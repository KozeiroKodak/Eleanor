package io.github.kozeirokodak.eleanor;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.RecognitionListener;
import android.speech.RecognitionSupport;
import android.speech.RecognitionSupportCallback;
import java.util.List;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import java.util.ArrayList;

/** System service owns audio capture. All methods/callbacks run on the main thread. */
final class SystemSpeech {
    interface Callback {
        void ready();
        void partial(String text);
        void decoding();
        void result(VoiceTranscript transcript,String detail);
        void error(String detail);
        default void failure(SpeechFailure kind,String detail){error(detail);}
    }
    private final Context context;
    private final Handler main=new Handler(Looper.getMainLooper());
    private SpeechRecognizer recognizer;
    private int generation;
    private boolean ending,startedListening;
    private Runnable deadline;
    SystemSpeech(Context context){this.context=context;}
    static boolean available(Context c,boolean offline){
        try{return offline?Build.VERSION.SDK_INT>=31&&SpeechRecognizer.isOnDeviceRecognitionAvailable(c):SpeechRecognizer.isRecognitionAvailable(c);}
        catch(RuntimeException|LinkageError e){return false;}
    }
    static String unavailableReason(boolean offline){
        if(!offline)return "Serviço de reconhecimento Android indisponível.";
        if(Build.VERSION.SDK_INT<31)return "Reconhecimento offline do Android exige Android 12 ou superior.";
        return "Serviço de reconhecimento local não disponível neste aparelho. Use Vosk/Whisper sem internet.";
    }
    static boolean hasPortugueseBrazil(List<String> languages){return hasLocale(languages,"pt-BR");}
    static boolean hasLocale(List<String> languages,String target){
        if(languages==null)return false;for(String language:languages)if(language!=null&&target.equalsIgnoreCase(language.replace('_','-')))return true;
        return false;
    }
    void cancel(){
        ++generation;ending=false;startedListening=false;clearDeadline();
        SpeechRecognizer s=recognizer;recognizer=null;
        if(s!=null){try{s.cancel();}catch(RuntimeException ignored){}try{s.destroy();}catch(RuntimeException ignored){}}
    }
    private void clearDeadline(){if(deadline!=null){main.removeCallbacks(deadline);deadline=null;}}
    private boolean current(int g){return g==generation&&recognizer!=null;}
    private void fail(int g,Callback cb,String reason){fail(g,cb,SpeechFailure.TECHNICAL,reason);}
    private void fail(int g,Callback cb,SpeechFailure kind,String reason){if(current(g)){cancel();cb.failure(kind,reason);}}
    private void arm(int g,Callback cb,long delay,boolean finish){
        clearDeadline();deadline=()->{if(!current(g))return;if(finish)stop(g,cb);else fail(g,cb,SpeechFailure.TIMEOUT,"Tempo limite do serviço de reconhecimento");};main.postDelayed(deadline,delay);
    }
    private Callback callback;
    void finish(){if(recognizer!=null&&callback!=null)stop(generation,callback);}
    private void stop(int g,Callback cb){
        if(!current(g)||ending)return;ending=true;cb.decoding();
        try{recognizer.stopListening();arm(g,cb,6000,false);}
        catch(RuntimeException e){fail(g,cb,"Não foi possível finalizar a fala");}
    }
    void start(boolean offline,int maxMs,String inputMode,String previous,Callback cb){
        cancel();callback=cb;
        if(!available(context,offline)){cb.failure(SpeechFailure.UNAVAILABLE,unavailableReason(offline));return;}
        final int g=generation;final long start=SystemClock.elapsedRealtime();
        final boolean automatic=LanguagePolicy.AUTO.equals(inputMode);
        final String requested=LanguagePolicy.orDefault(automatic?previous:inputMode);
        final String[] reported={automatic?"":requested};
        try{
            if(offline){
                if(Build.VERSION.SDK_INT<31){cb.failure(SpeechFailure.UNAVAILABLE,"Reconhecimento offline exige Android 12 ou superior.");return;}
                recognizer=SpeechRecognizer.createOnDeviceSpeechRecognizer(context);
            }else recognizer=SpeechRecognizer.createSpeechRecognizer(context);
            recognizer.setRecognitionListener(new RecognitionListener(){
                public void onReadyForSpeech(Bundle b){if(current(g)&&!ending)cb.ready();}
                public void onBeginningOfSpeech(){}
                public void onRmsChanged(float rms){}
                public void onBufferReceived(byte[] b){}
                @Override public void onLanguageDetection(Bundle b){
                    if(Build.VERSION.SDK_INT>=34&&current(g)&&automatic&&b!=null&&b.getInt(SpeechRecognizer.LANGUAGE_DETECTION_CONFIDENCE_LEVEL)>=SpeechRecognizer.LANGUAGE_DETECTION_CONFIDENCE_LEVEL_CONFIDENT){String detected=LanguagePolicy.tag(b.getString(SpeechRecognizer.DETECTED_LANGUAGE));if(!detected.isEmpty())reported[0]=detected;}
                }
                public void onEndOfSpeech(){if(current(g)){ending=true;cb.decoding();arm(g,cb,6000,false);}}
                public void onError(int error){fail(g,cb,errorKind(error),errorLabel(error));}
                public void onResults(Bundle b){
                    if(!current(g))return;
                    String text=first(b);float[] scores=b==null?null:b.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES);
                    VoiceTranscript transcript=VoiceTranscript.system(text,scores==null||scores.length==0?Float.NaN:scores[0]).withLanguage(reported[0]);
                    String detail=(offline?"Android offline (serviço local)":"Android (serviço padrão; rede permitida)")+" | idioma inicial "+requested+" | detectado "+(reported[0].isEmpty()?"não informado":reported[0])+" | tempo "+(SystemClock.elapsedRealtime()-start)+" ms | filtros e detecção do serviço";
                    String alternatives=TranscriptContext.alternatives(b==null?null:b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION),scores);
                    if(!alternatives.isEmpty())detail+="\n"+alternatives;
                    cancel();if(text.isEmpty())cb.failure(SpeechFailure.NO_MATCH,"Serviço não retornou transcrição");else cb.result(transcript,detail);
                }
                public void onPartialResults(Bundle b){if(current(g)&&!ending){String s=first(b);if(!s.isEmpty())cb.partial(s);}}
                public void onEvent(int type,Bundle b){}
            });
            Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,requested);
            if(automatic&&Build.VERSION.SDK_INT>=34){i.putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION,true);i.putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH,RecognizerIntent.LANGUAGE_SWITCH_BALANCED); }
            i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true);
            i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,3);
            // Optional recognition hint; provider may ignore it. No personal vocabulary is sent.
            if(Build.VERSION.SDK_INT>=33)i.putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS,new ArrayList<>(java.util.Arrays.asList("Eleonor")));
            if(offline)i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true);
            if(offline&&Build.VERSION.SDK_INT>=33){
                // Service availability is not proof that a language model is installed.
                clearDeadline();
                deadline=()->begin(g,cb,i,maxMs);
                main.postDelayed(deadline,2500);
                try{
                    recognizer.checkRecognitionSupport(i,context.getMainExecutor(),new RecognitionSupportCallback(){
                        public void onSupportResult(RecognitionSupport support){
                            if(!current(g)||deadline==null||startedListening)return;
                            if(hasLocale(support.getInstalledOnDeviceLanguages(),requested))begin(g,cb,i,maxMs);
                            else if(hasLocale(support.getPendingOnDeviceLanguages(),requested))fail(g,cb,SpeechFailure.UNAVAILABLE,"Idioma "+requested+" offline: download pendente. Use Wi-Fi ou Whisper.");
                            else if(hasLocale(support.getSupportedOnDeviceLanguages(),requested))fail(g,cb,SpeechFailure.UNAVAILABLE,"Idioma "+requested+" offline não instalado. Baixe pelo Android no Wi-Fi ou use Whisper.");
                            else if(support.getInstalledOnDeviceLanguages().isEmpty()&&support.getSupportedOnDeviceLanguages().isEmpty())begin(g,cb,i,maxMs);
                            else fail(g,cb,SpeechFailure.UNAVAILABLE,"O serviço local não informou suporte ao idioma inicial. Use Whisper ou instale o idioma compatível.");
                        }
                        public void onError(int error){if(current(g)&&!startedListening)begin(g,cb,i,maxMs);}
                    });
                }catch(RuntimeException ex){begin(g,cb,i,maxMs);}
            }else begin(g,cb,i,maxMs);
        }catch(RuntimeException|LinkageError e){cancel();cb.error("Serviço de voz: "+e.getClass().getSimpleName());}
    }
    private void begin(int g,Callback cb,Intent i,int maxMs){
        if(!current(g)||startedListening)return;
        clearDeadline();startedListening=true;
        try{recognizer.startListening(i);if(current(g)&&!ending)arm(g,cb,maxMs,true);}
        catch(RuntimeException e){fail(g,cb,"Não foi possível iniciar reconhecimento: "+e.getClass().getSimpleName());}
    }
    private static String first(Bundle b){
        ArrayList<String> a=b==null?null:b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return a==null||a.isEmpty()||a.get(0)==null?"":a.get(0).trim();
    }
    static SpeechFailure errorKind(int e){
        switch(e){
            case SpeechRecognizer.ERROR_NO_MATCH:return SpeechFailure.NO_MATCH;
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:return SpeechFailure.SILENCE;
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:case SpeechRecognizer.ERROR_NETWORK:case SpeechRecognizer.ERROR_SERVER:case SpeechRecognizer.ERROR_SERVER_DISCONNECTED:return SpeechFailure.NETWORK;
            case SpeechRecognizer.ERROR_AUDIO:case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:case SpeechRecognizer.ERROR_TOO_MANY_REQUESTS:return SpeechFailure.BUSY;
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:return SpeechFailure.PERMISSION;
            case SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED:case SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE:return SpeechFailure.LANGUAGE;
            default:return SpeechFailure.TECHNICAL;
        }
    }
    static String errorLabel(int e){
        switch(e){
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:case SpeechRecognizer.ERROR_NETWORK:case SpeechRecognizer.ERROR_SERVER:case SpeechRecognizer.ERROR_SERVER_DISCONNECTED:return "Rede indisponível no serviço de voz; tente novamente ou selecione motor offline.";
            case SpeechRecognizer.ERROR_AUDIO:return CapturePolicy.SERVICE_BUSY+" — conflito de captura possível; tente somente áudio interno no gravador.";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:return "Permissão de microfone necessária.";
            case SpeechRecognizer.ERROR_NO_MATCH:return "Serviço não reconheceu uma frase; nova tentativa automática.";
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:return "Nenhuma fala detectada; nova tentativa automática.";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:return CapturePolicy.SERVICE_BUSY+" — reconhecedor ocupado; nova tentativa automática.";
            case SpeechRecognizer.ERROR_TOO_MANY_REQUESTS:return "Serviço de voz limitou as requisições; aguarde antes de tentar novamente.";
            case SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED:case SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE:return "Idioma indisponível neste serviço; instale o idioma ou selecione um motor compatível.";
            default:return "Falha no reconhecimento Android (código "+e+").";
        }
    }
}
