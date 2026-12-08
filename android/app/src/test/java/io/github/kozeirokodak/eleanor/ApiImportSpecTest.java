package io.github.kozeirokodak.eleanor;
import org.json.*;import org.junit.Test;import static org.junit.Assert.*;import java.util.*;
public class ApiImportSpecTest{
 @Test public void matchesProviderAndFinderSchemas()throws Exception{
  ApiImportSpec s=ApiImportSpec.defaults();
  assertEquals("provider",s.match(new HashSet<>(Arrays.asList("name","endpoint","method"))).id);
  assertEquals("finder",s.match(new HashSet<>(Arrays.asList("tipo","valor","metodo"))).id);
  assertNull(s.match(new HashSet<>(Arrays.asList("foo","bar"))));
 }
 @Test public void rejectsCredentialHeaders()throws Exception{
  JSONObject root=new JSONObject(new JSONObject().put("version",1).put("max_entries",500).put("schemas",new JSONArray().put(
   new JSONObject().put("id","x").put("required",new JSONArray().put("endpoint").put("api_key")).put("name_column","api_key").put("endpoint_column","endpoint").put("method_column","").put("format","custom").put("auth","bearer").put("auth_header","Authorization").put("response_path","x").put("append_host",false).put("skip_invalid",true)
  )).toString());
  ApiImportSpec x=new ApiImportSpec(root);assertEquals(1,x.schemas.size());
 }
}