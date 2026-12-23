package io.github.kozeirokodak.eleanor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Fluxo de conexão de provedores em estilo OpenCode (/conect e /models) como
 * máquina de estados local e determinística: sem chamada neural, sem gateway
 * e sem rede nesta classe. Efeitos (credenciais, rede, UI) são executados pelo
 * host (MainActivity) a partir de {@link Outcome}.
 *
 * Segurança:
 * - Segredos nunca aparecem em {@code Outcome.text}; a única forma de exibição
 *   é {@link #mask(String)} (máscara com 4 últimos caracteres).
 * - A captura de segredo ocorre fora do prompt, do histórico visível, do
 *   contexto de sessão e de qualquer envio a modelo/gateway (ver
 *   MainActivity.submit/inferMessage/sendTranscript).
 * - Entrada falada durante a fase de segredo é recusada ({@code spokenInput}).
 * - Nenhum segredo é gravado neste repositório, em logs ou em MTP.
 *
 * Classe pura (sem android.*, sem org.json): testável via JUnit no CI.
 */
final class ProviderConnectFlow {

    // ==================== DADOS PUROS (snapshot do host) ====================

    /** Conta de credencial já mascarada (o host aplica {@link #mask}). */
    static final class AccountView {
        public String label;
        public boolean active;
        public String mask;

        AccountView() {}

        AccountView(String label, boolean active, String mask) {
            this.label = label;
            this.active = active;
            this.mask = mask;
        }
    }

    /** Provedor configurado (registro local + módulo OTA assinado). */
    static final class ProviderView {
        public String id;
        public String name;
        public String type;
        public String authType;
        public String authHeader;
        public String endpoint;
        public String modelsEndpoint;
        public String defaultModel;
        public boolean enabled;
        public int priority;
        public boolean gatewayManaged; // id presente em OnlineMode.PROVIDERS (exceto "auto")
        public List<AccountView> accounts = new ArrayList<>();
        public List<String> models = new ArrayList<>(); // descobertos em cache (limitado pelo host)
        public boolean hasCachedModels;
    }

    /** Template de provedor disponível para adicionar (não configurado). */
    static final class TemplateView {
        public String id;
        public String name;
        public String authType;
        public String authHeader;
        public String defaultModel;
        public String modelsEndpoint;

        TemplateView() {}

        TemplateView(String id, String name, String authType, String authHeader,
                     String defaultModel, String modelsEndpoint) {
            this.id = id;
            this.name = name;
            this.authType = authType;
            this.authHeader = authHeader;
            this.defaultModel = defaultModel;
            this.modelsEndpoint = modelsEndpoint;
        }
    }

    static final class Snapshot {
        public List<ProviderView> providers = new ArrayList<>();
        public List<TemplateView> templates = new ArrayList<>();
    }

    // ==================== RESULTADO PARA O HOST ====================

    enum Kind { NONE, EXECUTE }

    enum Command {
        NONE,
        CONNECT_TEMPLATE, // criar provedor a partir de template + salvar credencial (secret)
        CONNECT_CUSTOM,   // criar provedor personalizado + salvar credencial (secret; null se authType=none)
        ADD_ACCOUNT,      // adicionar conta a provedor existente (secret)
        TEST_PROVIDER,
        DISCOVER_MODELS,
        SET_MODEL,        // model + providerId
        TOGGLE_PROVIDER,
        SET_PRIORITY,     // priority
        REMOVE_PROVIDER,
        ACTIVATE_ACCOUNT, // label
        RENAME_ACCOUNT,   // label (antigo) + newLabel
        REMOVE_ACCOUNT,   // label
        OPEN_PANEL
    }

    /**
     * Resultado de um passo do fluxo. {@code secret} é de uso único: o host
     * deve gravá-lo (criptografado) e descartar a referência; nunca logar.
     */
    static final class Outcome {
        public String text;      // texto para exibição (já mascarado); null = nada imediato
        public boolean speak;    // sugerir leitura em voz (host decide conforme robotOn)
        public Kind kind = Kind.NONE;
        public Command command = Command.NONE;
        public String providerId;
        public String secret;
        public String label;
        public String newLabel;
        public String model;
        public int priority = -1;
        public boolean finished; // fluxo retorna a IDLE após este outcome
    }

    // ==================== ESTADO ====================

    private enum Phase {
        IDLE, PROVIDERS, CUSTOM_NAME, CUSTOM_ENDPOINT, CUSTOM_AUTH,
        SECRET, POST_SECRET, ACTIONS, ACCOUNTS, ACCOUNT_ACTION, ACCOUNT_LABEL,
        PRIORITY, DEFAULT_MODEL, REMOVE_CONFIRM, REMOVE_ACCOUNT_CONFIRM, MODELS
    }

    private enum SecretOrigin { ADD_TEMPLATE, ADD_CUSTOM, ADD_ACCOUNT }

    private enum LabelMode { ADD, RENAME }

    private static final Pattern MODEL_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_./:-]{0,120}");
    private static final int MAX_SECRET_CHARS = 1024;
    private static final int MODELS_PER_PROVIDER = 10;
    private static final int MODELS_TOTAL = 30;

    private Phase phase = Phase.IDLE;
    private boolean voice;
    private String providerId;
    private String providerName;
    private String templateId;
    private String customName;
    private String customEndpoint;
    private String customAuthType;
    private String customAuthHeader;
    private SecretOrigin secretOrigin = SecretOrigin.ADD_TEMPLATE;
    private String pendingLabel;
    private LabelMode labelMode = LabelMode.ADD;
    private Command lastCommand = Command.NONE;
    private String lastModel;

    // ==================== API PÚBLICA ====================

    boolean isActive() { return phase != Phase.IDLE; }

    /** true somente na fase de captura de segredo (gatilho de interceptação segura). */
    boolean awaitingSecret() { return phase == Phase.SECRET; }

    void cancel() { reset(); }

    /** Inicia o fluxo /conect: lista provedores configurados + templates. */
    String beginConnect(Snapshot snap, boolean voiceInitiated) {
        reset();
        voice = voiceInitiated;
        phase = Phase.PROVIDERS;
        return speakable("Conexão de provedores (estilo OpenCode).\n\n" + providersMenu(snap));
    }

    /** Inicia o fluxo /models: modelos dos provedores conectados. */
    String beginModels(Snapshot snap, boolean voiceInitiated) {
        reset();
        voice = voiceInitiated;
        phase = Phase.MODELS;
        return speakable(modelsMenu(snap));
    }

    /**
     * Processa uma entrada de texto do usuário. {@code spokenInput} indica
     * origem por voz (robô). Segredos: ver {@link #awaitingSecret()} — o host
     * captura a mensagem antes do prompt/histórico e chama este método com o
     * texto digitado.
     */
    Outcome input(String raw, Snapshot snap, boolean spokenInput) {
        Outcome o = new Outcome();
        o.speak = voice || spokenInput;
        String text = raw == null ? "" : raw.trim();
        String n = norm(text);
        if (phase == Phase.IDLE) return o;

        if (isCancel(n)) {
            reset();
            o.text = speakable("Conexão de provedores cancelada. Nenhuma alteração pendente.");
            return o;
        }

        switch (phase) {
            case PROVIDERS: return providersInput(text, n, snap, o);
            case CUSTOM_NAME: return customNameInput(text, n, o);
            case CUSTOM_ENDPOINT: return customEndpointInput(text, n, o);
            case CUSTOM_AUTH: return customAuthInput(n, o);
            case SECRET: return secretInput(text, n, spokenInput, o);
            case POST_SECRET: return postSecretInput(n, snap, o);
            case ACTIONS: return actionsInput(n, snap, o);
            case ACCOUNTS: return accountsInput(text, n, snap, o);
            case ACCOUNT_ACTION: return accountActionInput(n, snap, o);
            case ACCOUNT_LABEL: return accountLabelInput(text, n, snap, o);
            case PRIORITY: return priorityInput(n, snap, o);
            case DEFAULT_MODEL: return defaultModelInput(text, n, snap, o);
            case REMOVE_CONFIRM: return removeConfirmInput(n, snap, o);
            case REMOVE_ACCOUNT_CONFIRM: return removeAccountConfirmInput(n, snap, o);
            case MODELS: return modelsInput(n, snap, o);
            default:
                reset();
                return o;
        }
    }

    /**
     * Continuação após o host gravar (ou falhar ao gravar) uma credencial
     * oriunda de CONNECT_TEMPLATE/CONNECT_CUSTOM/ADD_ACCOUNT.
     */
    Outcome credentialSaved(boolean ok, String detail, Snapshot snap) {
        Outcome o = new Outcome();
        o.speak = voice;
        ProviderView pv = findProvider(snap, providerId);
        String name = pv != null ? pv.name : (providerName != null ? providerName : providerId);
        if (ok) {
            if (secretOrigin == SecretOrigin.ADD_ACCOUNT) {
                phase = Phase.ACCOUNTS;
                o.text = speakable(headline(detail) + "\n\n" + accountsMenu(pv));
            } else {
                phase = Phase.POST_SECRET;
                o.text = speakable(name + " configurado. " + detail
                    + "\n\nTestar conexão agora? (s/n)");
            }
        } else {
            if (secretOrigin == SecretOrigin.ADD_ACCOUNT) {
                phase = Phase.ACCOUNTS;
                o.text = speakable("Falha ao salvar a conta: " + detail + "\n\n"
                    + (pv != null ? accountsMenu(pv) : "Provedor não encontrado."));
            } else {
                phase = Phase.SECRET; // permite nova tentativa
                o.text = speakable("Falha ao salvar a credencial: " + detail
                    + "\n\nDigite a chave novamente, ou 'cancelar' para desistir.");
            }
        }
        return o;
    }

    /**
     * Continuação genérica após o host executar um {@link Command}: re-exibe o
     * menu da fase atual (ou conclui o fluxo), prependendo o resultado.
     */
    Outcome actionDone(boolean ok, String detail, Snapshot snap) {
        Outcome o = new Outcome();
        o.speak = voice;
        String prefix = (ok ? "" : "Falha: ") + (detail == null ? "" : detail);
        switch (lastCommand) {
            case TEST_PROVIDER:
                if (phase == Phase.POST_SECRET) {
                    reset();
                    o.text = speakable("Teste de conexão: " + prefix + ".\n\n"
                        + "Pronto. '/conect' gerencia contas e '/models' escolhe o modelo padrão.");
                } else {
                    o.text = speakable("Teste de conexão: " + prefix + ".\n\n" + currentMenu(snap));
                }
                break;
            case DISCOVER_MODELS:
                if (phase == Phase.MODELS) o.text = speakable(prefix + ".\n\n" + modelsMenu(snap));
                else o.text = speakable(prefix + ".\n\n" + currentMenu(snap));
                break;
            case REMOVE_PROVIDER: {
                String removed = providerName != null ? providerName : providerId; // capturar antes do reset
                reset();
                o.text = speakable("Provedor " + removed + " removido (credenciais incluídas).");
                break;
            }
            case SET_MODEL:
                if (phase == Phase.MODELS) {
                    String modelText = lastModelText(snap); // capturar antes do reset
                    reset();
                    o.text = speakable("Modelo definido: " + modelText + ".");
                } else {
                    o.text = speakable("Modelo padrão atualizado.\n\n" + currentMenu(snap));
                }
                break;
            case ACTIVATE_ACCOUNT:
            case RENAME_ACCOUNT:
            case REMOVE_ACCOUNT:
                phase = Phase.ACCOUNTS;
                o.text = speakable(prefix + ".\n\n" + currentMenu(snap));
                break;
            case CONNECT_TEMPLATE:
            case CONNECT_CUSTOM:
            case ADD_ACCOUNT:
                // handled via credentialSaved; here only generic fallback
                o.text = speakable(prefix + ".\n\n" + currentMenu(snap));
                break;
            case OPEN_PANEL:
                o.text = null; // o painel já abriu; texto de abertura saiu no próprio outcome
                break;
            case TOGGLE_PROVIDER:
            case SET_PRIORITY:
            default: {
                String menu = currentMenu(snap);
                o.text = speakable(menu == null
                    ? (prefix.isEmpty() ? "" : prefix + ".")
                    : (prefix.isEmpty() ? "" : prefix + ".\n\n") + menu);
                break;
            }
        }
        return o;
    }

    // ===== Acesso do host aos campos coletados do fluxo custom =====

    String customName() { return customName; }

    String customEndpoint() { return customEndpoint; }

    String customAuthType() { return customAuthType; }

    String customAuthHeader() { return customAuthHeader; }

    /** O host informa o id efetivo do provedor criado (custom) para etapas futuras. */
    void assignProvider(String id) {
        if (id != null && !id.isEmpty()) providerId = id;
    }

    /** Máscara de segredo: nunca revela mais que os 4 últimos caracteres. */
    static String mask(String secret) {
        if (secret == null || secret.isEmpty()) return "••••";
        int n = secret.length();
        String tail = n <= 4 ? "" : secret.substring(n - 4);
        return "••••" + tail;
    }

    // ==================== FASE PROVIDERS ====================

    private Outcome providersInput(String text, String n, Snapshot snap, Outcome o) {
        if (n.equals("0")) {
            reset();
            o.text = speakable("Conexão de provedores encerrada. '/conect' reabre o menu; '/models' escolhe modelos.");
            return o;
        }
        if (n.equals("painel") || n.equals("panel")) {
            reset();
            o.kind = Kind.EXECUTE;
            o.command = Command.OPEN_PANEL;
            o.finished = true;
            o.text = speakable("Abrindo o painel visual de provedores (CSV, edição avançada).");
            return o;
        }
        if (n.equals("personalizado") || n.equals("custom") || n.equals("novo") || n.equals("novo provedor")) {
            phase = Phase.CUSTOM_NAME;
            o.text = speakable("Novo provedor personalizado (tipo openai-compatible; para outros tipos use o painel).\n\n"
                + "Nome? (ex.: Meu Proxy)\n\nOu 'cancelar' para desistir.");
            return o;
        }
        List<Entry> entries = combined(snap);
        Entry e = selectEntry(n, text, entries);
        if (e == null) {
            o.text = speakable("Opção não reconhecida.\n\n" + providersMenu(snap));
            return o;
        }
        if (e.configured) {
            ProviderView pv = findProvider(snap, e.id);
            providerId = e.id;
            providerName = pv != null ? pv.name : e.name;
            phase = Phase.ACTIONS;
            o.text = speakable(pv != null ? actionsMenu(pv) : "Provedor não encontrado.");
            return o;
        }
        // template
        templateId = e.id;
        providerId = e.id;
        TemplateView t = findTemplate(snap, e.id);
        providerName = t != null ? t.name : e.name;
        if (t != null && "none".equals(t.authType)) {
            phase = Phase.POST_SECRET;
            o.kind = Kind.EXECUTE;
            o.command = Command.CONNECT_TEMPLATE;
            o.providerId = t.id;
            o.secret = null;
            return o;
        }
        secretOrigin = SecretOrigin.ADD_TEMPLATE;
        phase = Phase.SECRET;
        o.text = speakable("Adicionando " + providerName + " (autenticação: "
            + (t != null ? t.authType : "?") + "/" + (t != null ? t.authHeader : "?") + ").\n\n"
            + "Digite a chave de API. Ela fica apenas no aparelho (criptografada), fora do "
            + "histórico, do contexto e de qualquer modelo/gateway.\n\n"
            + "Ou 'cancelar' para desistir.");
        return o;
    }

    // ==================== FASE CUSTOM ====================

    private Outcome customNameInput(String text, String n, Outcome o) {
        if (text.isEmpty() || text.length() > 60 || text.indexOf('\n') >= 0) {
            o.text = speakable("Nome inválido (1 a 60 caracteres, sem quebras de linha). Tente de novo, ou 'cancelar'.");
            return o;
        }
        customName = text;
        phase = Phase.CUSTOM_ENDPOINT;
        o.text = speakable("Endpoint HTTPS de chat de " + customName + "?\n\n"
            + "Ex.: https://api.exemplo.com/v1/chat/completions\n\nOu 'cancelar' para desistir.");
        return o;
    }

    private Outcome customEndpointInput(String text, String n, Outcome o) {
        if (text.isEmpty() || !text.startsWith("https://") || text.contains(" ") || text.length() > 300) {
            o.text = speakable("Endpoint inválido. Deve começar com https:// e não conter espaços. Tente de novo, ou 'cancelar'.");
            return o;
        }
        customEndpoint = text;
        phase = Phase.CUSTOM_AUTH;
        o.text = speakable("Método de autenticação de " + customName + ":\n\n"
            + "1. Bearer token (header Authorization)\n"
            + "2. API key em header dedicado (X-Api-Key)\n"
            + "3. Nenhuma\n\nOu 'cancelar' para desistir.");
        return o;
    }

    private Outcome customAuthInput(String n, Outcome o) {
        String authType, authHeader;
        if (n.equals("1") || n.equals("bearer")) { authType = "bearer"; authHeader = "Authorization"; }
        else if (n.equals("2") || n.equals("api-key") || n.equals("apikey") || n.equals("key")) { authType = "api-key"; authHeader = "X-Api-Key"; }
        else if (n.equals("3") || n.equals("nenhuma") || n.equals("none")) { authType = "none"; authHeader = "Authorization"; }
        else {
            o.text = speakable("Opção inválida. Digite 1, 2 ou 3 — ou 'cancelar'.");
            return o;
        }
        customAuthType = authType;
        customAuthHeader = authHeader;
        secretOrigin = SecretOrigin.ADD_CUSTOM;
        providerId = null; // id será derivado do nome pelo host
        providerName = customName;
        if ("none".equals(authType)) {
            phase = Phase.POST_SECRET;
            o.kind = Kind.EXECUTE;
            o.command = Command.CONNECT_CUSTOM;
            o.secret = null;
            return o;
        }
        phase = Phase.SECRET;
        o.text = speakable("Digite a chave/token de " + customName + " (" + authType + ").\n\n"
            + "Ela fica apenas no aparelho (criptografada), fora do histórico e de qualquer modelo/gateway.\n\n"
            + "Ou 'cancelar' para desistir.");
        return o;
    }

    // ==================== FASE SECRET ====================

    private Outcome secretInput(String text, String n, boolean spokenInput, Outcome o) {
        if (spokenInput) {
            o.text = speakable("Por segurança, chaves e tokens são digitados — nunca recebidos por voz. "
                + "Digite a chave no campo de texto, ou 'cancelar' para desistir.");
            return o;
        }
        if (text.isEmpty()) {
            o.text = speakable("Chave vazia. Digite a chave, ou 'cancelar' para desistir.");
            return o;
        }
        if (text.length() > MAX_SECRET_CHARS) {
            o.text = speakable("Chave muito longa (máximo " + MAX_SECRET_CHARS + " caracteres). Tente de novo, ou 'cancelar'.");
            return o;
        }
        o.kind = Kind.EXECUTE;
        o.secret = text;
        switch (secretOrigin) {
            case ADD_ACCOUNT:
                o.command = Command.ADD_ACCOUNT;
                o.label = pendingLabel;
                o.providerId = providerId;
                break;
            case ADD_CUSTOM:
                o.command = Command.CONNECT_CUSTOM;
                break;
            case ADD_TEMPLATE:
            default:
                o.command = Command.CONNECT_TEMPLATE;
                o.providerId = templateId;
                break;
        }
        return o; // texto produzido por credentialSaved após o host gravar
    }

    // ==================== FASE POST_SECRET ====================

    private Outcome postSecretInput(String n, Snapshot snap, Outcome o) {
        if (isYes(n)) {
            lastCommand = Command.TEST_PROVIDER;
            o.kind = Kind.EXECUTE;
            o.command = Command.TEST_PROVIDER;
            o.providerId = providerId;
            return o;
        }
        if (isNo(n) || n.equals("pular") || n.equals("pular teste") || n.equals("next")) {
            reset();
            o.text = speakable("Pronto. '/conect' gerencia contas e '/models' escolhe o modelo padrão.");
            return o;
        }
        o.text = speakable("Digite 's' para testar a conexão agora, 'n' para pular — ou 'cancelar'.");
        return o;
    }

    // ==================== FASE ACTIONS ====================

    private Outcome actionsInput(String n, Snapshot snap, Outcome o) {
        Integer i = number(n);
        if (i == null) {
            o.text = speakable("Opção não reconhecida.\n\n" + currentMenu(snap));
            return o;
        }
        switch (i) {
            case 1:
                phase = Phase.ACCOUNTS;
                o.text = speakable(accountsMenu(findProvider(snap, providerId)));
                return o;
            case 2:
                lastCommand = Command.TEST_PROVIDER;
                o.kind = Kind.EXECUTE;
                o.command = Command.TEST_PROVIDER;
                o.providerId = providerId;
                return o;
            case 3:
                lastCommand = Command.DISCOVER_MODELS;
                o.kind = Kind.EXECUTE;
                o.command = Command.DISCOVER_MODELS;
                o.providerId = providerId;
                return o;
            case 4:
                lastCommand = Command.TOGGLE_PROVIDER;
                o.kind = Kind.EXECUTE;
                o.command = Command.TOGGLE_PROVIDER;
                o.providerId = providerId;
                return o;
            case 5:
                phase = Phase.PRIORITY;
                o.text = speakable("Nova prioridade (1 a 1000; maior = maior prioridade).\n\nOu '0' para voltar.");
                return o;
            // caso 6: DEFAULT_MODEL; caso 7: REMOVE_CONFIRM
            case 6:
                phase = Phase.DEFAULT_MODEL;
                o.text = speakable(defaultModelPrompt(findProvider(snap, providerId)));
                return o;
            case 7:
                phase = Phase.REMOVE_CONFIRM;
                o.text = speakable("Remover " + providerName + " e todas as suas contas/credenciais?\n\n"
                    + "Digite 'sim' para confirmar, 'não' para voltar.");
                return o;
            case 0:
                reset();
                o.text = speakable("Conexão de provedores encerrada. '/conect' reabre o menu; '/models' escolhe modelos.");
                return o;
            default:
                o.text = speakable("Opção não reconhecida.\n\n" + currentMenu(snap));
                return o;
        }
    }

    private String defaultModelPrompt(ProviderView pv) {
        StringBuilder sb = new StringBuilder("Modelo padrão para ");
        sb.append(pv != null ? pv.name : providerId).append(".\n\nDigite o ID do modelo");
        if (pv != null && pv.hasCachedModels && !pv.models.isEmpty()) {
            sb.append(" (ou 'd' para ver os descobertos: ");
            int shown = Math.min(5, pv.models.size());
            for (int i = 0; i < shown; i++) {
                if (i > 0) sb.append(", ");
                sb.append(pv.models.get(i));
            }
            if (pv.models.size() > shown) sb.append("…");
            sb.append(')');
        }
        sb.append(".\n\nOu '0' para voltar.");
        return sb.toString();
    }

    // ==================== FASE PRIORITY ====================

    private Outcome priorityInput(String n, Snapshot snap, Outcome o) {
        Integer i = number(n);
        if (i != null && i == 0) {
            phase = Phase.ACTIONS;
            o.text = speakable(currentMenu(snap));
            return o;
        }
        if (i == null) {
            o.text = speakable("Valor inválido. Digite um número de 1 a 1000, ou '0' para voltar.");
            return o;
        }
        if (i < 1 || i > 1000) {
            o.text = speakable("Fora do intervalo. Digite um número de 1 a 1000, ou '0' para voltar.");
            return o;
        }
        lastCommand = Command.SET_PRIORITY;
        o.kind = Kind.EXECUTE;
        o.command = Command.SET_PRIORITY;
        o.providerId = providerId;
        o.priority = i;
        return o;
    }

    // ==================== FASE DEFAULT_MODEL ====================

    private Outcome defaultModelInput(String text, String n, Snapshot snap, Outcome o) {
        ProviderView pv = findProvider(snap, providerId);
        if (n.equals("0")) {
            phase = Phase.ACTIONS;
            o.text = speakable(currentMenu(snap));
            return o;
        }
        if (n.equals("d") || n.equals("descobrir") || n.equals("lista")) {
            if (pv == null || !pv.hasCachedModels || pv.models.isEmpty()) {
                o.text = speakable("Sem modelos em cache para este provedor. Use a opção 3 do menu "
                    + "(Descobrir modelos) ou '0' para voltar.");
                return o;
            }
            StringBuilder sb = new StringBuilder("Modelos descobertos:\n");
            int shown = Math.min(MODELS_PER_PROVIDER, pv.models.size());
            for (int i = 0; i < shown; i++) sb.append(i + 1).append(". ").append(pv.models.get(i)).append('\n');
            if (pv.models.size() > shown) sb.append("… (").append(pv.models.size() - shown).append(" adicionais)\n");
            sb.append("\nDigite o ID do modelo para defini-lo, ou '0' para voltar.");
            o.text = speakable(sb.toString());
            return o;
        }
        // IDs de modelo diferenciam maiúsculas/minúsculas: validar o texto original.
        if (text == null || !MODEL_ID.matcher(text.trim()).matches()) {
            o.text = speakable("ID de modelo inválido (use apenas letras, números, . _ / : -). "
                + "Ou 'd' para ver descobertos, '0' para voltar.");
            return o;
        }
        lastCommand = Command.SET_MODEL;
        lastModel = text.trim();
        o.kind = Kind.EXECUTE;
        o.command = Command.SET_MODEL;
        o.providerId = providerId;
        o.model = lastModel;
        return o;
    }

    // ==================== FASE REMOVE_CONFIRM ====================

    private Outcome removeConfirmInput(String n, Snapshot snap, Outcome o) {
        if (isYes(n)) {
            lastCommand = Command.REMOVE_PROVIDER;
            o.kind = Kind.EXECUTE;
            o.command = Command.REMOVE_PROVIDER;
            o.providerId = providerId;
            o.finished = true;
            return o;
        }
        phase = Phase.ACTIONS;
        o.text = speakable("Remoção cancelada.\n\n" + currentMenu(snap));
        return o;
    }

    private Outcome removeAccountConfirmInput(String n, Snapshot snap, Outcome o) {
        if (isYes(n)) {
            lastCommand = Command.REMOVE_ACCOUNT;
            o.kind = Kind.EXECUTE;
            o.command = Command.REMOVE_ACCOUNT;
            o.providerId = providerId;
            o.label = pendingLabel;
            return o; // actionDone re-exibe a lista de contas atualizada
        }
        phase = Phase.ACCOUNTS;
        o.text = speakable("Remoção cancelada.\n\n" + currentMenu(snap));
        return o;
    }

    // ==================== FASE ACCOUNTS ====================

    private Outcome accountsInput(String text, String n, Snapshot snap, Outcome o) {
        ProviderView pv = findProvider(snap, providerId);
        if (n.equals("a") || n.equals("adicionar") || n.equals("nova") || n.equals("nova conta") || n.equals("add")) {
            labelMode = LabelMode.ADD;
            phase = Phase.ACCOUNT_LABEL;
            o.text = speakable("Rótulo para a nova conta de " + (pv != null ? pv.name : providerId)
                + " (ou 'auto' para um rótulo automático).\n\nOu 'cancelar' para desistir.");
            return o;
        }
        Integer i = number(n);
        if (i != null && i == 0) {
            phase = Phase.ACTIONS;
            o.text = speakable(currentMenu(snap));
            return o;
        }
        if (i != null && pv != null && i >= 1 && i <= pv.accounts.size()) {
            pendingLabel = pv.accounts.get(i - 1).label;
            phase = Phase.ACCOUNT_ACTION;
            o.text = speakable(accountActionMenu(pv, pendingLabel));
            return o;
        }
        o.text = speakable("Opção não reconhecida.\n\n" + accountsMenu(pv));
        return o;
    }

    private String accountActionMenu(ProviderView pv, String label) {
        AccountView acc = findAccount(pv, label);
        StringBuilder sb = new StringBuilder("Conta: ").append(label);
        if (acc != null && acc.active) sb.append(" (ativa)");
        sb.append("\n\n1. Tornar ativa\n2. Renomear\n3. Remover\n0. Voltar");
        return sb.toString();
    }

    private Outcome accountActionInput(String n, Snapshot snap, Outcome o) {
        Integer i = number(n);
        if (i == null) {
            o.text = speakable("Opção não reconhecida.\n\n" + accountActionMenu(findProvider(snap, providerId), pendingLabel));
            return o;
        }
        switch (i) {
            case 1:
                lastCommand = Command.ACTIVATE_ACCOUNT;
                o.kind = Kind.EXECUTE;
                o.command = Command.ACTIVATE_ACCOUNT;
                o.providerId = providerId;
                o.label = pendingLabel;
                return o;
            case 2:
                labelMode = LabelMode.RENAME;
                phase = Phase.ACCOUNT_LABEL;
                o.text = speakable("Novo rótulo para a conta '" + pendingLabel + "'?\n\nOu 'cancelar' para desistir.");
                return o;
            case 3:
                phase = Phase.REMOVE_ACCOUNT_CONFIRM;
                o.text = speakable("Remover a conta '" + pendingLabel + "'? A credencial correspondente será apagada.\n\n"
                    + "Digite 'sim' para confirmar, 'não' para voltar.");
                return o;
            case 0:
                phase = Phase.ACCOUNTS;
                o.text = speakable(accountsMenu(findProvider(snap, providerId)));
                return o;
            default:
                o.text = speakable("Opção não reconhecida.\n\n" + accountActionMenu(findProvider(snap, providerId), pendingLabel));
                return o;
        }
    }

    private Outcome accountLabelInput(String text, String n, Snapshot snap, Outcome o) {
        ProviderView pv = findProvider(snap, providerId);
        if (labelMode == LabelMode.RENAME) {
            if (text.isEmpty() || text.length() > 40) {
                o.text = speakable("Rótulo inválido (1 a 40 caracteres). Tente de novo, ou 'cancelar'.");
                return o;
            }
            if (pv != null && findAccount(pv, text) != null) {
                o.text = speakable("Já existe uma conta com o rótulo '" + text + "'. Escolha outro, ou 'cancelar'.");
                return o;
            }
            lastCommand = Command.RENAME_ACCOUNT;
            o.kind = Kind.EXECUTE;
            o.command = Command.RENAME_ACCOUNT;
            o.providerId = providerId;
            o.label = pendingLabel;
            o.newLabel = text;
            phase = Phase.ACCOUNTS;
            return o;
        }
        // ADD
        String label;
        if (n.equals("auto") || text.isEmpty()) {
            label = autoLabel(pv);
        } else {
            if (text.length() > 40) {
                o.text = speakable("Rótulo inválido (1 a 40 caracteres). Tente de novo, ou 'cancelar'.");
                return o;
            }
            label = text;
            if (pv != null && findAccount(pv, label) != null) {
                o.text = speakable("Já existe uma conta com o rótulo '" + label + "'. Escolha outro, 'auto', ou 'cancelar'.");
                return o;
            }
        }
        pendingLabel = label;
        secretOrigin = SecretOrigin.ADD_ACCOUNT;
        phase = Phase.SECRET;
        o.text = speakable("Digite a chave da conta '" + label + "' de "
            + (pv != null ? pv.name : providerId) + ".\n\n"
            + "Ela fica apenas no aparelho (criptografada), fora do histórico e de qualquer modelo/gateway.\n\n"
            + "Ou 'cancelar' para desistir.");
        return o;
    }

    private String autoLabel(ProviderView pv) {
        int base = pv != null ? pv.accounts.size() + 1 : 1;
        String label = "conta " + base;
        int guard = 0;
        while (pv != null && findAccount(pv, label) != null && guard < 100) {
            base++;
            label = "conta " + base;
            guard++;
        }
        return label;
    }

    // ==================== FASE MODELS ====================

    private Outcome modelsInput(String n, Snapshot snap, Outcome o) {
        if (n.equals("0")) {
            reset();
            o.text = speakable("/models encerrado. '/conect' gerencia provedores e contas.");
            return o;
        }
        if (n.startsWith("d") && n.length() > 1) {
            Integer i = number(n.substring(1));
            if (i != null) {
                List<ModelEntry> entries = modelEntries(snap);
                if (i >= 1 && i <= entries.size()) {
                    ModelEntry me = entries.get(i - 1);
                    providerId = me.providerId; // campo de estado (açãoDone/lastModelText dependem dele)
                    lastCommand = Command.DISCOVER_MODELS;
                    o.kind = Kind.EXECUTE;
                    o.command = Command.DISCOVER_MODELS;
                    o.providerId = me.providerId;
                    return o;
                }
            }
        }
        Integer i = number(n);
        if (i != null && i >= 1) {
            List<ModelEntry> entries = modelEntries(snap);
            if (i <= entries.size()) {
                ModelEntry me = entries.get(i - 1);
                if (me.model == null) {
                    o.text = speakable("Este provedor ainda não tem modelos em cache. Digite 'd" + i
                        + "' para descobrir, ou '0' para cancelar.");
                    return o;
                }
                providerId = me.providerId; // campo de estado (açãoDone/lastModelText dependem dele)
                lastCommand = Command.SET_MODEL;
                lastModel = me.model;
                o.kind = Kind.EXECUTE;
                o.command = Command.SET_MODEL;
                o.providerId = me.providerId;
                o.model = me.model;
                o.finished = true;
                return o;
            }
        }
        o.text = speakable("Opção não reconhecida.\n\n" + modelsMenu(snap));
        return o;
    }

    // ==================== RENDERIZAÇÃO ====================

    private String currentMenu(Snapshot snap) {
        switch (phase) {
            case PROVIDERS: return providersMenu(snap);
            case ACTIONS: {
                ProviderView pv = findProvider(snap, providerId);
                return pv != null ? actionsMenu(pv) : "Provedor não encontrado. '/conect' reabre o menu.";
            }
            case ACCOUNTS: return accountsMenu(findProvider(snap, providerId));
            case ACCOUNT_ACTION: return accountActionMenu(findProvider(snap, providerId), pendingLabel);
            case MODELS: return modelsMenu(snap);
            default: return null;
        }
    }

    private String providersMenu(Snapshot snap) {
        StringBuilder sb = new StringBuilder();
        List<Entry> entries = combined(snap);
        if (entries.isEmpty()) {
            sb.append("Nenhum provedor configurado e nenhum template disponível.\n");
        } else {
            sb.append("Provedores configurados:\n");
            boolean any = false;
            for (Entry e : entries) {
                if (!e.configured) continue;
                any = true;
                ProviderView pv = findProvider(snap, e.id);
                int idx = entries.indexOf(e) + 1;
                sb.append(idx).append(". ").append(e.name).append(" (").append(e.id).append(") — ");
                if (pv != null) {
                    sb.append(pv.enabled ? "ativo" : "desativado");
                    sb.append(" · ").append(pv.accounts.size()).append(pv.accounts.size() == 1 ? " conta" : " contas");
                    if (pv.defaultModel != null && !pv.defaultModel.isEmpty()) sb.append(" · modelo: ").append(pv.defaultModel);
                } else {
                    sb.append("—");
                }
                sb.append('\n');
            }
            if (!any) sb.append("(nenhum)\n");
            sb.append("\nDisponíveis para adicionar:\n");
            any = false;
            for (Entry e : entries) {
                if (e.configured) continue;
                any = true;
                int idx = entries.indexOf(e) + 1;
                sb.append(idx).append(". ").append(e.name).append('\n');
            }
            if (!any) sb.append("(nenhum)\n");
        }
        sb.append("\nDigite o número ou o nome. Comandos: 'painel' (gerenciador visual), ");
        sb.append("'personalizado' (provedor próprio), 'cancelar' (sair).");
        return sb.toString();
    }

    private String actionsMenu(ProviderView pv) {
        if (pv == null) return "Provedor não encontrado.";
        StringBuilder sb = new StringBuilder();
        sb.append(pv.name).append(" (").append(pv.id).append(")\n");
        sb.append("Estado: ").append(pv.enabled ? "ativo" : "desativado");
        sb.append(" · tipo ").append(pv.type);
        sb.append(" · prioridade ").append(pv.priority);
        sb.append(" · modelo: ").append(pv.defaultModel != null && !pv.defaultModel.isEmpty() ? pv.defaultModel : "—");
        sb.append(" · contas: ").append(pv.accounts.size());
        sb.append(pv.gatewayManaged ? " · gerenciado pelo gateway online" : "");
        sb.append("\n\n");
        sb.append("1. Contas (adicionar/ativar/renomear/remover)\n");
        sb.append("2. Testar conexão\n");
        sb.append("3. Descobrir modelos\n");
        sb.append("4. Ativar/Desativar\n");
        sb.append("5. Definir prioridade\n");
        sb.append("6. Definir modelo padrão\n");
        sb.append("7. Remover provedor\n");
        sb.append("0. Voltar");
        return sb.toString();
    }

    private String accountsMenu(ProviderView pv) {
        if (pv == null) return "Provedor não encontrado.";
        StringBuilder sb = new StringBuilder("Contas de ").append(pv.name).append(":\n");
        if (pv.accounts.isEmpty()) {
            sb.append("(nenhuma conta — sem credencial configurada)\n");
        } else {
            for (int i = 0; i < pv.accounts.size(); i++) {
                AccountView a = pv.accounts.get(i);
                sb.append(i + 1).append(". ").append(a.label);
                if (a.active) sb.append(" (ativa)");
                if (a.mask != null && !a.mask.isEmpty()) sb.append(" — ").append(a.mask);
                sb.append('\n');
            }
        }
        sb.append("\nDigite o número da conta, 'a' para adicionar nova conta, ou '0' para voltar.");
        return sb.toString();
    }

    private static final class ModelEntry {
        final String providerId;
        final String providerName;
        final String model; // null = sem cache
        final boolean isDefault;
        ModelEntry(String providerId, String providerName, String model, boolean isDefault) {
            this.providerId = providerId;
            this.providerName = providerName;
            this.model = model;
            this.isDefault = isDefault;
        }
    }

    private List<ModelEntry> modelEntries(Snapshot snap) {
        List<ModelEntry> entries = new ArrayList<>();
        for (ProviderView pv : snap.providers) {
            String def = pv.defaultModel != null ? pv.defaultModel : "";
            if (!pv.hasCachedModels || pv.models.isEmpty()) {
                entries.add(new ModelEntry(pv.id, pv.name, null, false));
                if (entries.size() >= MODELS_TOTAL) break;
                continue;
            }
            int shown = Math.min(MODELS_PER_PROVIDER, pv.models.size());
            for (int i = 0; i < shown; i++) {
                entries.add(new ModelEntry(pv.id, pv.name, pv.models.get(i), pv.models.get(i).equals(def)));
                if (entries.size() >= MODELS_TOTAL) break;
            }
            if (entries.size() >= MODELS_TOTAL) break;
        }
        return entries;
    }

    private String modelsMenu(Snapshot snap) {
        List<ModelEntry> entries = modelEntries(snap);
        StringBuilder sb = new StringBuilder("Modelos dos provedores conectados:\n");
        if (entries.isEmpty()) {
            sb.append("(nenhum provedor configurado — use '/conect' para conectar)\n");
        } else {
            for (int i = 0; i < entries.size(); i++) {
                ModelEntry me = entries.get(i);
                sb.append(i + 1).append(". ").append(me.providerName).append(" → ");
                if (me.model == null) sb.append("sem modelos em cache");
                else {
                    sb.append(me.model);
                    if (me.isDefault) sb.append(" (padrão)");
                }
                sb.append('\n');
            }
            sb.append("\nDigite o número para definir como modelo padrão do provedor.\n");
            sb.append("'dN' descobre modelos do item N (consulta o endpoint do provedor). '0' cancela.");
        }
        return sb.toString();
    }

    // ==================== AUXILIARES ====================

    private static final class Entry {
        final boolean configured;
        final String id, name;
        Entry(boolean configured, String id, String name) {
            this.configured = configured;
            this.id = id;
            this.name = name;
        }
    }

    private List<Entry> combined(Snapshot snap) {
        List<Entry> entries = new ArrayList<>();
        List<ProviderView> sorted = new ArrayList<>(snap.providers);
        sorted.sort((a, b) -> Integer.compare(b.priority, a.priority));
        for (ProviderView pv : sorted) entries.add(new Entry(true, pv.id, pv.name));
        for (TemplateView t : snap.templates) {
            boolean exists = false;
            for (ProviderView pv : snap.providers) {
                if (pv.id.equals(t.id)) { exists = true; break; }
            }
            if (!exists) entries.add(new Entry(false, t.id, t.name));
        }
        return entries;
    }

    private Entry selectEntry(String n, String text, List<Entry> entries) {
        Integer i = number(n);
        if (i != null && i >= 1 && i <= entries.size()) return entries.get(i - 1);
        String want = norm(text);
        if (!want.isEmpty()) {
            for (Entry e : entries) {
                if (norm(e.id).equals(want) || norm(e.name).equals(want)) return e;
            }
        }
        return null;
    }

    private ProviderView findProvider(Snapshot snap, String id) {
        if (snap == null || id == null) return null;
        for (ProviderView pv : snap.providers) {
            if (pv.id.equals(id)) return pv;
        }
        return null;
    }

    private TemplateView findTemplate(Snapshot snap, String id) {
        if (snap == null || id == null) return null;
        for (TemplateView t : snap.templates) {
            if (t.id.equals(id)) return t;
        }
        return null;
    }

    private AccountView findAccount(ProviderView pv, String label) {
        if (pv == null || label == null) return null;
        for (AccountView a : pv.accounts) {
            if (label.equals(a.label)) return a;
        }
        return null;
    }

    private String lastModelText(Snapshot snap) {
        ProviderView pv = findProvider(snap, providerId);
        String pname = pv != null ? pv.name : providerId;
        String note = pv != null && pv.gatewayManaged
            ? " Usado nas respostas online deste provedor."
            : " Modelo padrão do provedor (testes e descoberta).";
        return pname + " → " + lastModel + "." + note;
    }

    private String headline(String detail) {
        return detail == null || detail.isEmpty() ? "Credencial salva." : detail;
    }

    private String speakable(String text) {
        return text;
    }

    private void reset() {
        phase = Phase.IDLE;
        providerId = null;
        providerName = null;
        templateId = null;
        customName = null;
        customEndpoint = null;
        customAuthType = null;
        customAuthHeader = null;
        pendingLabel = null;
        lastCommand = Command.NONE;
        lastModel = null;
    }

    static String norm(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean isCancel(String n) {
        return n.equals("cancelar") || n.equals("cancel") || n.equals("sair") || n.equals("exit") || n.equals("x");
    }

    private static boolean isYes(String n) {
        return n.equals("s") || n.equals("sim") || n.equals("yes") || n.equals("y") || n.equals("claro");
    }

    private static boolean isNo(String n) {
        return n.equals("n") || n.equals("não") || n.equals("nao") || n.equals("no") || n.equals("pular");
    }

    /** Converte dígito ou número por extenso (pt/en básico) em índice. */
    static Integer number(String s) {
        if (s == null) return null;
        String t = s.trim();
        if (t.matches("\\d{1,4}")) {
            try { return Integer.parseInt(t); } catch (NumberFormatException e) { return null; }
        }
        String lower = t.toLowerCase(Locale.ROOT);
        // pt/en básico — mapeamento explícito (índice de array não confunde valor)
        if (lower.equals("zero")) return 0;
        if (lower.equals("um") || lower.equals("uma") || lower.equals("one")) return 1;
        if (lower.equals("dois") || lower.equals("duas") || lower.equals("two")) return 2;
        if (lower.equals("três") || lower.equals("tres") || lower.equals("three")) return 3;
        if (lower.equals("quatro") || lower.equals("four")) return 4;
        if (lower.equals("cinco") || lower.equals("five")) return 5;
        if (lower.equals("seis") || lower.equals("six")) return 6;
        if (lower.equals("sete") || lower.equals("seven")) return 7;
        if (lower.equals("oito") || lower.equals("eight")) return 8;
        if (lower.equals("nove") || lower.equals("nine")) return 9;
        if (lower.equals("dez") || lower.equals("ten")) return 10;
        if (lower.equals("onze") || lower.equals("eleven")) return 11;
        if (lower.equals("doze") || lower.equals("twelve")) return 12;
        return null;
    }
}