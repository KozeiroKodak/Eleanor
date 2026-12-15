package io.github.kozeirokodak.eleanor;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import androidx.annotation.NonNull;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.json.JSONObject;

/** Uses the authenticated gateway with provider credentials from UniversalProviderManager. */
final class OnlineEngine {
    static boolean enabled(SharedPreferences p){return p.getBoolean(OnlineMode.KEY,false);}
    static String provider(SharedPreferences p){return OnlineMode.provider(p.getString(OnlineMode.PROVIDER,"auto"));}
    static boolean eligible(String q,boolean standalone,boolean fresh){
        return standalone&&!fresh&&SearchPolicy.generalRemote(q)&&!SessionContext.unsafe(q)&&!VerificationPolicy.requiresEvidence(q);
    }
    static OnlineResearch.Result generate(Context c,String q,String language,BooleanSupplier stop){
        SharedPreferences p=OnlineResearch.prefs(c);
        if(!eligible(q,true,false)){OnlineMode.note(OnlineMode.ROUTING);return OnlineResearch.Result.fail("Online",OnlineMode.describe(OnlineMode.ROUTING));}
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
            String selectedModel = p.getString("eleonor.model." + provider, mgr.getDefaultModel(provider) == null ? "" : mgr.getDefaultModel(provider));

            JSONObject b = new JSONObject()
                .put("mode", "online")
                .put("provider", provider)
                .put("query", q)
                .put("language", LanguagePolicy.orDefault(language));

            if (!selectedModel.isEmpty()) {
                b.put("model", selectedModel);
            }

            // Add credentials and OTA registry for universal providers
            UniversalProviderManager.ProviderCredentials creds = mgr.getCredentials(provider);
            if (creds != null) {
                JSONObject credsObj = new JSONObject();
                if (creds.apiKey != null && !creds.apiKey.isEmpty()) {
                    credsObj.put("apiKey", creds.apiKey);
                }
                if (creds.oauthToken != null && !creds.oauthToken.isEmpty()) {
                    credsObj.put("oauthToken", creds.oauthToken);
                }
                if (credsObj.length() > 0) {
                    b.put("credentials", new JSONObject().put(provider, credsObj));
                }
            }
            b.put("providerRegistry", mgr.getOtaModule().toJson());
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