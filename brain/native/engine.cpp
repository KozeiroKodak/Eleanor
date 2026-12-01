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
Result generate(const std::string& path, const std::string& user, int threads,
                int limit, std::atomic<bool>& cancelled) {
    std::call_once(init, [] { llama_backend_init(); });
    if (user.empty() || user.size()>4096) throw std::runtime_error("Invalid prompt length");
    if (threads<1 || threads>4 || limit<1 || limit>96) throw std::runtime_error("Invalid inference profile");
    const auto start=Clock::now();
    if (cancelled.load()) throw std::runtime_error("Cancelled");
    auto mp=llama_model_default_params();
    mp.n_gpu_layers=0; mp.use_mmap=true; mp.use_mlock=false;
    std::unique_ptr<llama_model, decltype(&llama_model_free)> model(
        llama_model_load_from_file(path.c_str(),mp),llama_model_free);
    if (!model) throw std::runtime_error("Cannot load GGUF");
    const auto load=elapsed(start);
    if (cancelled.load()) throw std::runtime_error("Cancelled");
    char arch[64]{};
    if (llama_model_meta_val_str(model.get(),"general.architecture",arch,sizeof(arch))<0 ||
        std::string(arch)!="gemma3" || llama_model_n_params(model.get())>400000000ULL)
        throw std::runtime_error("Unexpected model architecture or size");
    auto cp=llama_context_default_params();
    cp.n_ctx=2048; cp.n_batch=128; cp.n_ubatch=128;
    cp.n_threads=threads; cp.n_threads_batch=threads;
    cp.abort_callback=abort_cb; cp.abort_callback_data=&cancelled;
    std::unique_ptr<llama_context, decltype(&llama_free)> ctx(llama_init_from_model(model.get(),cp),llama_free);
    if (!ctx) throw std::runtime_error("Cannot allocate context");
    const auto* vocab=llama_model_get_vocab(model.get());
    const char* tmpl=llama_model_chat_template(model.get(),nullptr);
    if (!tmpl) throw std::runtime_error("Missing chat template");
    std::string content="Seu nome e Eleanor. Responda em portugues brasileiro, de forma breve. Se nao souber, diga que nao sabe.\n"+user;
    llama_chat_message msg{"user",content.c_str()};
    int len=llama_chat_apply_template(tmpl,&msg,1,true,nullptr,0);
    if (len<=0 || len>16384) throw std::runtime_error("Invalid chat template");
    std::vector<char> formatted(len+1);
    if (llama_chat_apply_template(tmpl,&msg,1,true,formatted.data(),formatted.size())!=len)
        throw std::runtime_error("Chat template failed");
    int need=-llama_tokenize(vocab,formatted.data(),len,nullptr,0,true,true);
    if (need<=0 || need+limit>2048) throw std::runtime_error("Context limit exceeded");
    std::vector<llama_token> tokens(need);
    if (llama_tokenize(vocab,formatted.data(),len,tokens.data(),need,true,true)!=need)
        throw std::runtime_error("Tokenization failed");
    std::unique_ptr<llama_sampler,decltype(&llama_sampler_free)> sampler(llama_sampler_init_greedy(),llama_sampler_free);
    if (!sampler) throw std::runtime_error("Sampler failed");
    for (int pos=0;pos<need;pos+=128) {
        if (cancelled.load()) throw std::runtime_error("Cancelled");
        if (llama_decode(ctx.get(),llama_batch_get_one(tokens.data()+pos,std::min(128,need-pos)))!=0)
            throw std::runtime_error(cancelled.load()?"Cancelled":"Prompt decode failed");
    }
    Result result{"",0,load,-1,0};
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
        if (i+1<limit && llama_decode(ctx.get(),llama_batch_get_one(&tok,1))!=0)
            throw std::runtime_error(cancelled.load()?"Cancelled":"Generation decode failed");
    }
    result.total_ms=elapsed(start);
    if (result.text.empty()) throw std::runtime_error("Model produced no text");
    return result;
}
