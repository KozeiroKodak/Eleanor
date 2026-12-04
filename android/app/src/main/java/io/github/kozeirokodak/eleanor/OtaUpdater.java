package io.github.kozeirokodak.eleanor;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.*;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import androidx.core.content.FileProvider;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.cert.CertificateFactory;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.function.BooleanSupplier;

final class OtaUpdater {
    private final Activity activity;
    private static final Object DOWNLOAD_LOCK=new Object();
    OtaUpdater(Activity activity){this.activity=activity;}
    private static String hex(byte[] data){
        StringBuilder b=new StringBuilder();
        for(byte x:data)b.append(String.format(Locale.ROOT,"%02x",x&255));
        return b.toString();
    }
    private static long code(PackageInfo p){
        return Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode;
    }
    private static int signatureFlags(){
        return Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
    }
    private static String cert(PackageInfo p) throws Exception {
        Signature[] s=Build.VERSION.SDK_INT>=28?
            (p.signingInfo==null?null:p.signingInfo.getApkContentsSigners()):p.signatures;
        OtaManifest.require(s!=null&&s.length==1,"Assinatura do APK indisponível");
        return hex(MessageDigest.getInstance("SHA-256").digest(s[0].toByteArray()));
    }
    private static PublicKey publicKey(PackageInfo p)throws Exception{
        Signature[] s=Build.VERSION.SDK_INT>=28?(p.signingInfo==null?null:p.signingInfo.getApkContentsSigners()):p.signatures;
        OtaManifest.require(s!=null&&s.length==1,"Assinatura do APK indisponível");return CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(s[0].toByteArray())).getPublicKey();
    }
    private static boolean allowed(URL u,boolean manifest) {
        if(!"https".equals(u.getProtocol())||u.getUserInfo()!=null||(u.getPort()!=-1&&u.getPort()!=443))return false;
        String host=u.getHost();
        return manifest?("raw.githubusercontent.com".equals(host)||"api.github.com".equals(host)):
            "github.com".equals(host)||"release-assets.githubusercontent.com".equals(host)||"objects.githubusercontent.com".equals(host);
    }
    private static HttpURLConnection open(String address,boolean manifest,boolean manual) throws Exception {return open(address,manifest,manual,0);}
    private static HttpURLConnection open(String address,boolean manifest,boolean manual,long offset) throws Exception {
        URL url=new URL(address);
        for(int i=0;i<5;i++){
            OtaManifest.require(allowed(url,manifest),"Redirecionamento OTA não autorizado");
            HttpURLConnection c=(HttpURLConnection)url.openConnection();
            c.setConnectTimeout(manifest&&!manual?8000:15000); c.setReadTimeout(manifest&&!manual?12000:30000); c.setInstanceFollowRedirects(false);
            c.setRequestProperty("Accept-Encoding","identity");
            if(!manifest&&offset>0)c.setRequestProperty("Range","bytes="+offset+"-");
            if(manifest&&"api.github.com".equals(url.getHost()))c.setRequestProperty("Accept","application/vnd.github.raw+json");
            if(manifest){c.setUseCaches(false);c.setRequestProperty("Cache-Control","no-cache, no-store, max-age=0");c.setRequestProperty("Pragma","no-cache");}
            int status;try{status=c.getResponseCode();}catch(Exception ex){c.disconnect();throw ex;}
            if(status>=300&&status<400){
                String loc=c.getHeaderField("Location"); c.disconnect();
                OtaManifest.require(loc!=null,"Redirecionamento incompleto"); url=new URL(url,loc); continue;
            }
            if(manifest&&status!=200){c.disconnect();throw new IOException("Servidor OTA: HTTP "+status);}
            // APK status and headers are validated before the body is opened by OtaTransfer.
            return c;
        }
        throw new IOException("Muitos redirecionamentos OTA");
    }
    private static String manifest(String address,boolean manual) throws Exception {
        HttpURLConnection c=open(address,true,manual);
        try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[4096];int n;
            while((n=in.read(b))!=-1){if(out.size()+n>65536)throw new IOException("Manifesto excede limite");out.write(b,0,n);}
            return new String(out.toByteArray(),StandardCharsets.UTF_8);
        }finally{c.disconnect();}
    }
    OtaManifest check(boolean manual,OtaExpressStateStore express,long modulesRevision) throws Exception {
        PackageInfo installed=activity.getPackageManager().getPackageInfo(activity.getPackageName(),signatureFlags());
        String id=activity.getPackageName(),certificate=cert(installed);long version=code(installed);
        String channel=express==null?OtaExpressLedger.LEGACY:express.effectiveChannel();
        if(!OtaExpressLedger.LEGACY.equals(channel))return checkExpress(manual,express,modulesRevision,installed,id,certificate,version,channel);
        return checkLegacy(manual,id,certificate,version);
    }
    private OtaManifest checkLegacy(boolean manual,String id,String certificate,long version)throws Exception{
        Exception rawError=null;
        try{
            OtaManifest r=OtaManifest.parse(manifest(OtaManifest.URL+(manual?"?check="+System.currentTimeMillis():""),manual),id,version,certificate);
            if(r!=null||!manual)return r;
        }catch(Exception e){rawError=e;}
        // Independent transport for manual stale-cache checks or raw host failures.
        try{return OtaManifest.parse(manifest("https://api.github.com/repos/KozeiroKodak/Eleanor-ota/contents/manifest.json?ref=main",manual),id,version,certificate);}
        catch(Exception e){
            if(rawError==null)return null; // raw already returned a valid no-update response
            throw new IOException("Manifesto raw: "+rawError.getMessage()+" | API: "+e.getMessage(),e);
        }
    }
    private OtaManifest checkExpress(boolean manual,OtaExpressStateStore state,long modulesRevision,PackageInfo installed,String id,String certificate,long version,String channel)throws Exception{
        Exception rawError=null;try{
            OtaExpressManifest parsed=OtaExpressManifest.parse(manifest(OtaExpressManifest.rawUrl(channel)+(manual?"?check="+System.currentTimeMillis():""),manual),publicKey(installed),id,version,certificate,modulesRevision,System.currentTimeMillis());
            if(parsed.artifact!=null)state.stage(parsed.artifact);if(parsed.release!=null||!manual)return parsed.release;
        }catch(Exception e){rawError=e;}
        try{OtaExpressManifest parsed=OtaExpressManifest.parse(manifest(OtaExpressManifest.apiUrl(channel),manual),publicKey(installed),id,version,certificate,modulesRevision,System.currentTimeMillis());if(parsed.artifact!=null)state.stage(parsed.artifact);return parsed.release;}
        catch(Exception e){if(rawError==null)return null;throw new IOException("Express raw: "+rawError.getMessage()+" | API: "+e.getMessage(),e);}
    }
    interface Progress{void update(long done,long total);}
    private void verifyIdentity(File file,OtaManifest r)throws Exception{
        PackageManager pm=activity.getPackageManager();
        PackageInfo apk=pm.getPackageArchiveInfo(file.getAbsolutePath(),signatureFlags());
        PackageInfo installed=pm.getPackageInfo(activity.getPackageName(),signatureFlags());
        OtaManifest.require(apk!=null&&activity.getPackageName().equals(apk.packageName)&&code(apk)==r.code&&r.version.equals(apk.versionName)&&code(apk)>code(installed),"Identidade ou versão do APK inválida");
        OtaManifest.require(r.cert.equals(cert(apk))&&cert(installed).equals(cert(apk)),"Assinatura incompatível");
    }
    private boolean cached(File file,OtaManifest r)throws Exception{
        if(!OtaTransfer.shaMatches(file,r.size,r.sha))return false;
        verifyIdentity(file,r);return true;
    }
    private File root(){return new File(activity.getFilesDir(),"ota");}
    private String artifact(OtaManifest r){return r.code+"-"+r.sha+"-"+r.size;}
    private File partial(OtaManifest r){return new File(new File(root(),"partial"),artifact(r)+".part.apk");}
    private File ready(OtaManifest r){return new File(new File(root(),"ready"),artifact(r)+".apk");}
    boolean hasArtifact(OtaManifest r){return partial(r).exists()||ready(r).exists();}
    long savedBytes(OtaManifest r){
        File complete=ready(r);if(complete.isFile()&&complete.length()==r.size)return r.size;
        File p=partial(r);
        if(p.isFile()&&p.length()<=r.size)return p.length();
        return 0;
    }
    // Discard is an explicit action for this exact artifact only.
    void discard(OtaManifest r)throws IOException{
        synchronized(DOWNLOAD_LOCK){for(File p:new File[]{partial(r),ready(r)})if(p.exists()&&!p.delete())throw new IOException("Não foi possível descartar o arquivo OTA");}
    }
    File download(OtaManifest r,Progress progress,BooleanSupplier stop) throws Exception {
        synchronized(DOWNLOAD_LOCK){
            File part=partial(r),dir=part.getParentFile(),ready=new File(root(),"ready");
            if((!dir.isDirectory()&&!dir.mkdirs())||(!ready.isDirectory()&&!ready.mkdirs()))throw new IOException("Pasta OTA indisponível");
            File dest=ready(r);
            if(cached(dest,r)){progress.update(r.size,r.size);return dest;}
            if(part.length()>r.size)throw new OtaTransfer.Rejected("Parcial inválido. Descarte explicitamente para iniciar de novo.");
            // The user selected this newer release. Keep its exact partial; reclaim superseded partials.
            File[] old=dir.listFiles();if(old!=null)for(File x:old){
                if(!x.equals(part)&&x.isFile()&&x.getName().matches("[0-9]+-[a-f0-9]{64}-[0-9]+\\.part\\.apk")){
                    try{long previous=Long.parseLong(x.getName().substring(0,x.getName().indexOf('-')));if(previous<r.code)x.delete();}catch(NumberFormatException ignored){}
                }
            }
            if(dest.exists())throw new OtaTransfer.Rejected("APK armazenado inválido. Descarte explicitamente antes de baixar novamente.");
            File[] completed=ready.listFiles();if(completed!=null)for(File x:completed)if(!x.equals(dest)&&x.getName().matches("[0-9]+-[a-f0-9]{64}-[0-9]+\\.apk"))x.delete();
            OtaManifest.require(dir.getUsableSpace()>r.size-part.length()+16L*1024*1024,"Armazenamento insuficiente para o restante da OTA");
            OtaTransfer.transfer(part,r.size,offset->open(r.url,false,true,offset),progress::update,stop,3,2000);
            if(stop.getAsBoolean())throw new OtaTransfer.Paused("Download pausado");
            // Verify all bytes, including the old prefix, never only the resumed tail.
            try(RandomAccessFile sync=new RandomAccessFile(part,"rw")){sync.getFD().sync();}
            if(!OtaTransfer.shaMatches(part,r.size,r.sha))throw new OtaTransfer.Rejected("SHA-256 inválido. APK não instalado; descarte o parcial explicitamente.");
            verifyIdentity(part,r);
            Files.move(part.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            return dest;
        }
    }
    void install(File apk){
        if(!activity.getPackageManager().canRequestPackageInstalls()){
            activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+activity.getPackageName())));
            return;
        }
        Uri uri=FileProvider.getUriForFile(activity,activity.getPackageName()+".ota",apk);
        Intent i=new Intent(Intent.ACTION_INSTALL_PACKAGE);
        i.setData(uri);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        activity.startActivity(i);
    }
}
