package io.github.kozeirokodak.eleanor;

import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import javax.net.ssl.HttpsURLConnection;

/** Bounded independent read; no credentials, arbitrary hosts or redirects. */
final class OfficialEvidenceReader {
    private OfficialEvidenceReader(){}
    static String read(String url,BooleanSupplier stopped){
        return read(url,stopped,reason->{});
    }
    static String read(String url,BooleanSupplier stopped,java.util.function.Consumer<String> diagnostic){
        if(stopped.getAsBoolean()||url.isEmpty()||!url.equals(EvidenceSupervisor.officialMarkdown(url))){diagnostic.accept("cancelled or rejected URL");return "";}
        HttpsURLConnection conn=null;
        long deadline=System.nanoTime()+8_000_000_000L;
        try{
            conn=(HttpsURLConnection)new URL(url).openConnection();
            conn.setInstanceFollowRedirects(false);conn.setUseCaches(false);
            conn.setConnectTimeout(3000);conn.setReadTimeout(3000);
            conn.setRequestProperty("Accept","text/markdown, text/plain");conn.setRequestProperty("Cookie","");
            int status=conn.getResponseCode();
            if(status!=200||stopped.getAsBoolean()){diagnostic.accept("HTTP "+status+" or cancelled");return "";}
            String type=conn.getContentType();
            if(type==null||!(type.toLowerCase(Locale.ROOT).startsWith("text/markdown")||type.toLowerCase(Locale.ROOT).startsWith("text/plain"))){diagnostic.accept("unsupported content type");return "";}
            if(conn.getContentLengthLong()>262144){diagnostic.accept("declared size exceeds limit");return "";}
            try(InputStream in=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[4096];int n;
                while((n=in.read(buf))!=-1){
                    if(stopped.getAsBoolean()||System.nanoTime()>deadline||out.size()+n>262144){diagnostic.accept("cancelled, deadline or body size limit");return "";}
                    out.write(buf,0,n);
                }
                if(stopped.getAsBoolean()||System.nanoTime()>deadline){diagnostic.accept("cancelled or deadline");return "";}
                return new String(out.toByteArray(),StandardCharsets.UTF_8);
            }
        }catch(Exception error){diagnostic.accept(error.getClass().getSimpleName());return "";}finally{if(conn!=null)conn.disconnect();}
    }
}
