#include <jni.h>
#include <whisper.h>
#include <algorithm>
#include <vector>
#include <string>
#include <memory>
#include <stdexcept>
struct Cancel {JavaVM* vm;jobject flag;jmethodID get;};
static bool aborted(void* raw){
    auto* c=static_cast<Cancel*>(raw);
    JNIEnv* env=nullptr;bool attached=false;
    if(c->vm->GetEnv(reinterpret_cast<void**>(&env),JNI_VERSION_1_6)!=JNI_OK){
        if(c->vm->AttachCurrentThread(&env,nullptr)!=JNI_OK)return true;
        attached=true;
    }
    bool value=env->CallBooleanMethod(c->flag,c->get)==JNI_TRUE;
    if(env->ExceptionCheck()){env->ExceptionClear();value=true;}
    if(attached)c->vm->DetachCurrentThread();
    return value;
}
extern "C" JNIEXPORT jbyteArray JNICALL Java_io_github_kozeirokodak_eleanor_WhisperEngine_decode(
    JNIEnv* env,jclass,jbyteArray path,jshortArray audio,jint count,jint threads,jobject flag){
    try{
        if(!path||!audio||!flag||count<3200||count>320000||count>env->GetArrayLength(audio))throw std::runtime_error("Invalid PCM length");
        auto n=env->GetArrayLength(path);if(n<=0||n>4096)throw std::runtime_error("Invalid model path");
        std::string file(n,'\0');env->GetByteArrayRegion(path,0,n,reinterpret_cast<jbyte*>(&file[0]));
        std::vector<jshort> raw(count);env->GetShortArrayRegion(audio,0,count,raw.data());
        std::vector<float> pcm(count);for(int i=0;i<count;i++)pcm[i]=raw[i]/32768.f;
        std::fill(raw.begin(),raw.end(),0);
        JavaVM* vm=nullptr;env->GetJavaVM(&vm);
        jclass clazz=env->GetObjectClass(flag);jmethodID get=env->GetMethodID(clazz,"get","()Z");
        if(!get)throw std::runtime_error("Cancellation unavailable");
        jobject global=env->NewGlobalRef(flag);if(!global)throw std::runtime_error("Cancellation allocation failed");
        struct Ref{JNIEnv* env;jobject value;~Ref(){env->DeleteGlobalRef(value);}} ref{env,global};
        Cancel cancel{vm,global,get};
        if(aborted(&cancel))return env->NewByteArray(0);
        auto cp=whisper_context_default_params();cp.use_gpu=false;
        std::unique_ptr<whisper_context,decltype(&whisper_free)> ctx(whisper_init_from_file_with_params(file.c_str(),cp),whisper_free);
        if(!ctx||!whisper_is_multilingual(ctx.get()))throw std::runtime_error("Invalid multilingual Whisper model");
        if(aborted(&cancel))return env->NewByteArray(0);
        auto p=whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
        p.language="pt";p.translate=false;p.n_threads=std::clamp(static_cast<int>(threads),1,6);
        p.print_progress=false;p.print_realtime=false;p.print_timestamps=false;p.print_special=false;
        p.no_context=true;p.no_timestamps=true;p.temperature=0.0f;p.temperature_inc=0.0f;
        p.greedy.best_of=1;p.abort_callback=aborted;p.abort_callback_user_data=&cancel;
        int rc=whisper_full(ctx.get(),p,pcm.data(),count);
        std::fill(pcm.begin(),pcm.end(),0);
        if(aborted(&cancel))return env->NewByteArray(0);
        if(rc!=0)throw std::runtime_error("Whisper inference failed");
        std::string text;for(int i=0;i<whisper_full_n_segments(ctx.get());i++)text+=whisper_full_get_segment_text(ctx.get(),i);
        if(text.size()>4096)throw std::runtime_error("Transcript exceeds limit");
        jbyteArray result=env->NewByteArray(static_cast<jsize>(text.size()));
        if(result&&!text.empty())env->SetByteArrayRegion(result,0,static_cast<jsize>(text.size()),reinterpret_cast<const jbyte*>(text.data()));
        return result;
    }catch(const std::exception& e){if(!env->ExceptionCheck())env->ThrowNew(env->FindClass("java/lang/IllegalStateException"),e.what());return nullptr;}
}
