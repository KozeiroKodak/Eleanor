package io.github.kozeirokodak.eleanor;
import java.security.PublicKey;
import java.security.Signature;
import java.util.Base64;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;
final class ModuleEnvelope {
    static final int MAX=131072;
    static ModuleConfig verify(String envelope,PublicKey key,int core)throws Exception{return verify(envelope,key,core,true);}
    static ModuleConfig verifyStored(String envelope,PublicKey key,int core)throws Exception{return verify(envelope,key,core,false);}
    private static ModuleConfig verify(String envelope,PublicKey key,int core,boolean fresh)throws Exception{
        if(envelope.getBytes(StandardCharsets.UTF_8).length>MAX)throw new SecurityException("Módulo muito grande");
        JSONObject e=new JSONObject(envelope);if(e.length()!=2||!e.has("payload")||!e.has("signature"))throw new SecurityException("Envelope inválido");
        byte[] payload=Base64.getDecoder().decode(e.getString("payload")),sig=Base64.getDecoder().decode(e.getString("signature"));
        Signature verifier=Signature.getInstance("SHA256withRSA");verifier.initVerify(key);verifier.update(payload);
        if(!verifier.verify(sig))throw new SecurityException("Assinatura de módulo inválida");
        String json=new String(payload,StandardCharsets.UTF_8);
        Object floor=new JSONObject(json).get("min_core");
        if(!(floor instanceof Integer||floor instanceof Long))throw new SecurityException("Core mínimo inválido");
        if(((Number)floor).longValue()>core)throw new Incompatible();
        ModuleConfig c=ModuleConfig.parse(json);
        if(c.revision<1)throw new SecurityException("Revisão inválida");
        if(fresh&&c.contract!=null)c.contract.requireFresh(System.currentTimeMillis());
        return c;
    }
    static final class Incompatible extends Exception {Incompatible(){super("Módulo requer APK mais recente");}}
}
