#include "engine.h"
#include <iostream>
int main(int argc,char** argv) {
    if (argc!=2) return 2;
    std::atomic<bool> stop(false);
    try {
        auto r=generate(argv[1],"Qual e a capital do Brasil? Responda em uma frase.",4,48,stop);
        std::cout<<"tokens="<<r.tokens<<" load_ms="<<r.load_ms<<" first_ms="<<r.first_ms<<" total_ms="<<r.total_ms<<"\n"<<r.text<<"\n";
        return r.tokens>0 && r.tokens<=48 && r.first_ms>=0 ? 0:1;
    } catch(const std::exception& e) { std::cerr<<e.what()<<"\n"; return 1; }
}
