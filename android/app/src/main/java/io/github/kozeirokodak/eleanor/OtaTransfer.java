package io.github.kozeirokodak.eleanor;
import java.io.*;
import java.net.HttpURLConnection;
import java.security.MessageDigest;
import java.util.function.BooleanSupplier;
import java.util.regex.*;

/** Network-independent resume contract. The caller must verify APK identity before publishing. */
final class OtaTransfer {
    interface Connect { HttpURLConnection open(long offset)throws Exception; }
    interface Progress { void update(long bytes,long size); }
    static final class Paused extends IOException { Paused(String msg){super(msg);} }
    static final class Rejected extends IOException { Rejected(String msg){super(msg);} }
    private static final Pattern RANGE=Pattern.compile("bytes ([0-9]+)-([0-9]+)/([0-9]+)");
    static void checkResponse(int status,String range,String length,String encoding,long offset,long size)throws IOException{
        if(offset<0||offset>=size)throw new Rejected("Posição inválida");
        if(encoding!=null&&!"identity".equalsIgnoreCase(encoding))throw new Rejected("Compressão incompatível com retomada");
        if(status==200&&offset>0)throw new Rejected("Servidor não aceitou a retomada (HTTP 200). Parcial preservado; não reiniciaremos do zero.");
        if(status==416)throw new Rejected("Intervalo recusado pelo servidor (HTTP 416). Parcial preservado.");
        if(status!=200&&status!=206){
            if(status==408||status==429||status>=500)throw new IOException("Servidor OTA: HTTP "+status);
            throw new Rejected("Servidor OTA: HTTP "+status);
        }
        if(status==206){
            Matcher m=RANGE.matcher(range==null?"":range);
            try{
                if(!m.matches()||Long.parseLong(m.group(1))!=offset||Long.parseLong(m.group(2))!=size-1||Long.parseLong(m.group(3))!=size)
                    throw new Rejected("Content-Range incompatível; parcial preservado.");
            }catch(NumberFormatException e){throw new Rejected("Content-Range inválido");}
        }else if(range!=null)throw new Rejected("Resposta de download inconsistente");
        if(length!=null)try{if(Long.parseLong(length)!=size-offset)throw new Rejected("Tamanho da resposta incompatível");}
        catch(NumberFormatException e){throw new Rejected("Content-Length inválido");}
    }
    static void transfer(File partial,long size,Connect connect,Progress progress,BooleanSupplier stop,int attempts,long delayMs)throws Exception{
        if(size<=0||partial.length()>size)throw new Rejected("Arquivo parcial incompatível");
        progress.update(partial.length(),size);
        for(int attempt=0;partial.length()<size;attempt++){
            if(stop.getAsBoolean())throw new Paused("Download pausado");
            long offset=partial.length();
            HttpURLConnection c=null;
            try{
                c=connect.open(offset);
                checkResponse(c.getResponseCode(),c.getHeaderField("Content-Range"),c.getHeaderField("Content-Length"),c.getHeaderField("Content-Encoding"),offset,size);
                try(InputStream in=c.getInputStream();RandomAccessFile out=new RandomAccessFile(partial,"rw")){
                    if(out.length()!=offset)throw new Rejected("Parcial alterado durante a retomada");
                    out.seek(offset);byte[] buf=new byte[65536];long done=offset,last=0,checkpoint=offset;
                    try{
                        while(done<size){
                            if(stop.getAsBoolean())throw new Paused("Download pausado");
                            int n=in.read(buf,0,(int)Math.min(buf.length,size-done));
                            if(n<0)throw new EOFException("Conexão interrompida");
                            if(n==0)continue;
                            out.write(buf,0,n);done+=n;
                            if(done-checkpoint>=4L*1024*1024){out.getFD().sync();checkpoint=done;}
                            long now=System.nanoTime();if(now-last>=500000000L||done==size){last=now;progress.update(done,size);}
                        }
                        // Reject extra bytes before publishing. With a valid Content-Length, EOF is immediate.
                        if(in.read()!=-1){out.setLength(offset);throw new Rejected("Servidor enviou bytes além do manifesto");}
                    }finally{out.getFD().sync();}
                }
            }catch(Paused|Rejected e){throw e;}
            catch(IOException e){
                if(stop.getAsBoolean())throw new Paused("Download pausado");
                if(partial.length()==size)break; // Full length still requires whole-file SHA-256 and APK signature.
                if(attempt+1>=attempts){Paused pause=new Paused("Conexão interrompida. Progresso salvo; retome quando a rede voltar.");pause.initCause(e);throw pause;}
                progress.update(partial.length(),size);
                if(c!=null){c.disconnect();c=null;}
                // Bound retry time and observe cancellation between waits.
                long wait=Math.min(8000,delayMs*(1L<<Math.min(3,attempt)));
                for(long elapsed=0;elapsed<wait;elapsed+=100){if(stop.getAsBoolean())throw new Paused("Download pausado");try{Thread.sleep(Math.min(100,wait-elapsed));}catch(InterruptedException ex){Thread.currentThread().interrupt();throw new Paused("Download pausado");}}
            }finally{if(c!=null)c.disconnect();}
        }
    }
    static boolean shaMatches(File file,long size,String expected)throws Exception{
        if(!file.isFile()||file.length()!=size)return false;
        MessageDigest d=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(file)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)d.update(b,0,n);}
        StringBuilder hex=new StringBuilder();for(byte b:d.digest()){hex.append(Character.forDigit((b>>>4)&15,16));hex.append(Character.forDigit(b&15,16));}
        return expected.equals(hex.toString());
    }
}
