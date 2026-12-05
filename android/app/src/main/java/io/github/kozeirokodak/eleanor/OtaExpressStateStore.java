package io.github.kozeirokodak.eleanor;

import android.content.Context;
import android.content.pm.*;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import org.json.*;

/** Atomic channel ledger. Express transport remains behind the inactive transition bridge. */
final class OtaExpressStateStore {
    static final int SCHEMA=2,MAX_HISTORY=8;private static final boolean TRANSITION_BRIDGE=false;
    private final AtomicFile file;private OtaExpressLedger current;private final ArrayDeque<String> history=new ArrayDeque<>();private String selected=OtaExpressLedger.LEGACY;
    OtaExpressStateStore(Context context)throws Exception{
        File root=new File(context.getNoBackupFilesDir(),"ota-express");if(!root.isDirectory()&&!root.mkdirs())throw new IOException("Express state directory");file=new AtomicFile(new File(root,"channel-ledger.json"));
        try{JSONObject state=new JSONObject(read(file.openRead(),262144));int schema=state.getInt("schema");
            if(schema==1){OtaExpressLedger.keys(state,"schema","current","previous");current=OtaExpressLedger.parse(state.getString("current"));String previous=state.optString("previous","");if(!previous.isEmpty()){OtaExpressLedger.parse(previous);history.add(previous);}}
            else if(schema==SCHEMA){OtaExpressLedger.keys(state,"schema","current","history","selected_channel");current=OtaExpressLedger.parse(state.getString("current"));selected=channel(state.getString("selected_channel"));JSONArray old=state.getJSONArray("history");if(old.length()>MAX_HISTORY)throw new IOException("Express history limit");for(int i=0;i<old.length();i++){String raw=old.getString(i);OtaExpressLedger.parse(raw);history.add(raw);}}
            else throw new IOException("Express store schema");
        }catch(FileNotFoundException e){current=new OtaExpressLedger();}
    }
    synchronized boolean bootstrapLegacy(Context context,long modulesRevision)throws Exception{
        PackageInfo p=context.getPackageManager().getPackageInfo(context.getPackageName(),PackageManager.GET_SIGNING_CERTIFICATES);android.content.pm.Signature[] signers=p.signingInfo.getApkContentsSigners();if(signers.length!=1)throw new SecurityException("Certificate ambiguity");
        String before=current.json();ArrayDeque<String> old=new ArrayDeque<>(history);if(!current.bootstrapLegacy(p.getLongVersionCode(),p.versionName,hex(MessageDigest.getInstance("SHA-256").digest(signers[0].toByteArray())),modulesRevision))return false;try{commit(before);return true;}catch(Exception e){restore(before,old);throw e;}
    }
    synchronized boolean stage(OtaExpressLedger.Artifact artifact)throws Exception{String before=current.json();ArrayDeque<String> old=new ArrayDeque<>(history);boolean changed=OtaExpressLedger.PREVIEW.equals(artifact.channel)?current.stagePreview(artifact):current.stageOfficial(artifact);if(!changed)return false;try{commit(before);return true;}catch(Exception e){restore(before,old);throw e;}}
    synchronized void select(Context context,String requested)throws Exception{requested=channel(requested);if(requested.equals(selected))return;PersistenceGuard.prepare(context);String before=selected;selected=requested;try{persist();}catch(Exception e){selected=before;throw e;}}
    synchronized String selected(){return selected;}
    synchronized String effectiveChannel(){return TRANSITION_BRIDGE?selected:OtaExpressLedger.LEGACY;}
    synchronized boolean bridgeEnabled(){return TRANSITION_BRIDGE;}
    synchronized OtaExpressLedger snapshot(){try{return OtaExpressLedger.parse(current.json());}catch(Exception e){throw new IllegalStateException(e);}}
    synchronized int historySize(){return history.size();}
    private void commit(String previous)throws Exception{if(!previous.equals(current.json())){history.remove(previous);history.addFirst(previous);while(history.size()>MAX_HISTORY)history.removeLast();}persist();}
    private void restore(String ledger,ArrayDeque<String> old){try{current=OtaExpressLedger.parse(ledger);}catch(Exception impossible){throw new IllegalStateException(impossible);}history.clear();history.addAll(old);}
    private void persist()throws Exception{JSONArray old=new JSONArray();for(String raw:history)old.put(raw);JSONObject state=new JSONObject().put("schema",SCHEMA).put("current",current.json()).put("history",old).put("selected_channel",selected);FileOutputStream out=file.startWrite();try{out.write(state.toString().getBytes(StandardCharsets.UTF_8));out.getFD().sync();file.finishWrite(out);}catch(Exception e){file.failWrite(out);throw e;}}
    private static String channel(String value){if(!OtaExpressLedger.CHANNELS.contains(value))throw new IllegalArgumentException("Unknown OTA channel");return value;}
    private static String read(InputStream in,int max)throws IOException{try(InputStream source=in;ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=source.read(b))!=-1){if(out.size()+n>max)throw new IOException("Express state too large");out.write(b,0,n);}return new String(out.toByteArray(),StandardCharsets.UTF_8);}}
    private static String hex(byte[] bytes){StringBuilder out=new StringBuilder();for(byte b:bytes)out.append(String.format(Locale.ROOT,"%02x",b));return out.toString();}
}
