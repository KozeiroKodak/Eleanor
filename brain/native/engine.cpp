#include "engine.h"
#include "llama.h"
#include <algorithm>
#include <chrono>
#include <memory>
#include <mutex>
#include <stdexcept>
#include <vector>

using Clock = std::chrono::steady_clock;
static long elapsed(Clock::time_point t) {
    return std::chrono::duration_cast<std::chrono::milliseconds>(Clock::now()-t).count();
}
static bool abort_cb(void* p) { return static_cast<std::atomic<bool>*>(p)->load(); }
static std::once_flag init;
using ModelPtr=std::unique_ptr<llama_model,decltype(&llama_model_free)>;
static ModelPtr cached_model(nullptr,llama_model_free);
static std::string cached_path;
static std::mutex engine_mutex;
void release_model() {
    std::lock_guard<std::mutex> lock(engine_mutex);
    cached_model.reset();cached_path.clear();
}
Result generate(const std::string& path,const std::string& user,Profile p,std::atomic<bool>& cancelled,Progress progress,const std::string& policy) {
    std::lock_guard<std::mutex> lock(engine_mutex);
    const int limit=p.limit;
    std::call_once(init, [] { llama_backend_init(); });
    if (user.empty() || user.size()>4096) throw std::runtime_error("Invalid prompt length");
    if (p.threads<1 || p.threads>8 || p.batch_threads<1 || p.batch_threads>8 || (p.context!=512&&p.context!=1024&&p.context!=2048) || (p.batch!=32&&p.batch!=64&&p.batch!=128&&p.batch!=256) || limit<1 || limit>128) throw std::runtime_error("Invalid inference profile");
    const auto start=Clock::now();
    if (cancelled.load()) throw std::runtime_error("Cancelled");
    auto mp=llama_model_default_params();
    mp.n_gpu_layers=0; mp.use_mmap=true; mp.use_mlock=false;
    mp.progress_callback=[](float,void* data){return !static_cast<std::atomic<bool>*>(data)->load();};
    mp.progress_callback_user_data=&cancelled;
    const bool hit=cached_model && cached_path==path;
    if(!hit){cached_model.reset();cached_path.clear();}
    ModelPtr model(nullptr,llama_model_free);
    if(hit) { model=std::move(cached_model);cached_path.clear(); }
    else model.reset(llama_model_load_from_file(path.c_str(),mp));
    if (!model) throw std::runtime_error(cancelled.load()?"Cancelled":"Cannot load GGUF");
    const auto load=elapsed(start);
    if (cancelled.load()) throw std::runtime_error("Cancelled");
    char arch[64]{};
    if (llama_model_meta_val_str(model.get(),"general.architecture",arch,sizeof(arch))<0 ||
        std::string(arch)!=(p.qwen?"qwen2":"gemma3") || llama_model_n_params(model.get())>(p.qwen?2000000000ULL:400000000ULL) ||
        (p.qwen&&llama_model_n_params(model.get())<1000000000ULL))
        throw std::runtime_error("Unexpected model architecture or size");
    auto cp=llama_context_default_params();
    cp.n_ctx=p.context; cp.n_batch=p.batch; cp.n_ubatch=p.batch;
    cp.n_threads=p.threads; cp.n_threads_batch=p.batch_threads;
    cp.abort_callback=abort_cb; cp.abort_callback_data=&cancelled;
    std::unique_ptr<llama_context, decltype(&llama_free)> ctx(llama_init_from_model(model.get(),cp),llama_free);
    if (!ctx) throw std::runtime_error("Cannot allocate context");
    const auto* vocab=llama_model_get_vocab(model.get());
    const char* tmpl=llama_model_chat_template(model.get(),nullptr);
    if (!tmpl) throw std::runtime_error("Missing chat template");
    const std::string instruction=policy.empty()?"Responda somente à pergunta abaixo, em português brasileiro. Seja breve. Não invente fatos. Se não souber, diga que não sabe. Não se apresente sem ser perguntada.":policy;
    if(instruction.size()>1024)throw std::runtime_error("Invalid policy length");
    std::string content=instruction+"\nPergunta: "+user+"\nResposta:";
    // Gemma does not accept a separate system role; Qwen uses ChatML system/user.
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
    if (need<=0 || need+limit>p.context) throw std::runtime_error("Context limit exceeded");
    std::vector<llama_token> tokens(need);
    if (llama_tokenize(vocab,formatted.data(),len,tokens.data(),need,!p.qwen,true)!=need)
        throw std::runtime_error("Tokenization failed");
    std::unique_ptr<llama_sampler,decltype(&llama_sampler_free)> sampler(llama_sampler_init_greedy(),llama_sampler_free);
    if (!sampler) throw std::runtime_error("Sampler failed");
    for (int pos=0;pos<need;pos+=p.batch) {
        if (cancelled.load()) throw std::runtime_error("Cancelled");
        if (llama_decode(ctx.get(),llama_batch_get_one(tokens.data()+pos,std::min(p.batch,need-pos)))!=0)
            throw std::runtime_error(cancelled.load()?"Cancelled":"Prompt decode failed");
    }
    Result result{"",0,load,-1,0,hit};
    long last_progress=-1000;
    for (int i=0;i<limit;i++) {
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
        if (i+1<limit && llama_decode(ctx.get(),llama_batch_get_one(&tok,1))!=0)
            throw std::runtime_error(cancelled.load()?"Cancelled":"Generation decode failed");
    }
    result.total_ms=elapsed(start);
    if (result.text.empty()) throw std::runtime_error("Model produced no text");
    if(progress)progress(result.text);
    ctx.reset();
    if(p.keep&&!cancelled.load()){cached_model=std::move(model);cached_path=path;}
    return result;
}
