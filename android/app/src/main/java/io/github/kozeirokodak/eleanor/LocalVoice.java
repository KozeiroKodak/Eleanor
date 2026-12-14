package io.github.kozeirokodak.eleanor;
import android.annotation.SuppressLint;
import android.content.Context;
import android.app.ActivityManager;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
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
    interface Listener{void state(String state,String detail);void partial(String text);void heard(VoiceTranscript transcript,String diagnostics);void spoken();void interrupted();void audioNotice(String detail);default void failed(SpeechFailure kind,String detail){state("idle",detail);}}
    private final Handler main=new Handler(Looper.getMainLooper());
    private static final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Context context;private final String sessionMode;private final SystemSpeech systemSpeech;private boolean usingSystem;
    private static final ScheduledExecutorService GUARD=Executors.newSingleThreadScheduledExecutor();
    private AtomicBoolean whisperCancel;
    private Model cachedVosk;private String voskPath="";
    private void releaseVosk(){if(cachedVosk!=null){cachedVosk.close();cachedVosk=null;voskPath="";}}
    private void releaseWhisper(){try{WhisperEngine.release();}catch(LinkageError ignored){}}
    void releaseIdle(){worker.execute(()->{releaseVosk();releaseWhisper();});}
    private Model voskModel(String path) throws java.io.IOException {if(cachedVosk!=null&&!voskPath.equals(path))releaseVosk();if(cachedVosk==null){cachedVosk=new Model(path);voskPath=path;}return cachedVosk;}
    private boolean retainSpeech(){return !closed&&DeviceStats.retain(context,cfg.runtime,sessionMode,cfg.runtime.reserveMiB);}
    private final File files;private final Listener listener;private final ModuleConfig cfg;
    private volatile int epoch;
    private volatile AudioRecord recorder;
    private TextToSpeech tts;private boolean ttsReady;private volatile boolean closed;
    private int speakingEpoch=-1;
    private volatile boolean active,listening;
    private volatile boolean speaking,bargeIn,filtersRequested=true,recordingCompatibility;
    private volatile long speechEndedAt;
    private final AudioManager audioManager;
    private AudioFocusRequest focusRequest;private boolean focusHeld;
    private volatile String lastSpokenText="";
    private final Object preambleLock=new Object();private short[] pendingPreamble;private int pendingPreambleCount;
    private static final class Preamble{final short[] data;final int count;Preamble(short[] d,int n){data=d;count=n;}}
    private AudioManager.OnAudioFocusChangeListener focusListener;
    void setFilters(boolean on){filtersRequested=on;}
    void setRecordingCompatibility(boolean enabled){recordingCompatibility=enabled;configurePlayback();}
    private AudioAttributes playbackAttributes(){
        return new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .setAllowedCapturePolicy(recordingCompatibility?AudioAttributes.ALLOW_CAPTURE_BY_ALL:AudioAttributes.ALLOW_CAPTURE_BY_SYSTEM).build();
    }
    private void configurePlayback(){
        if(tts==null)return;
        try{tts.setAudioAttributes(playbackAttributes());}
        catch(RuntimeException ignored){}
    }
    private void requestFocus(){
        if(audioManager==null||focusHeld)return;
        try{
            if(focusRequest==null)focusRequest=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(playbackAttributes()).setWillPauseWhenDucked(false)
                .setOnAudioFocusChangeListener(focusListener).build();
            focusHeld=audioManager.requestAudioFocus(focusRequest)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        }catch(RuntimeException ignored){}
    }
    private void abandonFocus(){
        if(audioManager==null||!focusHeld)return;
        try{if(focusRequest!=null)audioManager.abandonAudioFocusRequest(focusRequest);}catch(RuntimeException ignored){}
        focusHeld=false;
    }
    private boolean micGranted(){
        return context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==android.content.pm.PackageManager.PERMISSION_GRANTED;
    }
    /** Let the speaker tail decay before the next capture; never mutates the PCM. */
    private void waitEchoTail(){
        long since=speechEndedAt;if(since<=0)return;
        long wait=350-(SystemClock.elapsedRealtime()-since);
        if(wait>0)SystemClock.sleep(wait);
    }
    private boolean echoRisk(boolean hadPreamble){
        long since=speechEndedAt<=0?Long.MAX_VALUE:SystemClock.elapsedRealtime()-speechEndedAt;
        return VoiceContinuity.echoWindow(hadPreamble,since);
    }
    private void clearPreamble(){
        synchronized(preambleLock){pendingPreamble=null;pendingPreambleCount=0;}
    }
    private void keepPreamble(short[] source,int count){
        if(source==null||count<=0){clearPreamble();return;}
        int n=Math.min(count,Math.min(source.length,VoiceContinuity.PREAMBLE_MS*16));
        short[] copy=new short[n];System.arraycopy(source,0,copy,0,n);
        synchronized(preambleLock){pendingPreamble=copy;pendingPreambleCount=n;}
    }
    private Preamble takePreamble(){
        synchronized(preambleLock){
            Preamble value=new Preamble(pendingPreamble,pendingPreambleCount);
            pendingPreamble=null;pendingPreambleCount=0;return value;
        }
    }
    private String inputLanguage=LanguagePolicy.AUTO,previousLanguage=LanguagePolicy.DEFAULT,outputLanguage=LanguagePolicy.DEFAULT;
    void setLanguages(String input,String previous,String output){inputLanguage=input;previousLanguage=LanguagePolicy.orDefault(previous);outputLanguage=LanguagePolicy.orDefault(output);}
    private boolean selectTtsVoice(String tag){
        if(tts==null||!ttsReady)return false;Locale target=Locale.forLanguageTag(tag);Voice best=null;int rank=Integer.MIN_VALUE;
        String preferred=context.getSharedPreferences(VoiceSettingsActivity.PREFS,0).getString(VoiceSettingsActivity.KEY,"");
        try{Set<Voice> voices=tts.getVoices();if(voices!=null)for(Voice v:voices){
            if(v.isNetworkConnectionRequired()||!target.getLanguage().equals(v.getLocale().getLanguage())||(v.getFeatures()!=null&&v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)))continue;
            if(v.getName().equals(preferred))return tts.setVoice(v)==TextToSpeech.SUCCESS;
            int score=v.getQuality()+(v.getLocale().equals(target)?10000:0);if(best==null||score>rank){best=v;rank=score;}
        }
        return best!=null&&tts.setVoice(best)==TextToSpeech.SUCCESS;}catch(RuntimeException e){return false;}
    }
    private boolean filters(){return cfg.audioFilters&&filtersRequested;}
    boolean isSpeaking(){return speaking;}
    void setBargeIn(boolean enabled){bargeIn=enabled;}
    void interrupt(){if(speaking){stop();listener.interrupted();}}
    private volatile boolean finishRequested;
    boolean isActive(){return active;}
    boolean canFinish(){return listening;}
    void finish(){if(listening){if(usingSystem)systemSpeech.finish();else finishRequested=true;}}
    LocalVoice(Context c,ModuleConfig cfg,String mode,Listener l){
        this.sessionMode=mode;this.cfg=cfg;context=c.getApplicationContext();systemSpeech=new SystemSpeech(context);
        audioManager=(AudioManager)context.getSystemService(Context.AUDIO_SERVICE);
        files=c.getFilesDir();listener=l;
        focusListener=change->{
            if(change==AudioManager.AUDIOFOCUS_LOSS||change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)main.post(()->{
                if(speaking){stop();listener.state("idle","Fala interrompida: foco de áudio perdido para outro aplicativo.");}
            });
        };
        tts=new TextToSpeech(c,status->main.post(()->{
            if(closed||status!=TextToSpeech.SUCCESS||tts==null)return;
            ttsReady=true;tts.setSpeechRate(cfg.rate);tts.setPitch(cfg.pitch);
        }));
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
            public void onStart(String id){}
            public void onDone(String id){done(id);}
            public void onError(String id){main.post(()->{if(!closed&&id.equals("eleanor-"+speakingEpoch)&&speakingEpoch==epoch){speaking=false;active=false;speechEndedAt=SystemClock.elapsedRealtime();abandonFocus();listener.state("idle","Falha na voz offline.");}});}
            private void done(String id){main.post(()->{if(!closed&&id.equals("eleanor-"+speakingEpoch)&&speakingEpoch==epoch){speaking=false;active=false;speechEndedAt=SystemClock.elapsedRealtime();abandonFocus();listener.spoken();}});}
        });
    }
    void stop(){
        boolean wasSpeaking=speaking;
        ++epoch;usingSystem=false;systemSpeech.cancel();speaking=false;if(whisperCancel!=null)whisperCancel.set(true);active=false;listening=false;finishRequested=false;
        if(wasSpeaking)speechEndedAt=SystemClock.elapsedRealtime();
        AudioRecord a=recorder;if(a!=null)try{a.stop();}catch(RuntimeException ignored){}
        if(tts!=null)tts.stop();
        abandonFocus();
    }
    void close(){closed=true;stop();clearPreamble();releaseIdle();if(tts!=null){tts.shutdown();tts=null;}}
    void speak(String text){speak(text,true);}
    void speakNotice(String text){speak(text,false);}
    private void speak(String text,boolean allowInterruption){
        stop();clearPreamble();lastSpokenText=text==null?"":text;
        if(!selectTtsVoice(outputLanguage)){listener.state("idle","Voz offline "+outputLanguage+" indisponível. Instale o idioma nas configurações de síntese Android; resposta textual preservada.");return;}
        configurePlayback();requestFocus();speakingEpoch=epoch;speaking=true;active=true;listener.state("speaking","Falando");
        if(tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,"eleanor-"+speakingEpoch)==TextToSpeech.ERROR){speaking=false;active=false;speechEndedAt=SystemClock.elapsedRealtime();abandonFocus();listener.state("idle","Falha de síntese");}
        else if(allowInterruption){
            final int e=speakingEpoch;
            if(bargeIn&&!filters())notice(e,VoiceContinuity.interruptionLabel(VoiceContinuity.Interruption.NO_FILTERS));
            else if(bargeIn&&recordingCompatibility)notice(e,VoiceContinuity.interruptionLabel(VoiceContinuity.Interruption.SCREEN_RECORDING));
            else if(bargeIn&&!micGranted())notice(e,VoiceContinuity.interruptionLabel(VoiceContinuity.Interruption.NO_PERMISSION));
            else if(bargeIn)monitorInterruption(e);
        }
    }
    @SuppressLint("MissingPermission")
    void listen(SpeechModels.Choice choice){
        stop();final int e=epoch;
        if(!micGranted()){listener.failed(SpeechFailure.PERMISSION,"Permissão de microfone necessária.");return;}
        if(choice.network()&&!OnlineEngine.enabled(OnlineResearch.prefs(context))){listener.failed(SpeechFailure.UNAVAILABLE,"Eleonor online desativada. Selecione audição offline.");return;}
        Preamble pre=takePreamble();
        if(choice.system()){listenSystem(choice,e,pre);return;}
        if(choice.whisper()){listenWhisper(choice,e,inputLanguage,pre);return;}
        if(!LanguagePolicy.supportsVosk(inputLanguage)){listener.failed(SpeechFailure.UNAVAILABLE,"Vosk importado é português. Selecione Whisper ou Google para este idioma.");return;}
        if(!VoiceModel.ready(files)){listener.failed(SpeechFailure.UNAVAILABLE,"Importe o modelo de voz português no laboratório.");return;}
        active=true;listener.state("listening","Preparando audição local...");
        worker.execute(()->{
            VoiceTranscript transcript=null;String error=null,reason="limite de tempo",effects="";AudioRecord audio=null;AudioFrontEnd front=null;
            VoiceTranscript.AudioStats stats=new VoiceTranscript.AudioStats();long began=0;int rate=0;
            AudioSignal signal=new AudioSignal(filters());SpeechDetector detector=null;String vadLabel="";
            final short[] seed=pre.data;final int seedCount=pre.count;
            if(e!=epoch)return;
            try{releaseWhisper();
                ActivityManager.MemoryInfo mem=memory();if(mem.lowMemory||mem.availMem<350L*1048576||thermal()>=4)throw new IllegalStateException("RAM/temperatura insuficiente para Vosk");
                try(Recognizer rec=new Recognizer(voskModel(VoiceModel.location(files).getAbsolutePath()),16000f)){
                if(e!=epoch)return;
                rec.setWords(true);
                rec.setEndpointerDelays(cfg.startSilenceMs/1000f,cfg.endSilenceMs/1000f,cfg.listenMs/1000f);
                if(seedCount>0&&e==epoch&&rec.acceptWaveForm(seed,seedCount)){
                    VoiceTranscript segment=VoiceTranscript.parse(rec.getResult());
                    if(!segment.text.isEmpty()){transcript=segment;reason="início preservado";}
                }
                if(transcript==null){
                    waitEchoTail();
                    int min=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
                    if(min<=0)throw new IllegalStateException("Microfone 16 kHz indisponível");
                    audio=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min,16000)*2);
                    if(audio.getState()!=AudioRecord.STATE_INITIALIZED)throw new IllegalStateException("Falha ao inicializar microfone");
                    front=new AudioFrontEnd(audio,filters());effects=front.label();detector=new SpeechDetector(context,cfg);
                    rate=audio.getSampleRate();
                    if(rate!=16000)throw new IllegalStateException("Taxa de amostragem inesperada: "+rate);
                    recorder=audio;if(e!=epoch)return;
                    audio.startRecording();
                    if(audio.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException("Microfone indisponível");
                    main.post(()->{if(e==epoch){listening=true;listener.state("listening","Ouvindo...");}});
                    CaptureInput input=new CaptureInput();short[] buf=new short[1600];began=SystemClock.elapsedRealtime();long end=began+cfg.listenMs,lastPartial=0;
                    while(e==epoch&&SystemClock.elapsedRealtime()<end&&!finishRequested){
                        int n=input.read(audio,buf,buf.length);if(e!=epoch)return;
                        if(CaptureAvailability.silenced(audio))throw new IllegalStateException(CaptureAvailability.MESSAGE);
                        if(n<0)throw new IllegalStateException("Leitura de áudio: "+n);
                        if(n==0)continue;
                        stats.add(buf,n);signal.process(buf,n);boolean endpoint=detector.add(buf,n);
                        if(rec.acceptWaveForm(buf,n)){
                            VoiceTranscript segment=VoiceTranscript.parse(rec.getResult());
                            if(!segment.text.isEmpty()){transcript=segment;reason="fim de frase";break;}
                        }else if(SystemClock.elapsedRealtime()-lastPartial>=300){
                            lastPartial=SystemClock.elapsedRealtime();
                            String partial=new JSONObject(rec.getPartialResult()).optString("partial","").trim();
                            if(!partial.isEmpty())main.post(()->{if(e==epoch&&listening)listener.partial(partial);});
                        }
                        if(endpoint){reason=detector.hasSpeech()?"fim de fala (VAD)":"sem fala";break;}
                    }
                    if(transcript==null&&e==epoch){if(finishRequested)reason="finalização manual";transcript=VoiceTranscript.parse(rec.getFinalResult());}
                    vadLabel=detector.label();
                }else{rate=16000;effects="pré-roll";vadLabel="início preservado";}
                }
            }catch(Exception|LinkageError|OutOfMemoryError ex){error=ex.getClass().getSimpleName()+": "+ex.getMessage();}
            finally{recorder=null;if(detector!=null)detector.close();if(front!=null)front.close();if(audio!=null){try{audio.stop();}catch(RuntimeException ignored){}audio.release();}if(error!=null||e!=epoch||!retainSpeech())releaseVosk();}
            final VoiceTranscript result=transcript;final String err=error;
            final String diag="Vosk | "+rate+" Hz | "+effects+" | "+vadLabel+" | "+signal.label()+" | "+stats.label()+" | "+reason+(seedCount>0?" | pré-roll "+(seedCount/16)+" ms":"")+" | "+(began==0?0:SystemClock.elapsedRealtime()-began)+" ms";
            main.post(()->{if(e!=epoch||closed)return;active=false;listening=false;finishRequested=false;
                if(err!=null)listener.failed(CaptureAvailability.failure(err),"Audição: "+err);
                else if(result==null||result.text.isEmpty())listener.failed(SpeechFailure.NO_MATCH,"Não ouvi uma frase. "+diag);
                else if(echoRisk(seedCount>0)&&VoiceContinuity.looksLikeEcho(result.text,lastSpokenText))listener.failed(SpeechFailure.ECHO,"Eco da própria voz descartado. "+diag);
                else listener.heard(result.withLanguage(LanguagePolicy.DEFAULT),diag);
            });
        });
    }
    private void listenSystem(SpeechModels.Choice choice,int e,Preamble pre){
        if(!micGranted()){listener.failed(SpeechFailure.PERMISSION,"Permissão de microfone necessária.");return;}
        if(!SystemSpeech.available(context,!choice.network())){listener.failed(SpeechFailure.UNAVAILABLE,"Reconhecimento "+choice.label+" indisponível; selecione outro motor.");return;}
        ActivityManager.MemoryInfo mem=memory();
        if(mem.lowMemory||mem.availMem<350L*1048576||thermal()>=4){listener.failed(SpeechFailure.UNAVAILABLE,"RAM/temperatura insuficiente para reconhecimento Android");return;}
        active=true;usingSystem=true;listener.state("listening","Preparando "+choice.label+"...");
        final boolean hadPreamble=pre.count>0;
        // Wait for prior local capture/decoder to release its microphone; no concurrent AudioRecord.
        worker.execute(()->{
            releaseVosk();releaseWhisper();
            main.post(()->{
                if(closed||e!=epoch||!usingSystem)return;
                if(hadPreamble)listener.audioNotice("Motor Android reinicia a captura; o início anterior não é reutilizado neste motor.");
                systemSpeech.start(!choice.network(),cfg.listenMs,inputLanguage,previousLanguage,new SystemSpeech.Callback(){
                    private boolean valid(){return !closed&&e==epoch&&usingSystem;}
                    public void ready(){if(valid()){listening=true;listener.state("listening","Ouvindo... "+choice.label);}}
                    public void partial(String text){if(valid())listener.partial(text);}
                    public void decoding(){if(valid()){listening=false;listener.state("thinking","Transcrevendo com "+choice.label+"...");}}
                    public void result(VoiceTranscript t,String detail){
                        if(!valid())return;
                        active=listening=usingSystem=false;
                        if(echoRisk(hadPreamble)&&VoiceContinuity.looksLikeEcho(t.text,lastSpokenText))listener.failed(SpeechFailure.ECHO,"Eco da própria voz descartado. "+detail);
                        else listener.heard(t,detail);
                    }
                    public void error(String detail){failure(SpeechFailure.TECHNICAL,detail);}
                    public void failure(SpeechFailure kind,String detail){if(valid()){active=listening=usingSystem=false;listener.failed(kind,"Audição: "+detail);}}
                });
            });
        });
    }
    private ActivityManager.MemoryInfo memory(){
        ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();
        ((ActivityManager)context.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(m);return m;
    }
    private int thermal(){return ((PowerManager)context.getSystemService(Context.POWER_SERVICE)).getCurrentThermalStatus();}
    @SuppressLint("MissingPermission")
    private void listenWhisper(SpeechModels.Choice choice,int e,String language,Preamble pre){
        if(!micGranted()){listener.failed(SpeechFailure.PERMISSION,"Permissão de microfone necessária.");return;}
        if(!SpeechModels.ready(files,choice)){listener.failed(SpeechFailure.UNAVAILABLE,"Importe "+choice.label+" no laboratório.");return;}
        ActivityManager.MemoryInfo mem=memory();
        if(mem.lowMemory||mem.availMem<(long)choice.minRam*1048576||thermal()>=4){listener.failed(SpeechFailure.UNAVAILABLE,"RAM ou temperatura insuficiente para "+choice.label+". Escolha um modelo menor.");return;}
        AtomicBoolean cancel=new AtomicBoolean();whisperCancel=cancel;
        active=true;listener.state("listening","Preparando "+choice.label+"...");
        worker.execute(()->{
            short[] pcm=new short[cfg.listenMs*16],chunk=new short[1600];
            int count=0;long started=0,capture=0,decode=0;
            String reason="limite de tempo",error=null,text="";
            VoiceTranscript.AudioStats stats=new VoiceTranscript.AudioStats();
            AudioSignal signal=new AudioSignal(filters());SpeechDetector detector=null;String vadLabel="";boolean hadSpeech=false;
            AudioRecord audio=null;AudioFrontEnd front=null;String effects="";ScheduledFuture<?> guard=null;
            AtomicLong peak=new AtomicLong(Debug.getPss()/1024),minRam=new AtomicLong(memory().availMem/1048576);
            AtomicReference<String> blocked=new AtomicReference<>();
            try{
                if(e!=epoch||cancel.get())return;
                releaseVosk();
                waitEchoTail();
                int min=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
                if(min<=0)throw new IllegalStateException("Microfone 16 kHz indisponível");
                audio=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min,16000)*2);
                if(audio.getState()!=AudioRecord.STATE_INITIALIZED||audio.getSampleRate()!=16000)throw new IllegalStateException("Microfone 16 kHz indisponível");
                front=new AudioFrontEnd(audio,filters());effects=front.label();
                detector=new SpeechDetector(context,cfg);
                boolean seededEnd=false;
                if(pre.count>0){
                    int seedCount=Math.min(pre.count,pcm.length);
                    System.arraycopy(pre.data,0,pcm,0,seedCount);count=seedCount;
                    stats.add(pre.data,seedCount);signal.process(pre.data,seedCount);
                    seededEnd=detector.add(pre.data,seedCount);
                    hadSpeech=detector.hasSpeech();
                    if(seededEnd)reason="início preservado";
                }
                recorder=audio;if(e!=epoch||cancel.get())return;
                audio.startRecording();if(audio.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException("Microfone indisponível");
                main.post(()->{if(e==epoch){listening=true;listener.state("listening","Ouvindo... "+choice.label);}});
                CaptureInput input=new CaptureInput();started=SystemClock.elapsedRealtime();
                while(!seededEnd&&e==epoch&&!cancel.get()&&!finishRequested&&count<pcm.length&&SystemClock.elapsedRealtime()-started<cfg.listenMs){
                    int n=input.read(audio,chunk,Math.min(chunk.length,pcm.length-count));
                    if(e!=epoch||cancel.get())return;
                    if(CaptureAvailability.silenced(audio))throw new IllegalStateException(CaptureAvailability.MESSAGE);
                    if(e!=epoch||cancel.get())return;
                    if(n<0)throw new IllegalStateException("Leitura de áudio: "+n);
                    if(n==0)continue;
                    stats.add(chunk,n);signal.process(chunk,n);System.arraycopy(chunk,0,pcm,count,n);count+=n;
                    if(detector.add(chunk,n)){reason=detector.hasSpeech()?"fim de fala (VAD)":"sem fala";break;}
                }
                if(finishRequested)reason="finalização manual";
                capture=SystemClock.elapsedRealtime()-started;
                hadSpeech=detector.hasSpeech();vadLabel=detector.label();detector.close();detector=null;
                if(front!=null){front.close();front=null;}
                recorder=null;try{audio.stop();}catch(RuntimeException ignored){}audio.release();audio=null;
                if(e!=epoch||cancel.get())return;
                if(hadSpeech){
                    ActivityManager.MemoryInfo before=memory();
                    if(before.lowMemory||before.availMem<(long)choice.minRam*1048576||thermal()>=4)throw new IllegalStateException("RAM/temperatura insuficiente; escolha um modelo menor");
                    main.post(()->{if(e==epoch){listening=false;listener.state("thinking","Transcrevendo com "+choice.label+"...");}});
                    guard=GUARD.scheduleAtFixedRate(()->{
                        ActivityManager.MemoryInfo m=memory();
                        peak.accumulateAndGet(Debug.getPss()/1024,Math::max);minRam.accumulateAndGet(m.availMem/1048576,Math::min);
                        if(m.lowMemory||m.availMem<180L*1048576||thermal()>=4){blocked.set("Transcrição interrompida: RAM ou temperatura crítica");cancel.set(true);}
                    },0,750,TimeUnit.MILLISECONDS);
                    long t=SystemClock.elapsedRealtime();
                    int threads=Math.min(cfg.whisperThreadsMax,Math.max(1,Runtime.getRuntime().availableProcessors()));
                    if(before.totalMem<3072L*1048576||thermal()>=2)threads=Math.min(2,threads);
                    text=WhisperEngine.transcribe(SpeechModels.file(files,choice).getAbsolutePath(),pcm,count,threads,cancel,retainSpeech(),language);
                    decode=SystemClock.elapsedRealtime()-t;
                    if(blocked.get()!=null)error=blocked.get();
                    if(cancel.get()&&error==null)return;
                }
            }catch(Exception|LinkageError|OutOfMemoryError ex){error=ex.getClass().getSimpleName()+": "+ex.getMessage();}
            finally{if(guard!=null)guard.cancel(false);if(detector!=null)detector.close();if(error!=null||cancel.get()||!retainSpeech())releaseWhisper();if(front!=null)front.close();recorder=null;if(audio!=null){try{audio.stop();}catch(RuntimeException ignored){}audio.release();}Arrays.fill(pcm,(short)0);Arrays.fill(chunk,(short)0);}
            final VoiceTranscript spoken=VoiceTranscript.whisper(text);final String err=error,diag=choice.label+" | "+vadLabel+" | "+effects+" | "+signal.label()+" | 16000 Hz | "+stats.label()+" | "+reason+(pre.count>0?" | pré-roll "+(pre.count/16)+" ms":"")+" | captação "+capture+" ms | transcrição "+decode+" ms | PSS pico amostrado "+peak.get()+" MiB | RAM mínima "+minRam.get()+" MiB";
            main.post(()->{if(e!=epoch||closed)return;active=false;listening=false;finishRequested=false;
                if(err!=null)listener.failed(CaptureAvailability.failure(err),"Audição: "+err);
                else if(spoken.text.isEmpty())listener.failed(SpeechFailure.NO_MATCH,"Não ouvi uma frase. "+diag);
                else if(echoRisk(pre.count>0)&&VoiceContinuity.looksLikeEcho(spoken.text,lastSpokenText))listener.failed(SpeechFailure.ECHO,"Eco da própria voz descartado. "+diag);
                else listener.heard(spoken,diag);
            });
        });
    }
    private void notice(int e,String detail){main.post(()->{if(e==epoch&&speaking)listener.audioNotice(detail);});}
    // Experimental barge-in: monitor only VAD while TTS is playing, never decode TTS audio.
    // Requires actual enabled AEC and explicit opt-in; after interruption restart normal capture.
    @SuppressLint("MissingPermission")
    private void monitorInterruption(int e){
        worker.execute(()->{
            AudioRecord audio=null;AudioFrontEnd front=null;NeuralVad vad=null;
            short[] chunk=new short[1600];
            VoiceContinuity.PcmWindow preRoll=null;short[] captured=null;int capturedCount=0;boolean speechStarted=false,triggered=false;
            try{
                if(e!=epoch||!speaking||!bargeIn||recordingCompatibility||!filters()||!micGranted())return;
                if(thermal()>=2||memory().availMem<500L*1048576){notice(e,"Interrupção por voz indisponível: RAM/temperatura");return;}
                int min=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
                if(min<=0){notice(e,"Interrupção por voz indisponível: microfone 16 kHz");return;}
                audio=new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min,16000)*2);
                if(audio.getState()!=AudioRecord.STATE_INITIALIZED||audio.getSampleRate()!=16000){notice(e,"Interrupção por voz indisponível: microfone 16 kHz");return;}
                front=new AudioFrontEnd(audio,true);
                if(!front.echoEnabled()){notice(e,VoiceContinuity.interruptionLabel(VoiceContinuity.Interruption.NO_AEC));return;}
                vad=new NeuralVad(context);
                if(e!=epoch||!speaking||!bargeIn||recordingCompatibility)return;
                preRoll=new VoiceContinuity.PcmWindow(VoiceContinuity.PRE_ROLL_MS*16);
                captured=new short[VoiceContinuity.PREAMBLE_MS*16];
                recorder=audio;audio.startRecording();
                if(audio.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING){notice(e,"Microfone indisponível durante a fala");return;}
                notice(e,"Interrupção por voz ativa | "+front.label());
                CaptureInput input=new CaptureInput();long started=SystemClock.elapsedRealtime();int consecutive=0;
                while(e==epoch&&speaking&&bargeIn&&!recordingCompatibility&&filters()&&!VoiceContinuity.monitorExpired(started,SystemClock.elapsedRealtime())){
                    int n=input.read(audio,chunk,chunk.length);if(n<0)break;if(n==0)continue;
                    if(CaptureAvailability.silenced(audio)){notice(e,"Microfone silenciado pelo Android durante a fala; interrupção pausada");break;}
                    preRoll.add(chunk,n);
                    if(thermal()>=2||memory().availMem<350L*1048576){notice(e,"Interrupção por voz indisponível: RAM/temperatura");break;}
                    float score=vad.add(chunk,n);
                    if(score<0||SystemClock.elapsedRealtime()-started<800)continue;
                    if(!speechStarted&&score>=cfg.bargeThreshold){
                        speechStarted=true;capturedCount=preRoll.copyTo(captured);
                    }else if(speechStarted&&capturedCount<captured.length){
                        int copy=Math.min(n,captured.length-capturedCount);
                        System.arraycopy(chunk,0,captured,capturedCount,copy);capturedCount+=copy;
                    }
                    consecutive=score>=cfg.bargeThreshold?consecutive+1:0;
                    if(consecutive>=3){
                        keepPreamble(captured,capturedCount);
                        main.post(()->{if(e==epoch&&speaking&&bargeIn&&!recordingCompatibility&&filters())interrupt();});
                        triggered=true;break;
                    }
                }
                if(!triggered&&speechStarted&&capturedCount>0)keepPreamble(captured,capturedCount);
                if(e==epoch&&speaking&&VoiceContinuity.monitorExpired(started,SystemClock.elapsedRealtime()))notice(e,"Monitor de interrupção encerrado após 5 min; use Interromper fala");
            }catch(Exception|LinkageError|OutOfMemoryError ex){notice(e,"Interrupção por voz indisponível: "+ex.getClass().getSimpleName());}
            finally{
                if(vad!=null)vad.close();if(front!=null)front.close();
                if(preRoll!=null)preRoll.clear();if(captured!=null)Arrays.fill(captured,(short)0);
                if(recorder==audio)recorder=null;
                if(audio!=null){try{audio.stop();}catch(RuntimeException ignored){}audio.release();}
                Arrays.fill(chunk,(short)0);
            }
        });
    }
}
