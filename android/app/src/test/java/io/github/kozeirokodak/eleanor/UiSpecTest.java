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
        // Test fixture with min_core=37, providers module present (required for core >= 37)
        // Use explicit JSON strings to avoid any mutable JSONObject sharing issues
        // Include required "theme" and "groups" fields for UiSpec, plus valid order/hidden structure
        String oldJson="{\"schema\":1,\"revision\":5,\"min_core\":37,\"modules\":{\"brain\":{\"version\":1,\"prompt\":\"Responda somente à pergunta abaixo, em português brasileiro. Seja breve. Não invente fatos. Se não souber, diga que não sabe. Não se apresente sem ser perguntada.\"},\"eyes\":{\"version\":1,\"smoothing\":0.24,\"blink_ms\":5100,\"hold_ms\":2500,\"travel_x\":0.48,\"travel_y\":0.42,\"color\":\"#52dcff\"},\"vision\":{\"version\":1,\"interval_ms\":200,\"face_hold_ms\":1500,\"alternate_ms\":8000},\"voice\":{\"version\":1,\"listen_ms\":12000,\"rate\":1,\"pitch\":1},\"knowledge\":{\"version\":1,\"entries\":[]},\"providers\":{\"schema\":1,\"version\":1,\"providers\":[],\"discovery\":{\"enabled\":true,\"intervalHours\":24,\"timeoutSeconds\":15,\"cacheTtlHours\":168},\"routing\":{\"fallbackOrder\":[],\"autoSelect\":true,\"preferFree\":true,\"maxRetries\":3,\"timeoutSeconds\":30}},\"ui\":{\"version\":1,\"padding_dp\":16,\"section_sp\":19,\"robot_controls_pct\":70,\"order\":{\"home\":[\"title\",\"power\",\"settings\",\"summary\",\"ota_status\",\"prompt\",\"run\",\"cancel\",\"response_title\",\"response\"],\"settings\":[\"brain_title\",\"brain_select\",\"gemma4\",\"gemma8\",\"qwen\",\"voice_title\",\"speech_select\",\"vosk\",\"whisper\",\"voice_help\",\"review\",\"filters\",\"barge\",\"barge_help\",\"vision_title\",\"camera_select\",\"face_select\",\"points\",\"ota_title\",\"ota_check\",\"revert\",\"restore\",\"system_title\",\"system_info\"],\"robot\":[\"robot_status\",\"camera_status\",\"face_status\",\"face_metrics\",\"robot_answer\",\"transcript\",\"camera\",\"face\",\"points\",\"speech\",\"hear\",\"automatic\",\"filters\",\"barge\",\"ota_status\",\"power_off\"]},\"hidden\":{\"home\":[],\"settings\":[],\"robot\":[]},\"labels\":{},\"theme\":{},\"groups\":[]}}}}";
        ModuleConfig a=ModuleConfig.parse(oldJson);
        
        // New config: revision bumped, ui padding changed, but versions NOT incremented (should fail)
        String newJsonFail="{\"schema\":1,\"revision\":6,\"min_core\":37,\"modules\":{\"brain\":{\"version\":1,\"prompt\":\"Responda somente à pergunta abaixo, em português brasileiro. Seja breve. Não invente fatos. Se não souber, diga que não sabe. Não se apresente sem ser perguntada.\"},\"eyes\":{\"version\":1,\"smoothing\":0.24,\"blink_ms\":5100,\"hold_ms\":2500,\"travel_x\":0.48,\"travel_y\":0.42,\"color\":\"#52dcff\"},\"vision\":{\"version\":1,\"interval_ms\":200,\"face_hold_ms\":1500,\"alternate_ms\":8000},\"voice\":{\"version\":1,\"listen_ms\":12000,\"rate\":1,\"pitch\":1},\"knowledge\":{\"version\":1,\"entries\":[]},\"providers\":{\"schema\":1,\"version\":1,\"providers\":[],\"discovery\":{\"enabled\":true,\"intervalHours\":24,\"timeoutSeconds\":15,\"cacheTtlHours\":168},\"routing\":{\"fallbackOrder\":[],\"autoSelect\":true,\"preferFree\":true,\"maxRetries\":3,\"timeoutSeconds\":30}},\"ui\":{\"version\":1,\"padding_dp\":20,\"section_sp\":19,\"robot_controls_pct\":70,\"order\":{\"home\":[\"title\",\"power\",\"settings\",\"summary\",\"ota_status\",\"prompt\",\"run\",\"cancel\",\"response_title\",\"response\"],\"settings\":[\"brain_title\",\"brain_select\",\"gemma4\",\"gemma8\",\"qwen\",\"voice_title\",\"speech_select\",\"vosk\",\"whisper\",\"voice_help\",\"review\",\"filters\",\"barge\",\"barge_help\",\"vision_title\",\"camera_select\",\"face_select\",\"points\",\"ota_title\",\"ota_check\",\"revert\",\"restore\",\"system_title\",\"system_info\"],\"robot\":[\"robot_status\",\"camera_status\",\"face_status\",\"face_metrics\",\"robot_answer\",\"transcript\",\"camera\",\"face\",\"points\",\"speech\",\"hear\",\"automatic\",\"filters\",\"barge\",\"ota_status\",\"power_off\"]},\"hidden\":{\"home\":[],\"settings\":[],\"robot\":[]},\"labels\":{},\"theme\":{},\"groups\":[]}}}}";
        try{a.validateUpgrade(ModuleConfig.parse(newJsonFail));fail();}catch(JSONException expected){}
        
        // New config: revision bumped, ui padding changed, ALL versions incremented (should pass)
        String newJsonPass="{\"schema\":1,\"revision\":6,\"min_core\":37,\"modules\":{\"brain\":{\"version\":2,\"prompt\":\"Responda somente à pergunta abaixo, em português brasileiro. Seja breve. Não invente fatos. Se não souber, diga que não sabe. Não se apresente sem ser perguntada.\"},\"eyes\":{\"version\":2,\"smoothing\":0.24,\"blink_ms\":5100,\"hold_ms\":2500,\"travel_x\":0.48,\"travel_y\":0.42,\"color\":\"#52dcff\"},\"vision\":{\"version\":2,\"interval_ms\":200,\"face_hold_ms\":1500,\"alternate_ms\":8000},\"voice\":{\"version\":2,\"listen_ms\":12000,\"rate\":1,\"pitch\":1},\"knowledge\":{\"version\":2,\"entries\":[]},\"providers\":{\"schema\":1,\"version\":2,\"providers\":[],\"discovery\":{\"enabled\":true,\"intervalHours\":24,\"timeoutSeconds\":15,\"cacheTtlHours\":168},\"routing\":{\"fallbackOrder\":[],\"autoSelect\":true,\"preferFree\":true,\"maxRetries\":3,\"timeoutSeconds\":30}},\"ui\":{\"version\":2,\"padding_dp\":20,\"section_sp\":19,\"robot_controls_pct\":70,\"order\":{\"home\":[\"title\",\"power\",\"settings\",\"summary\",\"ota_status\",\"prompt\",\"run\",\"cancel\",\"response_title\",\"response\"],\"settings\":[\"brain_title\",\"brain_select\",\"gemma4\",\"gemma8\",\"qwen\",\"voice_title\",\"speech_select\",\"vosk\",\"whisper\",\"voice_help\",\"review\",\"filters\",\"barge\",\"barge_help\",\"vision_title\",\"camera_select\",\"face_select\",\"points\",\"ota_title\",\"ota_check\",\"revert\",\"restore\",\"system_title\",\"system_info\"],\"robot\":[\"robot_status\",\"camera_status\",\"face_status\",\"face_metrics\",\"robot_answer\",\"transcript\",\"camera\",\"face\",\"points\",\"speech\",\"hear\",\"automatic\",\"filters\",\"barge\",\"ota_status\",\"power_off\"]},\"hidden\":{\"home\":[],\"settings\":[],\"robot\":[]},\"labels\":{},\"theme\":{},\"groups\":[]}}}}";
        a.validateUpgrade(ModuleConfig.parse(newJsonPass));
    }
}
