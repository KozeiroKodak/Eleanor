#pragma once
#include <atomic>
#include <string>
struct Result {
    std::string text;
    int tokens;
    long load_ms, first_ms, total_ms;
};
Result generate(const std::string& path, const std::string& user,
                int threads, int limit, std::atomic<bool>& cancelled);
