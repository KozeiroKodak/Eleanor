package io.github.kozeirokodak.eleanor;
final class NativeEngine {
    static {System.loadLibrary("eleanor");}
    interface Progress {void onBytes(byte[] bytes);}
    static native void reset();
    static native void cancel();
    private static native void releaseNative();
    private static volatile String resident="";
    static String resident(){return resident;}
    static void release(){try{releaseNative();}finally{resident="";}}
    private static native byte[] runNative(byte[] path,byte[] prompt,byte[] policy,int threads,int batchThreads,int context,int batch,int limit,boolean keep,boolean qwen,boolean plainGemma,Progress progress);
    static byte[] run(byte[] path,byte[] prompt,byte[] policy,int threads,int batchThreads,int context,int batch,int limit,boolean keep,boolean qwen,boolean plainGemma,Progress progress){
        resident="";
        byte[] result=runNative(path,prompt,policy,threads,batchThreads,context,batch,limit,keep,qwen,plainGemma,progress);
        if(keep&&result!=null)resident=new String(path,java.nio.charset.StandardCharsets.UTF_8);
        return result;
    }
}
