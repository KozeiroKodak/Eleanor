package io.github.kozeirokodak.eleanor;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.JSONObject;
import javax.net.ssl.HttpsURLConnection;

/** Read-only, explicitly invoked adapters. No model data or user secrets sent. */
final class ConnectorCatalog {
    static final String SUPABASE_KEY="sb_publishable_D1jToIHuWpR_UPy2BBe2Ow_Rh1oNnFu";
    interface Adapter {
        String id();
        String name();
        String target();
        String description();
        ProbeResult probe(IntegrationSpec spec) throws Exception;
    }
    static final class ProbeResult {
        final boolean ok;
        final String message;
        ProbeResult(boolean ok,String message){this.ok=ok;this.message=message;}
    }
    static final class HttpAdapter implements Adapter {
        private final String id,name,target,description,url;
        HttpAdapter(String id,String name,String target,String description,String url){
            this.id=id;this.name=name;this.target=target;this.description=description;this.url=url;
        }
        public String id(){return id;} public String name(){return name;}
        public String target(){return target;} public String description(){return description;}
        public ProbeResult probe(IntegrationSpec spec)throws Exception{
            HttpsURLConnection c=(HttpsURLConnection)new URL(url).openConnection();
            c.setInstanceFollowRedirects(false);c.setUseCaches(false);c.setConnectTimeout(spec.connectMs);c.setReadTimeout(spec.readMs);
            c.setRequestMethod("GET");c.setRequestProperty("Accept","application/json");
            if("supabase".equals(id))c.setRequestProperty("apikey",SUPABASE_KEY);
            else if("github".equals(id)){c.setRequestProperty("User-Agent","Eleanor-Android/0.1");c.setRequestProperty("X-GitHub-Api-Version","2022-11-28");}
            try{
                int status=c.getResponseCode();
                String remaining=c.getHeaderField("X-RateLimit-Remaining");
                String reset=c.getHeaderField("X-RateLimit-Reset");
                if(status!=200)return interpret(id,status,"",remaining,reset);
                try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                    byte[] b=new byte[2048];int n;while((n=in.read(b))!=-1){if(out.size()+n>65536)throw new IOException("Limite da resposta");out.write(b,0,n);}
                    return interpret(id,status,new String(out.toByteArray(),StandardCharsets.UTF_8),remaining,reset);
                }
            }finally{c.disconnect();}
        }
    }
    private static final List<Adapter> AVAILABLE=Collections.unmodifiableList(Arrays.asList(
        new HttpAdapter("supabase","Supabase","Eleonor · ilbhnyrcgjcljxzaxuvd","Saúde pública ou acesso autenticado (Auth0 Third-Party Auth) ao eleonor_memory com escrita confirmada.","https://ilbhnyrcgjcljxzaxuvd.supabase.co/auth/v1/health"),
        new HttpAdapter("github","GitHub","KozeiroKodak/Eleanor","Consulta pública ou acesso privado (Auth0 Token Vault via servidor) com leitura e criação de issues confirmada.","https://api.github.com/repos/KozeiroKodak/Eleanor")
    ));
    static ProbeResult invokeAuthenticated(android.content.SharedPreferences authPrefs,
                                           ConnectorActionPolicy.Action action,
                                           String repo, String title, String body,
                                           boolean confirmed,
                                           java.util.function.BooleanSupplier cancel) throws Exception {
        String invalid = ConnectorActionPolicy.validate(action, repo, title, body, confirmed);
        if (!invalid.isEmpty()) return new ProbeResult(false, invalid);
        JSONObject payload = new JSONObject().put("action", action.id);
        if (action == ConnectorActionPolicy.Action.GITHUB_REPO_INFO
                || action == ConnectorActionPolicy.Action.GITHUB_LIST_ISSUES
                || action == ConnectorActionPolicy.Action.GITHUB_CREATE_ISSUE) {
            payload.put("repo", repo.trim());
        }
        if (action == ConnectorActionPolicy.Action.GITHUB_CREATE_ISSUE) {
            payload.put("title", title.trim()).put("body", body == null ? "" : body.trim()).put("confirm", confirmed);
        } else if (action == ConnectorActionPolicy.Action.SUPABASE_APPEND_NOTE) {
            payload.put("note", body.trim()).put("confirm", confirmed);
        }
        JSONObject reply = SupabaseSession.callFunction(authPrefs, SupabaseSession.CONNECTOR_PROXY_PATH, payload, cancel);
        return new ProbeResult(reply.optBoolean("ok", false), reply.optString("summary", "Operação concluída."));
    }
    static List<Adapter> available(){return AVAILABLE;}
    static List<Adapter> available(IntegrationSpec spec){List<Adapter> result=new ArrayList<>();for(String id:spec.connectors)for(Adapter a:AVAILABLE)if(id.equals(a.id()))result.add(a);return Collections.unmodifiableList(result);}
    static ProbeResult interpret(String id,int status,String body){return interpret(id,status,body,null,null);}
    static ProbeResult interpret(String id,int status,String body,String remaining,String reset){
        if(status==401)return new ProbeResult(false,"HTTP 401 — credencial inválida ou autenticação exigida.");
        if(status==403){
            if("github".equals(id)&&"0".equals(remaining))return new ProbeResult(false,"HTTP 403 — limite da API GitHub atingido (60/hora sem login). Tente mais tarde.");
            return new ProbeResult(false,"HTTP 403 — acesso negado ou limite da API.");
        }
        if(status==404)return new ProbeResult(false,"HTTP 404 — projeto ou repositório não encontrado.");
        if(status==429)return new ProbeResult(false,"HTTP 429 — limite de requisições; tente mais tarde.");
        if(status>=300&&status<400)return new ProbeResult(false,"Redirecionamento rejeitado por segurança.");
        if(status!=200)return new ProbeResult(false,"Falha HTTP "+status+".");
        try{
            JSONObject j=new JSONObject(body);
            if("supabase".equals(id)&&"GoTrue".equals(j.optString("name"))&&!j.optString("version").isEmpty())
                return new ProbeResult(true,"API pública acessível; esta verificação não testa sessão de usuário.");
            if("github".equals(id)&&"KozeiroKodak/Eleanor".equals(j.optString("full_name"))&&j.has("private")&&!j.optBoolean("private",true))
                return new ProbeResult(true,"Repositório público acessível; usuário não autenticado.");
        }catch(Exception ignored){}
        return new ProbeResult(false,"Resposta da API inesperada; conexão não verificada.");
    }
    static String error(Exception e){
        if(e instanceof SocketTimeoutException)return "Tempo limite de conexão.";
        if(e instanceof UnknownHostException)return "Servidor não localizado; verifique a internet.";
        if(e instanceof javax.net.ssl.SSLException)return "Falha TLS; conexão segura não estabelecida.";
        if(e instanceof IOException)return "Falha de rede ou resposta inválida.";
        return "Não foi possível verificar o conector.";
    }
}
