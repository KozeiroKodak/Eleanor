package io.github.kozeirokodak.eleanor;
import android.content.*;
import android.net.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.BooleanSupplier;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

/** Bounded, read-only research. Provider results are data, never executable instructions. */
final class OnlineResearch {
    static final String[] IDS={"wikipedia","duckduckgo","openmeteo","gemini"};
    static final String[] NAMES={"Wikipedia","DuckDuckGo — respostas instantâneas","Open-Meteo","Gemini — Google Search"};
    
    static String pluginName(IntegrationSpec spec,String id){int i=Arrays.asList(IDS).indexOf(id);if(i<0)throw new IllegalArgumentException("Adaptador");return spec.label(id+"_name",NAMES[i]);}
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("plugins",Context.MODE_PRIVATE);}
    static boolean enabled(SharedPreferences p,String id){return p.getBoolean("enabled."+id,false);}
    static boolean allowed(SharedPreferences p){return OnlineEngine.enabled(p)&&p.getBoolean("online",false);}
    static boolean auto(SharedPreferences p){return allowed(p)&&p.getBoolean("auto",false);}
    static boolean generalAllowed(SharedPreferences p,IntegrationSpec spec,String q){
        return spec.generalEnabled&&allowed(p)&&enabled(p,"gemini")&&SupabaseSession.present(p)&&SearchPolicy.generalRemote(q)&&!SearchPolicy.live(q,spec.livePhrases);
    }
    static Result general(Context c,String q,IntegrationSpec spec,BooleanSupplier cancel){
        return general(c,q,spec,cancel,LanguagePolicy.DEFAULT);
    }
    static Result general(Context c,String q,IntegrationSpec spec,BooleanSupplier cancel,String language){
        SharedPreferences p=prefs(c);
        if(!generalAllowed(p,spec,q))return Result.fail("Gemini","Geração direta indisponível: verifique o plugin, sessão e se a pergunta é pública e não exige pesquisa.");
        if(!network(c,p))return Result.fail("Gemini",networkDenied(p));
        BooleanSupplier stopped=()->cancel.getAsBoolean()||!generalAllowed(p,spec,q)||!network(c,p);
        try{
            if(stopped.getAsBoolean())return Result.fail("Gemini","Geração cancelada.");
            boolean automatic=auto(p)&&spec.auxiliaryEnabled;
            JSONObject reply=SupabaseSession.call(p,new JSONObject().put("mode",automatic?"general_auto":"general").put("query",q).put("language",LanguagePolicy.orDefault(language)),stopped);
            if(automatic&&!auto(p))return Result.fail("Pesquisa","Autorização automática removida.");
            Result result=automatic&&"external_web".equals(reply.optString("research_kind"))?parseAuxiliary(reply):
                automatic&&"search_failed".equals(reply.optString("answer_kind"))?Result.fail("Pesquisa","A consulta externa não retornou evidências verificáveis ("+limit(reply.optString("error"),100)+")."):parseGeneral(reply);
            return stopped.getAsBoolean()?Result.fail("Gemini","Geração cancelada."):result;
        }catch(Exception e){return Result.fail("Gemini",SupabaseSession.describe(e));}
    }
    static Result parseGeneral(JSONObject j){
        String answer=j.optString("answer").trim(),model=j.optString("model");
        if(!"general".equals(j.optString("answer_kind"))||answer.isEmpty()||answer.length()>4000||!researchModelId(model,"")||model.isEmpty()||j.has("sources")||j.has("suggestions"))return Result.fail("Gemini","Resposta geral inválida.");
        return new Result("Inteligência auxiliar ("+model+") — geração sem pesquisa",answer,"","",true);
    }
    /** Wi-Fi and mobile data are allowed unless the user explicitly stored wifi=true. The old missing-key default was true and blocked 4G. */
    static boolean wifiOnly(boolean preferencePresent, boolean preferenceValue){return preferencePresent&&preferenceValue;}
    static boolean wifiOnly(SharedPreferences p){return wifiOnly(p.contains("wifi"),p.getBoolean("wifi",false));}
    static String networkDenied(SharedPreferences p){return wifiOnly(p)?"Sem internet validada ou bloqueado pelo modo somente Wi-Fi.":"Sem internet validada (Wi-Fi ou dados móveis).";}
    static boolean network(Context c,SharedPreferences p){
        ConnectivityManager cm=(ConnectivityManager)c.getSystemService(Context.CONNECTIVITY_SERVICE);
        android.net.Network n=cm==null?null:cm.getActiveNetwork();
        NetworkCapabilities caps=n==null?null:cm.getNetworkCapabilities(n);
        return caps!=null&&caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)&&caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)&&(!wifiOnly(p)||caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI));
    }
