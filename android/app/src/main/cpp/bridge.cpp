#include <jni.h>
#include <atomic>
#include <string>
#include <stdexcept>
#include "engine.h"
static std::atomic<bool> cancelled(false);
static std::string bytes(JNIEnv* env,jbyteArray a) {
    if(!a)throw std::runtime_error("Missing input");
    std::string s(env->GetArrayLength(a),'\0');
    env->GetByteArrayRegion(a,0,s.size(),reinterpret_cast<jbyte*>(s.data()));
    return s;
}
static jbyteArray to_bytes(JNIEnv* env,const std::string& s){
    auto a=env->NewByteArray(s.size());
    if(a)env->SetByteArrayRegion(a,0,s.size(),reinterpret_cast<const jbyte*>(s.data()));
    return a;
}
extern "C" JNIEXPORT void JNICALL
Java_io_github_kozeirokodak_eleanor_NativeEngine_reset(JNIEnv*,jclass){cancelled.store(false);}
extern "C" JNIEXPORT void JNICALL
Java_io_github_kozeirokodak_eleanor_NativeEngine_cancel(JNIEnv*,jclass){cancelled.store(true);}
extern "C" JNIEXPORT void JNICALL
Java_io_github_kozeirokodak_eleanor_NativeEngine_releaseNative(JNIEnv*,jclass){release_model();}
extern "C" JNIEXPORT void JNICALL
Java_io_github_kozeirokodak_eleanor_NativeEngine_configureNative(JNIEnv*,jclass,jint slots){configure_cache(slots);}
extern "C" JNIEXPORT jbyteArray JNICALL
Java_io_github_kozeirokodak_eleanor_NativeEngine_cachedPaths(JNIEnv* env,jclass){return to_bytes(env,cached_paths());}
extern "C" JNIEXPORT jbyteArray JNICALL
Java_io_github_kozeirokodak_eleanor_NativeEngine_runNative(JNIEnv* env,jclass,jbyteArray path,jbyteArray prompt,jbyteArray policy,jint threads,jint bt,jint context,jint batch,jint limit,jboolean keep,jboolean qwen,jboolean plainGemma,jobject progress) {
    try {
        jclass cls=progress?env->GetObjectClass(progress):nullptr;
        jmethodID cb=cls?env->GetMethodID(cls,"onBytes","([B)V"):nullptr;
        if(env->ExceptionCheck())return nullptr;
        Profile p{threads,bt,context,batch,limit,keep==JNI_TRUE,qwen==JNI_TRUE,plainGemma==JNI_TRUE};
        auto r=generate(bytes(env,path),bytes(env,prompt),p,cancelled,[&](const std::string& text){
            if(!cb)return;
            auto a=to_bytes(env,text);
            if(a){env->CallVoidMethod(progress,cb,a);env->DeleteLocalRef(a);}
            if(env->ExceptionCheck())throw std::runtime_error("Progress callback failed");
        },bytes(env,policy));
        auto out="Tokens: "+std::to_string(r.tokens)+" | Carga: "+std::to_string(r.load_ms)+" ms | Primeiro token: "+std::to_string(r.first_ms)+" ms | Total: "+std::to_string(r.total_ms)+" ms | Cache: "+(r.cached?"SIM":"NÃO")+" | Prompt: "+std::to_string(r.prompt_tokens)+" | KV reutilizado: "+std::to_string(r.reused_tokens)+" | Contexto real: "+std::to_string(r.context)+" | Prefill: "+std::to_string(r.prefill_ms)+" ms\n\n"+r.text;
        return to_bytes(env,out);
    }catch(const std::exception& e){if(!env->ExceptionCheck())env->ThrowNew(env->FindClass("java/lang/IllegalStateException"),e.what());return nullptr;}
}
