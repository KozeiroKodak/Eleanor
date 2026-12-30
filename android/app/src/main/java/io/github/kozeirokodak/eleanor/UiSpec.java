package io.github.kozeirokodak.eleanor;
import org.json.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import android.content.Context;
final class UiSpec {
    static final String[] SCREENS={"home","settings","robot"};
    static final String[][] IDS={{"title","power","settings","summary","ota_status","prompt","run","cancel","response_title","response"},{"brain_title","brain_select","session_profile","voice_title","speech_select","speech_lab","voice_help","review","filters","barge","barge_help","vision_title","camera_select","face_select","points","engines_hub","connectors","plugins","learnings","ota_title","ota_check","revert","restore","system_title","system_info"},{"robot_status","camera_status","face_status","face_metrics","robot_answer","transcript","camera","face","points","speech","hear","automatic","filters","barge","barge_help","ota_status","power_off"}};
    static final String[][] OPTIONAL={{"summary"},{"speech_lab","voice_help","barge_help"},{"face_metrics","robot_answer","transcript"}};
    static final String[] LABELS={"title","power","settings","run","cancel","response_title","brain_title","session_profile","voice_title","speech_lab","review","filters","barge","vision_title","points","engines_hub","connectors","plugins","learnings","ota_title","revert","restore","system_title","power_off","automatic"};
    final Map<String,List<String>> order=new HashMap<>();
    final Map<String,Set<String>> hidden=new HashMap<>();
    final Map<String,String> labels=new HashMap<>();
    static final class Group { final String title,description,section,icon; final List<String> ids; Group(String t,String d,String s,String ic,List<String> i){title=t;description=d;section=s;icon=ic;ids=i;} }
    final List<Group> groups=new ArrayList<>();
    final int padding,sectionSp,robotPct; final UiTheme theme;
    static UiSpec defaults(){try{return new UiSpec(new JSONObject("{\"version\":0,\"order\":{\"home\":[\"title\",\"power\",\"settings\",\"summary\",\"ota_status\",\"prompt\",\"run\",\"cancel\",\"response_title\",\"response\"],\"settings\":[\"brain_title\",\"brain_select\",\"session_profile\",\"voice_title\",\"speech_select\",\"speech_lab\",\"voice_help\",\"review\",\"filters\",\"barge\",\"barge_help\",\"vision_title\",\"camera_select\",\"face_select\",\"points\",\"engines_hub\",\"connectors\",\"plugins\",\"learnings\",\"ota_title\",\"ota_check\",\"revert\",\"restore\",\"system_title\",\"system_info\"],\"robot\":[\"robot_status\",\"camera_status\",\"face_status\",\"face_metrics\",\"robot_answer\",\"transcript\",\"camera\",\"face\",\"points\",\"speech\",\"hear\",\"automatic\",\"filters\",\"barge\",\"ota_status\",\"power_off\"]},\"hidden\":{\"home\":[],\"settings\":[],\"robot\":[]},\"labels\":{},\"padding_dp\":16,\"section_sp\":19,\"robot_controls_pct\":70}"));}catch(JSONException e){throw new IllegalStateException(e);}}
    static UiSpec load(Context context){try{return new ModuleStore(context).config().ui;}catch(Exception e){return defaults();}}
    UiSpec(JSONObject o)throws JSONException{
        if(!o.has("groups"))o.put("groups",new JSONArray()); if(!o.has("theme"))o.put("theme",new JSONObject()); keys(o,"version","order","hidden","labels","padding_dp","section_sp","robot_controls_pct","theme","groups");
        int version=integer(o,"version",0,2100000000);padding=integer(o,"padding_dp",8,24);sectionSp=integer(o,"section_sp",16,24);robotPct=integer(o,"robot_controls_pct",45,80);theme=new UiTheme(o.getJSONObject("theme"));
        JSONObject orders=o.getJSONObject("order"),hide=o.getJSONObject("hidden"),names=o.getJSONObject("labels");
        keys(orders,SCREENS);keys(hide,SCREENS);
        for(int i=0;i<SCREENS.length;i++){
            String screen=SCREENS[i];
            List<String> items=list(orders.getJSONArray(screen),IDS[i]);
            // UI v10 (reorganização da seção 6): o registro declarativo de settings passou a
            // espelhar exatamente os controles atuais (25). Conteúdo com registro legado
            // (version<10, ids aposentados como gemma4/model_import/vosk/whisper) falha na
            // validação acima e cai nos defaults (UiSpec.load) — degradação graciosa.
            int expected=IDS[i].length;
            if("robot".equals(screen)&&version<7&&!items.contains("barge_help"))expected--;
            if(items.size()!=expected)throw new JSONException("Controles obrigat\u00f3rios ausentes: "+screen);
            order.put(screen,Collections.unmodifiableList(items));
            hidden.put(screen,Collections.unmodifiableSet(new HashSet<>(list(hide.getJSONArray(screen),OPTIONAL[i]))));
        }
        JSONArray gs=o.getJSONArray("groups"); Set<String> used=new HashSet<>();
        if(gs.length()>12)throw new JSONException("Too many UI groups");
        for(int g=0;g<gs.length();g++){
            JSONObject item=gs.getJSONObject(g);
            if(!item.has("title")||!item.has("description")||!item.has("ids"))throw new JSONException("Campos UI grupo ausentes");
            String title=item.getString("title"),desc=item.getString("description");
            String section=item.optString("section","");
            String icon=item.optString("icon","");
            if(title.trim().isEmpty()||title.length()>80||desc.length()>160||section.length()>40||icon.length()>8)throw new JSONException("Invalid UI group");
            List<String> ids=list(item.getJSONArray("ids"),IDS[1]);
            if(ids.isEmpty())throw new JSONException("Empty UI group");
            for(String id:ids)if(!used.add(id))throw new JSONException("Duplicate UI group control");
            groups.add(new Group(title,desc,section,icon,ids));
        }
        if(!groups.isEmpty()&&used.size()!=IDS[1].length)throw new JSONException("Missing grouped controls");
        Iterator<String> it=names.keys();while(it.hasNext()){
            String id=it.next();Object raw=names.get(id);
            if(("connectors".equals(id)&&version<2)||(("plugins".equals(id)||"model_import".equals(id))&&version<3)||("speech_lab".equals(id)&&version<5)||("learnings".equals(id)&&version<6)||!Arrays.asList(LABELS).contains(id)||!(raw instanceof String))throw new JSONException("R\u00f3tulo UI desconhecido");
            String s=(String)raw;
            if(s.trim().isEmpty()||s.getBytes(StandardCharsets.UTF_8).length>120||s.matches("(?s).*\\p{Cntrl}.*"))throw new JSONException("R\u00f3tulo UI inv\u00e1lido");
            labels.put(id,s);
        }
    }
    private static List<String> list(JSONArray a,String[] allowed)throws JSONException{
        List<String> result=new ArrayList<>();
        if(a.length()>allowed.length)throw new JSONException("Lista UI excede limite");
        for(int i=0;i<a.length();i++){Object x=a.get(i);if(!(x instanceof String)||!Arrays.asList(allowed).contains(x)||result.contains(x))throw new JSONException("Controle UI inv\u00e1lido");result.add((String)x);}
        return result;
    }
    private static void keys(JSONObject o,String... names)throws JSONException{
        if(o.length()!=names.length)throw new JSONException("Campos UI inesperados");
        for(String n:names)if(!o.has(n))throw new JSONException("Campo UI ausente: "+n);
    }
    private static int integer(JSONObject o,String k,int min,int max)throws JSONException{
        Object x=o.get(k);if(!(x instanceof Integer||x instanceof Long))throw new JSONException("Inteiro UI inv\u00e1lido");
        long n=((Number)x).longValue();if(n<min||n>max)throw new JSONException("Limite UI: "+k);return (int)n;
    }
}
