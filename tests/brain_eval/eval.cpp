#include "engine.h"
#include <atomic>
#include <fstream>
#include <iostream>
#include <string>
#include <algorithm>
int main(int argc,char** argv){
    if(argc!=5)return 2;
    std::ifstream policies(argv[3]),questions(argv[4]);
    std::string policy,question;
    Profile p;p.qwen=std::string(argv[2])=="qwen";p.context=p.qwen?1024:512;p.limit=p.qwen?96:48;
    p.batch=p.qwen?64:32;p.threads=2;p.batch_threads=2;p.keep=true;
    std::atomic<bool> stop(false);
    if(!policies||!questions)return 2;
    int pi=0;
    while(std::getline(policies,policy)){
        p.plain_gemma=pi==1&&!p.qwen;
        questions.clear();questions.seekg(0);
        int qi=0;
        while(std::getline(questions,question)){
            try{
                auto r=generate(argv[1],question,p,stop,{},policy);
                std::string text=r.text;
                std::replace(text.begin(),text.end(),'\n',' ');
                std::replace(text.begin(),text.end(),'\r',' ');
                std::replace(text.begin(),text.end(),'\t',' ');
                std::cout<<"EVAL\t"<<pi<<"\t"<<qi<<"\t"<<r.tokens<<"\t"<<r.total_ms<<"\t"<<text<<std::endl;
            }catch(const std::exception& e){
                if(std::string(e.what())=="Model produced no text"){
                    std::cout<<"EVAL\t"<<pi<<"\t"<<qi<<"\t0\t0\t"<<std::endl;
                }else{std::cerr<<e.what()<<std::endl;return 1;}
            }
            qi++;
        }
        pi++;release_model();
    }
    // Empty candidates are measured by evaluate.py. The bounded recovery result must still be nonempty.
    return pi==2?0:1;
}
