package io.github.kozeirokodak.eleanor;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.function.BooleanSupplier;
import org.json.JSONObject;

/** Uses the existing authenticated gateway; no provider credential or history leaves the device. */
final class OnlineEngine {
    static boolean enabled(SharedPreferences p){return p.getBoolean(OnlineMode.KEY,false);}
    static String provider(SharedPreferences p){return OnlineMode.provider(p.getString(OnlineMode.PROVIDER,"auto"));}
    static boolean eligible(String q,boolean standalone,boolean fresh){
        return standalone&&!fresh&&SearchPolicy.generalRemote(q)&&!SessionContext.unsafe(q)&&!VerificationPolicy.requiresEvidence(q);
    }
    static OnlineResearch.Result generate(Context c,String q,String language,BooleanSupplier stop){
        SharedPreferences p=OnlineResearch.prefs(c);
        if(!eligible(q,true,false))return null;
        String provider=provider(p);
        BooleanSupplier cancelled=()->stop.getAsBoolean()||!enabled(p)||!provider.equals(provider(p));
        return OnlineMode.attempt(()->enabled(p),()->SupabaseSession.present(p)&&OnlineResearch.network(c,p),cancelled,()->
            parse(SupabaseSession.call(p,new JSONObject().put("mode","online").put("provider",provider).put("query",q).put("language",LanguagePolicy.orDefault(language)),cancelled)));
    }
    static OnlineResearch.Result parse(JSONObject j){
        String text=j.optString("answer").trim(),model=j.optString("model"),provider=j.optString("provider");
        if(!"online".equals(j.optString("answer_kind"))||"auto".equals(provider)||!OnlineMode.provider(provider).equals(provider)||text.isEmpty()||text.length()>4000||!model.matches("[A-Za-z0-9][A-Za-z0-9_./:-]{0,120}")||j.has("sources")||j.has("evidence")||j.has("suggestions"))return null;
        return new OnlineResearch.Result(provider+" ("+model+") — online, não verificado",text,"","",true);
    }
}
