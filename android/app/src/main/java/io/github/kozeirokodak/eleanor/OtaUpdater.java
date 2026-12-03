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
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

final class OtaUpdater {
    private final Activity activity;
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
    private static boolean allowed(URL u,boolean manifest) {
        if(!"https".equals(u.getProtocol())||u.getUserInfo()!=null||(u.getPort()!=-1&&u.getPort()!=443))return false;
        String host=u.getHost();
        return manifest?("raw.githubusercontent.com".equals(host)||"api.github.com".equals(host)):
            "github.com".equals(host)||"release-assets.githubusercontent.com".equals(host)||"objects.githubusercontent.com".equals(host);
    }
    private static HttpURLConnection open(String address,boolean manifest,boolean manual) throws Exception {
        URL url=new URL(address);
        for(int i=0;i<5;i++){
            OtaManifest.require(allowed(url,manifest),"Redirecionamento OTA não autorizado");
            HttpURLConnection c=(HttpURLConnection)url.openConnection();
            c.setConnectTimeout(manifest&&!manual?8000:15000); c.setReadTimeout(manifest&&!manual?12000:30000); c.setInstanceFollowRedirects(false);
            c.setRequestProperty("Accept-Encoding","identity");
            if(manifest&&"api.github.com".equals(url.getHost()))c.setRequestProperty("Accept","application/vnd.github.raw+json");
            if(manifest){c.setUseCaches(false);c.setRequestProperty("Cache-Control","no-cache, no-store, max-age=0");c.setRequestProperty("Pragma","no-cache");}
            int status=c.getResponseCode();
            if(status>=300&&status<400){
                String loc=c.getHeaderField("Location"); c.disconnect();
                OtaManifest.require(loc!=null,"Redirecionamento incompleto"); url=new URL(url,loc); continue;
            }
            if(status!=200){c.disconnect();throw new IOException("Servidor OTA: HTTP "+status);}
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
    OtaManifest check(boolean manual) throws Exception {
        PackageInfo installed=activity.getPackageManager().getPackageInfo(activity.getPackageName(),signatureFlags());
        String id=activity.getPackageName(),certificate=cert(installed);long version=code(installed);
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
    interface Progress{void update(long done,long total);}
    private void verifyIdentity(File file,OtaManifest r)throws Exception{
        PackageManager pm=activity.getPackageManager();
        PackageInfo apk=pm.getPackageArchiveInfo(file.getAbsolutePath(),signatureFlags());
        PackageInfo installed=pm.getPackageInfo(activity.getPackageName(),signatureFlags());
        OtaManifest.require(apk!=null&&activity.getPackageName().equals(apk.packageName)&&code(apk)==r.code&&r.version.equals(apk.versionName)&&code(apk)>code(installed),"Identidade ou versão do APK inválida");
        OtaManifest.require(r.cert.equals(cert(apk))&&cert(installed).equals(cert(apk)),"Assinatura incompatível");
    }
    private boolean cached(File file,OtaManifest r)throws Exception{
        if(!file.isFile()||file.length()!=r.size)return false;
        MessageDigest d=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(file)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)d.update(b,0,n);}
        if(!hex(d.digest()).equals(r.sha))return false;
        verifyIdentity(file,r);return true;
    }
    File download(OtaManifest r,Progress progress) throws Exception {
        File dir=new File(activity.getCacheDir(),"ota");
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Pasta OTA indisponível");
        File dest=new File(dir,"eleanor.apk");
        if(cached(dest,r)){progress.update(r.size,r.size);return dest;}
        if(dest.exists()&&!dest.delete())throw new IOException("Não foi possível limpar APK anterior");
        OtaManifest.require(dir.getUsableSpace()>r.size+16L*1024*1024,"Armazenamento insuficiente para OTA");
        File temp=File.createTempFile("update-",".apk",dir);
        try{
            MessageDigest sha=MessageDigest.getInstance("SHA-256");long total=0,last=0;
            HttpURLConnection c=open(r.url,false,true);
            try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(temp)){
                byte[] buf=new byte[65536];int n;
                while((n=in.read(buf))!=-1){
                    total+=n;
                    OtaManifest.require(total<=r.size,"APK maior que o manifesto");
                    sha.update(buf,0,n);out.write(buf,0,n);
                    long now=android.os.SystemClock.elapsedRealtime();if(now-last>=500||total==r.size){last=now;progress.update(total,r.size);}
                }
                out.getFD().sync();
            }finally{c.disconnect();}
            OtaManifest.require(total==r.size&&hex(sha.digest()).equals(r.sha),"Integridade do APK inválida");
            verifyIdentity(temp,r);
            Files.move(temp.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            return dest;
        }finally{if(temp.exists())temp.delete();}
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
