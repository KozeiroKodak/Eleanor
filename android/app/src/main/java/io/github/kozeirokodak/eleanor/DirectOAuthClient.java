package io.github.kozeirokodak.eleanor;

import android.os.SystemClock;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

/** First-party code exchange only; authenticated resource operations go to the provider API. */
final class DirectOAuthClient {
    static final String EXCHANGE = "https://ilbhnyrcgjcljxzaxuvd.supabase.co/functions/v1/direct-oauth";
    private static final String GH = "https://api.github.com";
    private static final String SB = "https://api.supabase.com";
    private DirectOAuthClient() {}

    static final class Session {
        final String access, refresh;
        final long expires;
        Session(JSONObject v) throws JSONException {
            access = v.getString("access_token");
            refresh = v.getString("refresh_token");
            long seconds = v.getLong("expires_in");
            if (access.isEmpty() || refresh.isEmpty() || seconds <= 0 || seconds > 86400)
                throw new JSONException("Invalid provider session");
            expires = SystemClock.elapsedRealtime() + seconds * 1000;
        }
        boolean expired() { return SystemClock.elapsedRealtime() + 60000 >= expires; }
    }

    static final class Failure extends IOException {
        final int status;
        final String code;
        Failure(int status, String code) { super(code); this.status = status; this.code = code; }
    }

    static JSONObject body(String action, String provider) throws JSONException {
        return new JSONObject().put("action", action).put("provider", provider);
    }
    static JSONObject exchange(JSONObject body) throws Exception {
        return (JSONObject) http(EXCHANGE, "POST", null, body, true);
    }
    static Session refresh(String provider, Session current) throws Exception {
        return new Session(exchange(body("refresh",provider).put("refresh_token",current.refresh)));
    }
    static void revoke(String provider, Session session) throws Exception {
        JSONObject p = body("revoke",provider);
        if ("github".equals(provider)) p.put("access_token",session.access);
        else p.put("refresh_token",session.refresh);
        if (!exchange(p).optBoolean("ok")) throw new IOException("Revocation not confirmed");
    }

    private static Object http(String url, String method, String token, JSONObject payload, boolean relay) throws Exception {
        HttpsURLConnection c=(HttpsURLConnection)new URL(url).openConnection();
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(8000); c.setReadTimeout(20000);
        c.setRequestMethod(method); c.setRequestProperty("Accept","application/json");
        if (relay) c.setRequestProperty("apikey", ConnectorCatalog.SUPABASE_KEY);
        else {
            if (token==null || token.isEmpty()) throw new IOException("Missing provider token");
            c.setRequestProperty("Authorization","Bearer "+token);
        }
        if (url.startsWith(GH+"/")) {
            c.setRequestProperty("X-GitHub-Api-Version","2022-11-28");
            c.setRequestProperty("User-Agent","Eleanor-Direct-OAuth");
        }
        try {
            if(payload!=null){
                c.setRequestProperty("Content-Type","application/json");
                c.setDoOutput(true);
                byte[] bytes=payload.toString().getBytes(StandardCharsets.UTF_8);
                c.setFixedLengthStreamingMode(bytes.length);
                try(OutputStream out=c.getOutputStream()){out.write(bytes);}
            }
            int status=c.getResponseCode(); boolean ok=status>=200&&status<300;
            InputStream source=ok?c.getInputStream():c.getErrorStream();
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            if(source!=null)try(InputStream in=source){
                byte[] buffer=new byte[4096];int n;
                while((n=in.read(buffer))!=-1){if(out.size()+n>1024*1024)throw new IOException("Response too large");out.write(buffer,0,n);}
            }
            String raw=new String(out.toByteArray(),StandardCharsets.UTF_8);
            if(!ok){
                String code="PROVIDER_REQUEST_REJECTED";
                if(relay)try{String e=new JSONObject(raw).optString("error");if(e.matches("[A-Z_]{1,64}"))code=e;}catch(JSONException ignored){}
                throw new Failure(status,code);
            }
            Object parsed=new JSONTokener(raw).nextValue();
            if(relay&&(!(parsed instanceof JSONObject)||!((JSONObject)parsed).optBoolean("ok")))throw new IOException("Invalid relay response");
            return parsed;
        }finally{c.disconnect();}
    }
    private static JSONObject ok() throws JSONException {return new JSONObject().put("ok",true);}
    private static JSONArray pages(String path,String key,String token) throws Exception {
        JSONArray all=new JSONArray();
        for(int page=1;page<=10;page++){
            JSONObject response=(JSONObject)http(GH+path+"?per_page=100&page="+page,"GET",token,null,false);
            JSONArray rows=response.getJSONArray(key);
            for(int i=0;i<rows.length();i++)all.put(rows.getJSONObject(i));
            if(rows.length()<100)return all;
        }
        throw new Failure(422,"RESOURCE_LIMIT_EXCEEDED");
    }
    private static boolean safeRepo(String repo){
        return repo.matches("[A-Za-z0-9][A-Za-z0-9-]{0,38}/[A-Za-z0-9._-]{1,100}")&&!repo.contains("..")&&!repo.endsWith("/.");
    }
    static JSONObject resources(String provider,Session session,JSONObject request) throws Exception {
        String action=request.getString("action"), token=session.access;
        if("github".equals(provider)){
            if("github_installations".equals(action)){
                JSONArray rows=pages("/user/installations","installations",token), list=new JSONArray();
                for(int i=0;i<rows.length();i++){
                    JSONObject row=rows.getJSONObject(i);
                    long id=row.getLong("id");
                    if(id>0)list.put(new JSONObject().put("id",id).put("account",row.getJSONObject("account").getString("login")));
                }
                return ok().put("installations",list);
            }
            long installation=request.getLong("installation_id");
            if(installation<=0)throw new Failure(400,"INVALID_INSTALLATION");
            JSONArray repos=pages("/user/installations/"+installation+"/repositories","repositories",token), list=new JSONArray();
            boolean authorized=false;String repo=request.optString("repo");
            for(int i=0;i<repos.length();i++){
                JSONObject row=repos.getJSONObject(i);String full=row.getString("full_name");
                if(!safeRepo(full))continue;
                if(full.equals(repo))authorized=true;
                list.put(new JSONObject().put("full_name",full).put("private",row.optBoolean("private")));
            }
            if("github_repositories".equals(action))return ok().put("repositories",list);
            if(!authorized||!safeRepo(repo))throw new Failure(403,"REPOSITORY_NOT_AUTHORIZED");
            if("github_repo_info".equals(action)){
                JSONObject r=(JSONObject)http(GH+"/repos/"+repo,"GET",token,null,false);
                return ok().put("repo",r.getString("full_name")).put("private",r.optBoolean("private")).put("default_branch",r.optString("default_branch"));
            }
            if("github_list_issues".equals(action)){
                JSONArray rows=(JSONArray)http(GH+"/repos/"+repo+"/issues?state=open&per_page=20","GET",token,null,false),issues=new JSONArray();
                for(int i=0;i<rows.length();i++){JSONObject r=rows.getJSONObject(i);issues.put(new JSONObject().put("number",r.getInt("number")).put("title",r.getString("title")));}
                return ok().put("issues",issues);
            }
            if("github_create_issue".equals(action)){
                String title=request.getString("title").trim(),body=request.getString("body");
                if(!request.optBoolean("confirm")||title.isEmpty()||title.length()>120||body.length()>2000)throw new Failure(400,"CONFIRMATION_OR_PAYLOAD_REQUIRED");
                JSONObject r=(JSONObject)http(GH+"/repos/"+repo+"/issues","POST",token,new JSONObject().put("title",title).put("body",body),false);
                return ok().put("number",r.getInt("number"));
            }
        }else if("supabase".equals(provider)&&("supabase_projects".equals(action)||"supabase_project_info".equals(action))){
            JSONArray projects=(JSONArray)http(SB+"/v1/projects","GET",token,null,false), list=new JSONArray();
            JSONObject selected=null;
            for(int i=0;i<projects.length();i++){
                JSONObject p=projects.getJSONObject(i);
                String ref=p.optString("ref",p.optString("id"));
                if(!ref.matches("[a-z0-9]{20}"))continue;
                JSONObject safe=new JSONObject().put("ref",ref).put("name",p.optString("name")).put("status",p.optString("status")).put("region",p.optString("region"));
                list.put(safe);if(ref.equals(request.optString("project_ref")))selected=safe;
            }
            if("supabase_projects".equals(action))return ok().put("projects",list);
            if(selected==null)throw new Failure(403,"PROJECT_NOT_AUTHORIZED");
            return ok().put("project",selected);
        }
        throw new Failure(400,"UNKNOWN_ACTION");
    }
}
