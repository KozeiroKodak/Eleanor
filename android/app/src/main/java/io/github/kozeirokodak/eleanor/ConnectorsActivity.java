package io.github.kozeirokodak.eleanor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import java.lang.ref.WeakReference;
import java.net.URI;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** Public connectors are isolated from the owner-only motor and memory session. */
public final class ConnectorsActivity extends Activity {
    private static final int CONNECT = 31, DISCONNECT = 32;
    private static WeakReference<ConnectorsActivity> active = new WeakReference<>(null);
    // Provider tokens remain in process memory only, never in preferences or the private owner session.
    private static String githubInstallationUrl;
    private static final Map<String, DirectOAuthClient.Session> sessions = new HashMap<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Map<String, String> status = new HashMap<>();
    private LinearLayout list;
    private boolean busy;
    private volatile boolean closed;
    private Pending pending;
    private static final class Pending {
        final String provider, state, verifier;
        final long deadline;
        String ticket;
        Pending(String id) {
            provider=id; state=DirectOAuthProtocol.random(); verifier=DirectOAuthProtocol.random();
            deadline=SystemClock.elapsedRealtime()+600000;
        }
    }
    static void receiveCallback(Intent intent) {
        ConnectorsActivity target=active.get();
        if(target!=null && intent!=null && Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData()!=null)
            target.acceptCallback(intent.getDataString());
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        active = new WeakReference<>(this);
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
            title(list, status.getOrDefault(id, sessions.containsKey(id) ? "Sessão disponível; consulte seus recursos." : "Não conectado."), 14);
            button(list, "Conectar " + name(id), v -> authenticate(id, CONNECT)).setEnabled(!busy);
            button(list, "Consultar meus recursos", v -> authenticate(id, 0)).setEnabled(!busy);
            if("github".equals(id)&&githubInstallationUrl!=null)button(list,"Autorizar repositórios no GitHub",v -> startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(githubInstallationUrl)).addCategory(Intent.CATEGORY_BROWSABLE))).setEnabled(!busy);
            button(list, "Desconectar " + name(id), v -> authenticate(id, DISCONNECT)).setEnabled(!busy);
        }
        if (pending != null) button(list, "Cancelar autorização", v -> {
            String id=pending.provider;pending=null;message(id,"Autorização cancelada.");
        });
        UiTheme.applyTree((View) list.getParent().getParent(), UiSpec.load(this).theme);
    }

    private void message(String id, String value) {
        status.put(id, value);
        busy = false;
        render();
    }

    private void authenticate(String id, int operation) {
        if (busy || closed) return;
        DirectOAuthClient.Session session = sessions.get(id);
        if (operation == DISCONNECT) {
            if (session == null) { message(id,"Nenhuma sessão neste aparelho. Revogue autorizações anteriores no painel do provedor."); return; }
            new AlertDialog.Builder(this).setTitle("Desconectar " + name(id) + "?")
                .setMessage("Revogar a autorização da Eleanor neste provedor. Outros dispositivos com a mesma autorização também poderão perder acesso.")
                .setNegativeButton("Cancelar", null).setPositiveButton("Revogar", (d,w) -> disconnect(id,session)).show();
            return;
        }
        if (operation == 0 && session != null) { resources(id); return; }
        Pending flow = new Pending(id); pending = flow; busy = true;
        status.put(id,"Preparando autorização oficial de " + name(id) + "…");render();
        executor.execute(() -> {
            try {
                String challenge=DirectOAuthProtocol.challenge(flow.verifier);
                JSONObject reply=DirectOAuthClient.exchange(DirectOAuthClient.body("begin",id)
                    .put("state",flow.state).put("challenge",challenge));
                URI url=DirectOAuthProtocol.authorization(id,reply.getString("authorization_url"),flow.state,challenge);
                String ticket=reply.getString("ticket");
                String installationUrl="github".equals(id)?reply.getString("installation_url"):null;
                if(installationUrl!=null&&!installationUrl.matches("https://github\\.com/apps/[a-z0-9][a-z0-9-]{0,99}/installations/new"))throw new IOException("Invalid installation URL");
                if(!ticket.matches("[0-9]{10}\\.[A-Za-z0-9_-]{43}"))throw new IOException("Invalid ticket");
                runOnUiThread(() -> {
                    if(closed||pending!=flow)return;
                    flow.ticket=ticket;
                    if(installationUrl!=null)githubInstallationUrl=installationUrl;
                    status.put(id,"Autorize no próprio " + name(id) + " e retorne ao Eleanor.");render();
                    try { startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url.toString())).addCategory(Intent.CATEGORY_BROWSABLE)); }
                    catch(RuntimeException e){pending=null;message(id,"Não foi possível abrir o login oficial.");}
                });
            }catch(Exception e){runOnUiThread(() -> {
                if(closed||pending!=flow)return;pending=null;
                message(id,e instanceof DirectOAuthClient.Failure?((DirectOAuthClient.Failure)e).code:"Falha ao iniciar OAuth.");
            });}
        });
    }

    private void acceptCallback(String value) {
        Pending flow=pending;if(closed||flow==null||flow.ticket==null)return;
        if(SystemClock.elapsedRealtime()>=flow.deadline){pending=null;message(flow.provider,"Autorização expirada.");return;}
        String code;
        try{code=DirectOAuthProtocol.callback(flow.provider,URI.create(value),flow.state);}
        catch(IllegalArgumentException e){return;}
        pending=null; // Consume state before the exchange. Replayed callbacks cannot be accepted.
        if(code==null){message(flow.provider,"Autorização cancelada.");return;}
        status.put(flow.provider,"Concluindo autorização…");render();
        executor.execute(() -> {
            try {
                DirectOAuthClient.Session session=new DirectOAuthClient.Session(
                    DirectOAuthClient.exchange(DirectOAuthClient.body("exchange",flow.provider)
                        .put("state",flow.state).put("verifier",flow.verifier).put("ticket",flow.ticket).put("code",code)));
                runOnUiThread(() -> {if(closed)return;sessions.put(flow.provider,session);busy=false;resources(flow.provider);});
            }catch(Exception e){runOnUiThread(() -> {if(!closed)message(flow.provider,e instanceof DirectOAuthClient.Failure?((DirectOAuthClient.Failure)e).code:"Falha na troca OAuth.");});}
        });
    }

    private void disconnect(String id, DirectOAuthClient.Session session) {
        if(busy||closed||sessions.get(id)!=session)return;
        busy=true;status.put(id,"Revogando autorização…");render();
        executor.execute(() -> {
            DirectOAuthClient.Session current=session;
            try {
                if(current.expired())current=DirectOAuthClient.refresh(id,current);
                DirectOAuthClient.revoke(id,current);
                runOnUiThread(() -> {if(sessions.get(id)==session)sessions.remove(id);if(!closed)message(id,"Autorização revogada.");});
            }catch(Exception e){
                DirectOAuthClient.Session refreshed=current;
                runOnUiThread(() -> {if(sessions.get(id)==session)sessions.put(id,refreshed);if(!closed)message(id,"Revogação não confirmada. Tente novamente.");});
            }
        });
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
        DirectOAuthClient.Session original=sessions.get(id);
        if(busy||closed||original==null)return;
        busy=true;status.put(id,"Consultando " + name(id) + "…");render();
        executor.execute(() -> {
            DirectOAuthClient.Session current=original;
            try {
                if(current.expired())current=DirectOAuthClient.refresh(id,current);
                JSONObject response=DirectOAuthClient.resources(id,current,body);
                DirectOAuthClient.Session refreshed=current;
                runOnUiThread(() -> {
                    if(sessions.get(id)!=original)return;
                    sessions.put(id,refreshed);if(closed)return;busy=false;
                    try{result.accept(response);}catch(Exception e){message(id,"Resposta de recursos inválida.");}
                });
            }catch(Exception e){
                DirectOAuthClient.Session refreshed=current;
                runOnUiThread(() -> {
                    if(sessions.get(id)!=original)return;
                    if(e instanceof DirectOAuthClient.Failure && ((DirectOAuthClient.Failure)e).status==401)sessions.remove(id);
                    else sessions.put(id,refreshed);
                    if(!closed)message(id,e instanceof DirectOAuthClient.Failure?((DirectOAuthClient.Failure)e).code:"Não foi possível consultar o serviço.");
                });
            }
        });
    }

    private void resources(String id) {
        if ("github".equals(id)) {
            invoke(id, payload("github_installations"), response -> {
                JSONArray items = response.getJSONArray("installations");
                message(id, items.length()==0?"Autorize os repositórios no GitHub e consulte novamente.":"Acesso GitHub verificado.");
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

    @Override protected void onDestroy() {
        closed = true;
        pending=null;
        if(active.get()==this)active.clear();
        executor.shutdownNow();
        super.onDestroy();
    }
}
