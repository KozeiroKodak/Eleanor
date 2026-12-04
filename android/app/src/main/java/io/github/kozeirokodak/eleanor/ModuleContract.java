package io.github.kozeirokodak.eleanor;
import java.util.*;
import org.json.*;
/** Declarative, non-executable compatibility contract inside the signed module payload. */
final class ModuleContract {
    static final long MAX_VALIDITY_MS=7L*86400000;
    final long issuedAt,expiresAt,baseRevision;final Map<String,String> hashes;
    ModuleContract(JSONObject root,ModuleConfig config)throws Exception{
        OtaExpressLedger.keys(root,"issued_at_epoch","expires_at_epoch","base_revision","modules");issuedAt=root.getLong("issued_at_epoch");expiresAt=root.getLong("expires_at_epoch");baseRevision=root.getLong("base_revision");
        if(issuedAt<1||expiresAt<=issuedAt||expiresAt-issuedAt>MAX_VALIDITY_MS||baseRevision<0||baseRevision>=config.revision)throw new JSONException("Module contract window");
        JSONObject actual=config.data.getJSONObject("modules"),entries=root.getJSONObject("modules");Set<String> ids=names(actual);if(!ids.equals(names(entries)))throw new JSONException("Module contract set");HashMap<String,String> found=new HashMap<>();
        for(String id:ids){JSONObject e=entries.getJSONObject(id);OtaExpressLedger.keys(e,"sha256","depends");String sha=e.getString("sha256");if(!sha.matches("[a-f0-9]{64}")||!sha.equals(CanonicalJson.sha256(actual.getJSONObject(id))))throw new JSONException("Module hash "+id);JSONObject deps=e.getJSONObject("depends");for(String dep:names(deps)){if(dep.equals(id)||!ids.contains(dep))throw new JSONException("Module dependency "+id);Object required=deps.get(dep);if(!(required instanceof Integer||required instanceof Long)||((Number)required).longValue()<0||((Number)required).longValue()>config.version(dep))throw new JSONException("Module dependency version "+id);}found.put(id,sha);}
        hashes=Collections.unmodifiableMap(found);rejectCycles(entries,ids);
    }
    void requireFresh(long now)throws JSONException{if(issuedAt>now+300000||expiresAt<=now)throw new JSONException("Module contract expired");}
    private static Set<String> names(JSONObject o){HashSet<String> out=new HashSet<>();Iterator<String> it=o.keys();while(it.hasNext())out.add(it.next());return out;}
    private static void rejectCycles(JSONObject entries,Set<String> ids)throws JSONException{for(String start:ids)visit(start,entries,new HashSet<>(),new HashSet<>());}
    private static void visit(String id,JSONObject entries,Set<String> active,Set<String> done)throws JSONException{if(done.contains(id))return;if(!active.add(id))throw new JSONException("Module dependency cycle");JSONObject deps=entries.getJSONObject(id).getJSONObject("depends");for(String dep:names(deps))visit(dep,entries,active,done);active.remove(id);done.add(id);}
}
