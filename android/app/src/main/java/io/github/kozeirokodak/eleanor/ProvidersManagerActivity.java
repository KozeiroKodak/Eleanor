// ProvidersManagerActivity.java - UI for managing universal providers
// Inspired by OpenCode's /connect and /models UI

package io.github.kozeirokodak.eleanor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.*;
import org.json.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class ProvidersManagerActivity extends Activity {
    private static final int PICK_CSV = 101;
    private static final int PICK_CSV_EXPORT = 102;

    private UniversalProviderManager manager;
    private RecyclerView list;
    private ProviderAdapter adapter;
    private TextView emptyView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            manager = new UniversalProviderManager(this);
        } catch (Exception e) {
            Toast.makeText(this, "Erro ao inicializar gerenciador: " + e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        setContentView(createLayout());
        loadProviders();
    }

    private View createLayout() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(p, p, p, p);

        // Header
        TextView title = new TextView(this);
        title.setText("Gerenciador Universal de Provedores");
        title.setTextSize(24);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Conecte, configure e descubra modelos de provedores de IA. Inspirado no /connect do OpenCode.");
        subtitle.setTextSize(14);
        subtitle.setTextColor(0xFF888888);
        root.addView(subtitle);

        // Toolbar
        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setPadding(0, p, 0, p);

        Button btnAdd = new Button(this);
        btnAdd.setText("Adicionar Provedor");
        btnAdd.setOnClickListener(v -> showAddProviderDialog());
        toolbar.addView(btnAdd);

        Button btnImport = new Button(this);
        btnImport.setText("Importar CSV");
        btnImport.setOnClickListener(v -> importCsv());
        toolbar.addView(btnImport);

        Button btnExport = new Button(this);
        btnExport.setText("Exportar CSV");
        btnExport.setOnClickListener(v -> exportCsv());
        toolbar.addView(btnExport);

        Button btnDiscover = new Button(this);
        btnDiscover.setText("Descobrir Modelos");
        btnDiscover.setOnClickListener(v -> discoverAllModels());
        toolbar.addView(btnDiscover);

        root.addView(toolbar);

        // Provider list
        list = new RecyclerView(this);
        list.setLayoutManager(new LinearLayoutManager(this));
        adapter = new ProviderAdapter();
        list.setAdapter(adapter);
        root.addView(list, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Empty view
        emptyView = new TextView(this);
        emptyView.setText("Nenhum provedor configurado.\nToque em 'Adicionar Provedor' para começar.");
        emptyView.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        emptyView.setTextColor(0xFF888888);
        emptyView.setVisibility(View.GONE);
        root.addView(emptyView, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        UiTheme.applyTree(root, UiSpec.load(this).theme);
        return root;
    }

    private void loadProviders() {
        List<UniversalProviderManager.ProviderConfig> providers = manager.getAllProviders();
        adapter.setProviders(providers);
        emptyView.setVisibility(providers.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void showAddProviderDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Adicionar Provedor");

        String[] options = {"De Template", "Personalizado", "Importar CSV"};
        builder.setItems(options, (dialog, which) -> {
            if (which == 0) showTemplateDialog();
            else if (which == 1) showCustomProviderDialog(null);
            else if (which == 2) importCsv();
        });
        builder.show();
    }

    private void showTemplateDialog() {
        List<UniversalProviderManager.ProviderTemplate> templates = UniversalProviderManager.getProviderTemplates();
        String[] names = new String[templates.size()];
        for (int i = 0; i < templates.size(); i++) names[i] = templates.get(i).name;

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Escolher Template");
        builder.setItems(names, (dialog, which) -> {
            UniversalProviderManager.ProviderTemplate t = templates.get(which);
            showCustomProviderDialog(t);
        });
        builder.show();
    }

    private void showCustomProviderDialog(@Nullable UniversalProviderManager.ProviderTemplate template) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(template != null ? "Configurar " + template.name : "Provedor Personalizado");

        ScrollView scroll = new ScrollView(this);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int p = (int) (16 * getResources().getDisplayMetrics().density);
        form.setPadding(p, p, p, p);
        scroll.addView(form);

        EditText etId = createEditText("ID (auto se vazio)");
        EditText etName = createEditText("Nome *");
        EditText etEndpoint = createEditText("Endpoint HTTPS *");
        EditText etModelsEndpoint = createEditText("Models Endpoint (opcional)");
        EditText etAuthHeader = createEditText("Header de Autenticação");
        EditText etDefaultModel = createEditText("Modelo Padrão (opcional)");
        EditText etPriority = createEditText("Prioridade (1-1000)");

        Spinner spType = new Spinner(this);
        String[] types = {"openai-compatible", "anthropic-compatible", "gemini", "custom"};
        spType.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, types));

        Spinner spAuth = new Spinner(this);
        String[] authTypes = {"bearer", "api-key", "oauth", "none"};
        spAuth.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, authTypes));

        if (template != null) {
            etId.setText(template.id);
            etName.setText(template.name);
            etEndpoint.setText(template.endpoint);
            etModelsEndpoint.setText(template.modelsEndpoint);
            etAuthHeader.setText(template.authHeader);
            etDefaultModel.setText(template.defaultModel);
            setSpinnerSelection(spType, template.type);
            setSpinnerSelection(spAuth, template.authType);
        } else {
            etAuthHeader.setText("Authorization");
            etPriority.setText("100");
        }

        addFormRow(form, "ID", etId, p);
        addFormRow(form, "Nome", etName, p);
        addFormRow(form, "Tipo", spType, p);
        addFormRow(form, "Endpoint", etEndpoint, p);
        addFormRow(form, "Models Endpoint", etModelsEndpoint, p);
        addFormRow(form, "Autenticação", spAuth, p);
        addFormRow(form, "Auth Header", etAuthHeader, p);
        addFormRow(form, "Modelo Padrão", etDefaultModel, p);
        addFormRow(form, "Prioridade", etPriority, p);

        builder.setView(scroll);
        builder.setPositiveButton("Salvar", (dialog, which) -> {
            String id = etId.getText().toString().trim();
            String name = etName.getText().toString().trim();
            String endpoint = etEndpoint.getText().toString().trim();
            String modelsEndpoint = etModelsEndpoint.getText().toString().trim();
            String authHeader = etAuthHeader.getText().toString().trim();
            String defaultModel = etDefaultModel.getText().toString().trim();
            String type = types[spType.getSelectedItemPosition()];
            String authType = authTypes[spAuth.getSelectedItemPosition()];
            int priority = 100;
            try { priority = Integer.parseInt(etPriority.getText().toString().trim()); } catch (NumberFormatException ex) {}

            if (name.isEmpty() || endpoint.isEmpty()) {
                Toast.makeText(this, "Nome e Endpoint são obrigatórios", Toast.LENGTH_SHORT).show();
                return;
            }
            if (!endpoint.startsWith("https://")) {
                Toast.makeText(this, "Endpoint deve usar HTTPS", Toast.LENGTH_SHORT).show();
                return;
            }

            UniversalProviderManager.ProviderConfig config = new UniversalProviderManager.ProviderConfig();
            config.id = id.isEmpty() ? name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "-") : id;
            config.name = name;
            config.type = type;
            config.endpoint = endpoint;
            config.modelsEndpoint = modelsEndpoint;
            config.authType = authType;
            config.authHeader = authHeader.isEmpty() ? "Authorization" : authHeader;
            config.defaultModel = defaultModel;
            config.enabled = true;
            config.priority = Math.max(1, Math.min(1000, priority));
            try {
                config.metadata = new JSONObject()
                    .put("method", "POST")
                    .put("responsePath", "choices.0.message.content");
            } catch (JSONException ignored) {}

            if (manager.upsertProvider(config)) {
                Toast.makeText(this, "Provedor salvo", Toast.LENGTH_SHORT).show();
                loadProviders();
            } else {
                Toast.makeText(this, "Configuração inválida", Toast.LENGTH_SHORT).show();
            }
        });
        builder.setNegativeButton("Cancelar", null);
        builder.show();
    }

    private EditText createEditText(String hint) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return et;
    }

    private void addFormRow(LinearLayout parent, String label, View field, int padding) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        tv.setPadding(0, padding, padding, 0);
        parent.addView(tv);
        parent.addView(field);
    }

    private void setSpinnerSelection(Spinner spinner, String value) {
        ArrayAdapter<String> adapter = (ArrayAdapter<String>) spinner.getAdapter();
        for (int i = 0; i < adapter.getCount(); i++) {
            if (adapter.getItem(i).equals(value)) {
                spinner.setSelection(i);
                break;
            }
        }
    }

    private void importCsv() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .setType("text/*")
            .addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(intent, PICK_CSV);
    }

    private void exportCsv() {
        String csv = manager.exportToCsv();
        try {
            File file = new File(getCacheDir(), "providers_export.csv");
            FileOutputStream fos = new FileOutputStream(file);
            fos.write(csv.getBytes(StandardCharsets.UTF_8));
            fos.close();

            Intent intent = new Intent(Intent.ACTION_SEND)
                .setType("text/csv")
                .putExtra(Intent.EXTRA_STREAM, Uri.fromFile(file))
                .putExtra(Intent.EXTRA_SUBJECT, "Provedores Eleanor Export");
            startActivityForResult(Intent.createChooser(intent, "Exportar CSV"), PICK_CSV_EXPORT);
        } catch (Exception e) {
            Toast.makeText(this, "Erro ao exportar: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void discoverAllModels() {
        new Thread(() -> {
            try {
                List<UniversalProviderManager.DiscoveredModels> results = manager.discoverAllModels();
                runOnUiThread(() -> {
                    StringBuilder sb = new StringBuilder("Descoberta concluída:\n");
                    for (UniversalProviderManager.DiscoveredModels dm : results) {
                        sb.append("• ").append(dm.providerId).append(": ");
                        if (dm.error != null) sb.append("Erro: ").append(dm.error);
                        else sb.append(dm.models.size()).append(" modelos");
                        sb.append("\n");
                    }
                    new AlertDialog.Builder(this)
                        .setTitle("Descoberta de Modelos")
                        .setMessage(sb.toString())
                        .setPositiveButton("OK", null)
                        .show();
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "Erro: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;

        if (requestCode == PICK_CSV) {
            try (InputStream in = getContentResolver().openInputStream(data.getData())) {
                BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) sb.append(line).append("\n");

                UniversalProviderManager.ImportResult result = manager.importFromCsv(sb.toString());
                String msg = result.imported + " provedores importados";
                if (!result.errors.isEmpty()) msg += "\nErros: " + String.join(", ", result.errors);
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                loadProviders();
            } catch (Exception e) {
                Toast.makeText(this, "Erro na importação: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
    }

    private class ProviderAdapter extends RecyclerView.Adapter<ProviderViewHolder> {
        private List<UniversalProviderManager.ProviderConfig> providers = new ArrayList<>();

        void setProviders(List<UniversalProviderManager.ProviderConfig> list) {
            providers = new ArrayList<>(list);
            notifyDataSetChanged();
        }

        @Override
        public ProviderViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                .inflate(android.R.layout.simple_list_item_2, parent, false);
            return new ProviderViewHolder(v);
        }

        @Override
        public void onBindViewHolder(ProviderViewHolder holder, int position) {
            UniversalProviderManager.ProviderConfig p = providers.get(position);
            holder.text1.setText(p.name + " (" + p.id + ")");
            String status = p.enabled ? "Ativado" : "Desativado";
            status += " | " + p.type + " | Prioridade: " + p.priority;
            if (p.defaultModel != null && !p.defaultModel.isEmpty()) {
                status += " | Modelo: " + p.defaultModel;
            }
            try {
                status += " | Contas: " + manager.getAccounts(p.id).size();
            } catch (Exception ignored) {}
            holder.text2.setText(status);
            holder.text2.setTextColor(p.enabled ? 0xFF4CAF50 : 0xFFF44336);

            holder.itemView.setOnClickListener(v -> showProviderOptions(p));
            holder.itemView.setOnLongClickListener(v -> {
                testProvider(p);
                return true;
            });
        }

        @Override
        public int getItemCount() {
            return providers.size();
        }
    }

    private static class ProviderViewHolder extends RecyclerView.ViewHolder {
        final TextView text1, text2;
        ProviderViewHolder(View v) {
            super(v);
            text1 = v.findViewById(android.R.id.text1);
            text2 = v.findViewById(android.R.id.text2);
        }
    }

    private void showProviderOptions(UniversalProviderManager.ProviderConfig provider) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(provider.name);

        String[] options = {
            "Editar",
            provider.enabled ? "Desativar" : "Ativar",
            "Testar Conexão",
            "Descobrir Modelos",
            "Configurar Credenciais",
            "Alterar Prioridade",
            "Remover"
        };

        builder.setItems(options, (dialog, which) -> {
            switch (which) {
                case 0: showCustomProviderDialog(null); break; // Edit - would need to pre-fill
                case 1: toggleProvider(provider); break;
                case 2: testProvider(provider); break;
                case 3: discoverModels(provider); break;
                case 4: configureCredentials(provider); break;
                case 5: changePriority(provider); break;
                case 6: removeProvider(provider); break;
            }
        });
        builder.show();
    }

    private void toggleProvider(UniversalProviderManager.ProviderConfig provider) {
        manager.setProviderEnabled(provider.id, !provider.enabled);
        Toast.makeText(this, provider.enabled ? "Desativado" : "Ativado", Toast.LENGTH_SHORT).show();
        loadProviders();
    }

    private void testProvider(UniversalProviderManager.ProviderConfig provider) {
        new Thread(() -> {
            UniversalProviderManager.ProviderStatus status = manager.testProvider(provider);
            runOnUiThread(() -> {
                String msg = status.authenticated ? "Conexão OK" : "Falha: " + status.error;
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
            });
        }).start();
    }

    private void discoverModels(UniversalProviderManager.ProviderConfig provider) {
        new Thread(() -> {
            try {
                UniversalProviderManager.DiscoveredModels dm = manager.discoverModels(provider);
                runOnUiThread(() -> {
                    if (dm.error != null) {
                        Toast.makeText(this, "Erro: " + dm.error, Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this, dm.models.size() + " modelos descobertos", Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "Erro: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void configureCredentials(UniversalProviderManager.ProviderConfig provider) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Credenciais para " + provider.name);

        EditText etApiKey = new EditText(this);
        etApiKey.setHint("API Key");
        if (provider.authType.equals("api-key")) etApiKey.setHint("API Key (x-goog-api-key, etc)");
        if (provider.authType.equals("bearer")) etApiKey.setHint("Bearer Token");

        UniversalProviderManager.ProviderCredentials existing = manager.getCredentials(provider.id);
        if (existing != null && existing.apiKey != null) {
            etApiKey.setText(existing.apiKey);
        }

        builder.setView(etApiKey);
        builder.setPositiveButton("Salvar", (dialog, which) -> {
            String key = etApiKey.getText().toString().trim();
            if (!key.isEmpty()) {
                UniversalProviderManager.ProviderCredentials creds = new UniversalProviderManager.ProviderCredentials();
                creds.providerId = provider.id;
                creds.apiKey = key;
                manager.setCredentials(creds);
                Toast.makeText(this, "Credenciais salvas (criptografadas)", Toast.LENGTH_SHORT).show();
            } else {
                manager.removeCredentials(provider.id);
                Toast.makeText(this, "Credenciais removidas", Toast.LENGTH_SHORT).show();
            }
        });
        builder.setNegativeButton("Cancelar", null);
        builder.show();
    }

    private void changePriority(UniversalProviderManager.ProviderConfig provider) {
        EditText et = new EditText(this);
        et.setText(String.valueOf(provider.priority));
        et.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);

        new AlertDialog.Builder(this)
            .setTitle("Prioridade para " + provider.name)
            .setView(et)
            .setPositiveButton("OK", (dialog, which) -> {
                try {
                    int p = Integer.parseInt(et.getText().toString().trim());
                    if (manager.setProviderPriority(provider.id, p)) {
                        Toast.makeText(this, "Prioridade atualizada", Toast.LENGTH_SHORT).show();
                        loadProviders();
                    }
                } catch (NumberFormatException ex) {
                    Toast.makeText(this, "Valor inválido", Toast.LENGTH_SHORT).show();
                }
            })
            .setNegativeButton("Cancelar", null)
            .show();
    }

    private void removeProvider(UniversalProviderManager.ProviderConfig provider) {
        new AlertDialog.Builder(this)
            .setTitle("Remover " + provider.name + "?")
            .setMessage("Esta ação não pode ser desfeita. Credenciais também serão removidas.")
            .setPositiveButton("Remover", (dialog, which) -> {
                if (manager.removeProvider(provider.id)) {
                    Toast.makeText(this, "Provedor removido", Toast.LENGTH_SHORT).show();
                    loadProviders();
                }
            })
            .setNegativeButton("Cancelar", null)
            .show();
    }
}
