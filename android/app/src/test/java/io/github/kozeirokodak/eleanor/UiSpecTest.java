package io.github.kozeirokodak.eleanor;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class UiSpecTest{
    private JSONObject data()throws Exception{
        JSONObject d=new JSONObject(ModuleConfig.defaults().data.toString());d.put("revision",5);d.put("min_core",37);
        // Set version=1 for all standard modules
        for(String id:new String[]{"brain","eyes","vision","voice","knowledge","providers"}){
            d.getJSONObject("modules").getJSONObject(id).put("version",1);
        }
        // Ensure providers module has all required fields (from defaults JSON)
        // Providers module needs: schema, version, providers[], discovery{}, routing{}
        JSONObject defaults=ModuleConfig.defaults().data;
        if(defaults.getJSONObject("modules").has("providers")){
            JSONObject defProv=defaults.getJSONObject("modules").getJSONObject("providers");
            JSONObject prov=d.getJSONObject("modules").getJSONObject("providers");
            prov.put("schema",defProv.getInt("schema"));
            prov.put("providers",defProv.getJSONArray("providers"));
            prov.put("discovery",defProv.getJSONObject("discovery"));
            prov.put("routing",defProv.getJSONObject("routing"));
        }
        JSONObject u=new JSONObject().put("version",1).put("padding_dp",16).put("section_sp",19).put("robot_controls_pct",70);
        JSONObject order=new JSONObject(),hidden=new JSONObject();
        for(int i=0;i<UiSpec.SCREENS.length;i++){order.put(UiSpec.SCREENS[i],new JSONArray(java.util.Arrays.stream(UiSpec.IDS[i]).filter(id->!id.equals("connectors")&&!id.equals("plugins")&&!id.equals("model_import")&&!id.equals("speech_lab")&&!id.equals("learnings")).collect(java.util.stream.Collectors.toList())));hidden.put(UiSpec.SCREENS[i],new JSONArray());}
        u.put("order",order).put("hidden",hidden).put("labels",new JSONObject()).put("theme",new JSONObject()).put("groups",new JSONArray());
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
        // Test revision/rollback with min_core=37 (providers module present, required for core >= 37)
        // Use same pattern as original passing test: mutate single JSON object
        JSONObject d=new JSONObject(ModuleConfig.defaults().data.toString());d.put("revision",5);d.put("min_core",37);
        for(String id:new String[]{"brain","eyes","vision","voice","knowledge","providers"}){
            d.getJSONObject("modules").getJSONObject(id).put("version",1);
        }
        JSONObject defaults=ModuleConfig.defaults().data;
        if(defaults.getJSONObject("modules").has("providers")){
            JSONObject defProv=defaults.getJSONObject("modules").getJSONObject("providers");
            JSONObject prov=d.getJSONObject("modules").getJSONObject("providers");
            prov.put("schema",defProv.getInt("schema"));
            prov.put("providers",defProv.getJSONArray("providers"));
            prov.put("discovery",defProv.getJSONObject("discovery"));
            prov.put("routing",defProv.getJSONObject("routing"));
        }
        JSONObject u=new JSONObject().put("version",1).put("padding_dp",16).put("section_sp",19).put("robot_controls_pct",70);
        JSONObject order=new JSONObject(),hidden=new JSONObject();
        for(int i=0;i<UiSpec.SCREENS.length;i++){order.put(UiSpec.SCREENS[i],new JSONArray(java.util.Arrays.stream(UiSpec.IDS[i]).filter(id->!id.equals("connectors")&&!id.equals("plugins")&&!id.equals("model_import")&&!id.equals("speech_lab")&&!id.equals("learnings")).collect(java.util.stream.Collectors.toList())));hidden.put(UiSpec.SCREENS[i],new JSONArray());}
        u.put("order",order).put("hidden",hidden).put("labels",new JSONObject()).put("theme",new JSONObject()).put("groups",new JSONArray());
        d.getJSONObject("modules").put("ui",u);
        ModuleConfig a=ModuleConfig.parse(d.toString());
        d.put("revision",6);d.getJSONObject("modules").getJSONObject("ui").put("padding_dp",20);
        try{a.validateUpgrade(ModuleConfig.parse(d.toString()));fail();}catch(JSONException expected){}
        // Increment all module versions to 2 (as validateUpgrade requires for non-downgrade)
        for(String id:new String[]{"brain","eyes","vision","voice","knowledge","providers","ui"}){
            d.getJSONObject("modules").getJSONObject(id).put("version",2);
        }
        a.validateUpgrade(ModuleConfig.parse(d.toString()));
    }
}
