package io.github.kozeirokodak.eleanor;
import android.content.Context;
/** Same capture endpoint for streaming and buffered recognizers; neural preferred. */
final class SpeechDetector implements AutoCloseable {
    private final SpeechGate energy;
    private final NeuralEndpoint endpoint;
    private NeuralVad vad;
    SpeechDetector(Context context,ModuleConfig cfg){
        energy=new SpeechGate(cfg.whisperVadDb,cfg.startSilenceMs,cfg.endSilenceMs);
        endpoint=new NeuralEndpoint(cfg.vadThreshold,cfg.startSilenceMs,cfg.endSilenceMs);
        try{vad=new NeuralVad(context);}catch(Exception|LinkageError|OutOfMemoryError ignored){}
    }
    boolean add(short[] pcm,int n){
        boolean fallback=energy.add(pcm,n);
        if(vad!=null)try{return endpoint.add(n,vad.add(pcm,n));}
        catch(RuntimeException|LinkageError ex){vad.close();vad=null;}
        return fallback;
    }
    boolean hasSpeech(){return vad!=null?endpoint.hasSpeech():energy.hasSpeech();}
    String label(){return vad!=null?"Silero VAD":"VAD energia adaptativa";}
    @Override public void close(){if(vad!=null){vad.close();vad=null;}}
}
