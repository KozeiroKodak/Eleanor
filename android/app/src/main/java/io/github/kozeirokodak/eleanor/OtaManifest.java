package io.github.kozeirokodak.eleanor;
import org.json.JSONObject;
import java.io.IOException;
final class OtaManifest {
    static final String URL="https://raw.githubusercontent.com/KozeiroKodak/Eleanor-ota/main/manifest.json";
    static final String BASE="https://github.com/KozeiroKodak/Eleanor-ota/releases/download/";
    static final long MAX_APK=200L*1024*1024;
    final long code, size;
    final String channel,version,sha,cert,url;final long sequence;
    OtaManifest(long code,long size,String version,String sha,String cert,String url) {this(OtaExpressLedger.LEGACY,0,code,size,version,sha,cert,url);}
    OtaManifest(String channel,long sequence,long code,long size,String version,String sha,String cert,String url) {
        this.channel=channel;this.sequence=sequence;this.code=code;this.size=size;this.version=version;this.sha=sha;this.cert=cert;this.url=url;
    }
    static void require(boolean condition,String message) throws IOException {
        if(!condition) throw new IOException(message);
    }
    static OtaManifest parse(String json,String packageId,long installedCode,String installedCert) throws Exception {
        JSONObject m=new JSONObject(json);
        require(m.getInt("schema_version")==1 && "alpha".equals(m.getString("channel")),"Manifesto incompatível");
        String status=m.getString("status");
        if("unreleased".equals(status)) {
            require(m.has("latest")&&m.isNull("latest"),"Manifesto inválido");
            return null;
        }
        require("available".equals(status),"Estado de atualização desconhecido");
        JSONObject r=m.getJSONObject("latest");
        long code=r.getLong("version_code"),size=r.getLong("size_bytes");
        String version=r.getString("version_name"),sha=r.getString("sha256"),cert=r.getString("certificate_sha256"),url=r.getString("url");
        require(code>0&&code<=2100000000L&&size>0&&size<=MAX_APK,"Versão ou tamanho inválido");
        require(version.matches("[0-9]+\\.[0-9]+\\.[0-9]+(?:-[a-zA-Z0-9][a-zA-Z0-9.-]*)?"),"Nome de versão inválido");
        require(packageId.equals(r.getString("package_id")),"Pacote incorreto");
        require(sha.matches("[a-f0-9]{64}")&&cert.matches("[a-f0-9]{64}")&&r.getString("source_sha").matches("[a-f0-9]{40}"),"Hash inválido");
        require(url.equals(BASE+"v"+version+"/eleanor.apk"),"Origem de download inválida");
        if(code<=installedCode)return null;
        require(cert.equals(installedCert),"Certificado diferente do aplicativo instalado");
        return new OtaManifest(code,size,version,sha,cert,url);
    }
}
