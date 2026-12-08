package io.github.kozeirokodak.eleanor;

import android.content.Context;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Local provider catalog imported by the owner. Credentials are deliberately not accepted or persisted here. */
final class ApiCatalog {
    static final String FILE="api_catalog.json";
    static final class Entry {
        final String name,endpoint,method,auth,authHeader,model,format,responsePath;
        Entry(String n,String e,String m,String a,String h,String mo,String f,String r){name=n;endpoint=e;method=m;auth=a;authHeader=h;model=mo;format=f;responsePath=r;}
    }
    static List<Entry> importCsv(Context c,InputStream in)throws Exception{
        BufferedReader br=new BufferedReader(new InputStreamReader(in,StandardCharsets.UTF_8));
        String header=br.readLine();if(header==null)throw new IOException("CSV vazio");
        List<String> cols=parse(header);Map<String,Integer> map=new HashMap<>();
        for(int i=0;i<cols.size();i++)map.put(cols.get(i).trim().toLowerCase(Locale.ROOT),i);
        String[] required={"name","endpoint"};for(String x:required)if(!map.containsKey(x))throw new IOException("Coluna obrigatória: "+x);
        JSONArray out=new JSONArray();String line;int count=0;
        while((line=br.readLine())!=null){if(line.trim().isEmpty())continue;List<String> v=parse(line);
            String name=get(v,map,"name"),endpoint=get(v,map,"endpoint");
            if(name.isEmpty()||name.length()>80)throw new IOException("Nome inválido na linha "+(count+2));
            android.net.Uri u=android.net.Uri.parse(endpoint);
            if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null)throw new IOException("Endpoint HTTPS inválido: "+name);
            JSONObject j=new JSONObject().put("name",name).put("endpoint",endpoint)
                .put("method",def(get(v,map,"method"),"POST").toUpperCase(Locale.ROOT))
                .put("auth",def(get(v,map,"auth"),"bearer"))
                .put("auth_header",def(get(v,map,"auth_header"),"Authorization"))
                .put("model",get(v,map,"model")).put("format",def(get(v,map,"format"),"custom"))
                .put("response_path",def(get(v,map,"response_path"),"choices.0.message.content"));
            // Never import secrets/tokens from CSV, even if a source file happens to contain them.
            out.put(j);if(++count>500)throw new IOException("Máximo de 500 APIs por catálogo");
        }
        try(FileOutputStream f=c.openFileOutput(FILE,Context.MODE_PRIVATE)){f.write(out.toString().getBytes(StandardCharsets.UTF_8));}
        return load(c);
    }
    static List<Entry> load(Context c)throws Exception{
        File f=new File(c.getFilesDir(),FILE);if(!f.exists())return Collections.emptyList();
        byte[] b=new byte[(int)f.length()];try(FileInputStream in=new FileInputStream(f)){int o=0,n;while(o<b.length&&(n=in.read(b,o,b.length-o))>0)o+=n;}
        JSONArray a=new JSONArray(new String(b,StandardCharsets.UTF_8));List<Entry> out=new ArrayList<>();
        for(int i=0;i<a.length();i++){JSONObject j=a.getJSONObject(i);out.add(new Entry(j.getString("name"),j.getString("endpoint"),j.getString("method"),j.getString("auth"),j.getString("auth_header"),j.optString("model"),j.optString("format"),j.optString("response_path")));}
        return out;
    }
    private static String def(String s,String d){return s==null||s.trim().isEmpty()?d:s.trim();}
    private static String get(List<String> v,Map<String,Integer> m,String k){Integer i=m.get(k);return i==null||i>=v.size()?"":v.get(i).trim();}
    private static List<String> parse(String s)throws IOException{List<String> out=new ArrayList<>();StringBuilder b=new StringBuilder();boolean q=false;for(int i=0;i<s.length();i++){char ch=s.charAt(i);if(ch=='"'){if(q&&i+1<s.length()&&s.charAt(i+1)=='"'){b.append('"');i++;}else q=!q;}else if(ch==','&&!q){out.add(b.toString());b.setLength(0);}else b.append(ch);}if(q)throw new IOException("Aspas CSV não fechadas");out.add(b.toString());return out;}
}
