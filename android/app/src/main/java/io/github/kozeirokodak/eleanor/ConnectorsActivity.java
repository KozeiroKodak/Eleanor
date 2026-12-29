package io.github.kozeirokodak.eleanor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import com.auth0.android.Auth0;
import com.auth0.android.authentication.AuthenticationException;
import com.auth0.android.callback.Callback;
import com.auth0.android.provider.WebAuthProvider;
import com.auth0.android.result.Credentials;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

/** Public connectors are isolated from the owner-only motor and memory session. */
public final class ConnectorsActivity extends Activity {
    private static final String AUDIENCE = "https://ilbhnyrcgjcljxzaxuvd.supabase.co/functions/v1/user-connectors";
    private static final String SCOPE = "openid profile use:connectors";
    private static final int CONNECT = 31, DISCONNECT = 32;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Map<String, Credentials> sessions = new HashMap<>();
    private final Map<String, String> status = new HashMap<>();
    private LinearLayout list;
    private boolean busy;
    private volatile boolean closed;
    private String pendingProvider;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);
        title(root, "Conectores", 23);
        button(root, "Voltar às configurações", v -> finish());
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        render();
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private String name(String id) { return "github".equals(id) ? "GitHub" : "Supabase"; }

    private void title(LinearLayout parent, String text, int size) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextSize(size);
        v.setPadding(0, dp(12), 0, dp(5));
        parent.addView(v);
    }

    private Button button(LinearLayout parent, String text, View.OnClickListener action) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(action);
        parent.addView(b);
        return b;
    }

    private void render() {
        if (closed) return;
        list.removeAllViews();
        for (String id : new String[]{"github", "supabase"}) {
            title(list, name(id), 19);
            title(list, status.getOrDefault(id, "Vínculo ainda não verificado."), 14);
            button(list, "Conectar " + name(id), v -> authenticate(id, CONNECT)).setEnabled(!busy);
            button(list, "Consultar meus recursos", v -> authenticate(id, 0)).setEnabled(!busy);
            button(list, "Desconectar " + name(id), v -> authenticate(id, DISCONNECT)).setEnabled(!busy);
        }
        UiTheme.applyTree((View) list.getParent().getParent(), UiSpec.load(this).theme);
    }

    private void message(String id, String value) {
        status.put(id, value);
        busy = false;
        render();
    }

    // A separate public access token is acquired for each requested provider.
    // Tokens live only in Activity memory: no owner credentials, preference aliases,
    // OAuth secrets, or upstream tokens are stored in the app.
    private void authenticate(String id, int operation) {
        if (busy || closed) return;
        if (!Auth0Config.isConfigured(this)) { message(id, Auth0Config.problem(this)); return; }
        busy = true;
        status.put(id, "Autenticando com Auth0…");
        render();
        WebAuthProvider.login(Auth0.getInstance(this))
            .withScheme(Auth0Config.scheme(this))
            .withAudience(AUDIENCE)
            .withScope(SCOPE)
            .start(this, new Callback<Credentials, AuthenticationException>() {
                @Override public void onSuccess(Credentials creds) {
                    runOnUiThread(() -> {
                        if (closed) return;
                        if (creds.getUser() == null || creds.getUser().getId() == null
                                || creds.getUser().getId().isEmpty()
                                || creds.getAccessToken() == null || creds.getAccessToken().isEmpty()) {
                            sessions.remove(id);
                            message(id, "Identidade Auth0 ausente.");
                            return;
                        }
                        sessions.put(id, creds);
                        if (operation != 0) {
                            pendingProvider = id;
                            startActivityForResult(GithubLinkActivity.newRequest(
                                ConnectorsActivity.this, creds.getUser().getId(), id,
                                operation == DISCONNECT), operation);
                        } else {
                            busy = false;
                            resources(id);
                        }
                    });
                }
                @Override public void onFailure(AuthenticationException error) {
                    runOnUiThread(() -> {
                        if (closed) return;
                        sessions.remove(id);
                        message(id, error.isCanceled() ? "Autorização cancelada." : "Auth0 não autorizou a sessão.");
                    });
                }
            });
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != CONNECT && requestCode != DISCONNECT) return;
        String id = pendingProvider;
        pendingProvider = null;
        if (closed || id == null) return;
        busy = false;
        if (resultCode != RESULT_OK) { message(id, "Vínculo não confirmado."); return; }
        if (requestCode == DISCONNECT) {
            sessions.remove(id);
            message(id, "Vínculo removido do Token Vault.");
        } else {
            resources(id); // Only claim connected after the provider's real resource response.
        }
    }

    private interface Result { void accept(JSONObject result) throws Exception; }

    private static JSONObject payload(String action) {
        try { return new JSONObject().put("action", action); }
        catch (JSONException e) { throw new IllegalArgumentException(e); }
    }

    private static JSONObject field(JSONObject object, String key, Object value) {
        try { return object.put(key, value); }
        catch (JSONException e) { throw new IllegalArgumentException(e); }
    }

    private void invoke(String id, JSONObject body, Result result) {
        Credentials session = sessions.get(id);
        if (busy || closed || session == null) return;
        busy = true;
        status.put(id, "Consultando " + name(id) + "…");
        render();
        executor.execute(() -> {
            try {
                JSONObject response = request(session.getAccessToken(), body);
                runOnUiThread(() -> {
                    if (closed || sessions.get(id) != session) return;
                    busy = false;
                    try { result.accept(response); }
                    catch (Exception e) { message(id, "Resposta de recursos inválida."); }
                });
            } catch (ProxyError e) {
                runOnUiThread(() -> {
                    if (closed || sessions.get(id) != session) return;
                    if (e.httpStatus == 401) sessions.remove(id);
                    message(id, e.code + " (HTTP " + e.httpStatus + ")");
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (closed || sessions.get(id) != session) return;
                    message(id, "Não foi possível consultar o serviço.");
                });
            }
        });
    }

    private void resources(String id) {
        if ("github".equals(id)) {
            invoke(id, payload("github_installations"), response -> {
                JSONArray items = response.getJSONArray("installations");
                message(id, "Acesso GitHub verificado.");
                choose("Instalações GitHub", items, "account", selected -> {
                    long installation = selected.getLong("id");
                    githubRepos(installation);
                });
            });
        } else {
            invoke(id, payload("supabase_projects"), response -> {
                JSONArray items = response.getJSONArray("projects");
                message(id, "Acesso Supabase verificado.");
                choose("Meus projetos", items, "name", selected -> {
                    String ref = selected.getString("ref");
                    invoke(id, field(payload("supabase_project_info"), "project_ref", ref), info -> {
                        JSONObject project = info.getJSONObject("project");
                        message(id, project.getString("name") + " · " + project.getString("ref"));
                        new AlertDialog.Builder(this).setTitle(project.getString("name"))
                            .setMessage("Projeto: " + project.getString("ref") + "\nRegião: "
                                + project.optString("region") + "\nEstado: " + project.optString("status"))
                            .setPositiveButton("Fechar", null).show();
                    });
                });
            });
        }
    }

    private void githubRepos(long installation) {
        invoke("github", field(payload("github_repositories"), "installation_id", installation), response -> {
            message("github", "Repositórios autorizados.");
            choose("Meus repositórios", response.getJSONArray("repositories"), "full_name",
                selected -> githubActions(installation, selected.getString("full_name")));
        });
    }

    private void choose(String label, JSONArray items, String key, Result action) throws JSONException {
        if (items.length() == 0) {
            new AlertDialog.Builder(this).setTitle(label).setMessage("Nenhum recurso autorizado.")
                .setPositiveButton("Fechar", null).show();
            return;
        }
        String[] labels = new String[items.length()];
        for (int i = 0; i < labels.length; i++) labels[i] = items.getJSONObject(i).getString(key);
        new AlertDialog.Builder(this).setTitle(label).setItems(labels, (d, which) -> {
            try { action.accept(items.getJSONObject(which)); }
            catch (Exception e) { Toast.makeText(this, "Recurso inválido.", Toast.LENGTH_SHORT).show(); }
        }).setNegativeButton("Cancelar", null).show();
    }

    private JSONObject repoAction(String action, long installation, String repo) {
        return field(field(payload(action), "installation_id", installation), "repo", repo);
    }

    private void githubActions(long installation, String repo) {
        message("github", "Repositório: " + repo);
        new AlertDialog.Builder(this).setTitle(repo)
            .setItems(new String[]{"Informações", "Issues abertas", "Criar issue"}, (d, which) -> {
                if (which == 0) invoke("github", repoAction("github_repo_info", installation, repo), r -> {
                    message("github", "Repositório verificado: " + r.getString("repo"));
                    new AlertDialog.Builder(this).setTitle(r.getString("repo"))
                        .setMessage("Branch padrão: " + r.optString("default_branch") + "\nPrivado: " + r.optBoolean("private"))
                        .setPositiveButton("Fechar", null).show();
                });
                else if (which == 1) invoke("github", repoAction("github_list_issues", installation, repo), r -> {
                    JSONArray items = r.getJSONArray("issues");
                    StringBuilder b = new StringBuilder();
                    for (int i = 0; i < items.length(); i++) {
                        JSONObject issue = items.getJSONObject(i);
                        b.append("#").append(issue.getInt("number")).append(" ").append(issue.getString("title")).append("\n");
                    }
                    message("github", "Issues consultadas.");
                    new AlertDialog.Builder(this).setTitle(repo).setMessage(b.length() == 0 ? "Nenhuma issue aberta." : b.toString())
                        .setPositiveButton("Fechar", null).show();
                });
                else promptIssue(installation, repo);
            }).setNegativeButton("Cancelar", null).show();
    }

    private void promptIssue(long installation, String repo) {
        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        EditText title = new EditText(this);
        title.setHint("Título");
        title.setSingleLine(true);
        fields.addView(title);
        EditText body = new EditText(this);
        body.setHint("Descrição (opcional)");
        fields.addView(body);
        new AlertDialog.Builder(this).setTitle("Criar issue em " + repo).setView(fields)
            .setNegativeButton("Cancelar", null).setPositiveButton("Pré-visualizar", (d,w) -> {
                String t = title.getText().toString().trim(), b = body.getText().toString();
                if (t.isEmpty() || t.length() > 120 || b.length() > 2000) {
                    message("github", "Título ou descrição inválidos."); return;
                }
                new AlertDialog.Builder(this).setTitle("Confirmar criação")
                    .setMessage(repo + "\n" + t + "\n" + b)
                    .setNegativeButton("Cancelar", null).setPositiveButton("Confirmar", (d2,w2) -> {
                        JSONObject p = repoAction("github_create_issue", installation, repo);
                        field(field(field(p,"title", t),"body", b),"confirm", true);
                        invoke("github", p, r -> message("github", "Issue criada: #" + r.getInt("number")));
                    }).show();
            }).show();
    }

    private static final class ProxyError extends IOException {
        final int httpStatus;
        final String code;
        ProxyError(int status, String code) { this.httpStatus = status; this.code = code; }
    }

    private static JSONObject request(String token, JSONObject payload) throws Exception {
        HttpsURLConnection c = (HttpsURLConnection) new URL(AUDIENCE).openConnection();
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(8000);
        c.setReadTimeout(30000);
        c.setRequestMethod("POST");
        c.setRequestProperty("Authorization", "Bearer " + token);
        // apikey do projeto (chave publishable, pública por design): obrigatório no
        // gateway Edge Supabase — paridade com todos os demais chamadores de funções.
        c.setRequestProperty("apikey", ConnectorCatalog.SUPABASE_KEY);
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("Accept", "application/json");
        c.setDoOutput(true);
        byte[] bytes = payload.toString().getBytes(StandardCharsets.UTF_8);
        c.setFixedLengthStreamingMode(bytes.length);
        try {
            try (OutputStream out = c.getOutputStream()) { out.write(bytes); }
            int status = c.getResponseCode();
            boolean ok = status >= 200 && status < 300;
            InputStream source = ok ? c.getInputStream() : c.getErrorStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (source != null) try (InputStream in = source) {
                byte[] buffer = new byte[4096];
                int n;
                while ((n = in.read(buffer)) != -1) {
                    if (out.size() + n > 1024 * 1024) throw new IOException("Response too large");
                    out.write(buffer, 0, n);
                }
            }
            if (!ok) {
                String code = "CONNECTOR_REQUEST_FAILED";
                try {
                    String candidate = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8)).optString("error");
                    if (candidate.matches("[A-Z_]{1,64}")) code = candidate;
                } catch (JSONException ignored) {}
                throw new ProxyError(status, code);
            }
            JSONObject result = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
            if (!result.optBoolean("ok", false)) throw new IOException("Invalid response");
            return result;
        } finally { c.disconnect(); }
    }

    @Override protected void onDestroy() {
        closed = true;
        sessions.clear();
        executor.shutdownNow();
        super.onDestroy();
    }
}
