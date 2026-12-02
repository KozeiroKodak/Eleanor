package io.github.kozeirokodak.eleanor;
import android.annotation.SuppressLint;
import android.content.Context;
import android.media.*;
import android.os.*;
import android.speech.tts.*;
import java.io.File;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;

final class LocalVoice {
    interface Listener{void state(String state,String detail);void partial(String text);void heard(VoiceTranscript transcript,String diagnostics);void spoken();}
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final File files;private final Listener listener;private final ModuleConfig cfg;
    private volatile int epoch;
    private volatile AudioRecord recorder;
    private TextToSpeech tts;private boolean ttsReady,closed;
    private int speakingEpoch=-1;
    private boolean active,listening;
    private volatile boolean finishRequested;
    boolean isActive(){return active;}
    boolean canFinish(){return listening;}
    void finish(){if(listening)finishRequested=true;}
    LocalVoice(Context c,ModuleConfig cfg,Listener l){
        this.cfg=cfg;
        files=c.getFilesDir();listener=l;
        tts=new TextToSpeech(c,status->main.post(()->{
            if(closed||status!=TextToSpeech.SUCCESS||tts==null)return;
            Set<Voice> voices=tts.getVoices();Voice best=null;
            if(voices!=null)for(Voice v:voices)if(!v.isNetworkConnectionRequired()&&"pt".equals(v.getLocale().getLanguage())&&"BR".equals(v.getLocale().getCountry())&&(v.getFeatures()==null||!v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))){if(best==null||v.getQuality()>best.getQuality())best=v;}
            if(best!=null&&tts.setVoice(best)==TextToSpeech.SUCCESS){tts.setSpeechRate(cfg.rate);tts.setPitch(cfg.pitch);ttsReady=true;}
        }));
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
            public void onStart(String id){}
            public void onDone(String id){done(id);}
            public void onError(String id){main.post(()->{if(!closed&&id.equals("eleanor-"+speakingEpoch)&&speakingEpoch==epoch){active=false;listener.state("idle","Falha na voz offline.");}});}
            private void done(String id){main.post(()->{if(!closed&&id.equals("eleanor-"+speakingEpoch)&&speakingEpoch==epoch){active=false;listener.spoken();}});}
        });
    }
    void stop(){
        ++epoch;active=false;listening=false;finishRequested=false;
        AudioRecord a=recorder;if(a!=null)try{a.stop();}catch(RuntimeException ignored){}
        if(tts!=null)tts.stop();
    }
    void close(){closed=true;stop();if(tts!=null){tts.shutdown();tts=null;}worker.shutdown();}
    void speak(String text){
        stop();
        if(!ttsReady||tts==null){listener.state("idle","Instale uma voz offline pt-BR nas configurações de síntese Android.");return;}
        speakingEpoch=epoch;active=true;listener.state("speaking","Falando");
        if(tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,"eleanor-"+speakingEpoch)==TextToSpeech.ERROR){active=false;listener.state("idle","Falha de síntese");}
    }
    @SuppressLint("MissingPermission")
    void listen(){
        stop();final int e=epoch;
        if(!VoiceModel.ready(files)){listener.state("idle","Importe o modelo de voz português no laboratório.");return;}
        active=true;listener.state("listening","Preparando audição local...");
        worker.execute(()->{
            VoiceTranscript transcript=null;String error=null,reason="limite de tempo";AudioRecord audio=null;
            VoiceTranscript.AudioStats stats=new VoiceTranscript.AudioStats();long began=0;int rate=0;
            try(Model model=new Model(VoiceModel.location(files).getAbsolutePath());Recognizer rec=new Recognizer(model,16000f)){
                if(e!=epoch)return;
                rec.setWords(true);
                rec.setEndpointerDelays(cfg.startSilenceMs/1000f,cfg.endSilenceMs/1000f,cfg.listenMs/1000f);
                int min=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
                if(min<=0)throw new IllegalStateException("Microfone 16 kHz indisponível");
                audio=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min,16000)*2);
                if(audio.getState()!=AudioRecord.STATE_INITIALIZED)throw new IllegalStateException("Falha ao inicializar microfone");
                rate=audio.getSampleRate();
                if(rate!=16000)throw new IllegalStateException("Taxa de amostragem inesperada: "+rate);
                recorder=audio;if(e!=epoch)return;
                audio.startRecording();
                if(audio.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException("Microfone indisponível");
                main.post(()->{if(e==epoch){listening=true;listener.state("listening","Ouvindo...");}});
                short[] buf=new short[1600];began=SystemClock.elapsedRealtime();long end=began+cfg.listenMs,lastPartial=0;
                while(e==epoch&&SystemClock.elapsedRealtime()<end&&!finishRequested){
                    int n=audio.read(buf,0,buf.length);if(e!=epoch)return;
                    if(n<0)throw new IllegalStateException("Leitura de áudio: "+n);
                    if(n==0)continue;
                    stats.add(buf,n);
                    if(rec.acceptWaveForm(buf,n)){
                        VoiceTranscript segment=VoiceTranscript.parse(rec.getResult());
                        if(!segment.text.isEmpty()){transcript=segment;reason="fim de frase";break;}
                    }else if(SystemClock.elapsedRealtime()-lastPartial>=300){
                        lastPartial=SystemClock.elapsedRealtime();
                        String partial=new JSONObject(rec.getPartialResult()).optString("partial","").trim();
                        if(!partial.isEmpty())main.post(()->{if(e==epoch&&listening)listener.partial(partial);});
                    }
                }
                if(transcript==null&&e==epoch){if(finishRequested)reason="finalização manual";transcript=VoiceTranscript.parse(rec.getFinalResult());}
            }catch(Exception|LinkageError ex){error=ex.getMessage();}
            finally{recorder=null;if(audio!=null){try{audio.stop();}catch(RuntimeException ignored){}audio.release();}}
            final VoiceTranscript result=transcript;final String err=error;
            final String diag=rate+" Hz | "+stats.label()+" | "+reason+" | "+(began==0?0:SystemClock.elapsedRealtime()-began)+" ms";
            main.post(()->{if(e!=epoch||closed)return;active=false;listening=false;finishRequested=false;
                if(err!=null)listener.state("idle","Audição: "+err);
                else if(result==null||result.text.isEmpty())listener.state("idle","Não ouvi uma frase. "+diag);
                else listener.heard(result,diag);
            });
        });
    }
}
