package io.github.kozeirokodak.eleanor;
import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.Arrays;

// Bounded rolling windows; Whisper VAD API resets recurrent state per invocation.
// Never persist recorded audio. On unavailable runtime the caller may use energy fallback.
final class NeuralVad implements AutoCloseable{
    private static final String NAME="ggml-silero-v5.1.2.bin";
    private static final String SHA="29940d98d42b91fbd05ce489f3ecf7c72f0a42f027e4875919a28fb4c04ea2cf";
    private static final int SIZE=885098;
    private static final int WINDOW=10240,HOP=5120;
    private final short[] samples=new short[WINDOW];
    private long handle;
    private int filled;
    private float probability=0;
    static{System.loadLibrary("eleanor_whisper");}
    private static native long open(byte[] path);
    private static native float score(long ptr,short[] pcm,int count);
    private static native void destroy(long ptr);
    NeuralVad(Context c)throws Exception{
        File model=prepare(c);
        handle=open(model.getAbsolutePath().getBytes(StandardCharsets.UTF_8));
        if(handle==0)throw new IOException("Silero indisponível");
    }
    private static synchronized File prepare(Context c)throws Exception{
        File file=new File(c.getFilesDir(),NAME);
        if(file.isFile()&&matches(file))return file;
        File tmp=File.createTempFile("vad-", ".part",c.getFilesDir());
        try{
            try(InputStream in=c.getAssets().open(NAME);FileOutputStream out=new FileOutputStream(tmp)){
                byte[] b=new byte[8192];int n,total=0;
                while((n=in.read(b))!=-1){total+=n;if(total>SIZE)throw new IOException("VAD excede limite");out.write(b,0,n);}
                out.getFD().sync();
            }
            if(!matches(tmp))throw new IOException("SHA-256 VAD incorreto");
            Files.move(tmp.toPath(),file.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            return file;
        }finally{tmp.delete();}
    }
    private static boolean matches(File f)throws Exception{
        if(f.length()!=SIZE)return false;
        MessageDigest d=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(f)){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)d.update(b,0,n);}
        StringBuilder s=new StringBuilder();for(byte b:d.digest())s.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return SHA.equals(s.toString());
    }
    // Returns -1 until a fresh probability is available. Does not extrapolate silence.
    float add(short[] pcm,int n){
        float result=-1;
        for(int i=0;i<n;){
            int take=Math.min(n-i,WINDOW-filled);System.arraycopy(pcm,i,samples,filled,take);i+=take;filled+=take;
            if(filled==WINDOW){
                probability=score(handle,samples,WINDOW);
                if(!Float.isFinite(probability)||probability<0||probability>1)throw new IllegalStateException("Falha VAD neural");
                result=probability;System.arraycopy(samples,HOP,samples,0,WINDOW-HOP);filled=WINDOW-HOP;
            }
        }return result;
    }
    @Override public void close(){if(handle!=0){destroy(handle);handle=0;}Arrays.fill(samples,(short)0);}
}
