package io.github.kozeirokodak.eleanor;
import android.content.SharedPreferences;
import java.io.*;
import java.net.*;
import javax.net.ssl.HttpsURLConnection;
import java.nio.charset.StandardCharsets;
import org.json.*;
import java.util.function.BooleanSupplier;
final class SupabaseSession {
    static final String BASE="https://ilbhnyrcgjcljxzaxuvd.supabase.co";
    static final class HttpError extends IOException{
        final int code;final String reason,attempts;
        HttpError(int code,String reason){this(code,reason,"");}
        HttpError(int code,String reason,String attempts){super("HTTP "+code);this.code=code;this.reason=reason;this.attempts=attempts;}
    }
    private static JSONObject request(String path,JSONObject body,String token,BooleanSupplier cancel)throws Exception{
        if(cancel.getAsBoolean())throw new InterruptedIOException("Cancelado");
        HttpsURLConnection c=(HttpsURLConnection)new URL(BASE+path).openConnection();
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(5000);c.setReadTimeout(path.startsWith("/functions/")?32000:12000);c.setUseCaches(false);c.setRequestMethod("POST");
        c.setRequestProperty("apikey",ConnectorCatalog.SUPABASE_KEY);c.setRequestProperty("Content-Type","application/json");c.setRequestProperty("Accept","application/json");
        if(!token.isEmpty())c.setRequestProperty("Authorization","Bearer "+token);
        c.setDoOutput(true);byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);c.setFixedLengthStreamingMode(bytes.length);
        try{
            try(OutputStream os=c.getOutputStream()){os.write(bytes);}
            int status=c.getResponseCode();InputStream stream=status>=200&&status<300?c.getInputStream():c.getErrorStream();
            if(stream==null)throw new HttpError(status,"");
            JSONObject json;
            try(InputStream in=stream;ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] b=new byte[4096];int n;long end=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(35);
                while((n=in.read(b))!=-1){if(cancel.getAsBoolean()||System.nanoTime()>end||out.size()+n>262144)throw new InterruptedIOException("Limite da resposta");out.write(b,0,n);}
                json=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
            }
            if(status<200||status>=300){String reason=json.optString("error_code",json.optString("error"));throw new HttpError(status,reason.matches("[a-zA-Z0-9_]{1,80}")?reason:"",attemptSummary(json));}
            return json;
        }finally{c.disconnect();}
    }
    static boolean present(SharedPreferences prefs){return prefs.contains("supabase.session.cipher");}
    private static JSONObject stored(SharedPreferences p)throws Exception{String s=PluginSecrets.load(p);return s.isEmpty()?null:new JSONObject(s);}
    private static JSONObject store(SharedPreferences p,JSONObject j)throws Exception{
        String token=j.getString("access_token"),refresh=j.getString("refresh_token");
        if(!token.matches("[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+")||refresh.isEmpty()||refresh.length()>4096)throw new IOException("Sessão inválida");
        long expires=j.optLong("expires_at",System.currentTimeMillis()/1000+Math.max(0,j.optLong("expires_in",0)));
        JSONObject save=new JSONObject().put("access_token",token).put("refresh_token",refresh).put("expires_at",expires);
        PluginSecrets.save(p,save.toString());return save;
    }
    static synchronized void login(SharedPreferences p,String email,String password,BooleanSupplier cancel)throws Exception{
        JSONObject j=request("/auth/v1/token?grant_type=password",new JSONObject().put("email",email).put("password",password),"",cancel);
        if(cancel.getAsBoolean())throw new InterruptedIOException("Cancelado");
        verifiedUntil=0;store(p,j);
    }
    private static volatile long verifiedUntil;
    static String status(SharedPreferences p){
        if(!present(p))return "Entre com seu usuário autorizado do Supabase Eleonor.";
        return android.os.SystemClock.elapsedRealtime()<verifiedUntil
            ?"Supabase: acesso confirmado nos últimos 5 minutos."
            :"Sessão salva. A próxima conexão verificará o acesso automaticamente.";
    }
    private static JSONObject renew(SharedPreferences p,JSONObject j,BooleanSupplier cancel)throws Exception{
        if(cancel.getAsBoolean())throw new InterruptedIOException("Cancelado");
        verifiedUntil=0;
        try{
            // Once dispatched, persist the rotated token even if the caller leaves the screen.
            return store(p,request("/auth/v1/token?grant_type=refresh_token",
                new JSONObject().put("refresh_token",j.getString("refresh_token")),"",()->false));
        }catch(HttpError e){
            if(AuthSessionPolicy.revoked(e.code,e.reason))PluginSecrets.clear(p);
            if(e.code==400||e.code==401||e.code==403)throw new HttpError(401,"AUTH_REQUIRED");
            throw e;
        }
    }
    static synchronized JSONObject call(SharedPreferences p,JSONObject body,BooleanSupplier cancel)throws Exception{
        JSONObject j=stored(p);
        if(j==null)throw new HttpError(401,"AUTH_REQUIRED");
        boolean refreshed=AuthSessionPolicy.refreshDue(j.optLong("expires_at"),System.currentTimeMillis()/1000);
        if(refreshed)j=renew(p,j,cancel);
        for(;;){
            try{
                JSONObject result=request("/functions/v1/gemini-chat",body,j.getString("access_token"),cancel);
                verifiedUntil=android.os.SystemClock.elapsedRealtime()+300000L;
                return result;
            }catch(HttpError e){
                if(e.code==401||e.code==403)verifiedUntil=0;
                if(!AuthSessionPolicy.retry(e.code,refreshed))throw e;
                j=renew(p,j,cancel);
                refreshed=true;
            }
        }
    }
    static synchronized boolean logout(SharedPreferences p){verifiedUntil=0;return PluginSecrets.clear(p);}
    static String attemptSummary(JSONObject j){
        JSONArray a=j.optJSONArray("attempts");if(a==null||a.length()==0)return "";
        StringBuilder b=new StringBuilder("\nTentativas:");
        for(int i=0;i<Math.min(8,a.length());i++){
            JSONObject v=a.optJSONObject(i);if(v==null)continue;
            String model=v.optString("model");int status=v.optInt("status");
            if(model.matches("gemini-[A-Za-z0-9.-]{1,60}")&&status>=100&&status<=599)b.append("\n").append(model).append(": HTTP ").append(status);
        }
        return b.toString();
    }
    static String describe(Exception e){
        if(e instanceof HttpError){HttpError h=(HttpError)e;
            if("OWNER_SETUP_REQUIRED".equals(h.reason))return "Configure o proprietário no Supabase da Eleanor.";
            if("GEMINI_SETUP_REQUIRED".equals(h.reason))return "Configure a chave Gemini no Supabase.";
            if("GENERAL_QUERY_REQUIRES_SOURCE_OR_LOCAL".equals(h.reason))return "Essa pergunta precisa de fonte atualizada ou processamento local; não será enviada à geração geral.";
            if("NO_GROUNDED_RESULT".equals(h.reason))return "Gemini não retornou fontes e evidências de pesquisa.";
            if(h.code==401)return "Sessão ausente, inválida ou expirada. Entre no Supabase.";
            if(h.code==403)return "Acesso negado: somente o proprietário autorizado.";
            if("GEMINI_FREE_LIMIT".equals(h.reason))return "Limite gratuito Gemini atingido."+h.attempts;
            if("FREE_SEARCH_MODEL_UNAVAILABLE".equals(h.reason))return "Modelo gratuito de pesquisa Google indisponível neste projeto. A geração de texto pode funcionar separadamente.";
            if(h.code==429)return "Cota ou limite Gemini atingido.";
            return "Gateway: HTTP "+h.code+(h.reason.isEmpty()?"":" ("+h.reason+")")+"."+h.attempts;
        }
        return OnlineResearch.error(e);
    }
}
