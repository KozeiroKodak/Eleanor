package io.github.kozeirokodak.eleanor;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Bounded local text/metric history. Deliberately stores no PCM or audio files. */
final class SpeechLabStore {
    private static final String PREFS="speech_lab",KEY="trials";
    private static final int MAX_TRIALS=100;
    private SpeechLabStore(){}

    static boolean add(Context context,SpeechModels.Choice engine,String language,String reference,String hypothesis,SpeechMetrics.Result metric,long elapsedMs,String diagnostics){
        SharedPreferences p=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
        JSONArray old=read(p),next=new JSONArray();
        int start=Math.max(0,old.length()-(MAX_TRIALS-1));
        for(int i=start;i<old.length();i++){JSONObject item=old.optJSONObject(i);if(item!=null)next.put(item);}
        JSONObject item=new JSONObject();
        try{
            item.put("at",System.currentTimeMillis()).put("engine",clip(engine.id,40)).put("label",clip(engine.label,120))
                .put("language",clip(LanguagePolicy.orDefault(language),20)).put("reference",clip(reference,500)).put("hypothesis",clip(hypothesis,500))
                .put("word_errors",metric.wordErrors).put("reference_words",metric.referenceWords)
                .put("character_errors",metric.characterErrors).put("reference_characters",metric.referenceCharacters)
                .put("elapsed_ms",Math.max(0,elapsedMs)).put("diagnostics",clip(diagnostics,1200));
            next.put(item);return p.edit().putString(KEY,next.toString()).commit();
        }catch(Exception ignored){return false;}
    }

    static String report(Context context){
        JSONArray data=read(context.getSharedPreferences(PREFS,Context.MODE_PRIVATE));
        if(data.length()==0)return "Nenhum teste salvo neste aparelho.";
        Map<String,long[]> totals=new LinkedHashMap<>();
        for(int i=0;i<data.length();i++){
            JSONObject x=data.optJSONObject(i);if(x==null)continue;
            String key=x.optString("label",x.optString("engine","?"))+" | "+x.optString("language","?");
            long[] n=totals.computeIfAbsent(key,k->new long[5]);n[0]++;n[1]+=x.optLong("word_errors");n[2]+=x.optLong("reference_words");n[3]+=x.optLong("character_errors");n[4]+=x.optLong("reference_characters");
        }
        StringBuilder out=new StringBuilder("Resumo local (texto e métricas; sem áudio):\n");
        for(Map.Entry<String,long[]> e:totals.entrySet()){
            long[] n=e.getValue();double wer=n[2]==0?Double.NaN:100d*n[1]/n[2],cer=n[4]==0?Double.NaN:100d*n[3]/n[4];
            out.append(String.format(Locale.US,"%s — %d teste(s), WER %.1f%%, CER %.1f%%\n",e.getKey(),n[0],wer,cer));
        }
        out.append("\nÚltimos resultados:\n");
        for(int i=Math.max(0,data.length()-8);i<data.length();i++){
            JSONObject x=data.optJSONObject(i);if(x==null)continue;
            double wer=x.optLong("reference_words")==0?Double.NaN:100d*x.optLong("word_errors")/x.optLong("reference_words");
            out.append(String.format(Locale.US,"• %s | %s | WER %.1f%% | %d ms\n  Esperado: %s\n  Ouvido: %s\n",x.optString("label",x.optString("engine","?")),x.optString("language","?"),wer,x.optLong("elapsed_ms"),x.optString("reference",""),x.optString("hypothesis","")));
        }
        return out.toString().trim();
    }

    static void clear(Context context){context.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().remove(KEY).apply();}
    private static JSONArray read(SharedPreferences p){try{return new JSONArray(p.getString(KEY,"[]"));}catch(Exception ignored){return new JSONArray();}}
    private static String clip(String value,int max){String s=value==null?"":value;return s.length()<=max?s:s.substring(0,max);}
}
