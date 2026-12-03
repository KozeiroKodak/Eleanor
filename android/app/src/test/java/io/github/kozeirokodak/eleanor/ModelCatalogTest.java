package io.github.kozeirokodak.eleanor;
import java.io.File;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class ModelCatalogTest{
    private JSONObject gguf(String id,String sha)throws Exception{return new JSONObject().put("id",id).put("label","Extra GGUF").put("sha256",sha).put("family","gemma3").put("max_bytes",200000000);}
    private JSONObject config(JSONObject entry)throws Exception{return new JSONObject().put("version",1).put("gguf",new JSONArray().put(entry)).put("whisper",new JSONArray().put(new JSONObject().put("id","EXTRA_VOICE").put("label","Whisper").put("sha256","b".repeat(64)).put("max_mib",40).put("min_ram_mib",950)));}
    @Test public void dynamicCatalogAndHashIsolation()throws Exception{
        ModelCatalog a=new ModelCatalog(config(gguf("EXTRA","a".repeat(64)))),b=new ModelCatalog(config(gguf("EXTRA","c".repeat(64))));
        assertEquals(4,a.models().length);assertEquals(7,a.speech().length);
        assertTrue(a.findModel("EXTRA").heavy());assertNotEquals(Models.file(new File("models"),a.findModel("EXTRA")),Models.file(new File("models"),b.findModel("EXTRA")));
        assertEquals(950,a.findSpeech("EXTRA_VOICE").minRam);assertEquals(Models.Quant.Q4_K_M,a.modelOrDefault("NOT_FOUND"));
    }
    @Test public void systemSpeechIsNotImportable()throws Exception{
        ModelCatalog c=ModelCatalog.defaults();
        for(String id:new String[]{"ANDROID_ON_DEVICE","ANDROID_NETWORK"}){
            SpeechModels.Choice s=c.findSpeech(id);assertNotNull(s);assertTrue(s.system());assertFalse(s.whisper());assertTrue(SpeechModels.ready(new File("unused"),s));
            try{SpeechModels.file(new File("unused"),s);fail();}catch(IllegalArgumentException expected){}
            try{SpeechModels.Choice.additional(id,"collision","a".repeat(64),40,950);fail();}catch(IllegalArgumentException expected){}
        }
        assertFalse(c.findSpeech("ANDROID_ON_DEVICE").network());assertTrue(c.findSpeech("ANDROID_NETWORK").network());
        assertEquals(SpeechModels.Choice.TINY,SpeechModels.Choice.values()[1]);assertEquals(SpeechModels.Choice.SMALL,SpeechModels.Choice.values()[3]);
    }
    @Test public void rejectsUnsafeDescriptors()throws Exception{
        for(JSONObject x:new JSONObject[]{gguf("Q4_K_M","a".repeat(64)),gguf("../BAD","a".repeat(64)),gguf("EXTRA","bad"),gguf("EXTRA","a".repeat(64)).put("max_bytes",1200000000),gguf("EXTRA","a".repeat(64)).put("family","unknown")}){
            try{new ModelCatalog(config(x));fail();}catch(JSONException expected){}
        }
    }
}
