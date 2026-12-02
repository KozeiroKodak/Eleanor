package io.github.kozeirokodak.eleanor;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class RuntimeSpecTest {
    @Test public void defaultPreservesQwenProfile(){
        DeviceProfile p=DeviceProfile.chooseQwen(7377,2796,8,4,false,false,0,true);
        DeviceProfile q=p.constrained(RuntimeSpec.defaults(),true);
        assertEquals(p.label(),q.label());
    }
    @Test public void capAndKeepSafety()throws Exception{
        JSONObject d=new JSONObject("{\"version\":1,\"threads_max\":2,\"batch_threads_max\":3,\"context_max\":512,\"batch_max\":32,\"output_max\":32,\"qwen_cache_ms\":0,\"gemma_cache_ms\":0}");
        RuntimeSpec r=new RuntimeSpec(d);
        DeviceProfile p=DeviceProfile.chooseQwen(7377,2796,8,4,false,false,0,true).constrained(r,true);
        assertEquals(2,p.threads);assertEquals(512,p.context);assertEquals(32,p.batch);assertFalse(p.keep);
        assertFalse(DeviceProfile.chooseQwen(1900,1700,8,2,false,false,0,true).constrained(r,true).allowed);
    }
}
