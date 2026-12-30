package io.github.kozeirokodak.eleanor;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Private offline ACBE store. Cloud synchronization is deliberately not implemented or invoked. */
final class KnowledgeStore extends SQLiteOpenHelper {
    private static final String DB="acbe_knowledge.db";private static final int VERSION=2;
    private final SharedPreferences prefs;
    static final class Item {
        final String id,subject,claim,scope,language,origin,status,model;final long createdAt,updatedAt,validUntil;final int uses;
        Item(String id,String subject,String claim,String scope,String language,String origin,String status,String model,long createdAt,long updatedAt,long validUntil,int uses){this.id=id;this.subject=subject;this.claim=claim;this.scope=scope;this.language=language;this.origin=origin;this.status=status;this.model=model;this.createdAt=createdAt;this.updatedAt=updatedAt;this.validUntil=validUntil;this.uses=uses;}
    }
    KnowledgeStore(Context context){super(context.getApplicationContext(),DB,null,VERSION);prefs=context.getSharedPreferences("acbe",Context.MODE_PRIVATE);setWriteAheadLoggingEnabled(true);}
    @Override public void onConfigure(SQLiteDatabase db){super.onConfigure(db);db.setForeignKeyConstraintsEnabled(true);}
    @Override public void onCreate(SQLiteDatabase db){for(String sql:schema())db.execSQL(sql);}
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){
        if(oldVersion==1&&newVersion==2){db.execSQL("UPDATE knowledge_items SET status='needs_revalidation' WHERE status='supported'");db.execSQL("CREATE INDEX IF NOT EXISTS knowledge_exact ON knowledge_items(subject,language,version,status)");return;}
        throw new SQLiteException("Migração ACBE ausente");
    }
    static String[] schema(){return new String[]{
        "CREATE TABLE knowledge_items (id TEXT PRIMARY KEY, subject TEXT NOT NULL, claim TEXT NOT NULL, scope TEXT NOT NULL DEFAULT 'general', language TEXT NOT NULL, version TEXT NOT NULL DEFAULT '', origin TEXT NOT NULL, status TEXT NOT NULL CHECK(status IN ('supported','needs_revalidation','revoked','expired','user_attributed')), model TEXT NOT NULL DEFAULT '', created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL, valid_until INTEGER NOT NULL DEFAULT 0, use_count INTEGER NOT NULL DEFAULT 0)",
        "CREATE TABLE evidence (id TEXT PRIMARY KEY, knowledge_id TEXT NOT NULL REFERENCES knowledge_items(id) ON DELETE CASCADE, url TEXT NOT NULL, title TEXT NOT NULL, excerpt TEXT NOT NULL, source_type TEXT NOT NULL, observed_at INTEGER NOT NULL, checksum TEXT NOT NULL, UNIQUE(knowledge_id,url))",
        "CREATE TABLE knowledge_dependencies (parent_id TEXT NOT NULL REFERENCES knowledge_items(id) ON DELETE CASCADE, child_id TEXT NOT NULL REFERENCES knowledge_items(id) ON DELETE CASCADE, PRIMARY KEY(parent_id,child_id), CHECK(parent_id<>child_id))",
        "CREATE TABLE learning_events (id INTEGER PRIMARY KEY AUTOINCREMENT, item_id TEXT, event_type TEXT NOT NULL, created_at INTEGER NOT NULL, metadata TEXT NOT NULL DEFAULT '')",
        "CREATE TABLE sync_tombstones (item_id TEXT PRIMARY KEY, deleted_at INTEGER NOT NULL, revision INTEGER NOT NULL DEFAULT 1, synced INTEGER NOT NULL DEFAULT 0 CHECK(synced IN (0,1)))",
        "CREATE INDEX knowledge_lookup ON knowledge_items(status,language,updated_at)",
        "CREATE INDEX knowledge_subject ON knowledge_items(subject)",
        "CREATE INDEX knowledge_exact ON knowledge_items(subject,language,version,status)",
        "CREATE INDEX evidence_item ON evidence(knowledge_id)"
    };}
    boolean learningEnabled(){return prefs.getBoolean("learning_enabled",true);}
    void setLearningEnabled(boolean enabled){prefs.edit().putBoolean("learning_enabled",enabled).apply();event(null,enabled?"learning_resumed":"learning_paused","");}
    synchronized Item findSupported(String query,String language,long now){
        if(!EvidenceSupervisor.reusableQuestion(query))return null;
        expireDue(now);
        Item best=null;
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,subject,claim,scope,language,origin,status,model,created_at,updated_at,valid_until,use_count FROM knowledge_items WHERE subject=? AND language=? AND version=? AND scope='source_quote' AND status='supported' AND updated_at<=? AND valid_until>? ORDER BY updated_at DESC LIMIT 1",new String[]{EvidenceSupervisor.key(query),LanguagePolicy.orDefault(language),EvidenceSupervisor.POLICY,Long.toString(now),Long.toString(now)})){if(c.moveToFirst())best=item(c);}
        if(best!=null){
            // A deleted quotation cannot be returned even when another subject held it.
            if(blocked(getReadableDatabase(),best.id,best.claim))return null;
            ContentValues v=new ContentValues();v.put("use_count",best.uses+1);getWritableDatabase().update("knowledge_items",v,"id=?",new String[]{best.id});event(best.id,"retrieved","");
        }
        return best;
    }
    private static String itemId(String subject,String language){return fingerprint("query-v2\n"+EvidenceSupervisor.key(subject)+"\n"+LanguagePolicy.orDefault(language));}
    private static String claimTombstone(String claim){return "claim:"+fingerprint(EvidenceSupervisor.key(claim));}
    private static boolean blocked(SQLiteDatabase db,String id,String claim){
        try(Cursor c=db.rawQuery("SELECT 1 FROM sync_tombstones WHERE item_id IN (?,?)",new String[]{id,claimTombstone(claim)})){return c.moveToFirst();}
    }
    private static void tombstone(SQLiteDatabase db,String id,long now){ContentValues t=new ContentValues();t.put("item_id",id);t.put("deleted_at",now);t.put("revision",1);t.put("synced",0);db.insertWithOnConflict("sync_tombstones",null,t,SQLiteDatabase.CONFLICT_REPLACE);}
    private static ArrayList<String> descendants(SQLiteDatabase db,String id){ArrayList<String> ids=new ArrayList<>();ids.add(id);for(int i=0;i<ids.size();i++)try(Cursor c=db.rawQuery("SELECT child_id FROM knowledge_dependencies WHERE parent_id=?",new String[]{ids.get(i)})){while(c.moveToNext())if(!ids.contains(c.getString(0)))ids.add(c.getString(0));}return ids;}
    private static void invalidateDescendants(SQLiteDatabase db,String id,long now){ContentValues v=new ContentValues();v.put("status","needs_revalidation");v.put("updated_at",now);for(String child:descendants(db,id))if(!child.equals(id))db.update("knowledge_items",v,"id=?",new String[]{child});}
    synchronized boolean promote(EvidenceSupervisor.Assessment a,String language,String model,long now){
        if(!learningEnabled()||a==null||!a.promotable()||SessionContext.unsafe(a.subject)||SessionContext.unsafe(a.claim))return false;
        String id=itemId(a.subject,language);SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();try{
            if(blocked(db,id,a.claim))return false;
            boolean existing=false;
            try(Cursor c=db.rawQuery("SELECT status FROM knowledge_items WHERE id=?",new String[]{id})){if(c.moveToFirst()){existing=true;if(!"supported".equals(c.getString(0))&&!"expired".equals(c.getString(0)))return false;}}
            if(!existing)try(Cursor c=db.rawQuery("SELECT count(*) FROM knowledge_items",null)){if(!c.moveToFirst()||c.getLong(0)>=2000)return false;}
            ContentValues v=new ContentValues();v.put("id",id);v.put("subject",a.subject);v.put("claim",a.claim);v.put("scope","source_quote");v.put("language",LanguagePolicy.orDefault(language));v.put("version",EvidenceSupervisor.POLICY);v.put("origin","verified_research");v.put("status","supported");v.put("model",safeModel(model));v.put("created_at",now);v.put("updated_at",now);v.put("valid_until",now+EvidenceSupervisor.TTL_MS);v.put("use_count",0);
            long inserted=db.insertWithOnConflict("knowledge_items",null,v,SQLiteDatabase.CONFLICT_IGNORE);
            if(inserted==-1){v.remove("id");v.remove("created_at");v.remove("use_count");if(db.update("knowledge_items",v,"id=? AND status IN ('supported','expired')",new String[]{id})!=1)return false;invalidateDescendants(db,id,now);}
            db.delete("evidence","knowledge_id=?",new String[]{id});
            for(OnlineResearch.Evidence e:a.evidence){ContentValues x=new ContentValues();x.put("id",fingerprint(id+"\n"+e.url));x.put("knowledge_id",id);x.put("url",e.url);x.put("title",clip(e.title,160));x.put("excerpt",clip(e.excerpt,1000));x.put("source_type","official_direct_quote");x.put("observed_at",now);x.put("checksum",fingerprint(e.excerpt));db.insertOrThrow("evidence",null,x);}
            event(db,id,"promoted",a.reason,now);db.setTransactionSuccessful();return true;
        }finally{db.endTransaction();}
    }
    synchronized List<Item> list(String query,String status,String origin,long since){return listPage(query,status,origin,since,0,200);}
    synchronized List<Item> listPage(String query,String status,String origin,long since,int offset,int limit){
        expireDue(System.currentTimeMillis());
        ArrayList<Item> out=new ArrayList<>();String q="%"+query.trim().replace("%","\\%").replace("_","\\_")+"%";
        String where=(status==null||status.isEmpty()?"1=1":"retired".equals(status)?"status IN ('revoked','expired')":"status=?")+(origin==null||origin.isEmpty()?"":" AND origin=?")+(since<=0?"":" AND updated_at>=?")+(query.trim().isEmpty()?"":" AND (subject LIKE ? ESCAPE '\\' OR claim LIKE ? ESCAPE '\\' OR origin LIKE ? ESCAPE '\\' OR model LIKE ? ESCAPE '\\')");ArrayList<String> args=new ArrayList<>();if(status!=null&&!status.isEmpty()&&!"retired".equals(status))args.add(status);if(origin!=null&&!origin.isEmpty())args.add(origin);if(since>0)args.add(Long.toString(since));if(!query.trim().isEmpty()){args.add(q);args.add(q);args.add(q);args.add(q);}
        args.add(Integer.toString(Math.max(1,Math.min(200,limit))));args.add(Integer.toString(Math.max(0,offset)));
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,subject,claim,scope,language,origin,status,model,created_at,updated_at,valid_until,use_count FROM knowledge_items WHERE "+where+" ORDER BY updated_at DESC,id DESC LIMIT ? OFFSET ?",args.toArray(new String[0]))){while(c.moveToNext())out.add(item(c));}return out;
    }
    synchronized String metrics(){
        expireDue(System.currentTimeMillis());long supported=0,all=0,uses=0;
        try(Cursor c=getReadableDatabase().rawQuery("SELECT count(*),COALESCE(sum(CASE WHEN status='supported' THEN 1 ELSE 0 END),0),COALESCE(sum(use_count),0) FROM knowledge_items",null)){if(c.moveToFirst()){all=c.getLong(0);supported=c.getLong(1);uses=c.getLong(2);}}
        return "Referências atuais: "+supported+" / "+all+" | Reutilizações registradas nos itens existentes: "+uses;
    }
    synchronized List<OnlineResearch.Evidence> evidence(String itemId){ArrayList<OnlineResearch.Evidence> out=new ArrayList<>();try(Cursor c=getReadableDatabase().rawQuery("SELECT title,url,excerpt FROM evidence WHERE knowledge_id=? ORDER BY observed_at",new String[]{itemId})){int n=1;while(c.moveToNext())out.add(new OnlineResearch.Evidence(n++,c.getString(0),c.getString(1),c.getString(2)));}return out;}
    synchronized void correct(String id,String claim,long now){
        if(claim==null||claim.trim().isEmpty()||claim.length()>2400||SessionContext.unsafe(claim))throw new IllegalArgumentException("Correção inválida");
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();try{
            ContentValues v=new ContentValues();v.put("claim",claim.trim());v.put("status","needs_revalidation");v.put("origin","user_correction");v.put("updated_at",now);v.put("valid_until",0);
            if(db.update("knowledge_items",v,"id=?",new String[]{id})!=1)return;
            db.delete("evidence","knowledge_id=?",new String[]{id});invalidateDescendants(db,id,now);event(db,id,"corrected_needs_revalidation","",now);db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    synchronized boolean applyRevalidation(String id,EvidenceSupervisor.Assessment a,String model,long now){
        if(!learningEnabled()||a==null||!a.promotable())return false;
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();try{
            String subject,language;
            try(Cursor c=db.rawQuery("SELECT subject,language FROM knowledge_items WHERE id=?",new String[]{id})){if(!c.moveToFirst())return false;subject=c.getString(0);language=c.getString(1);}
            if(!EvidenceSupervisor.key(subject).equals(a.subject)||blocked(db,itemId(subject,language),a.claim)||blocked(db,id,a.claim))return false;
            ContentValues v=new ContentValues();v.put("claim",a.claim);v.put("status","supported");v.put("origin","revalidated_research");v.put("scope","source_quote");v.put("version",EvidenceSupervisor.POLICY);v.put("model",safeModel(model));v.put("updated_at",now);v.put("valid_until",now+EvidenceSupervisor.TTL_MS);
            if(db.update("knowledge_items",v,"id=?",new String[]{id})!=1)return false;
            db.delete("evidence","knowledge_id=?",new String[]{id});invalidateDescendants(db,id,now);
            for(OnlineResearch.Evidence e:a.evidence){ContentValues x=new ContentValues();x.put("id",fingerprint(id+"\n"+e.url));x.put("knowledge_id",id);x.put("url",e.url);x.put("title",clip(e.title,160));x.put("excerpt",clip(e.excerpt,1000));x.put("source_type","official_direct_quote");x.put("observed_at",now);x.put("checksum",fingerprint(e.excerpt));db.insertOrThrow("evidence",null,x);}
            event(db,id,"revalidated",a.reason,now);db.setTransactionSuccessful();return true;
        }finally{db.endTransaction();}
    }
    synchronized void markNeedsRevalidation(String id,long now,String reason){SQLiteDatabase db=getWritableDatabase();db.beginTransaction();try{ContentValues v=new ContentValues();v.put("status","needs_revalidation");v.put("updated_at",now);db.update("knowledge_items",v,"id=?",new String[]{id});invalidateDescendants(db,id,now);event(db,id,"revalidation_requested","",now);db.setTransactionSuccessful();}finally{db.endTransaction();}}
    private static void remove(SQLiteDatabase db,String target,long now){try(Cursor c=db.rawQuery("SELECT subject,claim,language FROM knowledge_items WHERE id=?",new String[]{target})){if(c.moveToFirst()){tombstone(db,itemId(c.getString(0),c.getString(2)),now);tombstone(db,claimTombstone(c.getString(1)),now);}}db.delete("knowledge_items","id=?",new String[]{target});tombstone(db,target,now);db.delete("learning_events","item_id=?",new String[]{target});}
    synchronized void delete(String id,long now){SQLiteDatabase db=getWritableDatabase();db.beginTransaction();try{
        ArrayList<String> ids=descendants(db,id);
        // Remove exact duplicate quotations under other questions, including their descendants.
        for(int i=0;i<ids.size();i++)try(Cursor c=db.rawQuery("SELECT other.id FROM knowledge_items item JOIN knowledge_items other ON other.claim=item.claim WHERE item.id=?",new String[]{ids.get(i)})){while(c.moveToNext())for(String child:descendants(db,c.getString(0)))if(!ids.contains(child))ids.add(child);}
        for(String target:ids)remove(db,target,now);db.setTransactionSuccessful();
    }finally{db.endTransaction();}}
    synchronized void deleteAll(long now){SQLiteDatabase db=getWritableDatabase();db.beginTransaction();try{ArrayList<String> ids=new ArrayList<>();try(Cursor c=db.rawQuery("SELECT id FROM knowledge_items",null)){while(c.moveToNext())ids.add(c.getString(0));}for(String id:ids)remove(db,id,now);db.delete("learning_events",null,null);event(db,null,"delete_all",Integer.toString(ids.size()),now);db.setTransactionSuccessful();}finally{db.endTransaction();}}
    synchronized int pendingSyncTombstones(){try(Cursor c=getReadableDatabase().rawQuery("SELECT count(*) FROM sync_tombstones WHERE synced=0",null)){return c.moveToFirst()?c.getInt(0):0;}}
    /** Verificação de integridade em runtime, somente leitura (missão OC-01 seção 4): sem reparo automático — dados preservados para decisão do proprietário. */
    synchronized String integrity(){try(Cursor c=getReadableDatabase().rawQuery("PRAGMA integrity_check",null)){String r=c.moveToFirst()?c.getString(0):"ok";return "ok".equals(r)?"ok":"ATENÇÃO: "+r;}catch(Exception e){return "ATENÇÃO: consulta falhou ("+e.getClass().getSimpleName()+")";}}
    private void expireDue(long now){SQLiteDatabase db=getWritableDatabase();db.beginTransaction();try{ArrayList<String> ids=new ArrayList<>();try(Cursor c=db.rawQuery("SELECT id FROM knowledge_items WHERE status='supported' AND valid_until<=?",new String[]{Long.toString(now)})){while(c.moveToNext())ids.add(c.getString(0));}ContentValues v=new ContentValues();v.put("status","expired");v.put("updated_at",now);for(String id:ids){db.update("knowledge_items",v,"id=?",new String[]{id});invalidateDescendants(db,id,now);}db.setTransactionSuccessful();}finally{db.endTransaction();}}
    private Item item(Cursor c){return new Item(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4),c.getString(5),c.getString(6),c.getString(7),c.getLong(8),c.getLong(9),c.getLong(10),c.getInt(11));}
    private void event(String item,String kind,String metadata){event(getWritableDatabase(),item,kind,metadata,System.currentTimeMillis());}
    private static void event(SQLiteDatabase db,String item,String kind,String metadata,long now){ContentValues v=new ContentValues();if(item!=null)v.put("item_id",item);v.put("event_type",kind);v.put("created_at",now);v.put("metadata",metadata==null?"":metadata);db.insert("learning_events",null,v);db.execSQL("DELETE FROM learning_events WHERE id NOT IN (SELECT id FROM learning_events ORDER BY id DESC LIMIT 10000)");}
    private static String safeModel(String s){return s!=null&&s.matches("[A-Za-z0-9_. /:+-]{0,120}")?s:"";}
    private static String clip(String s,int max){return s.length()<=max?s:s.substring(0,max);}
    static String fingerprint(String text){try{byte[] b=MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));StringBuilder s=new StringBuilder();for(byte x:b)s.append(String.format(Locale.ROOT,"%02x",x));return s.toString();}catch(Exception e){throw new IllegalStateException(e);}}
}
