package io.github.kozeirokodak.eleanor;
import org.junit.Test;
import static org.junit.Assert.*;
import org.json.JSONObject;
import org.json.JSONException;
import java.security.*;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
public class ModuleConfigTest{
    private JSONObject next()throws Exception{
        JSONObject d=new JSONObject(ModuleConfig.defaults().data.toString());d.put("revision",1);
        for(String id:ModuleConfig.IDS){
            d.getJSONObject("modules").getJSONObject(id).put("version",1);
        }
        return d;
    }
    private String sign(JSONObject d,KeyPair k)throws Exception{
        byte[] p=d.toString().getBytes(StandardCharsets.UTF_8);Signature s=Signature.getInstance("SHA256withRSA");s.initSign(k.getPrivate());s.update(p);
        return new JSONObject().put("payload",Base64.getEncoder().encodeToString(p)).put("signature",Base64.getEncoder().encodeToString(s.sign())).toString();
    }
    private JSONObject contracted(long issued,long expires)throws Exception{
        JSONObject d=next().put("schema",2).put("min_core",37),entries=new JSONObject();JSONObject modules=d.getJSONObject("modules");java.util.Iterator<String> names=modules.keys();while(names.hasNext()){String id=names.next();entries.put(id,new JSONObject().put("sha256",CanonicalJson.sha256(modules.getJSONObject(id))).put("depends",new JSONObject()));}
        return d.put("contract",new JSONObject().put("issued_at_epoch",issued).put("expires_at_epoch",expires).put("base_revision",0).put("modules",entries));
    }
    @Test public void signatureAndTampering()throws Exception{
        KeyPairGenerator g=KeyPairGenerator.getInstance("RSA");g.initialize(2048);KeyPair k=g.generateKeyPair();
        String signed=sign(next(),k);ModuleConfig c=ModuleEnvelope.verify(signed,k.getPublic(),37);
        ModuleConfig.defaults().validateUpgrade(c);assertEquals(1,c.revision);
        JSONObject bad=new JSONObject(signed);byte[] p=Base64.getDecoder().decode(bad.getString("payload"));p[10]^=1;bad.put("payload",Base64.getEncoder().encodeToString(p));
        try{ModuleEnvelope.verify(bad.toString(),k.getPublic(),37);fail();}catch(SecurityException expected){}
        try{ModuleEnvelope.verify(signed,k.getPublic(),5);fail();}catch(ModuleEnvelope.Incompatible expected){}
    }
    @Test public void boundsAndReplay()throws Exception{
        JSONObject d=next();d.put("min_core",37);ModuleConfig c=ModuleConfig.parse(d.toString());
        try{c.validateUpgrade(c);fail();}catch(org.json.JSONException expected){}
        d.getJSONObject("modules").getJSONObject("eyes").put("smoothing",10);
        try{ModuleConfig.parse(d.toString());fail();}catch(org.json.JSONException expected){}
    }
    @Test public void declarativeContractHashesDiffAndExpiry()throws Exception{
        long now=System.currentTimeMillis();KeyPairGenerator g=KeyPairGenerator.getInstance("RSA");g.initialize(2048);KeyPair k=g.generateKeyPair();JSONObject d=contracted(now-1000,now+60000);ModuleConfig c=ModuleEnvelope.verify(sign(d,k),k.getPublic(),37);ModuleConfig.defaults().validateUpgrade(c);assertTrue(ModuleConfig.defaults().changedModules(c).contains("brain"));
        JSONObject bad=contracted(now-1000,now+60000);bad.getJSONObject("contract").getJSONObject("modules").getJSONObject("brain").put("sha256",repeat('a',64));try{ModuleEnvelope.verify(sign(bad,k),k.getPublic(),37);fail("bad module hash accepted");}catch(org.json.JSONException expected){}
        JSONObject expired=contracted(now-60000,now-1);String signed=sign(expired,k);try{ModuleEnvelope.verify(signed,k.getPublic(),37);fail("expired contract accepted");}catch(org.json.JSONException expected){}assertEquals(1,ModuleEnvelope.verifyStored(signed,k.getPublic(),37).revision);
    }
    @Test public void defaultsParsesAndValidates()throws Exception{
        ModuleConfig c=ModuleConfig.defaults();assertEquals(37,c.minCore);assertTrue(c.providersModule.providers.isEmpty());
    }

    @Test public void optionalProviderRemovalAndDowngradeRejected()throws Exception{
        ModuleConfig old=ModuleConfig.defaults();
        JSONObject removed=next();removed.getJSONObject("modules").remove("providers");
        try{old.validateUpgrade(ModuleConfig.parse(removed.toString()));fail("provider removal accepted");}catch(JSONException expected){}
        JSONObject downgraded=next();downgraded.getJSONObject("modules").getJSONObject("providers").put("version",0);
        try{old.validateUpgrade(ModuleConfig.parse(downgraded.toString()));fail("provider downgrade accepted");}catch(JSONException expected){}
    }

    @Test public void optionalProviderCanBeIntroducedWithoutLegacyRemoval()throws Exception{
        JSONObject legacy=new JSONObject(ModuleConfig.defaults().data.toString());legacy.getJSONObject("modules").remove("providers");
        ModuleConfig old=ModuleConfig.parse(legacy.toString());
        old.validateUpgrade(ModuleConfig.parse(next().toString()));
    }

    @Test public void validateUpgradeRejectsSameRevision()throws Exception{
        ModuleConfig c=ModuleConfig.defaults();
        try{c.validateUpgrade(c);fail();}catch(JSONException expected){}
    }

    @Test public void validateUpgradeAcceptsValidRevision()throws Exception{
        ModuleConfig c=ModuleConfig.defaults();
        JSONObject d=ModuleConfig.defaults().data;
        JSONObject next=new JSONObject(d.toString());
        next.put("revision",2);
        for(String id:ModuleConfig.IDS){
            next.getJSONObject("modules").getJSONObject(id).put("version",2);
        }
        ModuleConfig nextConfig=ModuleConfig.parse(next.toString());
        ModuleConfig.defaults().validateUpgrade(nextConfig);
    }
    private static String repeat(char c,int n){StringBuilder out=new StringBuilder();while(n-->0)out.append(c);return out.toString();}
}
