package io.github.kozeirokodak.eleanor;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.Base64;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;
public class OtaExpressManifestTest {
    private static final String P="io.github.kozeirokodak.eleanor";private static String r(char c,int n){StringBuilder out=new StringBuilder();while(n-->0)out.append(c);return out.toString();}
    private static JSONObject manifest(long now)throws Exception{JSONObject latest=new JSONObject().put("version_code",37).put("version_name","0.1.35-preview").put("size_bytes",123).put("package_id",P).put("sha256",r('a',64)).put("certificate_sha256",r('c',64)).put("source_sha",r('f',40)).put("url",OtaManifest.BASE+"v0.1.35-preview/eleanor.apk").put("modules_revision",22).put("core_schema",1).put("runtime_schema",1).put("dependencies_sha256",r('d',64));return new JSONObject().put("schema_version",2).put("channel","preview").put("sequence",1).put("issued_at_epoch",now-1000).put("expires_at_epoch",now+60000).put("status","available").put("latest",latest).put("signature","");}
    private static void sign(JSONObject m,PrivateKey key)throws Exception{Signature s=Signature.getInstance("SHA256withRSA");s.initSign(key);s.update(OtaExpressManifest.identity(m,m.getJSONObject("latest")).getBytes(StandardCharsets.UTF_8));m.put("signature",Base64.getEncoder().encodeToString(s.sign()));}
    @Test public void verifiesSignedIdentityAndCompatibility()throws Exception{long now=1700000000000L;KeyPairGenerator g=KeyPairGenerator.getInstance("RSA");g.initialize(2048);KeyPair k=g.generateKeyPair();JSONObject m=manifest(now);sign(m,k.getPrivate());OtaExpressManifest parsed=OtaExpressManifest.parse(m.toString(),k.getPublic(),P,36,r('c',64),22,now);assertEquals("preview",parsed.release.channel);assertEquals(1,parsed.artifact.sequence);}
    @Test public void tamperExpiryAndIncompatibleSetAreRejected()throws Exception{long now=1700000000000L;KeyPairGenerator g=KeyPairGenerator.getInstance("RSA");g.initialize(2048);KeyPair k=g.generateKeyPair();JSONObject m=manifest(now);sign(m,k.getPrivate());m.getJSONObject("latest").put("sha256",r('b',64));try{OtaExpressManifest.parse(m.toString(),k.getPublic(),P,36,r('c',64),22,now);fail("tamper accepted");}catch(SecurityException expected){}
        m=manifest(now);m.put("expires_at_epoch",now-1);sign(m,k.getPrivate());try{OtaExpressManifest.parse(m.toString(),k.getPublic(),P,36,r('c',64),22,now);fail("expired accepted");}catch(java.io.IOException expected){}
        m=manifest(now);m.getJSONObject("latest").put("modules_revision",21);sign(m,k.getPrivate());try{OtaExpressManifest.parse(m.toString(),k.getPublic(),P,36,r('c',64),22,now);fail("incompatible set accepted");}catch(java.io.IOException expected){}
    }
}
