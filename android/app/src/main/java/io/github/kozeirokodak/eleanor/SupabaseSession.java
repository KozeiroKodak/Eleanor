package io.github.kozeirokodak.eleanor;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import com.auth0.android.Auth0;
import com.auth0.android.authentication.AuthenticationException;
import com.auth0.android.authentication.storage.CredentialsManagerException;
import com.auth0.android.authentication.storage.SecureCredentialsManager;
import com.auth0.android.authentication.storage.SharedPreferencesStorage;
import com.auth0.android.callback.Callback;
import com.auth0.android.provider.WebAuthProvider;
import com.auth0.android.result.Credentials;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

/**
 * Auth0 Universal Login (PKCE) session driving Supabase Edge Functions and Third-Party Auth.
 *
 * O APK usa exclusivamente Auth0. O gateway valida assinatura, audiência e proprietário.
 * Cifrados legados nunca são lidos; são removidos após autenticação Auth0 confirmada ou logout.
 */
final class SupabaseSession {
    static final String BASE = "https://ilbhnyrcgjcljxzaxuvd.supabase.co";
    static final String GEMINI_PATH = "/functions/v1/gemini-chat";
    static final String CONNECTOR_PROXY_PATH = "/functions/v1/connector-proxy";
    static final String LEGACY_CIPHER = "supabase.session.cipher";
    static final String LEGACY_IV = "supabase.session.iv";

    private static volatile SecureCredentialsManager credentialsManager;
    private static volatile Context appContext;
    private static volatile long verifiedUntil;

    static final class HttpError extends IOException {
        final int code;
        final String reason, attempts;
        HttpError(int code, String reason) { this(code, reason, ""); }
        HttpError(int code, String reason, String attempts) {
            super("HTTP " + code);
            this.code = code;
            this.reason = reason;
            this.attempts = attempts;
        }
    }

    static synchronized void init(Context context) {
        if (context == null) return;
        appContext = context.getApplicationContext();
        if (credentialsManager == null && Auth0Config.isConfigured(appContext)) {
            try {
                Auth0 account = Auth0.getInstance(appContext);
                credentialsManager = new SecureCredentialsManager(
                    appContext, account, new SharedPreferencesStorage(appContext));
            } catch (RuntimeException error) {
                // An unavailable Android Keystore must not crash the local/offline app.
                credentialsManager = null;
            }
        }
    }

    private static synchronized SecureCredentialsManager manager(Context context) {
        if (context != null) init(context);
        return credentialsManager;
    }

    private static JSONObject request(String path, JSONObject body, String token, BooleanSupplier cancel) throws Exception {
        if (cancel.getAsBoolean()) throw new InterruptedIOException("Cancelado");
        HttpsURLConnection c = (HttpsURLConnection) new URL(BASE + path).openConnection();
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(5000);
        c.setReadTimeout(path.startsWith("/functions/") ? 32000 : 12000);
        c.setUseCaches(false);
        c.setRequestMethod("POST");
        c.setRequestProperty("apikey", ConnectorCatalog.SUPABASE_KEY);
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("Accept", "application/json");
        if (!token.isEmpty()) c.setRequestProperty("Authorization", "Bearer " + token);
        c.setDoOutput(true);
        byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
        c.setFixedLengthStreamingMode(bytes.length);
        try {
            try (OutputStream os = c.getOutputStream()) { os.write(bytes); }
            int status = c.getResponseCode();
            InputStream stream = status >= 200 && status < 300 ? c.getInputStream() : c.getErrorStream();
            if (stream == null) throw new HttpError(status, "");
            JSONObject json;
            try (InputStream in = stream; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] b = new byte[4096];
                int n;
                long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(35);
                while ((n = in.read(b)) != -1) {
                    if (cancel.getAsBoolean() || System.nanoTime() > end || out.size() + n > 262144) {
                        throw new InterruptedIOException("Limite da resposta");
                    }
                    out.write(b, 0, n);
                }
                json = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
            }
            if (status < 200 || status >= 300) {
                String reason = json.optString("error_code", json.optString("error"));
                throw new HttpError(status, reason.matches("[a-zA-Z0-9_]{1,80}") ? reason : "", attemptSummary(json));
            }
            return json;
        } finally {
            c.disconnect();
        }
    }

    /** Auth0 session is active on this device. */
    static boolean auth0Session(SharedPreferences prefs) {
        return prefs.getBoolean(Auth0Config.PREF_ACTIVE, false);
    }

    /** Auth0 is configured in this build (real values, not placeholders). */
    static boolean auth0Configured(Context ctx) {
        return ctx != null && Auth0Config.isConfigured(ctx);
    }

    /** Only an Auth0 session authorizes the new APK. */
    static boolean present(SharedPreferences prefs) { return auth0Session(prefs); }

    static String status(SharedPreferences p) {
        if (auth0Session(p)) {
            String email = p.getString(Auth0Config.PREF_USER_EMAIL, "");
            String who = email.isEmpty() ? "Sessão Auth0 ativa" : "Auth0: " + email;
            return android.os.SystemClock.elapsedRealtime() < verifiedUntil
                ? who + " (acesso confirmado nos últimos 5 minutos)."
                : who + ". A próxima conexão verificará o acesso automaticamente.";
        }
        if (appContext != null && !Auth0Config.isConfigured(appContext)) return Auth0Config.problem(appContext);
        return "Entre com sua conta Auth0 autorizada (Universal Login + PKCE).";
    }

    static void login(Activity activity, SharedPreferences prefs, Runnable onSuccess, Consumer<String> onError) {
        if (!Auth0Config.isConfigured(activity)) {
            onError.accept(Auth0Config.problem(activity));
            return;
        }
        init(activity);
        if (credentialsManager == null) {
            onError.accept("Armazenamento seguro Auth0 indisponível neste Android.");
            return;
        }
        Auth0 account = Auth0.getInstance(activity);
        String audience = Auth0Config.audience(activity);
        WebAuthProvider.Builder builder = WebAuthProvider.login(account)
            .withScheme(Auth0Config.scheme(activity))
            .withScope(Auth0Config.DEFAULT_SCOPE);
        if (Auth0Config.isValidAudience(audience)) {
            builder.withAudience(audience);
        }
        builder.start(activity, new Callback<Credentials, AuthenticationException>() {
            @Override public void onSuccess(Credentials result) {
                // Check the owner-only gateway before recording an authenticated session.
                new Thread(() -> {
                    try {
                        String token = result.getAccessToken();
                        if (token == null || token.isEmpty()) throw new HttpError(401, "AUTH_REQUIRED");
                        JSONObject reply = request(GEMINI_PATH, new JSONObject().put("mode", "online_status"),
                            token, () -> activity.isFinishing() || activity.isDestroyed());
                        if (!reply.optBoolean("ok")) throw new HttpError(502, "INVALID_PROVIDER_RESPONSE");
                    } catch (Exception failure) {
                        activity.runOnUiThread(() -> onError.accept(describe(failure)));
                        return;
                    }
                    activity.runOnUiThread(() -> {
                        if (activity.isFinishing() || activity.isDestroyed()) return;
                        SecureCredentialsManager mgr = manager(activity);
                        if (mgr == null) {
                            onError.accept("Armazenamento seguro Auth0 indisponível neste Android.");
                            return;
                        }
                        String sub = result.getUser() != null && result.getUser().getId() != null
                            ? result.getUser().getId() : "";
                        if (sub.isEmpty()) {
                            onError.accept("Identidade Auth0 ausente.");
                            return;
                        }
                        String email = result.getUser().getEmail() == null ? "" : result.getUser().getEmail();
                        try {
                            mgr.saveCredentials(result);
                        } catch (Exception failure) {
                            onError.accept("Falha no armazenamento seguro Auth0 neste Android.");
                            return;
                        }
                        boolean saved = prefs.edit()
                            .remove(LEGACY_CIPHER)
                            .remove(LEGACY_IV)
                            .putBoolean(Auth0Config.PREF_ACTIVE, true)
                            .putString(Auth0Config.PREF_USER_SUB, sub)
                            .putString(Auth0Config.PREF_USER_EMAIL, email)
                            .commit();
                        if (!saved) {
                            mgr.clearCredentials();
                            onError.accept("Falha ao registrar sessão Auth0 neste aparelho.");
                            return;
                        }
                        verifiedUntil = android.os.SystemClock.elapsedRealtime() + 300000L;
                        onSuccess.run();
                    });
                }, "eleanor-auth0-verify").start();
            }

            @Override public void onFailure(AuthenticationException error) {
                if (error.isBrowserAppNotAvailable()) {
                    onError.accept("Nenhum navegador compatível (Custom Tabs) disponível neste aparelho.");
                } else if (error.isCanceled()) {
                    onError.accept("Login Auth0 cancelado.");
                } else {
                    onError.accept("Falha no login Auth0 (" + error.getCode() + ").");
                }
            }
        });
    }

    static void logout(Activity activity, SharedPreferences prefs, Runnable onDone, Consumer<String> onError) {
        verifiedUntil = 0;
        clearLocalState(activity, prefs);
        if (!Auth0Config.isConfigured(activity)) {
            onDone.run();
            return;
        }
        Auth0 account = Auth0.getInstance(activity);
        WebAuthProvider.logout(account)
            .withScheme(Auth0Config.scheme(activity))
            .start(activity, new Callback<Void, AuthenticationException>() {
                @Override public void onSuccess(Void result) {
                    onDone.run();
                }

                @Override public void onFailure(AuthenticationException error) {
                    onError.accept("Sessão local removida, mas falha ao encerrar no navegador Auth0 (" + error.getCode() + ").");
                }
            });
    }

    static synchronized boolean logout(SharedPreferences p) {
        verifiedUntil = 0;
        return clearLocalState(appContext, p);
    }

    private static boolean clearLocalState(Context context, SharedPreferences prefs) {
        SecureCredentialsManager mgr = manager(context);
        if (mgr != null) mgr.clearCredentials();
        // Logout removes sessions ONLY (Auth0 + legacy); user consent toggles are
        // preserved — legacy semantics kept intentionally (review core 57).
        return prefs.edit()
            .remove(Auth0Config.PREF_ACTIVE)
            .remove(Auth0Config.PREF_USER_SUB)
            .remove(Auth0Config.PREF_USER_EMAIL)
            .remove(LEGACY_CIPHER)
            .remove(LEGACY_IV)
            .commit();
    }

    private static Credentials readCredentials(SharedPreferences prefs) throws HttpError, InterruptedException {
        SecureCredentialsManager mgr = credentialsManager;
        if (mgr == null || !auth0Session(prefs)) throw new HttpError(401, "AUTH_REQUIRED");
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Credentials> ok = new AtomicReference<>();
        AtomicReference<CredentialsManagerException> fail = new AtomicReference<>();
        mgr.getCredentials(Auth0Config.DEFAULT_SCOPE, 60, new Callback<Credentials, CredentialsManagerException>() {
            @Override public void onSuccess(Credentials result) { ok.set(result); latch.countDown(); }
            @Override public void onFailure(CredentialsManagerException error) { fail.set(error); latch.countDown(); }
        });
        if (!latch.await(15, TimeUnit.SECONDS)) throw new HttpError(504, "AUTH_TIMEOUT");
        Credentials creds = ok.get();
        if (creds != null) return creds;
        CredentialsManagerException err = fail.get();
        String msg = err == null || err.getMessage() == null ? "" : err.getMessage();
        if (err == null
                || msg.contains("No Credentials")
                || msg.contains("no Refresh Token")
                || msg.contains("session_expiry")
                || msg.contains("encryption keys invalid")
                || msg.contains("Credentials must have a valid")) {
            prefs.edit().remove(Auth0Config.PREF_ACTIVE).commit();
        }
        throw new HttpError(401, "AUTH_REQUIRED");
    }

    /** Returns a fresh Auth0 ID token (with role=authenticated claim) for Supabase Third-Party Auth. */
    static synchronized String idToken(SharedPreferences prefs) throws Exception {
        Credentials creds = readCredentials(prefs);
        String token = creds.getIdToken();
        if (token == null || token.isEmpty()) throw new HttpError(401, "AUTH_REQUIRED");
        return token;
    }

    static synchronized JSONObject call(SharedPreferences p, JSONObject body, BooleanSupplier cancel) throws Exception {
        return callFunction(p, GEMINI_PATH, body, cancel);
    }

    static synchronized JSONObject callFunction(SharedPreferences p, String path, JSONObject body, BooleanSupplier cancel) throws Exception {
        if (path == null || !path.startsWith("/functions/v1/")) throw new IllegalArgumentException("Rota inválida");
        if (!auth0Session(p)) throw new HttpError(401, "AUTH0_REQUIRED");
        Credentials creds = readCredentials(p);
        String token = creds.getAccessToken();
        if (token == null || token.isEmpty()) throw new HttpError(401, "AUTH_REQUIRED");
        try {
            JSONObject result = request(path, body, token, cancel);
            verifiedUntil = android.os.SystemClock.elapsedRealtime() + 300000L;
            return result;
        } catch (HttpError e) {
            if (e.code == 401 || e.code == 403) verifiedUntil = 0;
            throw e;
        }
    }

    static String attemptSummary(JSONObject j) {
        JSONArray a = j.optJSONArray("attempts");
        if (a == null || a.length() == 0) return "";
        StringBuilder b = new StringBuilder("\nTentativas:");
        for (int i = 0; i < Math.min(8, a.length()); i++) {
            JSONObject v = a.optJSONObject(i);
            if (v == null) continue;
            String model = v.optString("model");
            int status = v.optInt("status");
            if (model.matches("gemini-[A-Za-z0-9.-]{1,60}") && status >= 100 && status <= 599) {
                b.append("\n").append(model).append(": HTTP ").append(status);
            }
        }
        return b.toString();
    }

    static String describe(Exception e) {
        if (e instanceof HttpError) {
            HttpError h = (HttpError) e;
            if ("OWNER_SETUP_REQUIRED".equals(h.reason)) return "Configure o Auth0 e o proprietário (ELEANOR_OWNER_AUTH0_SUB) no Supabase da Eleanor.";
            if ("GEMINI_SETUP_REQUIRED".equals(h.reason)) return "Configure a chave Gemini no Supabase.";
            if ("TOKEN_VAULT_NOT_CONFIGURED".equals(h.reason)) return "Configure o Token Vault do Auth0 no servidor Supabase (connector-proxy).";
            if ("GITHUB_ACCOUNT_NOT_CONNECTED".equals(h.reason)) return "Conecte sua conta GitHub ao Auth0 (Connected Accounts / Token Vault).";
            if ("CONFIRMATION_REQUIRED".equals(h.reason)) return "Ação de escrita bloqueada: confirmação explícita obrigatória.";
            if ("AUTH0_REQUIRED".equals(h.reason)) return "Ações autenticadas de conectores exigem sessão Auth0 ativa neste aparelho.";
            if ("GENERAL_QUERY_REQUIRES_SOURCE_OR_LOCAL".equals(h.reason)) return "Essa pergunta precisa de fonte atualizada ou processamento local; não será enviada à geração geral.";
            if ("NO_GROUNDED_RESULT".equals(h.reason)) return "Gemini não retornou fontes e evidências de pesquisa.";
            if (h.code == 401) return "Sessão Auth0 ausente, inválida ou expirada. Entre com Auth0.";
            if (h.code == 403) return "Acesso negado: somente o proprietário autorizado.";
            if ("GEMINI_FREE_LIMIT".equals(h.reason)) return "Limite gratuito Gemini atingido." + h.attempts;
            if ("FREE_SEARCH_MODEL_UNAVAILABLE".equals(h.reason)) return "Modelo gratuito de pesquisa Google indisponível neste projeto. A geração de texto pode funcionar separadamente.";
            if (h.code == 429) return "Cota ou limite atingido.";
            return "Gateway: HTTP " + h.code + (h.reason.isEmpty() ? "" : " (" + h.reason + ")") + "." + h.attempts;
        }
        return OnlineResearch.error(e);
    }
}
