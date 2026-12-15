package io.github.kozeirokodak.eleanor;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class UiSpecTest{
    private JSONObject data()throws Exception{
        JSONObject d=new JSONObject(ModuleConfig.defaults().data.toString());d.put("revision",5);d.put("min_core",37);
        // For providers module, use full structure from defaults (has schema, providers[], discovery, routing)
        // Other modules just need version=1
        for(String id:new String[]{"brain","eyes","vision","voice","knowledge"}){
            d.getJSONObject("modules").getJSONObject(id).put("version",1);
        }
        // Providers module needs full structure - get from defaults
        JSONObject providers=d.getJSONObject("modules").getJSONObject("providers");
        providers.put("version",1);
        // Ensure providers module has all required fields from defaults
        JSONObject defaults=ModuleConfig.defaults().data;
        if(defaults.getJSONObject("modules").has("providers")){
            JSONObject defProv=defaults.getJSONObject("modules").getJSONObject("providers");
            if(defProv.has("schema"))providers.put("schema",defProv.getInt("schema"));
            if(defProv.has("providers"))providers.put("providers",defProv.getJSONArray("providers"));
            if(defProv.has("discovery"))providers.put("discovery",defProv.getJSONObject("discovery"));
            if(defProv.has("routing"))providers.put("routing",defProv.getJSONObject("routing"));
        }
        JSONObject u=new JSONObject().put("version",1).put("padding_dp",16).put("section_sp",19).put("robot_controls_pct",70);
        JSONObject order=new JSONObject(),hidden=new JSONObject();
        for(int i=0;i<UiSpec.SCREENS.length;i++){order.put(UiSpec.SCREENS[i],new JSONArray(java.util.Arrays.stream(UiSpec.IDS[i]).filter(id->!id.equals("connectors")&&!id.equals("plugins")&&!id.equals("model_import")&&!id.equals("speech_lab")&&!id.equals("learnings")).collect(java.util.stream.Collectors.toList())));hidden.put(UiSpec.SCREENS[i],new JSONArray());}
        u.put("order",order).put("hidden",hidden).put("labels",new JSONObject());
        d.getJSONObject("modules").put("ui",u);return d;
    }
    @Test public void legacyAndNew()throws Exception{
        ModuleConfig old=ModuleConfig.defaults(),next=ModuleConfig.parse(data().toString());old.validateUpgrade(next);
        assertEquals(70,next.ui.robotPct);assertEquals(1,next.version("ui"));assertTrue(next.ui.order.get("settings").contains("speech_lab"));
    }
    @Test public void cannotHidePowerOff()throws Exception{
        JSONObject d=data();d.getJSONObject("modules").getJSONObject("ui").getJSONObject("hidden").put("robot",new JSONArray().put("power_off"));
        try{ModuleConfig.parse(d.toString());fail();}catch(JSONException expected){}
    }
    @Test public void unknownActionAndMissingControlsRejected()throws Exception{
        JSONObject d=data();d.getJSONObject("modules").getJSONObject("ui").getJSONObject("order").put("home",new JSONArray().put("execute"));
        try{ModuleConfig.parse(d.toString());fail();}catch(JSONException expected){}
    }
    @Test public void revisionsAndRollbackCompatibility()throws Exception{
        // Test revision/rollback with min_core=37 (providers required)
        // Use data() helper to create valid JSON with providers module
        String baseJson=data().toString();
        
        // Old config: revision 5, all versions 1
        JSONObject oldJson=new JSONObject(baseJson);
        oldJson.put("revision",5);
        ModuleConfig oldConfig=ModuleConfig.parse(oldJson.toString());
        
        // Failing new config: revision 6, ui padding changed, versions NOT incremented (should fail)
        JSONObject failJson=new JSONObject(baseJson);
        failJson.put("revision",6);
        failJson.getJSONObject("modules").getJSONObject("ui").put("padding_dp",20);
        try{oldConfig.validateUpgrade(ModuleConfig.parse(failJson.toString()));fail();}catch(JSONException expected){}
        
        // Passing new config: create fresh from data() to ensure valid structure
        String passBaseJson=data().toString();
        JSONObject passJson=new JSONObject(passBaseJson);
        passJson.put("revision",6);
        passJson.getJSONObject("modules").getJSONObject("ui").put("padding_dp",20);
        // Increment versions for all modules that exist
        for(String id:new String[]{"brain","eyes","vision","voice","knowledge","providers","ui"}){
            if(passJson.getJSONObject("modules").has(id)){
                long v=passJson.getJSONObject("modules").getJSONObject(id).getLong("version");
                passJson.getJSONObject("modules").getJSONObject(id).put("version",v+1);
            }
        }
        oldConfig.validateUpgrade(ModuleConfig.parse(passJson.toString()));
    }
}
