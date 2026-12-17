package io.github.kozeirokodak.eleanor;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class UiSpecTest{
    private JSONObject data()throws Exception{
        JSONObject d=new JSONObject(ModuleConfig.defaults().data.toString());d.put("revision",5);d.put("min_core",13);
        // Remove providers module for min_core < 37 (required by ModuleConfig constructor)
        d.getJSONObject("modules").remove("providers");
        JSONObject u=new JSONObject().put("version",1).put("padding_dp",16).put("section_sp",19).put("robot_controls_pct",70);
        JSONObject order=new JSONObject(),hidden=new JSONObject();
        for(int i=0;i<UiSpec.SCREENS.length;i++){order.put(UiSpec.SCREENS[i],new JSONArray(java.util.Arrays.stream(UiSpec.IDS[i]).filter(id->!id.equals("connectors")&&!id.equals("plugins")&&!id.equals("model_import")&&!id.equals("speech_lab")&&!id.equals("learnings")).collect(java.util.stream.Collectors.toList())));hidden.put(UiSpec.SCREENS[i],new JSONArray());}
        u.put("order",order).put("hidden",hidden).put("labels",new JSONObject());
        d.getJSONObject("modules").put("ui",u);return d;
    }
    @Test public void legacyAndNew()throws Exception{
        // Use custom base config with min_core=13 (UI requirement) to avoid min_core downgrade from defaults (37)
        String baseJson=data().toString();
        JSONObject base=new JSONObject(baseJson);
        base.put("revision",0);
        ModuleConfig old=ModuleConfig.parse(base.toString());
        ModuleConfig next=ModuleConfig.parse(data().toString());
        old.validateUpgrade(next);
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
        // Use base config with min_core=13 (no providers module) for revision/rollback test
        String baseJson=data().toString();
        JSONObject base=new JSONObject(baseJson);
        base.put("revision",5);
        ModuleConfig a=ModuleConfig.parse(base.toString());
        
        // Failing: revision bump without version increment
        JSONObject failJson=new JSONObject(baseJson);
        failJson.put("revision",6);
        failJson.getJSONObject("modules").getJSONObject("ui").put("padding_dp",20);
        try{a.validateUpgrade(ModuleConfig.parse(failJson.toString()));fail();}catch(JSONException expected){}
        
        // Passing: revision bump with UI version increment and min_core bump for connectors
        JSONObject passJson=new JSONObject(baseJson);
        passJson.put("revision",6);
        passJson.getJSONObject("modules").getJSONObject("ui").put("padding_dp",20);
        passJson.getJSONObject("modules").getJSONObject("ui").put("version",2);
        passJson.put("min_core",15);
        passJson.getJSONObject("modules").getJSONObject("ui").getJSONObject("order").getJSONArray("settings").put("connectors");
        a.validateUpgrade(ModuleConfig.parse(passJson.toString()));
    }
}
