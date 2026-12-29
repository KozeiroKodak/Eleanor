package io.github.kozeirokodak.eleanor;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import androidx.annotation.NonNull;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Uses the authenticated gateway with provider credentials from
 * UniversalProviderManager. Personal NVIDIA NIM keys generate directly
 * against nvidia.com (no gateway, no Auth0); every other path is unchanged.
 */
final class OnlineEngine {
    static boolean enabled(SharedPreferences p){return p.getBoolean(OnlineMode.KEY,false);}
    static String provider(SharedPreferences p){return OnlineMode.provider(p.getString(OnlineMode.PROVIDER,"auto"));}
    static boolean eligible(String q,boolean standalone,boolean fresh){
        return standalone&&!fresh&&SearchPolicy.generalRemote(q)&&!SessionContext.unsafe(q)&&!VerificationPolicy.requiresEvidence(q);
    }
    static OnlineResearch.Result generate(Context c,String q,String language,BooleanSupplier stop){
        SharedPreferences p=OnlineResearch.prefs(c);
        if(!eligible(q,true,false)){OnlineMode.note(OnlineMode.ROUTING);return OnlineResearch.Result.fail("Online",OnlineMode.describe(OnlineMode.ROUTING));}
        // Chave pessoal NVIDIA (correção #261): geração direta sem gateway/Auth0.
        // Null quando não se aplica (provedor não é nim, sem chave pessoal ou
        // provedor desabilitado) — o caminho do gateway então ocorre como antes.
        OnlineResearch.Result direct=directNimGenerate(c,q,stop);
        if(direct!=null)return direct;
        if(!SupabaseSession.present(p)){OnlineMode.note(OnlineMode.AUTH);return OnlineResearch.Result.fail("Online",OnlineMode.describe(OnlineMode.AUTH));}
        if(!OnlineResearch.network(c,p)){OnlineMode.note(OnlineMode.CONNECTIVITY);return OnlineResearch.Result.fail("Online",OnlineMode.describe(OnlineMode.CONNECTIVITY));}
        final String provider = validateProvider(c, p, provider(p));
        BooleanSupplier cancelled=()->stop.getAsBoolean()||!enabled(p)||!provider.equals(provider(p));

        // Get credentials and selected model for the selected provider
        final JSONObject body = buildRequestBody(c, provider, q, language, p);

        OnlineResearch.Result parsed=OnlineMode.attempt(()->enabled(p),()->SupabaseSession.present(p)&&OnlineResearch.network(c,p),cancelled,()->
            parse(SupabaseSession.call(p,body,cancelled)));
        if(parsed!=null)return parsed;
        String code=OnlineMode.lastError().isEmpty()?OnlineMode.INVALID:OnlineMode.lastError();
        return OnlineResearch.Result.fail("Online",OnlineMode.describe(code));
    }
    static OnlineResearch.Result parse(JSONObject j){
        String text=j.optString("answer").trim(),model=j.optString("model"),provider=j.optString("provider");
        if(!"online".equals(j.optString("answer_kind"))||"auto".equals(provider)||!OnlineMode.provider(provider).equals(provider)||text.isEmpty()||text.length()>4000||!model.matches("[A-Za-z0-9][A-Za-z0-9_./:-]{0,120}")||j.has("sources")||j.has("evidence")||j.has("suggestions"))return null;
        return new OnlineResearch.Result(provider+" ("+model+") — online, não verificado",text,"","",true);
    }

    /**
     * Geração direta NVIDIA NIM com a chave pessoal do usuário (correção #261):
     * o /conect grava a chave no UniversalProviderManager e o motor online a usa
     * contra integrate.api.nvidia.com, sem gateway Supabase nem sessão Auth0.
     * Retorna null quando não se aplica (provedor selecionado não é nim, motor
     * desligado, provedor ausente/desabilitado no registro ou sem chave pessoal)
     * — nesse caso o fluxo do gateway permanece exatamente como antes.
     */
    private static OnlineResearch.Result directNimGenerate(Context c,String q,BooleanSupplier stop){
        final SharedPreferences p=OnlineResearch.prefs(c);
        if(!"nim".equals(provider(p))||!enabled(p))return null;
        final UniversalProviderManager.ProviderConfig pc;
        final UniversalProviderManager.ProviderCredentials creds;
        try{
            UniversalProviderManager mgr=new UniversalProviderManager(c);
            // Apply the signed OTA module before selecting engines or credentials.
            mgr.applyModuleConfig(new ModuleStore(c).config().providersModule);
            pc=mgr.findProvider("nim");
            creds=mgr.getCredentials("nim");
        }catch(Exception e){
            Log.w("OnlineEngine","direct NIM: registro/credenciais indisponíveis",e);
            return null;
        }
        if(pc==null||!pc.enabled)return null;
        String key=creds==null||creds.apiKey==null?"":creds.apiKey.trim();
        if(key.isEmpty())return null;
        String endpoint=pc.endpoint==null?"":pc.endpoint.trim();
        if(!nvidiaEndpoint(endpoint)){OnlineMode.note(OnlineMode.INVALID);return OnlineResearch.Result.fail("Online","endpoint do provedor nim inválido (exigido https em nvidia.com).");}
        String selected=p.getString("eleonor.model.nim","").trim();
        if(selected.isEmpty()&&pc.defaultModel!=null)selected=pc.defaultModel.trim();
        final String model=selected;
        if(!model.matches("[A-Za-z0-9][A-Za-z0-9_./:-]{0,120}")){
            OnlineMode.note(OnlineMode.INVALID);
            return OnlineResearch.Result.fail("Online","modelo NVIDIA não definido: selecione um modelo do provedor NVIDIA NIM no fluxo /models.");
        }
        if(!OnlineResearch.network(c,p)){OnlineMode.note(OnlineMode.CONNECTIVITY);return OnlineResearch.Result.fail("Online",OnlineMode.describe(OnlineMode.CONNECTIVITY));}
        BooleanSupplier cancelled=()->stop.getAsBoolean()||!enabled(p)||!"nim".equals(provider(p));
        OnlineResearch.Result parsed=OnlineMode.attempt(()->enabled(p),()->OnlineResearch.network(c,p),cancelled,
            ()->parseDirectNim(callNim(endpoint,key,model,q,cancelled),model));
        if(parsed!=null)return parsed;
        String code=OnlineMode.lastError().isEmpty()?OnlineMode.INVALID:OnlineMode.lastError();
        return OnlineResearch.Result.fail("Online",OnlineMode.describe(code));
    }

    /** Host https restrito a nvidia.com (anti-exfiltração; o binding credencial↔host é aplicado ao gravar a chave). */
    private static boolean nvidiaEndpoint(String endpoint){
        try{
            URL u=new URL(endpoint);
            if(!"https".equals(u.getProtocol()))return false;
            String host=u.getHost()==null?"":u.getHost().toLowerCase(Locale.ROOT);
            return host.equals("nvidia.com")||host.endsWith(".nvidia.com");
        }catch(Exception e){return false;}
    }

    /** POST OpenAI-compatible ao NVIDIA NIM com a chave pessoal; sem gateway, sem Auth0. */
    private static JSONObject callNim(String endpoint,String key,String model,String q,BooleanSupplier stop) throws Exception{
        HttpsURLConnection conn=(HttpsURLConnection)new URL(endpoint).openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(30000);
        conn.setInstanceFollowRedirects(false);
        conn.setDoOutput(true);
        conn.setRequestProperty("Authorization","Bearer "+key);
        conn.setRequestProperty("Content-Type","application/json");
        conn.setRequestProperty("Accept","application/json");
        JSONObject body=new JSONObject()
            .put("model",model)
            .put("stream",false)
            .put("messages",new JSONArray().put(new JSONObject().put("role","user").put("content",q)));
        byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);
        conn.setFixedLengthStreamingMode(bytes.length);
        try(OutputStream out=conn.getOutputStream()){out.write(bytes);}
        int status=conn.getResponseCode();
        InputStream stream=status>=200&&status<300?conn.getInputStream():conn.getErrorStream();
        ByteArrayOutputStream buffer=new ByteArrayOutputStream();
        if(stream!=null){
            byte[] chunk=new byte[4096];int read;int total=0;
            while((read=stream.read(chunk))>=0){
                if(stop.getAsBoolean())return null;
                total+=read;
                if(total>262144)throw new java.io.IOException("resposta excede o limite");
                buffer.write(chunk,0,read);
            }
        }
        if(status<200||status>=300)throw new java.io.IOException("HTTP "+status);
        return new JSONObject(buffer.toString("UTF-8"));
    }

    /** Valida a resposta OpenAI-compatible e devolve Result em paridade com parse() do gateway. */
    private static OnlineResearch.Result parseDirectNim(JSONObject j,String requestedModel){
        if(j==null)return null;
        try{
            JSONArray choices=j.optJSONArray("choices");
            if(choices==null||choices.length()==0)return null;
            JSONObject message=choices.getJSONObject(0).optJSONObject("message");
            String text=message==null?"":message.optString("content","").trim();
            if(text.isEmpty()||text.length()>4000)return null;
            String model=j.optString("model","").trim();
            if(!model.matches("[A-Za-z0-9][A-Za-z0-9_./:-]{0,120}"))model=requestedModel;
            return new OnlineResearch.Result("nim ("+model+") — online, não verificado",text,"","",true);
        }catch(Exception e){return null;}
    }

    /** Validates provider against UniversalProviderManager, falls back to "auto" if invalid */
    private static String validateProvider(Context c, SharedPreferences p, String provider) {
        if ("auto".equals(provider)) return "auto";
        try {
            UniversalProviderManager mgr = new UniversalProviderManager(c);
            List<UniversalProviderManager.ProviderConfig> providers = mgr.getAllProviders();
            for (UniversalProviderManager.ProviderConfig pc : providers) {
                if (pc.id.equals(provider) && pc.enabled) {
                    return provider;
                }
            }
        } catch (Exception e) {
            // Fall back to legacy behavior
        }
        return "auto";
    }

    @NonNull
    private static JSONObject buildRequestBody(Context c, String provider, String q, String language, SharedPreferences p) {
        try {
            UniversalProviderManager mgr = new UniversalProviderManager(c);
            // Apply the signed OTA module before selecting engines or credentials.
            mgr.applyModuleConfig(new ModuleStore(c).config().providersModule);

            // Get selected model for this provider
            String selectedModel = p.getString("eleonor.model." + provider, "");

            JSONObject b = new JSONObject()
                .put("mode", "online")
                .put("provider", provider)
                .put("query", q)
                .put("language", LanguagePolicy.orDefault(language));

            if (!selectedModel.isEmpty()) {
                b.put("model", selectedModel);
            }
            return b;
        } catch (Exception e) {
            // Ignore credential/JSON errors, fall back to env vars
            Log.w("OnlineEngine", "Failed to build request body for " + provider, e);
            try {
                JSONObject b = new JSONObject()
                    .put("mode", "online")
                    .put("provider", provider)
                    .put("query", q)
                    .put("language", LanguagePolicy.orDefault(language));
                String selectedModel = p.getString("eleonor.model." + provider, "");
                if (!selectedModel.isEmpty()) {
                    b.put("model", selectedModel);
                }
                return b;
            } catch (org.json.JSONException je) {
                Log.e("OnlineEngine", "Failed to create fallback body", je);
                return new JSONObject();
            }
        }
    }
}