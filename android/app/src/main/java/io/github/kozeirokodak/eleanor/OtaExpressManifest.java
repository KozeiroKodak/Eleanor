package io.github.kozeirokodak.eleanor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.Base64;
import org.json.JSONObject;

/** Strict signed manifest for the inactive Preview/Official transition bridge. */
final class OtaExpressManifest {
    static final int SCHEMA=2,CORE_SCHEMA=1,RUNTIME_SCHEMA=1;static final long MAX_VALIDITY_MS=7L*86400000;
    final OtaManifest release;final OtaExpressLedger.Artifact artifact;
    private OtaExpressManifest(OtaManifest release,OtaExpressLedger.Artifact artifact){this.release=release;this.artifact=artifact;}
    static String rawUrl(String channel){requireChannel(channel);return "https://raw.githubusercontent.com/KozeiroKodak/Eleanor-ota/main/channels/"+channel+"/manifest.json";}
    static String apiUrl(String channel){requireChannel(channel);return "https://api.github.com/repos/KozeiroKodak/Eleanor-ota/contents/channels/"+channel+"/manifest.json?ref=main";}
    static OtaExpressManifest parse(String json,PublicKey key,String packageId,long installedCode,String installedCert,long modulesRevision,long now)throws Exception{
        JSONObject root=new JSONObject(json);OtaExpressLedger.keys(root,"schema_version","channel","sequence","issued_at_epoch","expires_at_epoch","status","latest","signature");
        OtaManifest.require(root.getInt("schema_version")==SCHEMA,"Manifesto Express incompatível");String channel=requireChannel(root.getString("channel"));long sequence=root.getLong("sequence"),issued=root.getLong("issued_at_epoch"),expires=root.getLong("expires_at_epoch");
        OtaManifest.require(sequence>0&&issued>0&&issued<=now+300000&&expires>now&&expires>issued&&expires-issued<=MAX_VALIDITY_MS,"Janela Express inválida");String status=root.getString("status");JSONObject latest=null;
        if("available".equals(status))latest=root.getJSONObject("latest");else{OtaManifest.require("unreleased".equals(status)&&root.isNull("latest"),"Estado Express inválido");}
        String identity=identity(root,latest);byte[] signature;try{signature=Base64.getDecoder().decode(root.getString("signature"));}catch(IllegalArgumentException e){throw new SecurityException("Assinatura Express inválida",e);}OtaManifest.require(signature.length>=64&&signature.length<=512,"Assinatura Express inválida");
        Signature verifier=Signature.getInstance("SHA256withRSA");verifier.initVerify(key);verifier.update(identity.getBytes(StandardCharsets.UTF_8));if(!verifier.verify(signature))throw new SecurityException("Identidade Express não assinada");
        if(latest==null)return new OtaExpressManifest(null,null);
        OtaExpressLedger.keys(latest,"version_code","version_name","size_bytes","package_id","sha256","certificate_sha256","source_sha","url","modules_revision","core_schema","runtime_schema","dependencies_sha256");
        long code=latest.getLong("version_code"),size=latest.getLong("size_bytes"),module=latest.getLong("modules_revision");int core=latest.getInt("core_schema"),runtime=latest.getInt("runtime_schema");String version=latest.getString("version_name"),sha=latest.getString("sha256"),cert=latest.getString("certificate_sha256"),source=latest.getString("source_sha"),url=latest.getString("url"),dependencies=latest.getString("dependencies_sha256");
        OtaManifest.require(code>0&&code<=2100000000L&&size>0&&size<=OtaManifest.MAX_APK&&module>=modulesRevision&&core==CORE_SCHEMA&&runtime==RUNTIME_SCHEMA,"Conjunto Express incompatível");
        OtaManifest.require(version.matches("[0-9]+\\.[0-9]+\\.[0-9]+(?:-[A-Za-z0-9][A-Za-z0-9.-]*)?")&&packageId.equals(latest.getString("package_id")),"Identidade Express inválida");
        OtaManifest.require(sha.matches("[a-f0-9]{64}")&&cert.matches("[a-f0-9]{64}")&&source.matches("[a-f0-9]{40}")&&dependencies.matches("[a-f0-9]{64}"),"Hash Express inválido");
        OtaManifest.require(cert.equals(installedCert)&&url.equals(OtaManifest.BASE+"v"+version+"/eleanor.apk"),"Origem ou certificado Express inválido");
        OtaExpressLedger.Artifact artifact=new OtaExpressLedger.Artifact(channel,sequence,code,version,sha,cert,source,module,core,runtime,dependencies);
        OtaManifest release=code<=installedCode?null:new OtaManifest(channel,sequence,code,size,version,sha,cert,url);return new OtaExpressManifest(release,artifact);
    }
    static String identity(JSONObject root,JSONObject latest)throws Exception{
        StringBuilder out=new StringBuilder("eleonor-ota-express-v1").append('\n').append(root.getString("channel")).append('\n').append(root.getLong("sequence")).append('\n').append(root.getLong("issued_at_epoch")).append('\n').append(root.getLong("expires_at_epoch")).append('\n').append(root.getString("status"));
        if(latest!=null)for(String key:new String[]{"version_code","version_name","size_bytes","package_id","sha256","certificate_sha256","source_sha","url","modules_revision","core_schema","runtime_schema","dependencies_sha256"})out.append('\n').append(latest.get(key).toString());return out.toString();
    }
    private static String requireChannel(String channel){if(!OtaExpressLedger.PREVIEW.equals(channel)&&!OtaExpressLedger.OFFICIAL.equals(channel))throw new IllegalArgumentException("Canal Express inválido");return channel;}
}
