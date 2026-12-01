package io.github.kozeirokodak.eleanor;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;
public class OtaManifestTest {
    private static final String P="io.github.kozeirokodak.eleanor", H=repeat('a',64);
    private static String repeat(char c,int n){StringBuilder b=new StringBuilder();while(n-->0)b.append(c);return b.toString();}
    private JSONObject manifest() throws Exception {
        JSONObject r=new JSONObject().put("version_code",2).put("version_name","0.1.1-alpha").put("size_bytes",123)
            .put("package_id",P).put("sha256",H).put("certificate_sha256",H).put("source_sha",repeat('b',40))
            .put("url",OtaManifest.BASE+"v0.1.1-alpha/eleanor.apk");
        return new JSONObject().put("schema_version",1).put("channel","alpha").put("status","available").put("latest",r);
    }
    private OtaManifest parse(JSONObject m,long installed) throws Exception {return OtaManifest.parse(m.toString(),P,installed,H);}
    @Test public void valid() throws Exception {assertEquals(2,parse(manifest(),1).code);}
    @Test public void noDowngrade() throws Exception {assertNull(parse(manifest(),3));assertNull(parse(manifest(),2));}
    @Test public void unreleased() throws Exception {assertNull(parse(new JSONObject().put("schema_version",1).put("channel","alpha").put("status","unreleased").put("latest",JSONObject.NULL),1));}
    @Test(expected=java.io.IOException.class) public void rejectWrongCertificate() throws Exception {JSONObject m=manifest();m.getJSONObject("latest").put("certificate_sha256",repeat('c',64));parse(m,1);}
    @Test(expected=java.io.IOException.class) public void rejectWrongUrl() throws Exception {JSONObject m=manifest();m.getJSONObject("latest").put("url","https://example.org/eleanor.apk");parse(m,1);}
    @Test(expected=java.io.IOException.class) public void rejectWrongPackage() throws Exception {JSONObject m=manifest();m.getJSONObject("latest").put("package_id","other.app");parse(m,1);}
    @Test(expected=java.io.IOException.class) public void rejectOversize() throws Exception {JSONObject m=manifest();m.getJSONObject("latest").put("size_bytes",OtaManifest.MAX_APK+1);parse(m,1);}
    @Test(expected=java.io.IOException.class) public void rejectWrongHash() throws Exception {JSONObject m=manifest();m.getJSONObject("latest").put("sha256","invalid");parse(m,1);}
}
