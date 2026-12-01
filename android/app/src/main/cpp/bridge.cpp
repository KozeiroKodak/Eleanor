#include <jni.h>
#include <atomic>
#include <string>
#include <stdexcept>
#include "engine.h"
static std::atomic<bool> cancelled(false);
static std::string bytes(JNIEnv* env,jbyteArray a) {
    if (!a) throw std::runtime_error("Missing input");
    std::string s(env->GetArrayLength(a),'\0');
    env->GetByteArrayRegion(a,0,s.size(),reinterpret_cast<jbyte*>(s.data()));
    return s;
}
extern "C" JNIEXPORT void JNICALL
Java_io_github_kozeirokodak_eleanor_NativeEngine_reset(JNIEnv*,jclass) { cancelled.store(false); }
extern "C" JNIEXPORT void JNICALL
Java_io_github_kozeirokodak_eleanor_NativeEngine_cancel(JNIEnv*,jclass) { cancelled.store(true); }
extern "C" JNIEXPORT jbyteArray JNICALL
Java_io_github_kozeirokodak_eleanor_NativeEngine_run(JNIEnv* env,jclass,jbyteArray path,jbyteArray prompt,jint threads) {
    try {
        auto r=generate(bytes(env,path),bytes(env,prompt),threads,96,cancelled);
        auto out="Tokens: "+std::to_string(r.tokens)+" | Carga: "+std::to_string(r.load_ms)+" ms | Primeiro token: "+std::to_string(r.first_ms)+" ms | Total: "+std::to_string(r.total_ms)+" ms\n\n"+r.text;
        auto a=env->NewByteArray(out.size());
        if (a) env->SetByteArrayRegion(a,0,out.size(),reinterpret_cast<const jbyte*>(out.data()));
        return a;
    } catch(const std::exception& e) {
        env->ThrowNew(env->FindClass("java/lang/IllegalStateException"),e.what());
        return nullptr;
    }
}
