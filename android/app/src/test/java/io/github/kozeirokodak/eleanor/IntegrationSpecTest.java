package io.github.kozeirokodak.eleanor;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class IntegrationSpecTest {
    private JSONObject spec()throws Exception{return new JSONObject("{\"version\":1,\"plugin_order\":[\"wikipedia\",\"duckduckgo\",\"openmeteo\",\"gemini\"],\"research_order\":[\"wikipedia\",\"duckduckgo\",\"gemini\"],\"connector_order\":[\"supabase\",\"github\"],\"diagnostics\":[{\"id\":\"generation\",\"label\":\"Testar geração Gemini (sem pesquisa)\"},{\"id\":\"catalog\",\"label\":\"Verificar catálogo Gemini\"},{\"id\":\"search\",\"label\":\"Testar pesquisa Google\"}],\"labels\":{},\"connect_ms\":5000,\"read_ms\":7000,\"ota_poll_ms\":120000}");}
    @Test public void newDiagnosticAndOrder()throws Exception{
        JSONObject x=spec();x.getJSONArray("diagnostics").put(new JSONObject().put("id","latency").put("label","Medir latência"));
        x.put("plugin_order",new JSONArray().put("gemini").put("openmeteo").put("duckduckgo").put("wikipedia"));
        IntegrationSpec s=new IntegrationSpec(x);assertEquals("gemini",s.plugins.get(0));assertEquals("latency",s.diagnostics.get(3).id);
    }
    @Test public void unknownActionAndBounds()throws Exception{
        JSONObject x=spec();x.getJSONArray("diagnostics").put(new JSONObject().put("id","https://bad").put("label","x"));
        try{new IntegrationSpec(x);fail();}catch(JSONException expected){}
        x=spec().put("ota_poll_ms",1000);try{new IntegrationSpec(x);fail();}catch(JSONException expected){}
    }
    @Test public void consentAndEndpointsNotConfigurable()throws Exception{
        for(String key:new String[]{"online","enabled.gemini","url","script","apikey"}){
            JSONObject x=spec();x.put(key,true);try{new IntegrationSpec(x);fail();}catch(JSONException expected){}
        }
    }
    @Test public void versionAndCoreGate()throws Exception{
        JSONObject d=new JSONObject(ModuleConfig.defaults().data.toString());d.put("revision",1);d.put("min_core",19);
        d.getJSONObject("modules").put("integrations",spec());
        d.getJSONObject("modules").remove("providers");
        ModuleConfig old=ModuleConfig.parse(d.toString());
        d.put("revision",2);d.getJSONObject("modules").getJSONObject("integrations").put("read_ms",8000);
        try{old.validateUpgrade(ModuleConfig.parse(d.toString()));fail();}catch(JSONException expected){}
        d.getJSONObject("modules").getJSONObject("integrations").put("version",2);old.validateUpgrade(ModuleConfig.parse(d.toString()));
        d.put("min_core",18);try{ModuleConfig.parse(d.toString());fail();}catch(JSONException expected){}
    }
}
