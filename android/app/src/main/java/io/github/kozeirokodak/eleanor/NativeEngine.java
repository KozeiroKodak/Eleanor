package io.github.kozeirokodak.eleanor;
final class NativeEngine {
    static {System.loadLibrary("eleanor");}
    interface Progress {void onBytes(byte[] bytes);}
    static native void reset();
    static native void cancel();
    private static native void releaseNative();
    private static native void configureNative(int slots);
    private static native byte[] cachedPaths();
    private static volatile String[] residents=new String[0];
    static String resident(){String[] a=residents;return a.length==0?"":a[0];}
    static boolean isResident(String path){for(String s:residents)if(s.equals(path))return true;return false;}
    static int residentCount(){return residents.length;}
    static void release(){try{releaseNative();}finally{residents=new String[0];}}
    private static void snapshot(){byte[] a=cachedPaths();String s=a==null?"":new String(a,java.nio.charset.StandardCharsets.UTF_8);residents=s.isEmpty()?new String[0]:s.split("\\n");}
    private static native byte[] runNative(byte[] path,byte[] prompt,byte[] policy,int threads,int batchThreads,int context,int batch,int limit,boolean keep,boolean qwen,boolean plainGemma,Progress progress);
    static byte[] run(byte[] path,byte[] prompt,byte[] policy,int threads,int batchThreads,int context,int batch,int limit,boolean keep,boolean qwen,boolean plainGemma,Progress progress){
        return run(path,prompt,policy,threads,batchThreads,context,batch,limit,keep,qwen,plainGemma,progress,1);
    }
    static byte[] run(byte[] path,byte[] prompt,byte[] policy,int threads,int batchThreads,int context,int batch,int limit,boolean keep,boolean qwen,boolean plainGemma,Progress progress,int slots){
        configureNative(slots);
        try{return runNative(path,prompt,policy,threads,batchThreads,context,batch,limit,keep,qwen,plainGemma,progress);}
        catch(RuntimeException|LinkageError|OutOfMemoryError e){try{release();}catch(LinkageError ignored){}throw e;}
        finally{snapshot();}
    }
}
