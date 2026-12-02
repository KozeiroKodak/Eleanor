package io.github.kozeirokodak.eleanor;
import org.json.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
/** Metadata only: every binary is explicitly imported and checked against the signed SHA-256.
 * Extra models must fit the existing engine, device guards and size envelopes.
 */
final class ModelCatalog {
    private final List<Models.Quant> gguf;
    private final List<SpeechModels.Choice> speech;
    static ModelCatalog defaults(){try{return new ModelCatalog(new JSONObject("{\"version\":1,\"gguf\":[],\"whisper\":[]}"));}catch(JSONException e){throw new IllegalStateException(e);}}
    ModelCatalog(JSONObject o)throws JSONException{
        keys(o,"version","gguf","whisper");integer(o,"version",1,2100000000);
        List<Models.Quant> g=new ArrayList<>(Arrays.asList(Models.Quant.values()));
        List<SpeechModels.Choice> w=new ArrayList<>(Arrays.asList(SpeechModels.Choice.values()));
        JSONArray a=o.getJSONArray("gguf"),b=o.getJSONArray("whisper");
        if(a.length()>16||b.length()>16)throw new JSONException("Catálogo excede limite");
        Set<String> ids=new HashSet<>();for(Models.Quant q:g)ids.add(q.id);
        for(int i=0;i<a.length();i++){
            JSONObject x=a.getJSONObject(i);keys(x,"id","label","sha256","family","max_bytes");
            String id=text(x,"id",40),label=text(x,"label",120),sha=text(x,"sha256",64),family=text(x,"family",12);
            if(!ids.add(id))throw new JSONException("ID GGUF repetido");
            try{g.add(Models.Quant.additional(id,sha,label,integer(x,"max_bytes",1000000,1200000000),family));}catch(IllegalArgumentException e){throw new JSONException("GGUF incompatível");}
        }
        ids.clear();for(SpeechModels.Choice c:w)ids.add(c.id);
        for(int i=0;i<b.length();i++){
            JSONObject x=b.getJSONObject(i);keys(x,"id","label","sha256","max_mib","min_ram_mib");
            String id=text(x,"id",40),label=text(x,"label",120),sha=text(x,"sha256",64);
            if(!ids.add(id))throw new JSONException("ID Whisper repetido");
            try{w.add(SpeechModels.Choice.additional(id,label,sha,integer(x,"max_mib",1,210),integer(x,"min_ram_mib",950,2048)));}catch(IllegalArgumentException e){throw new JSONException("Whisper incompatível");}
        }
        gguf=Collections.unmodifiableList(g);speech=Collections.unmodifiableList(w);
    }
    Models.Quant[] models(){return gguf.toArray(new Models.Quant[0]);}
    SpeechModels.Choice[] speech(){return speech.toArray(new SpeechModels.Choice[0]);}
    Models.Quant findModel(String id){for(Models.Quant q:gguf)if(q.id.equals(id))return q;return null;}
    SpeechModels.Choice findSpeech(String id){for(SpeechModels.Choice c:speech)if(c.id.equals(id))return c;return null;}
    Models.Quant modelOrDefault(String id){Models.Quant q=findModel(id);return q==null?Models.Quant.Q4_K_M:q;}
    SpeechModels.Choice speechOrDefault(String id){SpeechModels.Choice c=findSpeech(id);return c==null?SpeechModels.Choice.VOSK:c;}
    static int index(Models.Quant[] a,Models.Quant q){for(int i=0;i<a.length;i++)if(a[i].id.equals(q.id)&&a[i].sha.equals(q.sha))return i;return 0;}
    static int index(SpeechModels.Choice[] a,SpeechModels.Choice q){for(int i=0;i<a.length;i++)if(a[i].id.equals(q.id)&&a[i].sha.equals(q.sha))return i;return 0;}
    private static void keys(JSONObject o,String... names)throws JSONException{if(o.length()!=names.length)throw new JSONException("Campos de modelo inesperados");for(String k:names)if(!o.has(k))throw new JSONException("Campo ausente "+k);}
    private static String text(JSONObject o,String k,int max)throws JSONException{Object x=o.get(k);if(!(x instanceof String))throw new JSONException("Texto inválido");String s=(String)x;if(s.trim().isEmpty()||s.getBytes(StandardCharsets.UTF_8).length>max||s.matches("(?s).*\\p{Cntrl}.*"))throw new JSONException("Texto inválido "+k);return s;}
    private static int integer(JSONObject o,String k,int lo,int hi)throws JSONException{Object x=o.get(k);if(!(x instanceof Integer||x instanceof Long))throw new JSONException("Inteiro inválido");long n=((Number)x).longValue();if(n<lo||n>hi)throw new JSONException("Limite "+k);return (int)n;}
}
