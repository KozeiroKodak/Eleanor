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
        // Test revision/rollback with min_core=37 (providers required)
        // Build each config independently to avoid any shared state issues
        
        // Build old config: revision 5, all versions 1
        JSONObject oldJson=new JSONObject(ModuleConfig.defaults().data.toString());
        oldJson.put("revision",5);oldJson.put("min_core",37);
        for(String id:new String[]{"brain","eyes","vision","voice","knowledge","providers"}){
            oldJson.getJSONObject("modules").getJSONObject(id).put("version",1);
        }
        JSONObject defaults=ModuleConfig.defaults().data;
        if(defaults.getJSONObject("modules").has("providers")){
            JSONObject defProv=defaults.getJSONObject("modules").getJSONObject("providers");
            JSONObject prov=oldJson.getJSONObject("modules").getJSONObject("providers");
            prov.put("schema",defProv.getInt("schema"));
            prov.put("providers",defProv.getJSONArray("providers"));
            prov.put("discovery",defProv.getJSONObject("discovery"));
            prov.put("routing",defProv.getJSONObject("routing"));
        }
        JSONObject u=new JSONObject().put("version",1).put("padding_dp",16).put("section_sp",19).put("robot_controls_pct",70);
        JSONObject order=new JSONObject(),hidden=new JSONObject();
        for(int i=0;i<UiSpec.SCREENS.length;i++){order.put(UiSpec.SCREENS[i],new JSONArray(java.util.Arrays.stream(UiSpec.IDS[i]).filter(id->!id.equals("connectors")&&!id.equals("plugins")&&!id.equals("model_import")&&!id.equals("speech_lab")&&!id.equals("learnings")).collect(java.util.stream.Collectors.toList())));hidden.put(UiSpec.SCREENS[i],new JSONArray());}
        u.put("order",order).put("hidden",hidden).put("labels",new JSONObject()).put("theme",new JSONObject()).put("groups",new JSONArray());
        oldJson.getJSONObject("modules").put("ui",u);
        ModuleConfig oldConfig=ModuleConfig.parse(oldJson.toString());
        
        // Build failing new config: revision 6, ui padding changed, versions NOT incremented
        JSONObject failJson=new JSONObject(ModuleConfig.defaults().data.toString());
        failJson.put("revision",6);failJson.put("min_core",37);
        for(String id:new String[]{"brain","eyes","vision","voice","knowledge","providers"}){
            failJson.getJSONObject("modules").getJSONObject(id).put("version",1);
        }
        if(defaults.getJSONObject("modules").has("providers")){
            JSONObject defProv=defaults.getJSONObject("modules").getJSONObject("providers");
            JSONObject prov=failJson.getJSONObject("modules").getJSONObject("providers");
            prov.put("schema",defProv.getInt("schema"));
            prov.put("providers",defProv.getJSONArray("providers"));
            prov.put("discovery",defProv.getJSONObject("discovery"));
            prov.put("routing",defProv.getJSONObject("routing"));
        }
        JSONObject u2=new JSONObject().put("version",1).put("padding_dp",20).put("section_sp",19).put("robot_controls_pct",70);
        JSONObject order2=new JSONObject(),hidden2=new JSONObject();
        for(int i=0;i<UiSpec.SCREENS.length;i++){order2.put(UiSpec.SCREENS[i],new JSONArray(java.util.Arrays.stream(UiSpec.IDS[i]).filter(id->!id.equals("connectors")&&!id.equals("plugins")&&!id.equals("model_import")&&!id.equals("speech_lab")&&!id.equals("learnings")).collect(java.util.stream.Collectors.toList())));hidden2.put(UiSpec.SCREENS[i],new JSONArray());}
        u2.put("order",order2).put("hidden",hidden2).put("labels",new JSONObject()).put("theme",new JSONObject()).put("groups",new JSONArray());
        failJson.getJSONObject("modules").put("ui",u2);
        try{oldConfig.validateUpgrade(ModuleConfig.parse(failJson.toString()));fail();}catch(JSONException expected){}
        
        // Build passing new config: revision 6, ui padding changed, ALL versions incremented to 2
        JSONObject passJson=new JSONObject(ModuleConfig.defaults().data.toString());
        passJson.put("revision",6);passJson.put("min_core",37);
        for(String id:new String[]{"brain","eyes","vision","voice","knowledge","providers"}){
            passJson.getJSONObject("modules").getJSONObject(id).put("version",2);
        }
        if(defaults.getJSONObject("modules").has("providers")){
            JSONObject defProv=defaults.getJSONObject("modules").getJSONObject("providers");
            JSONObject prov=passJson.getJSONObject("modules").getJSONObject("providers");
            prov.put("schema",defProv.getInt("schema"));
            prov.put("providers",defProv.getJSONArray("providers"));
            prov.put("discovery",defProv.getJSONObject("discovery"));
            prov.put("routing",defProv.getJSONObject("routing"));
            prov.put("version",2);
        }
        JSONObject u3=new JSONObject().put("version",2).put("padding_dp",20).put("section_sp",19).put("robot_controls_pct",70);
        JSONObject order3=new JSONObject(),hidden3=new JSONObject();
        for(int i=0;i<UiSpec.SCREENS.length;i++){order3.put(UiSpec.SCREENS[i],new JSONArray(java.util.Arrays.stream(UiSpec.IDS[i]).filter(id->!id.equals("connectors")&&!id.equals("plugins")&&!id.equals("model_import")&&!id.equals("speech_lab")&&!id.equals("learnings")).collect(java.util.stream.Collectors.toList())));hidden3.put(UiSpec.SCREENS[i],new JSONArray());}
        u3.put("order",order3).put("hidden",hidden3).put("labels",new JSONObject()).put("theme",new JSONObject()).put("groups",new JSONArray());
        passJson.getJSONObject("modules").put("ui",u3);
        oldConfig.validateUpgrade(ModuleConfig.parse(passJson.toString()));
    }
}
