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
    interface Listener{void state(String state,String detail);void heard(String text);void spoken();}
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final File files;private final Listener listener;private final ModuleConfig cfg;
    private volatile int epoch;
    private volatile AudioRecord recorder;
    private TextToSpeech tts;private boolean ttsReady,closed;
    private int speakingEpoch=-1;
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
            public void onError(String id){main.post(()->{if(!closed&&id.equals("eleanor-"+speakingEpoch)&&speakingEpoch==epoch)listener.state("idle","Falha na voz offline.");});}
            private void done(String id){main.post(()->{if(!closed&&id.equals("eleanor-"+speakingEpoch)&&speakingEpoch==epoch)listener.spoken();});}
        });
    }
    void stop(){
        ++epoch;
        AudioRecord a=recorder;if(a!=null)try{a.stop();}catch(RuntimeException ignored){}
        if(tts!=null)tts.stop();
    }
    void close(){closed=true;stop();if(tts!=null){tts.shutdown();tts=null;}worker.shutdown();}
    void speak(String text){
        stop();
        if(!ttsReady||tts==null){listener.state("idle","Instale uma voz offline pt-BR nas configurações de síntese Android.");return;}
        speakingEpoch=epoch;listener.state("speaking","Falando");
        if(tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,"eleanor-"+speakingEpoch)==TextToSpeech.ERROR){listener.state("idle","Falha de síntese");}
    }
    @SuppressLint("MissingPermission")
    void listen(){
        stop();final int e=epoch;
        if(!VoiceModel.ready(files)){listener.state("idle","Importe o modelo de voz português no laboratório.");return;}
        listener.state("listening","Preparando audição local...");
        worker.execute(()->{
            String text="",error=null;AudioRecord audio=null;
            try(Model model=new Model(VoiceModel.location(files).getAbsolutePath());Recognizer rec=new Recognizer(model,16000f)){
                if(e!=epoch)return;
                int min=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
                if(min<=0)throw new IllegalStateException("Microfone 16 kHz indisponível");
                audio=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min,6400)*2);
                recorder=audio;if(e!=epoch)return;
                audio.startRecording();
                if(audio.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException("Microfone indisponível");
                main.post(()->{if(e==epoch)listener.state("listening","Ouvindo...");});
                short[] buf=new short[1600];long end=SystemClock.elapsedRealtime()+cfg.listenMs;
                while(e==epoch&&SystemClock.elapsedRealtime()<end){
                    int n=audio.read(buf,0,buf.length);if(e!=epoch)return;
                    if(n<0)throw new IllegalStateException("Leitura de áudio: "+n);
                    if(n>0&&rec.acceptWaveForm(buf,n)){text=new JSONObject(rec.getResult()).optString("text").trim();if(!text.isEmpty())break;}
                }
                if(text.isEmpty()&&e==epoch)text=new JSONObject(rec.getFinalResult()).optString("text").trim();
            }catch(Exception|LinkageError ex){error=ex.getMessage();}
            finally{recorder=null;if(audio!=null){try{audio.stop();}catch(RuntimeException ignored){}audio.release();}}
            final String result=text,err=error;
            main.post(()->{if(e!=epoch||closed)return;if(err!=null)listener.state("idle","Audição: "+err);else if(result.isEmpty())listener.state("idle","Não ouvi uma frase. Toque em ouvir novamente.");else listener.heard(result);});
        });
    }
}
