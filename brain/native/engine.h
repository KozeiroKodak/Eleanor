#pragma once
#include <atomic>
#include <functional>
#include <string>
struct Result {
    std::string text;
    int tokens;
    long load_ms, first_ms, total_ms;
    bool cached=false;
    int prompt_tokens=0,reused_tokens=0,context=0;
    long prefill_ms=0;
};
struct Profile {
    int threads=4, batch_threads=4, context=1024, batch=128, limit=96;
    bool keep=false;
    bool qwen=false;
    bool plain_gemma=false;
};
using Progress=std::function<void(const std::string&)>;
Result generate(const std::string& path,const std::string& user,Profile profile,std::atomic<bool>& cancelled,Progress progress={},const std::string& policy="");
void release_model();

void configure_cache(int slots);
std::string cached_paths();
