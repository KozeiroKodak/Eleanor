package io.github.kozeirokodak.eleanor;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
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

/** Links GitHub to the current owner using an Auth0 My Account API access token. */
public final class GithubLinkActivity extends Activity {
    private static final String LAUNCH_NONCE = "github_link_nonce";
    private static final AtomicReference<String> REQUESTED_LAUNCH = new AtomicReference<>();
    private static final String CONNECTED_ACCOUNTS = "/me/v1/connected-accounts/";
    private static final String SCOPE = "openid create:me:connected_accounts";
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    private SharedPreferences prefs;
    private TextView status;
    private String issuer;
    private URI redirect;
    private Pending pending;
    private boolean closed;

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

    static Intent newRequest(Context context) {
        String nonce = GithubLinkProtocol.randomValue();
        REQUESTED_LAUNCH.set(nonce);
        return new Intent(context, GithubLinkActivity.class).putExtra(LAUNCH_NONCE, nonce);
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Intent intent = getIntent();
        if ((saved == null && !consumeLaunch(intent)) || !Auth0Config.isConfigured(this)) {
            finish();
            return;
        }
        setIntent(new Intent());
        prefs = OnlineResearch.prefs(this);
        if (!SupabaseSession.auth0Session(prefs) || owner().isEmpty()) {
            finish();
            return;
        }
        String domain = Auth0Config.domain(this);
        issuer = "https://" + domain;
        redirect = URI.create(Auth0Config.scheme(this) + "://" + domain
            + "/android/" + getPackageName() + "/github-connected");

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(16 * getResources().getDisplayMetrics().density);
        content.setPadding(pad, pad, pad, pad);
        status = new TextView(this);
        status.setText("Vinculando GitHub pelo Auth0…");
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

    private static boolean consumeLaunch(Intent intent) {
        String nonce = intent.getStringExtra(LAUNCH_NONCE);
        String expected = REQUESTED_LAUNCH.get();
        return intent.getData() == null && expected != null && expected.equals(nonce)
            && REQUESTED_LAUNCH.compareAndSet(expected, null);
    }

    private String owner() {
        return prefs.getString(Auth0Config.PREF_USER_SUB, "");
    }

    private boolean sameSession(String owner) {
        return !closed && !isFinishing() && SupabaseSession.auth0Session(prefs)
            && !owner.isEmpty() && owner.equals(owner());
    }

    private void requestAccountAccess() {
        String expectedOwner = owner();
        WebAuthProvider.login(Auth0.getInstance(this))
            .withScheme(Auth0Config.scheme(this))
            .withAudience(issuer + "/me/")
            .withScope(SCOPE)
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
                        worker.execute(() -> begin(expectedOwner, credentials.getAccessToken()));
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
                .put("connection", "github")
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
                status.setText("Autorize a conta GitHub no navegador e retorne ao Eleanor.");
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url.toString()))
                        .addCategory(Intent.CATEGORY_BROWSABLE));
                } catch (RuntimeException e) {
                    pending = null;
                    status.setText("Não foi possível abrir o navegador para vincular o GitHub.");
                }
            });
        } catch (Exception e) {
            show("Não foi possível iniciar a vinculação GitHub no Auth0.");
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
            show("Vinculação GitHub cancelada ou recusada.");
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
            if (!"github".equals(result.optString("connection")) || result.optString("id").isEmpty()) {
                throw new IOException("Unexpected connected account");
            }
            runOnUiThread(() -> {
                if (!sameSession(request.owner)) return;
                status.setText("Conta GitHub vinculada. Volte aos conectores para testar o acesso.");
            });
        } catch (Exception e) {
            show("O Auth0 não concluiu a vinculação GitHub. Volte e tente novamente.");
        }
    }

    private JSONObject post(String action, String token, JSONObject payload) throws Exception {
        HttpsURLConnection connection = (HttpsURLConnection)
            new URL(issuer + CONNECTED_ACCOUNTS + action).openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(12000);
        connection.setRequestMethod("POST");
        connection.setRequestProperty("Authorization", "Bearer " + token);
        connection.setRequestProperty("Content-Type", "application/json");
        connection.setRequestProperty("Accept", "application/json");
        connection.setDoOutput(true);
        byte[] body = payload.toString().getBytes(StandardCharsets.UTF_8);
        connection.setFixedLengthStreamingMode(body.length);
        try {
            try (OutputStream out = connection.getOutputStream()) {
                out.write(body);
            }
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) throw new IOException("Auth0 HTTP " + status);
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
