package io.github.kozeirokodak.eleanor;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
final class WhisperEngine {
    static {System.loadLibrary("eleanor_whisper");}
    private static native byte[] decode(byte[] path,short[] pcm,int count,int threads,AtomicBoolean cancelled,boolean keep);
    private static native void releaseNative();
    static synchronized void release(){releaseNative();}
    static synchronized String transcribe(String path,short[] pcm,int count,int threads,AtomicBoolean cancelled,boolean keep){
        if(cancelled.get())return "";
        byte[] out=decode(path.getBytes(StandardCharsets.UTF_8),pcm,count,threads,cancelled,keep);
        if(cancelled.get())return "";
        if(out==null)throw new IllegalStateException("Whisper não conseguiu transcrever");
        return new String(out,StandardCharsets.UTF_8).trim();
    }
}
