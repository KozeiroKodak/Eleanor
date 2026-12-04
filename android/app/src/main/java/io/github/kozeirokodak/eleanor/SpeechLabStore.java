package io.github.kozeirokodak.eleanor;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.*;

/** Private SQLite; all methods are invoked on the dedicated laboratory executor. */
final class SpeechLabStore {
    private static final String PREFS="speech_lab",KEY="trials";
    static final int MAX_TRIALS=5000;
    private SpeechLabStore(){}
    private static final class Db extends SQLiteOpenHelper{
        Db(Context c){super(c.getApplicationContext(),"speech_lab.db",null,1);}
        @Override public void onCreate(SQLiteDatabase db){
            db.execSQL("CREATE TABLE trials (id TEXT PRIMARY KEY, at_ms INTEGER NOT NULL, payload TEXT NOT NULL)");
            db.execSQL("CREATE TABLE meta (key TEXT PRIMARY KEY)");
        }
        @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){throw new IllegalStateException("Versão de histórico não suportada");}
    }
    private static void migrate(Context c,SQLiteDatabase db)throws Exception{
        db.beginTransaction();
        try{
            try(Cursor cur=db.rawQuery("SELECT key FROM meta WHERE key='legacy-v1'",null)){if(cur.moveToFirst()){db.setTransactionSuccessful();return;}}
            SharedPreferences old=c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
            JSONArray rows=new JSONArray(old.getString(KEY,"[]"));
            for(int i=0;i<rows.length();i++){
                JSONObject row=rows.optJSONObject(i);if(row==null)throw new IllegalStateException("Registro legado inválido");
                row.put("outcome","SUCCESS").put("profile","legacy-v1").put("environment","não informado").put("model","não informado");
                insert(db,"legacy-"+i,row.optLong("at"),row);
            }
            db.execSQL("INSERT INTO meta(key) VALUES ('legacy-v1')");db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    private static void insert(SQLiteDatabase db,String id,long at,JSONObject payload){
        ContentValues values=new ContentValues();values.put("id",id);values.put("at_ms",at);values.put("payload",payload.toString());db.insertOrThrow("trials",null,values);
    }
    static boolean add(Context c,SpeechLabTrial trial,String hypothesis,String detected,SpeechMetrics.Result metric,SpeechMetrics.Result strict,long elapsedMs,String diagnostics){
        try(Db helper=new Db(c)){
            SQLiteDatabase db=helper.getWritableDatabase();migrate(c,db);
            db.beginTransaction();try{
                try(Cursor cur=db.rawQuery("SELECT count(*) FROM trials",null)){if(!cur.moveToFirst()||cur.getLong(0)>=MAX_TRIALS)return false;}
                JSONObject row=new JSONObject().put("at",trial.wallTime).put("engine",trial.engine).put("label",trial.label)
                    .put("model",trial.model).put("language",trial.language).put("detected",clip(detected,40)).put("environment",trial.environment)
                    .put("profile",trial.profile).put("reference",trial.reference).put("hypothesis",clip(hypothesis,4096))
                    .put("outcome",trial.outcome().name()).put("elapsed_ms",elapsedMs).put("diagnostics",clip(diagnostics,1800));
                if(metric!=null)row.put("word_errors",metric.wordErrors).put("reference_words",metric.referenceWords).put("character_errors",metric.characterErrors).put("reference_characters",metric.referenceCharacters);
                if(strict!=null)row.put("strict_word_errors",strict.wordErrors).put("strict_words",strict.referenceWords).put("strict_char_errors",strict.characterErrors).put("strict_chars",strict.referenceCharacters);
                insert(db,trial.id,trial.wallTime,row);db.setTransactionSuccessful();return true;
            }finally{db.endTransaction();}
        }catch(Exception e){return false;}
    }
    private static final class Aggregate{
        long success,noMatch,technical,timeout,unavailable,cancelled,interrupted,wordErrors,words,charErrors,chars,strictErrors,strictWords,strictCharErrors,strictChars;
        final ArrayList<Long> times=new ArrayList<>();
        void add(JSONObject x){
            switch(x.optString("outcome")){
                case "SUCCESS":success++;wordErrors+=x.optLong("word_errors");words+=x.optLong("reference_words");charErrors+=x.optLong("character_errors");chars+=x.optLong("reference_characters");strictErrors+=x.optLong("strict_word_errors");strictWords+=x.optLong("strict_words");strictCharErrors+=x.optLong("strict_char_errors");strictChars+=x.optLong("strict_chars");times.add(x.optLong("elapsed_ms"));break;
                case "NO_MATCH":noMatch++;break;
                case "TECHNICAL":technical++;break;
                case "TIMEOUT":timeout++;break;
                case "UNAVAILABLE":unavailable++;break;
                case "CANCELLED":cancelled++;break;
                case "INTERRUPTED":interrupted++;break;
            }
        }
        String summary(){
            long attempts=success+noMatch+technical+timeout;
            String delivery=attempts==0?"—":String.format(Locale.US,"%.1f%%",100d*success/attempts);
            String wer=words==0?"—":String.format(Locale.US,"%.1f%%",100d*wordErrors/words),cer=chars==0?"—":String.format(Locale.US,"%.1f%%",100d*charErrors/chars);
            String strictWer=strictWords==0?"—":String.format(Locale.US,"%.1f%%",100d*strictErrors/strictWords),strictCer=strictChars==0?"—":String.format(Locale.US,"%.1f%%",100d*strictCharErrors/strictChars);
            Collections.sort(times);
            String latency=times.isEmpty()?"—":times.get((int)Math.ceil(times.size()*.5)-1)+"/"+times.get((int)Math.ceil(times.size()*.95)-1)+" ms";
            return "entrega "+delivery+" ("+success+"/"+attempts+") | WER "+wer+" | CER "+cer+" | acentos WER/CER "+strictWer+"/"+strictCer+" | p50/p95 "+latency+" | sem texto "+noMatch+" | erro "+technical+" | timeout "+timeout+" | indisponível "+unavailable+" | cancelado "+cancelled+" | interrompido "+interrupted;
        }
    }
    static String report(Context c){
        try(Db helper=new Db(c)){
            SQLiteDatabase db=helper.getWritableDatabase();migrate(c,db);
            Map<String,Aggregate> totals=new LinkedHashMap<>();SpeechCalibration calibration=new SpeechCalibration();List<String> recent=new ArrayList<>();int count=0;
            try(Cursor cur=db.rawQuery("SELECT payload FROM trials ORDER BY at_ms DESC,id DESC",null)){
                while(cur.moveToNext()){
                    JSONObject x=new JSONObject(cur.getString(0));count++;
                    String key=x.optString("engine")+" | "+x.optString("label")+" | "+x.optString("model")+" | "+x.optString("language")+" | "+x.optString("environment")+" | "+x.optString("profile");
                    totals.computeIfAbsent(key,k->new Aggregate()).add(x);
                    calibration.add(x.optString("language")+" | "+x.optString("environment")+" | "+x.optString("profile"),x.optString("engine")+" / "+x.optString("model"),x.optString("reference"),x.optString("outcome"),x.optLong("strict_word_errors",-1),x.optLong("strict_words",0),x.optLong("elapsed_ms",0));
                    if(recent.size()<8)recent.add(x.optString("label")+" | "+x.optString("outcome")+" | "+x.optLong("elapsed_ms")+" ms\n  Esperado: "+x.optString("reference")+"\n  Ouvido: "+x.optString("hypothesis")+"\n  "+x.optString("diagnostics"));
                }
            }
            if(count==0)return "Nenhum teste salvo neste aparelho.";
            StringBuilder out=new StringBuilder("Histórico local: "+count+"/"+MAX_TRIALS+" (sem áudio). WER/CER apenas quando há transcrição; taxa de entrega inclui falhas e timeouts, exclui cancelamentos e indisponibilidade. Dados legados não têm denominadores completos.\n");
            if(count>=MAX_TRIALS)out.append("Limite atingido; novos testes não serão salvos. Apague o histórico somente se desejar.\n");
            for(Map.Entry<String,Aggregate> item:totals.entrySet())out.append(item.getKey()).append("\n").append(item.getValue().summary()).append("\n");
            out.append(calibration.report());
            out.append("\nÚltimos resultados:\n");for(String row:recent)out.append(row).append("\n");
            return out.toString();
        }catch(Exception e){return "Não foi possível ler/migrar o histórico. Nenhum dado foi apagado.";}
    }
    static boolean clear(Context c){
        try(Db helper=new Db(c)){
            SQLiteDatabase db=helper.getWritableDatabase();migrate(c,db);
            // Legacy data is removed only after explicit user confirmation.
            if(!c.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().remove(KEY).commit())return false;
            db.delete("trials",null,null);return true;
        }catch(Exception e){return false;}
    }
    private static String clip(String value,int max){String s=value==null?"":value;return s.length()<=max?s:s.substring(0,max);}
}
