package io.github.kozeirokodak.eleanor;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.app.AlertDialog;
import org.json.JSONArray;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.auth0.android.Auth0;
import com.auth0.android.authentication.AuthenticationException;
import com.auth0.android.callback.Callback;
import com.auth0.android.provider.WebAuthProvider;
import com.auth0.android.result.Credentials;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

/** Links or disconnects one provider for the authenticated public connector user. */
public final class GithubLinkActivity extends Activity {
    private static final String LAUNCH_NONCE = "github_link_nonce";
    private static final AtomicReference<Launch> REQUESTED_LAUNCH = new AtomicReference<>();
    private static final String CONNECTED_ACCOUNTS = "/me/v1/connected-accounts/";
    private static final String LINK_SCOPE = "openid create:me:connected_accounts";
    private static final String UNLINK_SCOPE = "openid read:me:connected_accounts delete:me:connected_accounts";
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    private Launch launch;
    private TextView status;
    private String issuer;
    private URI redirect;
    private Pending pending;
    private volatile boolean closed;

    private static final class Launch {
        final String nonce, subject, provider;
        final boolean disconnect;
        Launch(String nonce, String subject, String provider, boolean disconnect) {
            this.nonce = nonce; this.subject = subject; this.provider = provider; this.disconnect = disconnect;
        }
    }

    private String connectionName() { return "github".equals(launch.provider) ? "github" : "supabase-management"; }
    private String providerName() { return "github".equals(launch.provider) ? "GitHub" : "Supabase"; }

    private static final class Pending {
        final String owner, token, state, verifier, session;
        final long deadline;

        Pending(String owner, String token, String state, String verifier,
                String session, long deadline) {
            this.owner = owner;
            this.token = token;
            this.state = state;
            this.verifier = verifier;
            this.session = session;
            this.deadline = deadline;
        }
    }

    static Intent newRequest(Context context, String subject, String provider, boolean disconnect) {
        if (subject == null || subject.isEmpty() || !("github".equals(provider) || "supabase".equals(provider))) {
            throw new IllegalArgumentException("Invalid connector request");
        }
        String nonce = GithubLinkProtocol.randomValue();
        REQUESTED_LAUNCH.set(new Launch(nonce, subject, provider, disconnect));
        return new Intent(context, GithubLinkActivity.class).putExtra(LAUNCH_NONCE, nonce);
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Intent intent = getIntent();
        launch = saved == null ? consumeLaunch(intent) : null;
        if (launch == null || !Auth0Config.isConfigured(this)) {
            finish();
            return;
        }
        setIntent(new Intent());
        String domain = Auth0Config.domain(this);
        issuer = "https://" + domain;
        redirect = URI.create(Auth0Config.scheme(this) + "://" + domain
            + "/android/" + getPackageName() + "/github-connected");

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(16 * getResources().getDisplayMetrics().density);
        content.setPadding(pad, pad, pad, pad);
        status = new TextView(this);
        status.setText((launch.disconnect ? "Desconectando " : "Vinculando ") + providerName() + " pelo Auth0…");
        content.addView(status);
        Button close = new Button(this);
        close.setText("Voltar aos conectores");
        close.setOnClickListener(view -> finish());
        content.addView(close);
        setContentView(content);
        if (saved == null) {
            requestAccountAccess();
        } else {
            status.setText("A vinculação foi interrompida. Volte aos conectores e tente novamente.");
        }
    }

    private static Launch consumeLaunch(Intent intent) {
        String nonce = intent.getStringExtra(LAUNCH_NONCE);
        Launch expected = REQUESTED_LAUNCH.get();
        return intent.getData() == null && expected != null && expected.nonce.equals(nonce)
            && REQUESTED_LAUNCH.compareAndSet(expected, null) ? expected : null;
    }

    private String owner() { return launch.subject; }

    private boolean sameSession(String owner) {
        return !closed && !isFinishing() && launch != null
            && !owner.isEmpty() && owner.equals(launch.subject);
    }

    private void requestAccountAccess() {
        String expectedOwner = owner();
        WebAuthProvider.login(Auth0.getInstance(this))
            .withScheme(Auth0Config.scheme(this))
            .withAudience(issuer + "/me/")
            .withScope(launch.disconnect ? UNLINK_SCOPE : LINK_SCOPE)
            .start(this, new Callback<Credentials, AuthenticationException>() {
                @Override public void onSuccess(Credentials credentials) {
                    runOnUiThread(() -> {
                        if (!sameSession(expectedOwner)) return;
                        if (credentials.getUser() == null
                                || !expectedOwner.equals(credentials.getUser().getId())
                                || credentials.getAccessToken().isEmpty()) {
                            status.setText("Entre com a mesma conta Auth0 usada nos conectores.");
                            return;
                        }
                        worker.execute(() -> {
                            if (launch.disconnect) prepareDisconnect(expectedOwner, credentials.getAccessToken());
                            else begin(expectedOwner, credentials.getAccessToken());
                        });
                    });
                }

                @Override public void onFailure(AuthenticationException error) {
                    show(error.isCanceled() ? "Vinculação cancelada."
                        : "O Auth0 não autorizou o acesso para vincular contas.");
                }
            });
    }

    private void begin(String owner, String token) {
        String state = GithubLinkProtocol.randomValue();
        String verifier = GithubLinkProtocol.randomValue();
        try {
            JSONObject response = post("connect", token, new JSONObject()
                .put("connection", connectionName())
                .put("redirect_uri", redirect.toString())
                .put("state", state)
                .put("code_challenge", GithubLinkProtocol.pkceChallenge(verifier))
                .put("code_challenge_method", "S256"));
            String session = response.getString("auth_session");
            int expiry = response.getInt("expires_in");
            if (session.isEmpty() || session.length() > 4096 || expiry <= 0) {
                throw new IOException("Invalid Auth0 session");
            }
            URI url = GithubLinkProtocol.browserUri(Auth0Config.domain(this),
                response.getString("connect_uri"),
                response.getJSONObject("connect_params").getString("ticket"));
            Pending next = new Pending(owner, token, state, verifier, session,
                SystemClock.elapsedRealtime() + Math.min(expiry, 600) * 1000L);
            runOnUiThread(() -> {
                if (!sameSession(owner)) return;
                pending = next;
                status.setText("Autorize a conta " + providerName() + " e retorne ao Eleanor.");
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url.toString()))
                        .addCategory(Intent.CATEGORY_BROWSABLE));
                } catch (RuntimeException e) {
                    pending = null;
                    status.setText("Não foi possível abrir a autorização de " + providerName() + ".");
                }
            });
        } catch (Exception e) {
            show("Não foi possível iniciar a vinculação de " + providerName() + " no Auth0.");
        }
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        Pending request = pending;
        if (request == null || !Intent.ACTION_VIEW.equals(intent.getAction())
                || intent.getData() == null) return;
        if (!sameSession(request.owner) || SystemClock.elapsedRealtime() >= request.deadline) {
            pending = null;
            show("O pedido de vinculação expirou. Volte aos conectores e tente novamente.");
            return;
        }
        String code;
        try {
            code = GithubLinkProtocol.callbackCode(URI.create(intent.getDataString()),
                redirect, request.state);
        } catch (IllegalArgumentException e) {
            return;
        }
        pending = null;
        if (code == null) {
            show("Vinculação cancelada ou recusada.");
            return;
        }
        worker.execute(() -> complete(request, code));
    }

    private void complete(Pending request, String code) {
        try {
            JSONObject result = post("complete", request.token, new JSONObject()
                .put("auth_session", request.session)
                .put("connect_code", code)
                .put("redirect_uri", redirect.toString())
                .put("code_verifier", request.verifier));
            if (!connectionName().equals(result.optString("connection")) || result.optString("id").isEmpty()) {
                throw new IOException("Unexpected connected account");
            }
            runOnUiThread(() -> {
                if (!sameSession(request.owner)) return;
                setResult(RESULT_OK);
                finish();
            });
        } catch (Exception e) {
            show("O Auth0 não concluiu a vinculação de " + providerName() + ".");
        }
    }

    private void prepareDisconnect(String subject, String token) {
        try {
            JSONArray accounts = request("GET", "accounts?connection=" + connectionName(), token, null)
                .getJSONArray("accounts");
            java.util.ArrayList<String> ids = new java.util.ArrayList<>();
            for (int i = 0; i < accounts.length(); i++) {
                JSONObject account = accounts.getJSONObject(i);
                String id = account.getString("id");
                if (!connectionName().equals(account.getString("connection")) || !id.matches("cac_[A-Za-z0-9_-]{1,120}")) {
                    throw new IOException("Unexpected account");
                }
                ids.add(id);
            }
            runOnUiThread(() -> {
                if (!sameSession(subject)) return;
                if (ids.isEmpty()) { show("Nenhum vínculo deste provedor."); return; }
                new AlertDialog.Builder(this).setTitle("Desconectar " + providerName() + "?")
                    .setMessage("Remover " + ids.size() + " vínculo(s) deste provedor do Token Vault. Os demais permanecem.")
                    .setNegativeButton("Cancelar", (d,w) -> finish())
                    .setPositiveButton("Desconectar", (d,w) -> worker.execute(() -> {
                        try {
                            for (String id : ids) {
                                if (closed) return;
                                request("DELETE", "accounts/" + id, token, null);
                            }
                            runOnUiThread(() -> {
                                if (sameSession(subject)) { setResult(RESULT_OK); finish(); }
                            });
                        } catch (Exception e) { show("Desconexão não concluída; confira o vínculo novamente."); }
                    })).show();
            });
        } catch (Exception e) { show("Não foi possível consultar os vínculos no Auth0."); }
    }

    private JSONObject post(String action, String token, JSONObject payload) throws Exception {
        return request("POST", action, token, payload);
    }

    private JSONObject request(String method, String action, String token, JSONObject payload) throws Exception {
        HttpsURLConnection connection = (HttpsURLConnection)
            new URL(issuer + CONNECTED_ACCOUNTS + action).openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(12000);
        connection.setRequestMethod(method);
        connection.setRequestProperty("Authorization", "Bearer " + token);
        connection.setRequestProperty("Content-Type", "application/json");
        connection.setRequestProperty("Accept", "application/json");
        try {
            if (payload != null) {
                connection.setDoOutput(true);
                byte[] body = payload.toString().getBytes(StandardCharsets.UTF_8);
                connection.setFixedLengthStreamingMode(body.length);
                try (OutputStream out = connection.getOutputStream()) { out.write(body); }
            }
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) throw new IOException("Auth0 HTTP " + status);
            if (status == 204) return new JSONObject();
            try (InputStream in = connection.getInputStream();
                    ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[4096];
                int size;
                while ((size = in.read(buffer)) != -1) {
                    if (out.size() + size > 32768) throw new IOException("Auth0 response too large");
                    out.write(buffer, 0, size);
                }
                return new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
            }
        } finally {
            connection.disconnect();
        }
    }

    private void show(String message) {
        runOnUiThread(() -> {
            if (!closed && !isFinishing() && status != null) status.setText(message);
        });
    }

    @Override protected void onDestroy() {
        closed = true;
        pending = null;
        worker.shutdownNow();
        super.onDestroy();
    }
}
