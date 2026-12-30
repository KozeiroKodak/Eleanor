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
 * UniversalProviderManager. Personal provider keys generate directly against
 * the selected provider (no gateway, no Auth0); every other path is unchanged.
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
        // Chave pessoal do usuário (correção #261, escopo global): geração direta
        // com o provedor selecionado, sem gateway/Auth0. Null quando não se aplica
        // (auto, sem chave pessoal, provedor ausente/desabilitado ou protocolo sem
        // suporte) — o caminho do gateway então ocorre como antes.
        OnlineResearch.Result direct=directProviderGenerate(c,q,stop);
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
     * Geração direta com a chave pessoal do usuário (correção #261, escopo global):
     * o /conect grava a chave no UniversalProviderManager e o motor online a usa
     * direto contra o provedor selecionado — sem gateway Supabase nem sessão Auth0.
     * Protocolos suportados: "openai-compatible" (chat/completions: OpenRouter,
     * Groq, NVIDIA NIM, ...) e "gemini" (generateContent). Retorna null quando não
     * se aplica (provedor auto, motor desligado, provedor ausente/desabilitado no
     * registro, protocolo sem suporte ou sem chave pessoal) — nesse caso o fluxo do
     * gateway permanece exatamente como antes.
     */
    private static OnlineResearch.Result directProviderGenerate(Context c,String q,BooleanSupplier stop){
        final SharedPreferences p=OnlineResearch.prefs(c);
        final String selected=provider(p);
        if("auto".equals(selected)||!enabled(p))return null;
        final UniversalProviderManager.ProviderConfig pc;
        final UniversalProviderManager.ProviderCredentials creds;
        try{
            UniversalProviderManager mgr=new UniversalProviderManager(c);
            // Apply the signed OTA module before selecting engines or credentials.
            mgr.applyModuleConfig(new ModuleStore(c).config().providersModule);
            pc=mgr.findProvider(selected);
            creds=mgr.getCredentials(selected);
        }catch(Exception e){
            Log.w("OnlineEngine","direct generation: registro/credenciais indisponíveis",e);
            return null;
        }
        if(pc==null||!pc.enabled)return null;
        final String type=pc.type==null?"":pc.type;
        if(!"openai-compatible".equals(type)&&!"gemini".equals(type))return null;
        String key=creds==null||creds.apiKey==null?"":creds.apiKey.trim();
        if(key.isEmpty())return null;
        String endpoint=pc.endpoint==null?"":pc.endpoint.trim();
        if(!trustedEndpoint(selected,endpoint)){OnlineMode.note(OnlineMode.INVALID);return OnlineResearch.Result.fail("Online","endpoint do provedor "+selected+" inválido (exigido https no host oficial do template).");}
        String preferred=p.getString("eleonor.model."+selected,"").trim();
        if(preferred.isEmpty()&&pc.defaultModel!=null)preferred=pc.defaultModel.trim();
        final String model=preferred;
        if(!model.matches("[A-Za-z0-9][A-Za-z0-9_./:-]{0,120}")){
            OnlineMode.note(OnlineMode.INVALID);
            return OnlineResearch.Result.fail("Online","modelo do provedor "+selected+" não definido: selecione um modelo no fluxo /models.");
        }
        if(!OnlineResearch.network(c,p)){OnlineMode.note(OnlineMode.CONNECTIVITY);return OnlineResearch.Result.fail("Online",OnlineMode.describe(OnlineMode.CONNECTIVITY));}
        BooleanSupplier cancelled=()->stop.getAsBoolean()||!enabled(p)||!selected.equals(provider(p));
        OnlineResearch.Result parsed=OnlineMode.attempt(()->enabled(p),()->OnlineResearch.network(c,p),cancelled,
            ()->parseDirect(callDirect(pc,type,endpoint,key,model,q,cancelled),type,selected,model));
        if(parsed!=null)return parsed;
        String code=OnlineMode.lastError().isEmpty()?OnlineMode.INVALID:OnlineMode.lastError();
        return OnlineResearch.Result.fail("Online",OnlineMode.describe(code));
    }

    /** Host https do template oficial do provedor (anti-exfiltração; o binding credencial↔host já é aplicado ao gravar a chave). */
    private static boolean trustedEndpoint(String providerId,String endpoint){
        try{
            URL u=new URL(endpoint);
            if(!"https".equals(u.getProtocol()))return false;
            String host=u.getHost()==null?"":u.getHost().toLowerCase(Locale.ROOT);
            for(UniversalProviderManager.ProviderTemplate t:UniversalProviderManager.getProviderTemplates()){
                if(!t.id.equals(providerId))continue;
                URL official=new URL(t.endpoint);
                String officialHost=official.getHost()==null?"":official.getHost().toLowerCase(Locale.ROOT);
                return host.equals(officialHost);
            }
            return false;
        }catch(Exception e){return false;}
    }

    /** POST direto ao provedor com a chave pessoal; URL/cabeçalhos/corpo conforme o protocolo do registro (sem gateway, sem Auth0). */
    private static JSONObject callDirect(UniversalProviderManager.ProviderConfig pc,String type,String endpoint,String key,String model,String q,BooleanSupplier stop) throws Exception{
        String base=endpoint.endsWith("/")?endpoint.substring(0,endpoint.length()-1):endpoint;
        String url="gemini".equals(type)?base+"/"+model+":generateContent":base;
        HttpsURLConnection conn=(HttpsURLConnection)new URL(url).openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(30000);
        conn.setInstanceFollowRedirects(false);
        conn.setDoOutput(true);
        String header=pc.authHeader==null||pc.authHeader.isEmpty()?"Authorization":pc.authHeader;
        conn.setRequestProperty(header,"bearer".equals(pc.authType)?"Bearer "+key:key);
        conn.setRequestProperty("Content-Type","application/json");
        conn.setRequestProperty("Accept","application/json");
        JSONObject body="gemini".equals(type)
            ?new JSONObject().put("contents",new JSONArray().put(new JSONObject().put("role","user").put("parts",new JSONArray().put(new JSONObject().put("text",q)))))
            :new JSONObject().put("model",model).put("stream",false).put("messages",new JSONArray().put(new JSONObject().put("role","user").put("content",q)));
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

    /** Valida a resposta do provedor (OpenAI-compatible ou Gemini) e devolve Result em paridade com parse() do gateway. */
    private static OnlineResearch.Result parseDirect(JSONObject j,String type,String providerId,String requestedModel){
        if(j==null)return null;
        try{
            String text="gemini".equals(type)?geminiText(j):openAiText(j);
            if(text==null)return null;
            text=text.trim();
            if(text.isEmpty()||text.length()>4000)return null;
            String model=j.optString("model","").trim();
            if(!model.matches("[A-Za-z0-9][A-Za-z0-9_./:-]{0,120}"))model=requestedModel;
            return new OnlineResearch.Result(providerId+" ("+model+") — online, não verificado",text,"","",true);
        }catch(Exception e){return null;}
    }

    private static String openAiText(JSONObject j) throws Exception{
        JSONArray choices=j.optJSONArray("choices");
        if(choices==null||choices.length()==0)return null;
        JSONObject message=choices.getJSONObject(0).optJSONObject("message");
        if(message==null)return null;
        Object content=message.opt("content");
        if(content instanceof JSONArray){
            // Variantes OpenAI-compatible podem retornar content como partes
            // (ex.: modelos de raciocínio via OpenRouter); concatena só texto.
            StringBuilder text=new StringBuilder();
            JSONArray parts=(JSONArray)content;
            for(int i=0;i<parts.length();i++){
                JSONObject part=parts.optJSONObject(i);
                if(part!=null)text.append(part.optString("text",""));
            }
            return text.toString();
        }
        return content==null?null:message.optString("content","");
    }

    private static String geminiText(JSONObject j) throws Exception{
        JSONArray candidates=j.optJSONArray("candidates");
        if(candidates==null||candidates.length()==0)return null;
        JSONObject content=candidates.getJSONObject(0).optJSONObject("content");
        JSONArray parts=content==null?null:content.optJSONArray("parts");
        if(parts==null)return null;
        StringBuilder text=new StringBuilder();
        for(int i=0;i<parts.length();i++){
            JSONObject part=parts.getJSONObject(i);
            text.append(part==null?"":part.optString("text",""));
        }
        return text.toString();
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