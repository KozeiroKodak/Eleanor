#include "engine.h"
#include <iostream>
#include <string>
int main(int argc,char** argv) {
    if(argc!=2&&argc!=3)return 2;
    const bool qwen=argc==3&&std::string(argv[2])=="qwen";
    if(argc==3&&!qwen)return 2;
    std::atomic<bool> stop(false);
    try {
        Profile p; p.limit=48;p.keep=true;p.context=512;p.batch=32;p.threads=2;p.batch_threads=2;
        if(qwen){p.qwen=true;p.keep=false;p.limit=64;p.context=1024;
            auto r=generate(argv[1],"Escreva uma única linha Python que imprime 42. Não explique.",p,stop);
            std::cout<<"Qwen tokens="<<r.tokens<<" total="<<r.total_ms<<" ms\n"<<r.text<<"\n";
            p.keep=true;
            auto cold=generate(argv[1],"Escreva uma única linha Python que imprime 42. Não explique.",p,stop);
            auto warm=generate(argv[1],"Escreva uma única linha Python que imprime 42. Não explique.",p,stop);
            auto other=generate(argv[1],"Escreva uma única linha Python que imprime 17. Não explique.",p,stop);
            release_model();
            std::cout<<"KV reused="<<warm.reused_tokens<<" cold="<<cold.total_ms<<" warm="<<warm.total_ms<<"\n";
            return r.tokens>0&&r.text.find("42")!=std::string::npos&&r.text.find("print")!=std::string::npos&&warm.cached&&warm.reused_tokens>0&&cold.text==warm.text&&other.text.find("17")!=std::string::npos?0:1;
        }
        int calls=0;
        auto a=generate(argv[1],"Qual é a capital do Brasil? Responda em uma frase.",p,stop,[&](const std::string& s){if(!s.empty())calls++;});
        auto b=generate(argv[1],"Diga olá em português.",p,stop);
        release_model();
        p.keep=false;p.context=1024;p.batch=128;
        auto c=generate(argv[1],"Qual é a capital do Brasil?",p,stop);
        std::cout<<"cold="<<a.total_ms<<" warm="<<b.total_ms<<" cached="<<b.cached<<" callbacks="<<calls<<"\n"<<a.text<<"\n";
        stop=true;bool cancelled=false;try{generate(argv[1],"teste",p,stop);}catch(const std::exception&){cancelled=true;}
        return a.tokens>0&&b.tokens>0&&c.tokens>0&&!a.cached&&b.cached&&!c.cached&&calls>0&&cancelled?0:1;
    }catch(const std::exception& e){std::cerr<<e.what()<<"\n";return 1;}
}
