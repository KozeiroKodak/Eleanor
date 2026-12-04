package io.github.kozeirokodak.eleanor;

import java.util.*;
import org.json.*;

/** Pure, signed-input state machine. It performs no networking, download or activation. */
final class OtaExpressLedger {
    static final int SCHEMA=2;
    static final String LEGACY="legacy",PREVIEW="preview",OFFICIAL="official";
    static final List<String> CHANNELS=Collections.unmodifiableList(Arrays.asList(LEGACY,PREVIEW,OFFICIAL));
    static final class Artifact {
        final long sequence,code,moduleRevision;final int coreSchema,runtimeSchema;
        final String channel,version,apkSha,certSha,sourceSha,dependenciesSha;
        Artifact(String channel,long sequence,long code,String version,String apkSha,String certSha,String sourceSha,long moduleRevision,int coreSchema,int runtimeSchema,String dependenciesSha){this.channel=channel;this.sequence=sequence;this.code=code;this.version=version;this.apkSha=apkSha;this.certSha=certSha;this.sourceSha=sourceSha;this.moduleRevision=moduleRevision;this.coreSchema=coreSchema;this.runtimeSchema=runtimeSchema;this.dependenciesSha=dependenciesSha;validate(this,LEGACY.equals(channel));}
        JSONObject json()throws JSONException{return new JSONObject().put("channel",channel).put("sequence",sequence).put("version_code",code).put("version_name",version).put("apk_sha256",apkSha).put("certificate_sha256",certSha).put("source_sha",sourceSha).put("modules_revision",moduleRevision).put("core_schema",coreSchema).put("runtime_schema",runtimeSchema).put("dependencies_sha256",dependenciesSha);}
        static Artifact parse(JSONObject j)throws JSONException{keys(j,"channel","sequence","version_code","version_name","apk_sha256","certificate_sha256","source_sha","modules_revision","core_schema","runtime_schema","dependencies_sha256");return new Artifact(j.getString("channel"),j.getLong("sequence"),j.getLong("version_code"),j.getString("version_name"),j.getString("apk_sha256"),j.getString("certificate_sha256"),j.getString("source_sha"),j.getLong("modules_revision"),j.getInt("core_schema"),j.getInt("runtime_schema"),j.getString("dependencies_sha256"));}
        boolean sameBinary(Artifact other){return other!=null&&code==other.code&&version.equals(other.version)&&apkSha.equals(other.apkSha)&&certSha.equals(other.certSha)&&sourceSha.equals(other.sourceSha)&&moduleRevision==other.moduleRevision&&coreSchema==other.coreSchema&&runtimeSchema==other.runtimeSchema&&dependenciesSha.equals(other.dependenciesSha);}
    }
    private final Map<String,Artifact> channels=new HashMap<>();private long globalSequence,globalCode;
    OtaExpressLedger(){}
    static OtaExpressLedger parse(String raw)throws JSONException{
        JSONObject root=new JSONObject(raw);int schema=root.getInt("schema");if(schema==1)keys(root,"schema","global_sequence","global_version_code","channels");else if(schema==SCHEMA)keys(root,"schema","global_sequence","global_version_code","high_water","channels");else throw new JSONException("Ledger schema");
        OtaExpressLedger out=new OtaExpressLedger();out.globalSequence=root.getLong("global_sequence");out.globalCode=root.getLong("global_version_code");JSONObject c=root.getJSONObject("channels");
        Iterator<String> it=c.keys();while(it.hasNext()){String name=it.next();if(!CHANNELS.contains(name))throw new JSONException("Channel");Artifact a=Artifact.parse(c.getJSONObject(name));if(!name.equals(a.channel))throw new JSONException("Channel identity");out.channels.put(name,a);}
        out.verifyState();if(schema==SCHEMA){JSONObject h=root.getJSONObject("high_water");keys(h,LEGACY,PREVIEW,OFFICIAL);for(String name:CHANNELS)if(h.getLong(name)!=out.highWater(name))throw new JSONException("Channel high-water");}return out;
    }
    synchronized boolean bootstrapLegacy(long code,String version,String cert,long modules){
        Artifact current=channels.get(LEGACY);Artifact next=new Artifact(LEGACY,0,code,version,"",cert,"",modules,1,1,"");
        if(current!=null){if(code<current.code)throw new IllegalArgumentException("Legacy downgrade");if(code==current.code){if(!version.equals(current.version)||!cert.equals(current.certSha))throw new IllegalArgumentException("Legacy conflict");return false;}}
        if(!channels.isEmpty()&&code<globalCode)throw new IllegalArgumentException("Global downgrade");channels.put(LEGACY,next);globalCode=Math.max(globalCode,code);return true;
    }
    synchronized boolean stagePreview(Artifact candidate){if(!PREVIEW.equals(candidate.channel))throw new IllegalArgumentException("Preview required");return stage(candidate);}
    synchronized boolean stageOfficial(Artifact candidate){if(!OFFICIAL.equals(candidate.channel))throw new IllegalArgumentException("Official required");Artifact preview=channels.get(PREVIEW);if(preview!=null&&preview.code==candidate.code&&!preview.sameBinary(candidate))throw new IllegalArgumentException("Channel artifact conflict");return stage(candidate);}
    private boolean stage(Artifact candidate){
        requireCandidate(candidate);Artifact existing=channels.get(candidate.channel);
        if(existing!=null&&candidate.sequence==existing.sequence){if(existing.sameBinary(candidate))return false;throw new IllegalArgumentException("Channel conflict");}
        if(existing!=null&&candidate.code==existing.code&&!existing.sameBinary(candidate))throw new IllegalArgumentException("Version artifact conflict");
        if(existing!=null&&candidate.sequence<existing.sequence)throw new IllegalArgumentException("Channel replay");
        if(candidate.code<globalCode)throw new IllegalArgumentException("Global downgrade");
        String cert=pinnedCertificate();if(!cert.isEmpty()&&!cert.equals(candidate.certSha))throw new IllegalArgumentException("Certificate change");
        channels.put(candidate.channel,candidate);globalSequence=Math.max(globalSequence,candidate.sequence);globalCode=Math.max(globalCode,candidate.code);return true;
    }
    synchronized boolean promoteOfficial(long sequence){
        Artifact preview=channels.get(PREVIEW);if(preview==null)throw new IllegalStateException("Preview absent");Artifact existing=channels.get(OFFICIAL);if(existing!=null&&sequence<=existing.sequence)throw new IllegalArgumentException("Official replay");
        Artifact official=new Artifact(OFFICIAL,sequence,preview.code,preview.version,preview.apkSha,preview.certSha,preview.sourceSha,preview.moduleRevision,preview.coreSchema,preview.runtimeSchema,preview.dependenciesSha);
        channels.put(OFFICIAL,official);globalSequence=Math.max(globalSequence,sequence);globalCode=Math.max(globalCode,official.code);return true;
    }
    synchronized Artifact channel(String name){return channels.get(name);}
    synchronized long highWater(String name){Artifact a=channels.get(name);return a==null?0:a.sequence;}
    synchronized long globalSequence(){return globalSequence;}
    synchronized long globalCode(){return globalCode;}
    synchronized String json(){try{JSONObject c=new JSONObject(),h=new JSONObject();for(String name:CHANNELS){Artifact a=channels.get(name);if(a!=null)c.put(name,a.json());h.put(name,highWater(name));}return new JSONObject().put("schema",SCHEMA).put("global_sequence",globalSequence).put("global_version_code",globalCode).put("high_water",h).put("channels",c).toString();}catch(JSONException e){throw new IllegalStateException(e);}}
    private String pinnedCertificate(){for(String n:Arrays.asList(OFFICIAL,PREVIEW,LEGACY)){Artifact a=channels.get(n);if(a!=null&&!a.certSha.isEmpty())return a.certSha;}return "";}
    private void verifyState(){long seq=0,code=0;String cert="";for(Artifact a:channels.values()){seq=Math.max(seq,a.sequence);code=Math.max(code,a.code);if(!a.certSha.isEmpty()){if(!cert.isEmpty()&&!cert.equals(a.certSha))throw new IllegalArgumentException("Certificate conflict");cert=a.certSha;}}if(seq!=globalSequence||code!=globalCode)throw new IllegalArgumentException("Invalid high-water");}
    private void requireCandidate(Artifact a){if(a.sequence<1||a.code<1||a.moduleRevision<0||a.coreSchema<1||a.runtimeSchema<1||!a.version.matches("[0-9]+\\.[0-9]+\\.[0-9]+(?:-[A-Za-z0-9][A-Za-z0-9.-]*)?")||!a.apkSha.matches("[a-f0-9]{64}")||!a.certSha.matches("[a-f0-9]{64}")||!a.sourceSha.matches("[a-f0-9]{40}")||!a.dependenciesSha.matches("[a-f0-9]{64}"))throw new IllegalArgumentException("Invalid artifact");}
    private static void validate(Artifact a,boolean legacy){if(!CHANNELS.contains(a.channel)||a.code<1||a.sequence<0||a.moduleRevision<0||a.coreSchema<1||a.runtimeSchema<1||a.version==null||a.certSha==null)throw new IllegalArgumentException("Invalid state");if(!legacy){if(a.sequence<1||!a.apkSha.matches("[a-f0-9]{64}")||!a.certSha.matches("[a-f0-9]{64}")||!a.sourceSha.matches("[a-f0-9]{40}")||!a.dependenciesSha.matches("[a-f0-9]{64}"))throw new IllegalArgumentException("Invalid channel state");}else if(!a.certSha.matches("[a-f0-9]{64}"))throw new IllegalArgumentException("Invalid legacy certificate");}
    static void keys(JSONObject o,String... names)throws JSONException{if(o.length()!=names.length)throw new JSONException("Unexpected fields");for(String n:names)if(!o.has(n))throw new JSONException("Missing "+n);}
}
