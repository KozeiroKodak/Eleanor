package io.github.kozeirokodak.eleanor;
import java.io.*;
import java.security.MessageDigest;
import java.nio.file.*;
import java.util.Locale;
final class SpeechModels {
    enum Choice {
        VOSK("Vosk PT 0.3","", "",0,0),
        TINY("Whisper Tiny Q5_1","ggml-tiny-q5_1.bin","818710568da3ca15689e31a743197b520007872ff9576237bda97bd1b469c3d7",40,350),
        BASE("Whisper Base Q5_1","ggml-base-q5_1.bin","422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898",70,500),
        SMALL("Whisper Small Q5_1","ggml-small-q5_1.bin","ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb",210,950);
        final String label,filename,sha;final int maxMiB,minRam;
        Choice(String label,String file,String sha,int cap,int ram){this.label=label;filename=file;this.sha=sha;maxMiB=cap;minRam=ram;}
        boolean whisper(){return this!=VOSK;}
    }
    static Choice choice(String name){try{return Choice.valueOf(name);}catch(Exception e){return Choice.VOSK;}}
    static File file(File root,Choice c){if(!c.whisper())throw new IllegalArgumentException();return new File(new File(root,"speech-models"),c.filename);}
    static boolean ready(File root,Choice c){return c.whisper()?file(root,c).isFile():VoiceModel.ready(root);}
    static void install(InputStream in,File root,Choice c)throws Exception{
        File dest=file(root,c),dir=dest.getParentFile();
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Pasta indisponível");
        if(dir.getUsableSpace()<((long)c.maxMiB+20)*1048576)throw new IOException("Armazenamento insuficiente");
        File tmp=File.createTempFile("voice-", ".part",dir);
        try{
            MessageDigest digest=MessageDigest.getInstance("SHA-256");long total=0;
            byte[] buf=new byte[65536];
            try(FileOutputStream out=new FileOutputStream(tmp)){
                int n;while((n=in.read(buf))!=-1){total+=n;if(total>(long)c.maxMiB*1048576)throw new IOException("Arquivo maior que o modelo esperado");digest.update(buf,0,n);out.write(buf,0,n);}
                out.getFD().sync();
            }
            StringBuilder hex=new StringBuilder();for(byte b:digest.digest())hex.append(String.format(Locale.ROOT,"%02x",b&255));
            if(!hex.toString().equals(c.sha))throw new IOException("SHA-256 não corresponde a "+c.label);
            Files.move(tmp.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{tmp.delete();}
    }
}
