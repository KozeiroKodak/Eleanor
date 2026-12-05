package io.github.kozeirokodak.eleanor;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import org.json.*;

/** One-time, private and idempotent snapshot before OTA Express state migrations. */
final class PersistenceGuard {
    static final int SCHEMA=1;private static final long MAX_TOTAL=64L*1024*1024;private static final int MAX_SNAPSHOTS=2;
    static final class Report {final boolean created;final String id;Report(boolean created,String id){this.created=created;this.id=id;}}
    private PersistenceGuard(){}
    static synchronized Report prepare(Context context)throws Exception{
        long sourceCore=context.getPackageManager().getPackageInfo(context.getPackageName(),0).getLongVersionCode();
        File root=new File(context.getNoBackupFilesDir(),"ota-express"),snapshots=new File(root,"snapshots");if(!snapshots.isDirectory()&&!snapshots.mkdirs())throw new IOException("Snapshot directory");
        AtomicFile marker=new AtomicFile(new File(root,"migration-state.json"));
        try{JSONObject state=new JSONObject(read(marker.openRead(),32768));if(state.getInt("schema")==SCHEMA){String existingId=state.getString("snapshot_id");if(!existingId.matches("[A-Za-z0-9_.-]{1,96}"))throw new IOException("Snapshot marker identity");verifySnapshot(new File(snapshots,existingId));return new Report(false,existingId);}}catch(FileNotFoundException ignored){}
        String id="pre-express-v1-core"+sourceCore;File complete=new File(snapshots,id);
        if(complete.isDirectory()){verifySnapshot(complete);writeMarker(marker,id,sourceCore);return new Report(false,id);}
        File[] existing=snapshots.listFiles(f->f.isDirectory()&&!f.getName().startsWith(".staging-"));if(existing!=null&&existing.length>=MAX_SNAPSHOTS)throw new IOException("Snapshot limit reached");
        File staging=new File(snapshots,".staging-"+id);if(staging.exists())removeStaging(staging,snapshots);if(!staging.mkdir())throw new IOException("Snapshot staging");
        boolean finished=false;try{
            JSONArray files=new JSONArray();long total=0;
            for(String db:new String[]{"acbe_knowledge.db","speech_lab.db"}){File source=context.getDatabasePath(db);if(source.isFile()){File target=new File(staging,db);copyDatabase(source,target);long size=target.length();total+=size;files.put(entry(db,target,size,"sqlite"));}}
            File modules=new File(context.getFilesDir(),"ota-modules-state.json");if(modules.isFile()){File target=new File(staging,"ota-modules-state.json");copy(modules,target,ModuleEnvelope.MAX*3L);long size=target.length();total+=size;files.put(entry("ota-modules-state.json",target,size,"signed_modules"));}
            File preferences=new File(context.getApplicationInfo().dataDir,"shared_prefs"),preferencesTarget=new File(staging,"preferences");File[] preferenceFiles=preferences.listFiles(f->f.isFile()&&!"plugins.xml".equals(f.getName())&&f.getName().matches("[A-Za-z0-9_.-]+\\.xml"));
            if(preferenceFiles!=null&&preferenceFiles.length>64)throw new IOException("Preference file limit");
            if(preferenceFiles!=null&&preferenceFiles.length>0){if(!preferencesTarget.mkdir())throw new IOException("Preference snapshot directory");Arrays.sort(preferenceFiles,Comparator.comparing(File::getName));for(File source:preferenceFiles){File target=new File(preferencesTarget,source.getName());copy(source,target,4L*1024*1024);long size=target.length();total+=size;files.put(entry("preferences/"+source.getName(),target,size,"private_preferences"));}}
            if(total>MAX_TOTAL)throw new IOException("Snapshot exceeds private limit");
            File modelDir=new File(context.getFilesDir(),"models");File[] models=modelDir.listFiles(File::isFile);long modelBytes=0;if(models!=null)for(File m:models)modelBytes+=m.length();
            JSONObject inventory=new JSONObject().put("schema",SCHEMA).put("snapshot_id",id).put("source_core",sourceCore).put("created_at",System.currentTimeMillis()).put("files",files).put("models_count",models==null?0:models.length).put("models_bytes",modelBytes).put("acbe_preferences_present",!context.getSharedPreferences("acbe",Context.MODE_PRIVATE).getAll().isEmpty()).put("encrypted_session_present",context.getSharedPreferences("plugins",Context.MODE_PRIVATE).contains("supabase.session.cipher"));
            write(new File(staging,"inventory.json"),inventory.toString());verifySnapshot(staging);
            if(!staging.renameTo(complete))throw new IOException("Snapshot commit");writeMarker(marker,id,sourceCore);finished=true;return new Report(true,id);
        }finally{if(!finished&&staging.exists())removeStaging(staging,snapshots);}
    }
    private static JSONObject entry(String name,File file,long size,String kind)throws Exception{return new JSONObject().put("name",name).put("kind",kind).put("size",size).put("sha256",sha(file));}
    private static void copyDatabase(File source,File target)throws Exception{
        try(SQLiteDatabase db=SQLiteDatabase.openDatabase(source.getAbsolutePath(),null,SQLiteDatabase.OPEN_READWRITE)){
            try(Cursor c=db.rawQuery("PRAGMA integrity_check(1)",null)){if(!c.moveToFirst()||!"ok".equalsIgnoreCase(c.getString(0)))throw new IOException("Database integrity: "+source.getName());}
            try(Cursor c=db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)",null)){if(c.moveToFirst()&&c.getInt(0)!=0)throw new IOException("Database busy: "+source.getName());}
        }
        File wal=new File(source.getPath()+"-wal");if(wal.exists()&&wal.length()>0)throw new IOException("Database WAL not checkpointed: "+source.getName());copy(source,target,MAX_TOTAL);
        try(SQLiteDatabase db=SQLiteDatabase.openDatabase(target.getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY);Cursor c=db.rawQuery("PRAGMA integrity_check(1)",null)){if(!c.moveToFirst()||!"ok".equalsIgnoreCase(c.getString(0)))throw new IOException("Snapshot integrity: "+source.getName());}
    }
    private static void verifySnapshot(File dir)throws Exception{
        JSONObject inventory=new JSONObject(read(new FileInputStream(new File(dir,"inventory.json")),262144));if(inventory.getInt("schema")!=SCHEMA||!dir.getName().replace(".staging-","").equals(inventory.getString("snapshot_id")))throw new IOException("Snapshot identity");JSONArray files=inventory.getJSONArray("files");long total=0;String base=dir.getCanonicalPath()+File.separator;for(int i=0;i<files.length();i++){JSONObject e=files.getJSONObject(i);File f=new File(dir,e.getString("name"));if(!f.getCanonicalPath().startsWith(base)||!f.isFile()||f.length()!=e.getLong("size")||!sha(f).equals(e.getString("sha256")))throw new IOException("Snapshot checksum");total+=f.length();}if(total>MAX_TOTAL)throw new IOException("Snapshot limit");}
    private static void writeMarker(AtomicFile marker,String id,long core)throws Exception{JSONObject state=new JSONObject().put("schema",SCHEMA).put("snapshot_id",id).put("source_core",core).put("completed_at",System.currentTimeMillis());FileOutputStream out=marker.startWrite();try{out.write(state.toString().getBytes(StandardCharsets.UTF_8));out.getFD().sync();marker.finishWrite(out);}catch(Exception e){marker.failWrite(out);throw e;}}
    private static void write(File target,String value)throws Exception{try(FileOutputStream out=new FileOutputStream(target)){out.write(value.getBytes(StandardCharsets.UTF_8));out.getFD().sync();}}
    private static void copy(File source,File target,long max)throws Exception{if(source.length()>max)throw new IOException("Snapshot file limit");try(InputStream in=new FileInputStream(source);FileOutputStream out=new FileOutputStream(target)){byte[] b=new byte[16384];long total=0;int n;while((n=in.read(b))!=-1){total+=n;if(total>max)throw new IOException("Snapshot file limit");out.write(b,0,n);}out.getFD().sync();}}
    private static String sha(File file)throws Exception{MessageDigest d=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(file)){byte[] b=new byte[16384];int n;while((n=in.read(b))!=-1)d.update(b,0,n);}StringBuilder s=new StringBuilder();for(byte b:d.digest())s.append(String.format(Locale.ROOT,"%02x",b));return s.toString();}
    private static String read(InputStream in,int max)throws IOException{try(InputStream source=in;ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=source.read(b))!=-1){if(out.size()+n>max)throw new IOException("Metadata too large");out.write(b,0,n);}return new String(out.toByteArray(),StandardCharsets.UTF_8);}}
    private static void removeStaging(File target,File root)throws IOException{String a=target.getCanonicalPath(),b=root.getCanonicalPath()+File.separator;if(!a.startsWith(b)||!target.getName().startsWith(".staging-"))throw new IOException("Unsafe staging path");removeTree(target,a+File.separator);}
    private static void removeTree(File target,String allowed)throws IOException{File[] children=target.listFiles();if(children!=null)for(File child:children){String path=child.getCanonicalPath();if(!path.startsWith(allowed))throw new IOException("Unsafe staging child");if(child.isDirectory())removeTree(child,allowed);else if(!child.delete())throw new IOException("Staging cleanup");}if(!target.delete())throw new IOException("Staging cleanup");}
}
