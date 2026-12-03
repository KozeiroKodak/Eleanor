package io.github.kozeirokodak.eleanor;
import java.io.*;
import java.security.MessageDigest;
import java.nio.file.*;
import java.util.Locale;
final class SpeechModels {
    static final class Choice {
        static final Choice VOSK=new Choice("VOSK","Vosk PT 0.3","","",0,0);
        static final Choice TINY=new Choice("TINY","Whisper Tiny Q5_1","ggml-tiny-q5_1.bin","818710568da3ca15689e31a743197b520007872ff9576237bda97bd1b469c3d7",40,350);
        static final Choice BASE=new Choice("BASE","Whisper Base Q5_1","ggml-base-q5_1.bin","422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898",70,500);
        static final Choice SMALL=new Choice("SMALL","Whisper Small Q5_1","ggml-small-q5_1.bin","ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb",210,950);
        static final Choice ANDROID_ON_DEVICE=new Choice("ANDROID_ON_DEVICE","Google/Android — offline","","",0,350);
        static final Choice ANDROID_NETWORK=new Choice("ANDROID_NETWORK","Google/Android — permite internet","","",0,350);
        final String id,label,filename,sha;final int maxMiB,minRam;
        private Choice(String id,String label,String file,String sha,int cap,int ram){this.id=id;this.label=label;filename=file;this.sha=sha;maxMiB=cap;minRam=ram;}
        String name(){return id;}boolean whisper(){return this!=VOSK&&!system();}
        boolean system(){return this==ANDROID_ON_DEVICE||this==ANDROID_NETWORK;}
        boolean network(){return this==ANDROID_NETWORK;}
        static Choice[] values(){return new Choice[]{VOSK,TINY,BASE,SMALL,ANDROID_ON_DEVICE,ANDROID_NETWORK};}
        static Choice valueOf(String name){for(Choice c:values())if(c.id.equals(name))return c;throw new IllegalArgumentException("Modelo desconhecido");}
        static Choice additional(String id,String label,String sha,int cap,int ram){
            if(!id.matches("[A-Z][A-Z0-9_]{1,39}")||!sha.matches("[0-9a-f]{64}")||cap<1||cap>210||ram<950||ram>2048)throw new IllegalArgumentException("Whisper inválido");
            for(Choice c:values())if(c.id.equals(id))throw new IllegalArgumentException("ID reservado");
            return new Choice(id,label,id+"-"+sha+".bin",sha,cap,ram);
        }
    }
    static Choice choice(String name){try{return Choice.valueOf(name);}catch(Exception e){return Choice.VOSK;}}
    static File file(File root,Choice c){if(!c.whisper())throw new IllegalArgumentException();return new File(new File(root,"speech-models"),c.filename);}
    static boolean ready(File root,Choice c){return c.system()|| (c.whisper()?file(root,c).isFile():VoiceModel.ready(root));}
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
