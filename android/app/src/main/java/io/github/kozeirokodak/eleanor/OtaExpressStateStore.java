package io.github.kozeirokodak.eleanor;

import android.content.Context;
import android.content.pm.*;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.json.JSONObject;

/** Atomic local ledger. Preview/Official networking and activation remain disabled. */
final class OtaExpressStateStore {
    private final AtomicFile file;private OtaExpressLedger current;
    OtaExpressStateStore(Context context)throws Exception{
        File root=new File(context.getNoBackupFilesDir(),"ota-express");if(!root.isDirectory()&&!root.mkdirs())throw new IOException("Express state directory");file=new AtomicFile(new File(root,"channel-ledger.json"));
        try{JSONObject state=new JSONObject(read(file.openRead(),131072));if(state.getInt("schema")!=1)throw new IOException("Express store schema");current=OtaExpressLedger.parse(state.getString("current"));String previous=state.optString("previous","");if(!previous.isEmpty())OtaExpressLedger.parse(previous);}catch(FileNotFoundException e){current=new OtaExpressLedger();}
    }
    synchronized boolean bootstrapLegacy(Context context,long modulesRevision)throws Exception{
        PackageInfo p=context.getPackageManager().getPackageInfo(context.getPackageName(),PackageManager.GET_SIGNING_CERTIFICATES);android.content.pm.Signature[] signers=p.signingInfo.getApkContentsSigners();if(signers.length!=1)throw new SecurityException("Certificate ambiguity");
        String before=current.json();if(!current.bootstrapLegacy(p.getLongVersionCode(),p.versionName,hex(MessageDigest.getInstance("SHA-256").digest(signers[0].toByteArray())),modulesRevision))return false;persist(current.json(),before);return true;
    }
    synchronized OtaExpressLedger snapshot(){try{return OtaExpressLedger.parse(current.json());}catch(Exception e){throw new IllegalStateException(e);}}
    private void persist(String now,String previous)throws Exception{JSONObject state=new JSONObject().put("schema",1).put("current",now).put("previous",previous);FileOutputStream out=file.startWrite();try{out.write(state.toString().getBytes(StandardCharsets.UTF_8));out.getFD().sync();file.finishWrite(out);}catch(Exception e){file.failWrite(out);throw e;}}
    private static String read(InputStream in,int max)throws IOException{try(InputStream source=in;ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=source.read(b))!=-1){if(out.size()+n>max)throw new IOException("Express state too large");out.write(b,0,n);}return new String(out.toByteArray(),StandardCharsets.UTF_8);}}
    private static String hex(byte[] bytes){StringBuilder out=new StringBuilder();for(byte b:bytes)out.append(String.format(java.util.Locale.ROOT,"%02x",b));return out.toString();}
}
