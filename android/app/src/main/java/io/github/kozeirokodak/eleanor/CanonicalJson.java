package io.github.kozeirokodak.eleanor;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;
final class CanonicalJson {
    private CanonicalJson(){}
    static String text(Object value)throws JSONException{
        if(value==null||value==JSONObject.NULL)return "null";if(value instanceof String)return JSONObject.quote((String)value);if(value instanceof Boolean)return value.toString();if(value instanceof Number)return JSONObject.numberToString((Number)value);
        if(value instanceof JSONArray){JSONArray a=(JSONArray)value;StringBuilder out=new StringBuilder("[");for(int i=0;i<a.length();i++){if(i>0)out.append(',');out.append(text(a.get(i)));}return out.append(']').toString();}
        if(value instanceof JSONObject){JSONObject o=(JSONObject)value;ArrayList<String> keys=new ArrayList<>();Iterator<String> it=o.keys();while(it.hasNext())keys.add(it.next());Collections.sort(keys);StringBuilder out=new StringBuilder("{");for(int i=0;i<keys.size();i++){if(i>0)out.append(',');String k=keys.get(i);out.append(JSONObject.quote(k)).append(':').append(text(o.get(k)));}return out.append('}').toString();}
        throw new JSONException("Canonical JSON type");
    }
    static String sha256(Object value)throws Exception{byte[] digest=MessageDigest.getInstance("SHA-256").digest(text(value).getBytes(StandardCharsets.UTF_8));StringBuilder out=new StringBuilder();for(byte b:digest)out.append(String.format(Locale.ROOT,"%02x",b));return out.toString();}
}
