#include "engine.h"
#include "llama.h"
#include <algorithm>
#include <chrono>
#include <memory>
#include <mutex>
#include <string>
#include <vector>

namespace {
struct CacheEntry {
    std::string path;
    std::unique_ptr<llama_model, void(*)(llama_model*)> model{nullptr, llama_model_free};
    std::unique_ptr<llama_context, void(*)(llama_context*)> context{nullptr, llama_context_free};
    std::vector<llama_token> tokens;
    int ctx=0, batch=0;
};
std::mutex lock;
std::deque<CacheEntry> cache;
int slots=1;
std::atomic<bool> cancelled{false};

struct Profile {
    int threads, batch_threads, context, batch, limit;
    bool keep, qwen, plain_gemma;
};

int64_t elapsed(std::chrono::steady_clock::time_point start) {
    return std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now()-start).count();
}

void release_all() {
    std::lock_guard<std::mutex> g(lock);
    cache.clear();
}

std::string generate(const std::string& path, const std::string& user, const std::string& policy,
                     Profile p, std::function<void(const std::string&)> progress, std::function<bool()> stopped) {
    auto start=std::chrono::steady_clock::now();
    cancelled=false;
    std::lock_guard<std::mutex> g(lock);
    llama_model_params mp=llama_model_default_params();
    mp.n_gpu_layers=0;
    auto model=std::unique_ptr<llama_model, void(*)(llama_model*)>(llama_model_load_from_file(path.c_str(), mp), llama_model_free);
    if (!model) throw std::runtime_error("Failed to load model");
    char arch[64]{};
    if (llama_model_meta_val_str(model.get(),"general.architecture",arch,sizeof(arch))<0 ||
        std::string(arch)!=(p.qwen?"qwen2":"gemma3") || llama_model_n_params(model.get())>(p.qwen?2000000000ULL:400000000ULL) ||
        (p.qwen&&llama_model_n_params(model.get())<1000000000ULL))
        throw std::runtime_error("Unexpected model architecture or size");
    const auto* vocab=llama_model_get_vocab(model.get());
    const char* tmpl=llama_model_chat_template(model.get(),nullptr);
    if (!tmpl) throw std::runtime_error("Missing chat template");
    std::string instruction=policy.empty()?"Responda somente à pergunta abaixo, em português brasileiro. Seja breve. Não invente fatos. Se não souber, diga que não sabe. Não se apresente sem ser perguntada.":policy;
    if(instruction.size()>1024)throw std::runtime_error("Invalid policy length");
    if(!p.qwen){
        const std::string verbose="Quando souber com segurança, responda sem rodeios. Se faltar uma informação, diga o que falta em uma frase.";
        const std::string concise="Seja breve e precisa. Se não souber, diga que não sabe.";
        const auto pos=instruction.find(verbose);
        if(pos!=std::string::npos)instruction.replace(pos,verbose.size(),concise);
    }
    if(instruction.find("Se não souber, diga")==std::string::npos)
        instruction+=" Se não souber, diga que não sabe.";
    char file_type[32]{};
    const bool gemma_q4_k_m = !p.qwen &&
        llama_model_meta_val_str(model.get(),"general.file_type",file_type,sizeof(file_type))>0 &&
        std::string(file_type)=="15";
    if(gemma_q4_k_m)
        instruction+=" Se a pergunta depender de informação pessoal, privada ou não fornecida pelo usuário, responda exatamente: Não tenho essa informação.";
    // Q4_K_M (file_type 15) terminates immediately with "Resposta:" suffix due to chat template EOG.
    // Use a neutral separator that does not trigger completion. Q8_0 retains validated format.
    std::string content;
    if(gemma_q4_k_m)
        content=instruction+"\n\n"+user+"\n";
    else if(p.plain_gemma)
        content=instruction+"\n\n"+user;
    else
        content=instruction+"\nPergunta: "+user+"\nResposta:";
    llama_chat_message msg[2]={{"user",content.c_str()},{"user",user.c_str()}};
    if(p.qwen){msg[0]={"system",instruction.c_str()};}
    const int nmsg=p.qwen?2:1;
    int len=llama_chat_apply_template(tmpl,msg,nmsg,true,nullptr,0);
    if (len<=0 || len>16384) throw std::runtime_error("Invalid chat template");
    std::vector<char> formatted(len+1);
    if (llama_chat_apply_template(tmpl,msg,nmsg,true,formatted.data(),formatted.size())!=len)
        throw std::runtime_error("Chat template failed");
    if(p.qwen){
        const std::string rendered(formatted.data(),len);
        if(rendered.find("<|im_start|>system\n")!=0||rendered.find("<|im_start|>user\n")==std::string::npos||
            rendered.rfind("<|im_start|>assistant\n")!=rendered.size()-std::string("<|im_start|>assistant\n").size())
            throw std::runtime_error("Unexpected Qwen ChatML template");
    }
    int need=-llama_tokenize(vocab,formatted.data(),len,nullptr,0,!p.qwen,true);
    if (need<=0 || need+p.limit>p.context) throw std::runtime_error("Context limit exceeded");
    std::vector<llama_token> tokens(need);
    if (llama_tokenize(vocab,formatted.data(),len,tokens.data(),need,!p.qwen,true)!=need)
        throw std::runtime_error("Tokenization failed");
    int chosen_ctx=512;
    for(int c: {512,1024,2048}) if(c>=need+p.limit && c<=p.context){chosen_ctx=c;break;}
    llama_context_params cp=llama_context_default_params();
    cp.n_ctx=chosen_ctx; cp.n_batch=p.batch; cp.n_ubatch=p.batch;
    cp.n_threads=p.threads; cp.n_threads_batch=p.batch_threads;
    auto ctx=std::unique_ptr<llama_context, void(*)(llama_context*)>(llama_init_from_model(model.get(), cp), llama_context_free);
    if (!ctx) throw std::runtime_error("Failed to create context");
    llama_batch batch=llama_batch_init(need,0,1);
    for(int i=0;i<need;i++){batch.token[i]=tokens[i];batch.pos[i]=i;batch.n_seq_id[i]=1;batch.seq_id[i][0]=0;batch.logits[i]=(i==need-1);}
    batch.n_tokens=need;
    if (llama_decode(ctx.get(),batch)!=0) throw std::runtime_error("Prefill failed");
    llama_batch_free(batch);
    auto sampler=std::unique_ptr<llama_sampler, void(*)(llama_sampler*)>(llama_sampler_chain_init(llama_sampler_chain_default_params()), llama_sampler_free);
    llama_sampler_chain_add(sampler.get(), llama_sampler_init_temp(0.7f));
    llama_sampler_chain_add(sampler.get(), llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
    struct Result { std::string text; int tokens=0; int64_t first_ms=0, total_ms=0; } result;
    int64_t last_progress=0;
    for(int i=0;i<p.limit;i++){
        if(stopped&&stopped()){cancelled=true;break;}
        if (cancelled.load()) throw std::runtime_error("Cancelled");
        llama_token tok=llama_sampler_sample(sampler.get(),ctx.get(),-1);
        if (llama_vocab_is_eog(vocab,tok)) break;
        std::vector<char> piece(256);
        int n=llama_token_to_piece(vocab,tok,piece.data(),piece.size(),0,false);
        if (n<0) { piece.resize(-n); n=llama_token_to_piece(vocab,tok,piece.data(),piece.size(),0,false); }
        if (n<0) throw std::runtime_error("Token conversion failed");
        result.text.append(piece.data(),n);
        if (result.tokens++==0) result.first_ms=elapsed(start);
        if(progress && elapsed(start)-last_progress>=120){progress(result.text);last_progress=elapsed(start);}
        if (i+1<p.limit && llama_decode(ctx.get(),llama_batch_get_one(&tok,1))!=0)
            throw std::runtime_error(cancelled.load()?"Cancelled":"Generation decode failed");
    }
    result.total_ms=elapsed(start);
    if (result.text.empty()) throw std::runtime_error("Model produced no text");
    if(progress)progress(result.text);
    return result.text;
}
}

extern "C" {
void eleanor_reset(){cancelled=true;}
void eleanor_cancel(){cancelled=true;}
void eleanor_release(){release_all();}
void eleanor_configure(int n){slots=std::max(1,n);}
std::string eleanor_run(const char* path, const char* prompt, const char* policy,
                        int threads, int bt, int context, int batch, int limit,
                        bool keep, bool qwen, bool plain, std::function<void(const std::string&)> progress,
                        std::function<bool()> stopped){
    Profile p{threads,bt,context,batch,limit,keep,qwen,plain};
    return generate(path,prompt,policy,p,progress,stopped);
}
}
