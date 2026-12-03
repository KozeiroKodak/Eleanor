package io.github.kozeirokodak.eleanor;
import org.json.*;
import java.util.*;
import java.nio.charset.StandardCharsets;

/** Signed declarative settings. Never interprets code, URLs, credentials or permission grants. */
final class IntegrationSpec {
    static final String[] PLUGINS={"wikipedia","duckduckgo","openmeteo","gemini"};
    static final String[] RESEARCH={"wikipedia","duckduckgo","gemini"};
    static final String[] CONNECTORS={"supabase","github"};
    static final String[] LABELS={"plugins_title","plugins_back","plugins_intro","wikipedia_name","wikipedia_help","duckduckgo_name","duckduckgo_help","openmeteo_name","openmeteo_help","gemini_name","gemini_help","city","diagnostic_help","connectors_title","connectors_back","connectors_intro","active","available","empty","all_added","future_title","future_help","supabase_name","supabase_help","github_name","github_help","add","remove","test"};
    final List<String> plugins,research,connectors,livePhrases;
    final List<Diagnostic> diagnostics;
    final Map<String,String> labels;
    final int connectMs,readMs,otaPollMs;final boolean generalEnabled,weatherTool,auxiliaryEnabled;final String auxiliaryPrompt;
    static final class Diagnostic {
        final String id,label;
        Diagnostic(String id,String label){this.id=id;this.label=label;}
    }
    static IntegrationSpec defaults(){try{return new IntegrationSpec(new JSONObject("{\"version\":1,\"plugin_order\":[\"wikipedia\",\"duckduckgo\",\"openmeteo\",\"gemini\"],\"research_order\":[\"wikipedia\",\"duckduckgo\",\"gemini\"],\"connector_order\":[\"supabase\",\"github\"],\"diagnostics\":[{\"id\":\"generation\",\"label\":\"Testar geração Gemini (sem pesquisa)\"},{\"id\":\"catalog\",\"label\":\"Verificar catálogo Gemini\"},{\"id\":\"search\",\"label\":\"Testar pesquisa Google\"}],\"labels\":{},\"connect_ms\":5000,\"read_ms\":7000,\"ota_poll_ms\":120000}"));}catch(JSONException e){throw new IllegalStateException(e);}}
    static IntegrationSpec load(android.content.Context context){
        try{return new ModuleStore(context).config().integrations;}catch(Exception e){return defaults();}
    }
    IntegrationSpec(JSONObject o)throws JSONException{
        auxiliaryEnabled=o.has("auxiliary_policy")&&"enabled".equals(string(o,"auxiliary_policy",32));
        auxiliaryPrompt=o.has("auxiliary_prompt")?string(o,"auxiliary_prompt",480):"Responda usando os trechos externos.";
        if(o.has("auxiliary_policy")||o.has("auxiliary_prompt")){
            if(o.has("live_phrases")){
                keys(o,"version","plugin_order","research_order","connector_order","diagnostics","labels","connect_ms","read_ms","ota_poll_ms","general_policy","weather_tool","auxiliary_policy","auxiliary_prompt","live_phrases");
                number(o,"version",7,2100000000);
            }else keys(o,"version","plugin_order","research_order","connector_order","diagnostics","labels","connect_ms","read_ms","ota_poll_ms","general_policy","weather_tool","auxiliary_policy","auxiliary_prompt");
            number(o,"version",5,2100000000);
            String ap=string(o,"auxiliary_policy",32);
            if(!"enabled".equals(ap)&&!"disabled".equals(ap))throw new JSONException("Política auxiliar inválida");
            String gp=string(o,"general_policy",32),wt=string(o,"weather_tool",32);
            if(!"enabled".equals(gp)&&!"disabled".equals(gp)||!"enabled".equals(wt)&&!"disabled".equals(wt))throw new JSONException("Política Gemini inválida");
            generalEnabled="enabled".equals(gp);weatherTool="enabled".equals(wt);
        }else if(o.has("general_policy")){
            if(o.has("weather_tool")){
                keys(o,"version","plugin_order","research_order","connector_order","diagnostics","labels","connect_ms","read_ms","ota_poll_ms","general_policy","weather_tool");
                number(o,"version",3,2100000000);
                String tool=string(o,"weather_tool",32);if(!"enabled".equals(tool)&&!"disabled".equals(tool))throw new JSONException("Ferramenta de clima inválida");
                weatherTool="enabled".equals(tool);
            }else{keys(o,"version","plugin_order","research_order","connector_order","diagnostics","labels","connect_ms","read_ms","ota_poll_ms","general_policy");weatherTool=false;}
            if(number(o,"version",2,2100000000)<2)throw new JSONException("Versão de política");
            String policy=string(o,"general_policy",32);if(!"enabled".equals(policy)&&!"disabled".equals(policy))throw new JSONException("Política Gemini inválida");
            generalEnabled="enabled".equals(policy);
        }else{keys(o,"version","plugin_order","research_order","connector_order","diagnostics","labels","connect_ms","read_ms","ota_poll_ms");generalEnabled=false;weatherTool=false;}
        List<String> phrases=new ArrayList<>();
        if(o.has("live_phrases")){
            JSONArray a=o.getJSONArray("live_phrases");if(a.length()>48)throw new JSONException("Limite de regras atuais");
            for(int i=0;i<a.length();i++){Object item=a.get(i);if(!(item instanceof String))throw new JSONException("Regra atual inválida");String s=(String)item;
                if(s.length()<3||s.length()>64||!s.matches("[a-z0-9]+(?: [a-z0-9]+)*")||phrases.contains(s))throw new JSONException("Regra atual inválida");
                phrases.add(s);}
        }
        livePhrases=Collections.unmodifiableList(phrases);
        number(o,"version",1,2100000000);connectMs=number(o,"connect_ms",2000,10000);readMs=number(o,"read_ms",3000,15000);otaPollMs=number(o,"ota_poll_ms",120000,900000);
        plugins=order(o.getJSONArray("plugin_order"),PLUGINS);
        research=order(o.getJSONArray("research_order"),RESEARCH);
        connectors=order(o.getJSONArray("connector_order"),CONNECTORS);
        JSONArray actions=o.getJSONArray("diagnostics");
        if(actions.length()<1||actions.length()>12)throw new JSONException("Limite de diagnósticos");
        List<Diagnostic> ds=new ArrayList<>();Set<String> ids=new HashSet<>();
        for(int i=0;i<actions.length();i++){
            JSONObject a=actions.getJSONObject(i);keys(a,"id","label");
            String id=string(a,"id",40);
            if(!id.matches("[a-z][a-z0-9_]{0,39}")||!ids.add(id))throw new JSONException("Diagnóstico inválido");
            ds.add(new Diagnostic(id,string(a,"label",160)));
        }
        diagnostics=Collections.unmodifiableList(ds);
        JSONObject l=o.getJSONObject("labels");Map<String,String> map=new HashMap<>();
        Iterator<String> it=l.keys();while(it.hasNext()){String k=it.next();if(!Arrays.asList(LABELS).contains(k))throw new JSONException("Rótulo de integração desconhecido");map.put(k,string(l,k,480));}
        labels=Collections.unmodifiableMap(map);
    }
    String label(String key,String fallback){return labels.containsKey(key)?labels.get(key):fallback;}
    private static List<String> order(JSONArray a,String[] expected)throws JSONException{
        if(a.length()!=expected.length)throw new JSONException("Ordem incompleta");
        List<String> list=new ArrayList<>();for(int i=0;i<a.length();i++){Object x=a.get(i);if(!(x instanceof String)||!Arrays.asList(expected).contains(x)||list.contains(x))throw new JSONException("Adaptador desconhecido/duplicado");list.add((String)x);}
        return Collections.unmodifiableList(list);
    }
    private static String string(JSONObject o,String k,int max)throws JSONException{
        Object x=o.get(k);if(!(x instanceof String))throw new JSONException("Texto inválido");String s=(String)x;
        if(s.trim().isEmpty()||s.getBytes(StandardCharsets.UTF_8).length>max||s.matches("(?s).*\\p{Cntrl}.*"))throw new JSONException("Limite de texto "+k);return s;
    }
    private static void keys(JSONObject o,String... k)throws JSONException{if(o.length()!=k.length)throw new JSONException("Campos de integração inesperados");for(String s:k)if(!o.has(s))throw new JSONException("Campo ausente "+s);}
    private static int number(JSONObject o,String k,int lo,int hi)throws JSONException{Object x=o.get(k);if(!(x instanceof Integer||x instanceof Long))throw new JSONException("Inteiro inválido");long v=((Number)x).longValue();if(v<lo||v>hi)throw new JSONException("Limite "+k);return (int)v;}
}
