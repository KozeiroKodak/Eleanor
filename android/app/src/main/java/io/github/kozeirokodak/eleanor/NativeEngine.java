package io.github.kozeirokodak.eleanor;
final class NativeEngine {
    static {System.loadLibrary("eleanor");}
    interface Progress {void onBytes(byte[] bytes);}
    static native void reset();
    static native void cancel();
    static native void release();
    static native byte[] run(byte[] path,byte[] prompt,byte[] policy,int threads,int batchThreads,int context,int batch,int limit,boolean keep,boolean qwen,boolean plainGemma,Progress progress);
}
