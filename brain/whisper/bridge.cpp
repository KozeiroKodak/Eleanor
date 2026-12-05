#include <jni.h>
#include <whisper.h>
#include <algorithm>
#include <vector>
#include <string>
#include <memory>
#include <stdexcept>
#include <mutex>
#include <cmath>
#include <sstream>
#include <iomanip>
#include <locale>
using WhisperPtr=std::unique_ptr<whisper_context,decltype(&whisper_free)>;
static WhisperPtr cached_whisper(nullptr,whisper_free);
static std::string cached_path;
static std::mutex whisper_mutex;
extern "C" JNIEXPORT void JNICALL Java_io_github_kozeirokodak_eleanor_WhisperEngine_releaseNative(JNIEnv*,jclass){std::lock_guard<std::mutex> lock(whisper_mutex);cached_whisper.reset();cached_path.clear();}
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
    JNIEnv* env,jclass,jbyteArray path,jshortArray audio,jint count,jint threads,jobject flag,jboolean keep,jbyteArray language){
    std::lock_guard<std::mutex> lock(whisper_mutex);
    try{
        if(!path||!audio||!flag||count<3200||count>320000||count>env->GetArrayLength(audio))throw std::runtime_error("Invalid PCM length");
        auto n=env->GetArrayLength(path);if(n<=0||n>4096)throw std::runtime_error("Invalid model path");
        std::string file(n,'\0');env->GetByteArrayRegion(path,0,n,reinterpret_cast<jbyte*>(&file[0]));
        std::vector<jshort> raw(count);env->GetShortArrayRegion(audio,0,count,raw.data());
        std::vector<float> pcm(count);for(int i=0;i<count;i++)pcm[i]=raw[i]/32768.f;
        std::fill(raw.begin(),raw.end(),0);
        JavaVM* vm=nullptr;env->GetJavaVM(&vm);
        jclass clazz=env->GetObjectClass(flag);
        if(!clazz)throw std::runtime_error("Cancellation unavailable");
        jmethodID get=env->GetMethodID(clazz,"get","()Z");
        if(!get){if(env->ExceptionCheck())env->ExceptionClear();env->DeleteLocalRef(clazz);throw std::runtime_error("Cancellation unavailable");}
        env->DeleteLocalRef(clazz);
        jobject global=env->NewGlobalRef(flag);if(!global)throw std::runtime_error("Cancellation allocation failed");
        struct Ref{JNIEnv* env;jobject value;~Ref(){env->DeleteGlobalRef(value);}} ref{env,global};
        Cancel cancel{vm,global,get};
        if(aborted(&cancel))return env->NewByteArray(0);
        auto cp=whisper_context_default_params();cp.use_gpu=false;
        WhisperPtr ctx(nullptr,whisper_free);
        if(cached_whisper&&cached_path==file)ctx=std::move(cached_whisper);else{cached_whisper.reset();ctx.reset(whisper_init_from_file_with_params(file.c_str(),cp));}
        cached_path.clear();
        if(!ctx||!whisper_is_multilingual(ctx.get()))throw std::runtime_error("Invalid multilingual Whisper model");
        if(aborted(&cancel))return env->NewByteArray(0);
        auto p=whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
        std::string lang="auto";
        if(language){int len=env->GetArrayLength(language);if(len<1||len>16)throw std::runtime_error("Invalid speech language");
            lang.resize(len);env->GetByteArrayRegion(language,0,len,reinterpret_cast<jbyte*>(&lang[0]));}
        if(lang!="auto"&&whisper_lang_id(lang.c_str())<0)throw std::runtime_error("Unsupported speech language");
        p.language=lang.c_str();p.translate=false;p.n_threads=std::clamp(static_cast<int>(threads),1,6);
        p.print_progress=false;p.print_realtime=false;p.print_timestamps=false;p.print_special=false;
        p.no_context=true;p.no_timestamps=true;p.temperature=0.0f;p.temperature_inc=0.0f;
        p.greedy.best_of=1;p.abort_callback=aborted;p.abort_callback_user_data=&cancel;
        int rc=whisper_full(ctx.get(),p,pcm.data(),count);
        std::fill(pcm.begin(),pcm.end(),0);
        if(aborted(&cancel))return env->NewByteArray(0);
        if(rc!=0)throw std::runtime_error("Whisper inference failed");
        std::string text;for(int i=0;i<whisper_full_n_segments(ctx.get());i++)text+=whisper_full_get_segment_text(ctx.get(),i);
        if(text.size()>4096)throw std::runtime_error("Transcript exceeds limit");
        // Whisper token scores are estimates, not calibrated word accuracy.
        double sum=0,min=1;int tokens=0;
        for(int i=0;i<whisper_full_n_segments(ctx.get());i++)for(int j=0;j<whisper_full_n_tokens(ctx.get(),i);j++){
            auto token=whisper_full_get_token_data(ctx.get(),i,j);
            if(token.id>=whisper_token_eot(ctx.get())||!std::isfinite(token.p)||token.p<0||token.p>1)continue;
            sum+=token.p;min=std::min(min,(double)token.p);tokens++;
        }
        std::ostringstream header;header.imbue(std::locale::classic());const char* detected=whisper_lang_str(whisper_full_lang_id(ctx.get()));header<<tokens<<" "<<(tokens?sum/tokens:0)<<" "<<(tokens?min:0)<<" "<<(detected?detected:"und")<<"\n\n";
        text=header.str()+text;
        if(keep==JNI_TRUE&&!aborted(&cancel)){cached_path=file;cached_whisper=std::move(ctx);}
        jbyteArray result=env->NewByteArray(static_cast<jsize>(text.size()));
        if(result&&!text.empty())env->SetByteArrayRegion(result,0,static_cast<jsize>(text.size()),reinterpret_cast<const jbyte*>(text.data()));
        return result;
    }catch(const std::exception& e){
        if(!env->ExceptionCheck()){jclass ise=env->FindClass("java/lang/IllegalStateException");if(ise){env->ThrowNew(ise,e.what());env->DeleteLocalRef(ise);}}
        return nullptr;
    }
}

extern "C" JNIEXPORT jlong JNICALL Java_io_github_kozeirokodak_eleanor_NeuralVad_open(
    JNIEnv* env,jclass,jbyteArray path){
    try{
        if(!path)return 0;
        int n=env->GetArrayLength(path);if(n<=0||n>4096)return 0;
        std::string file(n,'\0');env->GetByteArrayRegion(path,0,n,reinterpret_cast<jbyte*>(&file[0]));
        auto p=whisper_vad_default_context_params();p.n_threads=1;p.use_gpu=false;
        return reinterpret_cast<jlong>(whisper_vad_init_from_file_with_params(file.c_str(),p));
    }catch(...){return 0;}
}
extern "C" JNIEXPORT jfloat JNICALL Java_io_github_kozeirokodak_eleanor_NeuralVad_score(
    JNIEnv* env,jclass,jlong ptr,jshortArray pcm,jint count){
    try{
        if(!ptr||!pcm||count<=0||count>16000||count>env->GetArrayLength(pcm))return -1;
        auto* ctx=reinterpret_cast<whisper_vad_context*>(ptr);
        std::vector<jshort> raw(count);env->GetShortArrayRegion(pcm,0,count,raw.data());
        std::vector<float> x(count);for(int i=0;i<count;i++)x[i]=raw[i]/32768.f;
        if(!whisper_vad_detect_speech(ctx,x.data(),count))return -1;
        int n=whisper_vad_n_probs(ctx);float* probs=whisper_vad_probs(ctx);
        if(n<2||!probs)return -1;
        // Second-largest probability: at least two frames must be speech-like.
        float first=0,second=0;for(int i=0;i<n;i++){float p=probs[i];if(p>=first){second=first;first=p;}else if(p>second)second=p;}
        return second;
    }catch(...){return -1;}
}
extern "C" JNIEXPORT void JNICALL Java_io_github_kozeirokodak_eleanor_NeuralVad_destroy(
    JNIEnv*,jclass,jlong ptr){if(ptr)whisper_vad_free(reinterpret_cast<whisper_vad_context*>(ptr));}
