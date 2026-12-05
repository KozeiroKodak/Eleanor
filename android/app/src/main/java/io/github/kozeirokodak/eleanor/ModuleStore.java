package io.github.kozeirokodak.eleanor;
import android.content.Context;
import android.content.pm.*;
import android.util.AtomicFile;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.PublicKey;
import java.security.cert.CertificateFactory;
import org.json.JSONObject;
final class ModuleStore {
    private static final String URL="https://raw.githubusercontent.com/KozeiroKodak/Eleanor-ota/main/modules/signed.json";
    private final AtomicFile file;private final PublicKey key;private final int core;
    private String current="",previous="";private boolean reverted;
    private ModuleConfig latest=ModuleConfig.defaults(),active=latest;
    ModuleStore(Context c)throws Exception{
        PackageInfo p=c.getPackageManager().getPackageInfo(c.getPackageName(),PackageManager.GET_SIGNING_CERTIFICATES);
        android.content.pm.Signature[] s=p.signingInfo.getApkContentsSigners();
        if(s.length!=1)throw new SecurityException("Certificado ambíguo");
        key=CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(s[0].toByteArray())).getPublicKey();
        core=(int)p.getLongVersionCode();
        file=new AtomicFile(new File(c.getFilesDir(),"ota-modules-state.json"));
        try{
            JSONObject state=new JSONObject(new String(read(file.openRead(),ModuleEnvelope.MAX*3),StandardCharsets.UTF_8));
            String a=state.getString("current"),b=state.optString("previous","");
            ModuleConfig verified=ModuleEnvelope.verifyStored(a,key,core);
            ModuleConfig old=ModuleConfig.defaults();
            if(!b.isEmpty()){try{old=ModuleEnvelope.verifyStored(b,key,core);if(old.revision>=verified.revision)throw new SecurityException("Histórico inválido");}catch(Exception ignored){b="";old=ModuleConfig.defaults();}}
            current=a;previous=b;latest=verified;reverted=state.optBoolean("reverted",false);active=reverted?old:latest;
        }catch(FileNotFoundException ignored){}catch(Exception ex){android.util.Log.w("EleanorOTA","Conteúdo local inválido; usando padrão",ex);}
    }
    synchronized ModuleConfig config(){return active;}
    synchronized String label(){return active.label()+(reverted?" (restaurado; última r"+latest.revision+")":"");}
    static byte[] read(InputStream in,int max)throws IOException{
        try(InputStream source=in;ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[4096];int n;while((n=source.read(buf))!=-1){if(out.size()+n>max)throw new IOException("Módulo excede limite");out.write(buf,0,n);}return out.toByteArray();}
    }
    String fetch(boolean manual)throws Exception{
        String envelope;
        try{envelope=fetchUrl(URL+(manual?"?check="+System.currentTimeMillis():""),manual);}
        catch(IOException e){envelope=fetchUrl("https://api.github.com/repos/KozeiroKodak/Eleanor-ota/contents/modules/signed.json?ref=main",manual);}
        if(envelope==null)return null;
        ModuleConfig next;try{next=ModuleEnvelope.verify(envelope,key,core);}catch(ModuleEnvelope.Incompatible e){return null;}
        synchronized(this){if(next.revision<=latest.revision)return null;latest.validateUpgrade(next);}
        return envelope;
    }
    private String fetchUrl(String address,boolean manual)throws IOException{
        HttpURLConnection c=(HttpURLConnection)new URL(address).openConnection();
        c.setInstanceFollowRedirects(false);c.setUseCaches(false);c.setConnectTimeout(manual?15000:8000);c.setReadTimeout(manual?30000:12000);c.setRequestProperty("Cache-Control","no-cache");
        if("api.github.com".equals(c.getURL().getHost()))c.setRequestProperty("Accept","application/vnd.github.raw+json");
        try{int status=c.getResponseCode();if(status==404)return null;if(status!=200)throw new IOException("Módulos HTTP "+status);
            return new String(read(c.getInputStream(),ModuleEnvelope.MAX),StandardCharsets.UTF_8);
        }finally{c.disconnect();}
    }
    synchronized boolean activate(String envelope)throws Exception{
        if(envelope==null)return false;ModuleConfig next=ModuleEnvelope.verify(envelope,key,core);
        if(next.revision<=latest.revision)return false;latest.validateUpgrade(next);
        persist(envelope,current,false);previous=current;current=envelope;latest=next;active=next;reverted=false;return true;
    }
    synchronized boolean rollback()throws Exception{
        if(current.isEmpty()||reverted)return false;
        ModuleConfig old=previous.isEmpty()?ModuleConfig.defaults():ModuleEnvelope.verifyStored(previous,key,core);
        persist(current,previous,true);active=old;reverted=true;return true;
    }
    synchronized boolean restore()throws Exception{
        if(!reverted)return false;persist(current,previous,false);active=latest;reverted=false;return true;
    }
    private void persist(String a,String b,boolean r)throws Exception{
        JSONObject state=new JSONObject();state.put("current",a);state.put("previous",b);state.put("reverted",r);
        FileOutputStream out=file.startWrite();
        try{out.write(state.toString().getBytes(StandardCharsets.UTF_8));file.finishWrite(out);}catch(Exception ex){file.failWrite(out);throw ex;}
    }
}
