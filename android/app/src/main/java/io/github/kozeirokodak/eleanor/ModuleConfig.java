package io.github.kozeirokodak.eleanor;
import org.json.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
final class ModuleConfig {
    static final String[] IDS={"brain","eyes","vision","voice","knowledge"};
    final long revision;final int minCore;final String prompt;
    final boolean plainGemma,cognitiveRetry;final int memoryTurns;
    final float smoothing,travelX,travelY,rate,pitch,confidenceMin,whisperVadDb,vadThreshold,bargeThreshold;
    final boolean audioFilters;
    final VisionPerformance performance;
    final int blinkMs,holdMs,color,intervalMs,faceHoldMs,alternateMs,listenMs,startSilenceMs,endSilenceMs,whisperThreadsMax;
    final Map<String,String> knowledge;final JSONObject data;final UiSpec ui;final RuntimeSpec runtime;final IntegrationSpec integrations;final ModelCatalog modelCatalog;final ProvidersModule providersModule;final ModuleContract contract;
    private ModuleConfig(JSONObject d)throws JSONException{
        data=d;int schema=integer(d,"schema",1,2);if(schema==1)keys(d,"schema","revision","min_core","modules");else keys(d,"schema","revision","min_core","modules","contract");
        revision=integer(d,"revision",0,2100000000);minCore=integer(d,"min_core",6,2100000000);
        if(schema==2&&minCore<36)throw new JSONException("Contrato modular requer core 36");
        JSONObject m=d.getJSONObject("modules");
        List<String> names=new ArrayList<>(Arrays.asList(IDS));
        if(m.has("ui")){if(minCore<13)throw new JSONException("UI requer core 13");names.add("ui");int uv=integer(m.getJSONObject("ui"),"version",1,2100000000);if(uv>=2&&minCore<15)throw new JSONException("UI v2 requer core 15");if(uv>=3&&minCore<19)throw new JSONException("UI v3 requer core 19");ui=new UiSpec(m.getJSONObject("ui"));}
        else ui=UiSpec.defaults();
        if(m.has("runtime")){if(minCore<13)throw new JSONException("Runtime requer core 13");names.add("runtime");if(m.getJSONObject("runtime").has("session")&&minCore<27)throw new JSONException("Sessão requer core 27");runtime=new RuntimeSpec(m.getJSONObject("runtime"));integer(m.getJSONObject("runtime"),"version",1,2100000000);}
        else runtime=RuntimeSpec.defaults();
        if(m.has("integrations")){if(minCore<19)throw new JSONException("Integrações requerem core 19");if(m.getJSONObject("integrations").has("general_policy")&&minCore<20)throw new JSONException("Política Gemini requer core 20");if(m.getJSONObject("integrations").has("weather_tool")&&minCore<21)throw new JSONException("Ferramenta Gemini requer core 21");if(m.getJSONObject("integrations").has("auxiliary_policy")&&minCore<22)throw new JSONException("Pesquisa auxiliar requer core 22");if(m.getJSONObject("integrations").has("live_phrases")&&minCore<24)throw new JSONException("Regras de atualidade requerem core 24");names.add("integrations");integrations=new IntegrationSpec(m.getJSONObject("integrations"));}
        else integrations=IntegrationSpec.defaults();
        if(m.has("catalog")){if(minCore<19)throw new JSONException("Catálogo requer core 19");names.add("catalog");modelCatalog=new ModelCatalog(m.getJSONObject("catalog"));}else modelCatalog=ModelCatalog.defaults();
        if(m.has("providers")){if(minCore<37)throw new JSONException("Provedores requerem core 37");names.add("providers");providersModule=new ProvidersModule(m.getJSONObject("providers"));}
        else providersModule=ProvidersModule.defaults();
        keys(m,names.toArray(new String[0]));
        for(String id:IDS)integer(m.getJSONObject(id),"version",0,2100000000);
        JSONObject b=m.getJSONObject("brain");
        boolean cognitive=b.has("plain_gemma")||b.has("retry")||b.has("memory_turns");
        if(cognitive){if(minCore<14)throw new JSONException("Cognição requer core 14");keys(b,"version","prompt","plain_gemma","retry","memory_turns");}
        else keys(b,"version","prompt");
        prompt=string(b,"prompt",1,1024);plainGemma=cognitive&&integer(b,"plain_gemma",0,1)==1;
        cognitiveRetry=cognitive&&integer(b,"retry",0,1)==1;memoryTurns=cognitive?integer(b,"memory_turns",0,1):0;
        JSONObject e=m.getJSONObject("eyes");keys(e,"version","smoothing","blink_ms","hold_ms","travel_x","travel_y","color");
        smoothing=number(e,"smoothing",.08,.5);blinkMs=integer(e,"blink_ms",2000,15000);holdMs=integer(e,"hold_ms",500,5000);
        travelX=number(e,"travel_x",.1,.65);travelY=number(e,"travel_y",.1,.55);
        String c=string(e,"color",7,7);if(!c.matches("#[0-9a-fA-F]{6}"))throw new JSONException("Cor inválida");color=(int)(0xff000000L|Long.parseLong(c.substring(1),16));
        JSONObject v=m.getJSONObject("vision");
        if(v.has("performance")){
            if(minCore<25||integer(v,"version",2,2100000000)<2)throw new JSONException("Desempenho requer core 25");
            keys(v,"version","interval_ms","face_hold_ms","alternate_ms","performance");JSONObject a=v.getJSONObject("performance");
            keys(a,"eyes_fps","reduced_fps","idle_ms","voice_ms","busy_ms","capture_fps","camera_width","metrics_ms");
            performance=new VisionPerformance(integer(a,"eyes_fps",30,60),integer(a,"reduced_fps",15,30),integer(a,"idle_ms",300,2000),integer(a,"voice_ms",200,2000),integer(a,"busy_ms",500,2000),integer(a,"capture_fps",5,30),integer(a,"camera_width",480,640),integer(a,"metrics_ms",1000,5000));
        }else{keys(v,"version","interval_ms","face_hold_ms","alternate_ms");performance=VisionPerformance.defaults();}
        intervalMs=integer(v,"interval_ms",200,2000);faceHoldMs=integer(v,"face_hold_ms",500,5000);alternateMs=integer(v,"alternate_ms",4000,30000);
        JSONObject s=m.getJSONObject("voice");
        boolean extended=s.has("start_silence_ms")||s.has("end_silence_ms")||s.has("confidence_min");
        boolean whisper=s.has("whisper_vad_dbfs")||s.has("whisper_threads_max");
        boolean neural=s.has("vad_threshold")||s.has("barge_threshold")||s.has("audio_filters");
        if(neural){if(minCore<10)throw new JSONException("Áudio requer core 10");keys(s,"version","listen_ms","rate","pitch","start_silence_ms","end_silence_ms","confidence_min","whisper_vad_dbfs","whisper_threads_max","vad_threshold","barge_threshold","audio_filters");}
        else if(whisper){if(minCore<8)throw new JSONException("Whisper requer core 8");keys(s,"version","listen_ms","rate","pitch","start_silence_ms","end_silence_ms","confidence_min","whisper_vad_dbfs","whisper_threads_max");}
        else if(extended){if(minCore<7)throw new JSONException("Voz requer core 7");keys(s,"version","listen_ms","rate","pitch","start_silence_ms","end_silence_ms","confidence_min");}
        else keys(s,"version","listen_ms","rate","pitch");
        listenMs=integer(s,"listen_ms",3000,20000);
        startSilenceMs=extended?integer(s,"start_silence_ms",2000,10000):5000;
        endSilenceMs=extended?integer(s,"end_silence_ms",800,3000):1600;
        confidenceMin=extended?number(s,"confidence_min",.5,.95):.75f;
        whisperVadDb=whisper?number(s,"whisper_vad_dbfs",-55,-25):-43f;
        whisperThreadsMax=whisper?integer(s,"whisper_threads_max",1,6):4;
        vadThreshold=neural?number(s,"vad_threshold",.3,.9):.55f;
        bargeThreshold=neural?number(s,"barge_threshold",.65,.95):.85f;
        audioFilters=!neural||integer(s,"audio_filters",0,1)==1;
        rate=number(s,"rate",.7,1.3);pitch=number(s,"pitch",.7,1.3);
        JSONObject k=m.getJSONObject("knowledge");keys(k,"version","entries");JSONArray list=k.getJSONArray("entries");if(list.length()>100)throw new JSONException("Conhecimento excede limite");
        Map<String,String> found=new HashMap<>();
        for(int i=0;i<list.length();i++){JSONObject a=list.getJSONObject(i);keys(a,"question","answer");String q=AnswerRouter.knowledgeKey(string(a,"question",1,200));String answer=string(a,"answer",1,500);if(q.isEmpty()||found.put(q,answer)!=null)throw new JSONException("Pergunta duplicada");}
        knowledge=Collections.unmodifiableMap(found);
        try{contract=schema==2?new ModuleContract(d.getJSONObject("contract"),this):null;}catch(JSONException ex){throw ex;}catch(Exception ex){throw new JSONException("Contrato modular inválido: "+ex.getMessage());}
    }
    static ModuleConfig parse(String json)throws JSONException{return new ModuleConfig(new JSONObject(json));}
    static ModuleConfig defaults(){try{return parse(DEFAULT_JSON);}catch(JSONException ex){throw new IllegalStateException(ex);}}
    private static final String DEFAULT_JSON="{\"schema\":1,\"revision\":0,\"min_core\":37,\"modules\":{\"brain\":{\"version\":0,\"prompt\":\"Responda somente à pergunta abaixo, em português brasileiro. Seja breve. Não invente fatos. Se não souber, diga que não sabe. Não se apresente sem ser perguntada.\"},\"eyes\":{\"version\":0,\"smoothing\":0.24,\"blink_ms\":5100,\"hold_ms\":2500,\"travel_x\":0.48,\"travel_y\":0.42,\"color\":\"#52dcff\"},\"vision\":{\"version\":0,\"interval_ms\":200,\"face_hold_ms\":1500,\"alternate_ms\":8000},\"voice\":{\"version\":0,\"listen_ms\":12000,\"rate\":1,\"pitch\":1},\"knowledge\":{\"version\":0,\"entries\":[]},\"providers\":{\"schema\":1,\"version\":1,\"providers\":[],\"discovery\":{\"enabled\":true,\"intervalHours\":24,\"timeoutSeconds\":15,\"cacheTtlHours\":168},\"routing\":{\"fallbackOrder\":[],\"autoSelect\":true,\"preferFree\":true,\"maxRetries\":3,\"timeoutSeconds\":30}}}}";
    private static void keys(JSONObject o,String... names)throws JSONException{if(o.length()!=names.length)throw new JSONException("Campos inesperados");for(String n:names)if(!o.has(n))throw new JSONException("Campo ausente: "+n);}
    private static int integer(JSONObject o,String k,int min,int max)throws JSONException{Object x=o.get(k);if(!(x instanceof Integer||x instanceof Long))throw new JSONException("Inteiro inválido "+k);long n=((Number)x).longValue();if(n<min||n>max)throw new JSONException("Limite "+k);return (int)n;}
    private static float number(JSONObject o,String k,double min,double max)throws JSONException{Object x=o.get(k);if(!(x instanceof Number))throw new JSONException("Número inválido "+k);double n=((Number)x).doubleValue();if(!Double.isFinite(n)||n<min||n>max)throw new JSONException("Limite "+k);return (float)n;}
    private static String string(JSONObject o,String k,int min,int max)throws JSONException{Object x=o.get(k);if(!(x instanceof String))throw new JSONException("Texto inválido "+k);String s=(String)x;int n=s.getBytes(StandardCharsets.UTF_8).length;if(n<min||n>max||s.indexOf('\0')>=0)throw new JSONException("Limite "+k);return s;}
    long version(String id){try{JSONObject m=data.getJSONObject("modules");return ("ui".equals(id)||"runtime".equals(id)||"integrations".equals(id)||"catalog".equals(id)||"providers".equals(id))&&!m.has(id)?0:m.getJSONObject(id).getLong("version");}catch(JSONException e){return 0;}}
    void validateUpgrade(ModuleConfig next)throws JSONException{
        if(next.revision<=revision||next.minCore<minCore)throw new JSONException("Revisão incompatível");
        if(next.contract!=null&&next.contract.baseRevision!=revision)throw new JSONException("Base modular incompatível");
        for(String id:new String[]{"ui","runtime","integrations","catalog","providers"}){
            try{if(!hasModule(id)||!next.hasModule(id)) continue;
                if(version(id)>next.version(id)||(version(id)>0&&version(id)==next.version(id)&&!same(data.getJSONObject("modules").getJSONObject(id),next.data.getJSONObject("modules").getJSONObject(id))))throw new JSONException("Revisão inválida "+id);
            }catch(JSONException e){throw new JSONException("Revisão inválida "+id+": "+e.getMessage());}
        }
        for(String id:IDS){long a=version(id),b=next.version(id);if(b<a)throw new JSONException("Downgrade "+id);if(b==a&&!same(data.getJSONObject("modules").getJSONObject(id),next.data.getJSONObject("modules").getJSONObject(id)))throw new JSONException("Versão não incrementada: "+id);}
    }
    private boolean hasModule(String id){try{return data.has("modules")&&data.getJSONObject("modules").has(id);}catch(JSONException e){return false;}}
    Set<String> changedModules(ModuleConfig next)throws JSONException{LinkedHashSet<String> changed=new LinkedHashSet<>();JSONObject a=data.getJSONObject("modules"),b=next.data.getJSONObject("modules");Iterator<String> it=b.keys();while(it.hasNext()){String id=it.next();if(!a.has(id)||!same(a.get(id),b.get(id)))changed.add(id);}return Collections.unmodifiableSet(changed);}
    private static boolean same(Object a,Object b)throws JSONException{
        if(a instanceof JSONObject&&b instanceof JSONObject){JSONObject x=(JSONObject)a,y=(JSONObject)b;if(x.length()!=y.length())return false;Iterator<String> it=x.keys();while(it.hasNext()){String k=it.next();if(!y.has(k)||!same(x.get(k),y.get(k)))return false;}return true;}
        if(a instanceof JSONArray&&b instanceof JSONArray){JSONArray x=(JSONArray)a,y=(JSONArray)b;if(x.length()!=y.length())return false;for(int i=0;i<x.length();i++)if(!same(x.get(i),y.get(i)))return false;return true;}
        if(a instanceof Number&&b instanceof Number)return Double.compare(((Number)a).doubleValue(),((Number)b).doubleValue())==0;
        return a.equals(b);
    }
    String label(){StringBuilder s=new StringBuilder("Conteúdo r"+revision);for(String id:IDS)try{s.append(" | ").append(id).append(" v").append(version(id));}catch(JSONException ignored){}return s.append(" | ui v").append(extraVersion("ui")).append(" | runtime v").append(extraVersion("runtime")).append(" | integrations v").append(extraVersion("integrations")).append(" | catalog v").append(extraVersion("catalog")).append(" | providers v").append(extraVersion("providers")).toString();}
    private long extraVersion(String id){try{return version(id);}catch(JSONException e){return 0;}}
}
