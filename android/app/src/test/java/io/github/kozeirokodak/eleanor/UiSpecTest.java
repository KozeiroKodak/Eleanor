package io.github.kozeirokodak.eleanor;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class UiSpecTest{
    private JSONObject data()throws Exception{
        JSONObject d=new JSONObject(ModuleConfig.defaults().data.toString());d.put("revision",5);d.put("min_core",37);
        for(String id:new String[]{"brain","eyes","vision","voice","knowledge","providers"}){
            d.getJSONObject("modules").getJSONObject(id).put("version",1);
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
        // Test revision/rollback with min_core=13 (UI required, providers NOT required)
        // Build minimal valid JSON without providers module
        String baseJson="{\"schema\":1,\"revision\":5,\"min_core\":13,\"modules\":{\"brain\":{\"version\":1,\"prompt\":\"Responda somente à pergunta abaixo, em português brasileiro. Seja breve. Não invente fatos. Se não souber, diga que não sabe. Não se apresente sem ser perguntada.\"},\"eyes\":{\"version\":1,\"smoothing\":0.24,\"blink_ms\":5100,\"hold_ms\":2500,\"travel_x\":0.48,\"travel_y\":0.42,\"color\":\"#52dcff\"},\"vision\":{\"version\":1,\"interval_ms\":200,\"face_hold_ms\":1500,\"alternate_ms\":8000},\"voice\":{\"version\":1,\"listen_ms\":12000,\"rate\":1,\"pitch\":1},\"knowledge\":{\"version\":1,\"entries\":[]},\"ui\":{\"version\":1,\"padding_dp\":16,\"section_sp\":19,\"robot_controls_pct\":70,\"order\":{\"home\":[\"title\",\"power\",\"settings\",\"summary\",\"ota_status\",\"prompt\",\"run\",\"cancel\",\"response_title\",\"response\"],\"settings\":[\"brain_title\",\"brain_select\",\"gemma4\",\"gemma8\",\"qwen\",\"voice_title\",\"speech_select\",\"vosk\",\"whisper\",\"voice_help\",\"review\",\"filters\",\"barge\",\"barge_help\",\"vision_title\",\"camera_select\",\"face_select\",\"points\",\"ota_title\",\"ota_check\",\"revert\",\"restore\",\"system_title\",\"system_info\"],\"robot\":[\"robot_status\",\"camera_status\",\"face_status\",\"face_metrics\",\"robot_answer\",\"transcript\",\"camera\",\"face\",\"points\",\"speech\",\"hear\",\"automatic\",\"filters\",\"barge\",\"ota_status\",\"power_off\"]},\"hidden\":{\"home\":[],\"settings\":[],\"robot\":[]},\"labels\":{},\"theme\":{},\"groups\":[]}}}}";
        
        // Old config: revision 5, all versions 1
        ModuleConfig oldConfig=ModuleConfig.parse(baseJson);
        
        // Failing new config: revision 6, ui padding changed, versions NOT incremented (should fail)
        JSONObject failJson=new JSONObject(baseJson);
        failJson.put("revision",6);
        failJson.getJSONObject("modules").getJSONObject("ui").put("padding_dp",20);
        try{oldConfig.validateUpgrade(ModuleConfig.parse(failJson.toString()));fail();}catch(JSONException expected){}
        
        // Passing new config: revision 6, ui padding changed, ALL versions incremented to 2 (should pass)
        JSONObject passJson=new JSONObject(baseJson);
        passJson.put("revision",6);
        passJson.getJSONObject("modules").getJSONObject("ui").put("padding_dp",20);
        for(String id:new String[]{"brain","eyes","vision","voice","knowledge","ui"}){
            if(passJson.getJSONObject("modules").has(id)){
                long v=passJson.getJSONObject("modules").getJSONObject(id).getLong("version");
                passJson.getJSONObject("modules").getJSONObject(id).put("version",v+1);
            }
        }
        oldConfig.validateUpgrade(ModuleConfig.parse(passJson.toString()));
    }
}
