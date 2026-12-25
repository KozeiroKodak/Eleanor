package io.github.kozeirokodak.eleanor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

/** Separate settings screen with Auth0 login, authenticated tests, and confirmed write actions. */
public final class ConnectorsActivity extends Activity {
    private static final String DEFAULT_REPO = "KozeiroKodak/Eleanor";
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Map<String, Integer> generation = new HashMap<>();
    private final Map<String, String> status = new HashMap<>();
    private SharedPreferences prefs;
    private SharedPreferences authPrefs;
    private IntegrationSpec spec;
    private LinearLayout list;
    private boolean closed;
    private boolean authBusy;
    private String authMessage = "";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("connectors", MODE_PRIVATE);
        authPrefs = OnlineResearch.prefs(this);
        SupabaseSession.init(this);
        spec = IntegrationSpec.load(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);
        title(root, spec.label("connectors_title", "Conectores"), 23);
        button(root, spec.label("connectors_back", "Voltar às configurações"), v -> finish());
        TextView intro = new TextView(this);
        intro.setText(spec.label("connectors_intro",
            "Conecte GitHub e Supabase via Auth0 (Universal Login + PKCE). Tokens do GitHub ficam somente no servidor (Token Vault); ações de escrita exigem confirmação explícita."));
        root.addView(intro);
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

    private boolean enabled(String id) { return prefs.getBoolean("enabled." + id, false); }
    private int next(String id) { int n = generation.getOrDefault(id, 0) + 1; generation.put(id, n); return n; }

    private void render() {
        list.removeAllViews();
        title(list, "Conta Auth0 (Supabase + GitHub)", 19);
        title(list, SupabaseSession.status(authPrefs), 14);
        if (!authMessage.isEmpty()) title(list, authMessage, 14);
        if (!authBusy) {
            boolean auth0Session = SupabaseSession.auth0Session(authPrefs);
            boolean sessionPresent = SupabaseSession.present(authPrefs);
            if (!auth0Session && SupabaseSession.auth0Configured(this)) {
                button(list, "Entrar com Auth0", v -> login());
            }
            if (sessionPresent) {
                button(list, auth0Session ? "Sair do Auth0 neste aparelho" : "Sair do Supabase neste aparelho", v -> logout());
            }
        } else {
            title(list, "Autenticando…", 14);
        }

        title(list, spec.label("active", "Meus conectores"), 19);
        boolean any = false;
        for (ConnectorCatalog.Adapter a : ConnectorCatalog.available(spec)) {
            if (enabled(a.id())) { any = true; row(a, true); }
        }
        if (!any) title(list, spec.label("empty", "Nenhum conector adicionado."), 14);

        title(list, spec.label("available", "Disponíveis para adicionar"), 19);
        boolean others = false;
        for (ConnectorCatalog.Adapter a : ConnectorCatalog.available(spec)) {
            if (!enabled(a.id())) { others = true; row(a, false); }
        }
        if (!others) title(list, spec.label("all_added", "Todos os conectores disponíveis foram adicionados."), 14);

        title(list, spec.label("future_title", "Novas integrações"), 19);
        title(list, spec.label("future_help", "Outros conectores poderão ser disponibilizados em atualizações compatíveis."), 14);
        UiTheme.applyTree((View) list.getParent().getParent(), UiSpec.load(this).theme);
    }

    private void login() {
        if (authBusy || closed) return;
        authBusy = true;
        authMessage = "";
        render();
        SupabaseSession.login(this, authPrefs,
            () -> runOnUiThread(() -> {
                if (closed) return;
                authBusy = false;
                authMessage = "Login Auth0 concluído.";
                render();
            }),
            msg -> runOnUiThread(() -> {
                if (closed) return;
                authBusy = false;
                authMessage = msg;
                render();
            }));
    }

    private void logout() {
        if (authBusy || closed) return;
        authBusy = true;
        authMessage = "";
        render();
        SupabaseSession.logout(this, authPrefs,
            () -> runOnUiThread(() -> {
                if (closed) return;
                authBusy = false;
                authMessage = "Sessão Auth0 encerrada.";
                render();
            }),
            msg -> runOnUiThread(() -> {
                if (closed) return;
                authBusy = false;
                authMessage = msg;
                render();
            }));
    }

    private void row(ConnectorCatalog.Adapter a, boolean active) {
        String name = spec.label(a.id() + "_name", a.name());
        title(list, name, 18);
        title(list, a.target(), 14);
        title(list, spec.label(a.id() + "_help", a.description()), 14);
        if (!active) {
            button(list, spec.label("add", "Adicionar") + " " + name, v -> {
                if (prefs.edit().putBoolean("enabled." + a.id(), true).commit()) {
                    status.remove(a.id());
                    render();
                } else {
                    Toast.makeText(this, "Não foi possível salvar a configuração.", Toast.LENGTH_SHORT).show();
                }
            });
            return;
        }
        String current = status.getOrDefault(a.id(), "Adicionado — acesso ainda não verificado.");
        title(list, current, 14);
        boolean busy = "Verificando acesso…".equals(current);
        Button test = button(list, spec.label("test", "Testar conexão pública"), v -> testPublic(a));
        test.setEnabled(!busy);

        // Ações autenticadas de conectores exigem sessão Auth0 ativa (Token Vault não existe no caminho legado).
        if (SupabaseSession.auth0Session(authPrefs)) {
            if ("supabase".equals(a.id())) {
                Button authRead = button(list, "Testar acesso autenticado (Auth0)", v ->
                    runProxy(a, ConnectorActionPolicy.Action.SUPABASE_MEMORY_STATUS, "", "", "", false));
                authRead.setEnabled(!busy);
                Button noteWrite = button(list, "Registrar nota em eleonor_memory", v -> promptSupabaseNote(a));
                noteWrite.setEnabled(!busy);
            } else if ("github".equals(a.id())) {
                Button link = button(list, "Vincular conta GitHub", v -> startActivity(
                    GithubLinkActivity.newRequest(this)));
                link.setEnabled(!busy);
                Button authRead = button(list, "Testar GitHub via Token Vault", v ->
                    runProxy(a, ConnectorActionPolicy.Action.GITHUB_REPO_INFO, DEFAULT_REPO, "", "", false));
                authRead.setEnabled(!busy);
                Button issuesRead = button(list, "Listar issues abertas", v ->
                    runProxy(a, ConnectorActionPolicy.Action.GITHUB_LIST_ISSUES, DEFAULT_REPO, "", "", false));
                issuesRead.setEnabled(!busy);
                Button issueWrite = button(list, "Criar issue (com confirmação)", v -> promptGitHubIssue(a));
                issueWrite.setEnabled(!busy);
            }
        }

        button(list, spec.label("remove", "Remover") + " " + name, v -> {
            if (!prefs.edit().remove("enabled." + a.id()).commit()) {
                Toast.makeText(this, "Não foi possível remover a configuração.", Toast.LENGTH_SHORT).show();
                return;
            }
            next(a.id());
            status.remove(a.id());
            render();
        });
    }

    private void promptGitHubIssue(ConnectorCatalog.Adapter a) {
        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        EditText repo = new EditText(this);
        repo.setHint("Repositório (KozeiroKodak/...)");
        repo.setText(DEFAULT_REPO);
        repo.setSingleLine(true);
        fields.addView(repo);
        EditText issueTitle = new EditText(this);
        issueTitle.setHint("Título da issue");
        issueTitle.setSingleLine(true);
        fields.addView(issueTitle);
        EditText issueBody = new EditText(this);
        issueBody.setHint("Descrição (opcional)");
        fields.addView(issueBody);
        new AlertDialog.Builder(this)
            .setTitle("Preparar issue no GitHub")
            .setView(fields)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Pré-visualizar", (d, w) -> {
                String r = repo.getText().toString().trim();
                String t = issueTitle.getText().toString().trim();
                String b = issueBody.getText().toString().trim();
                String err = ConnectorActionPolicy.validate(ConnectorActionPolicy.Action.GITHUB_CREATE_ISSUE, r, t, b, true);
                if (!err.isEmpty()) {
                    status.put(a.id(), "Bloqueado — " + err);
                    render();
                    return;
                }
                confirmWrite(a, ConnectorActionPolicy.Action.GITHUB_CREATE_ISSUE, r, t, b);
            })
            .show();
    }

    private void promptSupabaseNote(ConnectorCatalog.Adapter a) {
        EditText note = new EditText(this);
        note.setHint("Texto da nota para eleonor_memory.timeline");
        new AlertDialog.Builder(this)
            .setTitle("Preparar nota no Supabase")
            .setView(note)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Pré-visualizar", (d, w) -> {
                String n = note.getText().toString().trim();
                String err = ConnectorActionPolicy.validate(ConnectorActionPolicy.Action.SUPABASE_APPEND_NOTE, "", "", n, true);
                if (!err.isEmpty()) {
                    status.put(a.id(), "Bloqueado — " + err);
                    render();
                    return;
                }
                confirmWrite(a, ConnectorActionPolicy.Action.SUPABASE_APPEND_NOTE, "", "", n);
            })
            .show();
    }

    private void confirmWrite(ConnectorCatalog.Adapter a, ConnectorActionPolicy.Action action,
                              String repo, String title, String body) {
        new AlertDialog.Builder(this)
            .setTitle("Confirmar ação de escrita")
            .setMessage(ConnectorActionPolicy.preview(action, repo, title, body))
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Confirmar e executar", (d, w) ->
                runProxy(a, action, repo, title, body, true))
            .show();
    }

    private void testPublic(ConnectorCatalog.Adapter a) {
        if (!enabled(a.id()) || closed) return;
        int ticket = next(a.id());
        status.put(a.id(), "Verificando acesso…");
        render();
        executor.execute(() -> {
            String result;
            try {
                ConnectorCatalog.ProbeResult x = a.probe(spec);
                result = (x.ok ? "Verificado — " : "Falha — ") + x.message;
            } catch (Exception e) {
                result = "Falha — " + ConnectorCatalog.error(e);
            }
            final String message = result;
            runOnUiThread(() -> {
                if (closed || !enabled(a.id()) || generation.getOrDefault(a.id(), 0) != ticket) return;
                status.put(a.id(), message);
                render();
            });
        });
    }

    private void runProxy(ConnectorCatalog.Adapter a, ConnectorActionPolicy.Action action,
                          String repo, String title, String body, boolean confirmed) {
        if (!enabled(a.id()) || closed) return;
        int ticket = next(a.id());
        status.put(a.id(), "Verificando acesso…");
        render();
        executor.execute(() -> {
            String result;
            try {
                ConnectorCatalog.ProbeResult x = ConnectorCatalog.invokeAuthenticated(
                    authPrefs, action, repo, title, body, confirmed,
                    () -> closed || !enabled(a.id()) || generation.getOrDefault(a.id(), 0) != ticket);
                result = (x.ok ? "Verificado — " : "Falha — ") + x.message;
            } catch (Exception e) {
                result = "Falha — " + SupabaseSession.describe(e);
            }
            final String message = result;
            runOnUiThread(() -> {
                if (closed || !enabled(a.id()) || generation.getOrDefault(a.id(), 0) != ticket) return;
                status.put(a.id(), message);
                render();
            });
        });
    }

    @Override protected void onDestroy() {
        closed = true;
        executor.shutdownNow();
        super.onDestroy();
    }
}
