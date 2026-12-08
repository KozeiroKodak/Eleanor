package io.github.kozeirokodak.eleanor;
import org.json.*;import java.util.*;
/** Signed OTA rules for interpreting API catalog files. No executable code or credentials. */
final class ApiImportSpec{
 static final class Schema{
  final String id,nameColumn,endpointColumn,methodColumn,format,auth,authHeader,responsePath;final boolean appendHost,skipInvalid;final Set<String> required;
  Schema(JSONObject o)throws JSONException{
   keys(o,"id","required","name_column","endpoint_column","method_column","format","auth","auth_header","response_path","append_host","skip_invalid");
   id=str(o,"id",1,40);nameColumn=str(o,"name_column",1,64);endpointColumn=str(o,"endpoint_column",1,64);methodColumn=o.optString("method_column","");
   format=str(o,"format",1,32);auth=str(o,"auth",1,32);authHeader=str(o,"auth_header",1,64);responsePath=str(o,"response_path",1,128);
   appendHost=o.getBoolean("append_host");skipInvalid=o.getBoolean("skip_invalid");
   JSONArray a=o.getJSONArray("required");if(a.length()<2||a.length()>12)throw new JSONException("required inválido");
   LinkedHashSet<String> r=new LinkedHashSet<>();for(int i=0;i<a.length();i++){String x=a.getString(i).trim().toLowerCase(Locale.ROOT);if(x.isEmpty()||!r.add(x))throw new JSONException("required duplicado");}required=Collections.unmodifiableSet(r);
   if(!required.contains(endpointColumn.toLowerCase(Locale.ROOT)))throw new JSONException("endpoint_column ausente de required");
   for(String x:required)if(Arrays.asList("key","api_key","token","password","secret","senha").contains(x))throw new JSONException("Credenciais não são permitidas no esquema");
  }
 }
 final int version,maxEntries;final List<Schema> schemas;
 ApiImportSpec(JSONObject o)throws JSONException{
  keys(o,"version","max_entries","schemas");version=integer(o,"version",1,2100000000);maxEntries=integer(o,"max_entries",1,2000);
  JSONArray a=o.getJSONArray("schemas");if(a.length()<1||a.length()>24)throw new JSONException("schemas inválidos");
  ArrayList<Schema> s=new ArrayList<>();HashSet<String> ids=new HashSet<>();for(int i=0;i<a.length();i++){Schema x=new Schema(a.getJSONObject(i));if(!ids.add(x.id))throw new JSONException("schema duplicado");s.add(x);}schemas=Collections.unmodifiableList(s);
 }
 static ApiImportSpec defaults(){try{return new ApiImportSpec(new JSONObject(DEFAULT));}catch(Exception e){throw new IllegalStateException(e);}}
 Schema match(Set<String> headers){for(Schema s:schemas)if(headers.containsAll(s.required))return s;return null;}
 private static void keys(JSONObject o,String... n)throws JSONException{if(o.length()!=n.length)throw new JSONException("Campos api_import inesperados");for(String x:n)if(!o.has(x))throw new JSONException("Campo api_import ausente: "+x);}
 private static int integer(JSONObject o,String k,int a,int b)throws JSONException{Object x=o.get(k);if(!(x instanceof Integer||x instanceof Long))throw new JSONException("Inteiro api_import inválido");long n=((Number)x).longValue();if(n<a||n>b)throw new JSONException("Limite api_import: "+k);return(int)n;}
 private static String str(JSONObject o,String k,int a,int b)throws JSONException{String s=o.getString(k).trim();if(s.length()<a||s.length()>b||s.indexOf('\0')>=0)throw new JSONException("Texto api_import inválido: "+k);return s;}
 private static final String DEFAULT="{\"version\":1,\"max_entries\":500,\"schemas\":[{\"id\":\"provider\",\"required\":[\"name\",\"endpoint\"],\"name_column\":\"name\",\"endpoint_column\":\"endpoint\",\"method_column\":\"method\",\"format\":\"custom\",\"auth\":\"bearer\",\"auth_header\":\"Authorization\",\"response_path\":\"choices.0.message.content\",\"append_host\":false,\"skip_invalid\":false},{\"id\":\"finder\",\"required\":[\"tipo\",\"valor\"],\"name_column\":\"tipo\",\"endpoint_column\":\"valor\",\"method_column\":\"metodo\",\"format\":\"custom\",\"auth\":\"bearer\",\"auth_header\":\"Authorization\",\"response_path\":\"choices.0.message.content\",\"append_host\":true,\"skip_invalid\":true}]}";
}