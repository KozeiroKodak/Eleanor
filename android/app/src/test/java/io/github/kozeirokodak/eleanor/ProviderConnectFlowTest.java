package io.github.kozeirokodak.eleanor;

import org.junit.*;
import static org.junit.Assert.*;

/**
 * Testes da máquina de estados do fluxo /conect /models (estilo OpenCode).
 * Classe pura — sem Android, sem rede. Foco em: captura segura de segredo
 * (máscara, recusa de voz, não-eco), transições de fase e resultados.
 */
public class ProviderConnectFlowTest {

    private ProviderConnectFlow flow;
    private ProviderConnectFlow.Snapshot snap;

    private ProviderConnectFlow.ProviderView groqView() {
        ProviderConnectFlow.ProviderView groq = new ProviderConnectFlow.ProviderView();
        groq.id = "groq";
        groq.name = "Groq";
        groq.type = "openai-compatible";
        groq.authType = "bearer";
        groq.authHeader = "Authorization";
        groq.endpoint = "https://api.groq.com/openai/v1/chat/completions";
        groq.modelsEndpoint = "https://api.groq.com/openai/v1/models";
        groq.defaultModel = "openai/gpt-oss-20b";
        groq.enabled = true;
        groq.priority = 100;
        groq.gatewayManaged = true;
        groq.accounts.add(new ProviderConnectFlow.AccountView("padrão", true, "••••abcd"));
        groq.hasCachedModels = true;
        groq.models.add("openai/gpt-oss-20b");
        groq.models.add("llama3-8b-8192");
        return groq;
    }

    @Before
    public void setUp() {
        flow = new ProviderConnectFlow();
        snap = new ProviderConnectFlow.Snapshot();
        snap.providers.add(groqView());
        snap.templates.add(new ProviderConnectFlow.TemplateView(
            "mistral", "Mistral", "bearer", "Authorization", "", "https://api.mistral.ai/v1/models"));
        snap.templates.add(new ProviderConnectFlow.TemplateView(
            "openai", "OpenAI", "bearer", "Authorization", "", "https://api.openai.com/v1/models"));
    }

    // ==================== máscara de segredo ====================

    @Test
    public void testMaskNeverRevealsSecret() {
        assertEquals("••••", ProviderConnectFlow.mask(null));
        assertEquals("••••", ProviderConnectFlow.mask(""));
        assertEquals("••••", ProviderConnectFlow.mask("abc"));
        assertEquals("••••abcd", ProviderConnectFlow.mask("gsk_1234abcd"));
        String masked = ProviderConnectFlow.mask("gsk_1234abcd");
        assertFalse(masked.contains("gsk"));
        assertFalse(masked.contains("1234"));
        assertFalse(masked.contains("gsk_1234abcd"));
    }

    // ==================== menu inicial ====================

    @Test
    public void testBeginListsConfiguredAndTemplates() {
        String menu = flow.beginConnect(snap, false);
        assertTrue(flow.isActive());
        assertFalse(flow.awaitingSecret());
        assertNotNull(menu);
        assertTrue(menu.contains("Groq"));
        assertTrue(menu.contains("Mistral"));
        assertTrue(menu.contains("OpenAI"));
    }

    @Test
    public void testConfiguredProviderNotListedAsTemplate() {
        // groq já configurado: template "groq" não deve existir no snapshot (host filtra);
        // aqui verificamos que a seleção por nome abre o menu de ações.
        flow.beginConnect(snap, false);
        ProviderConnectFlow.Outcome o = flow.input("groq", snap, false);
        assertNotNull(o.text);
        assertTrue(o.text.contains("Contas"));
        assertTrue(o.text.contains("Testar conexão"));
    }

    // ==================== fluxo de template + segredo ====================

    @Test
    public void testTemplateFlowCapturesSecretSafely() {
        flow.beginConnect(snap, false);
        ProviderConnectFlow.Outcome pick = flow.input("2", snap, false); // Mistral
        assertNotNull(pick.text);
        assertTrue(flow.awaitingSecret());
        assertNull(pick.secret);

        ProviderConnectFlow.Outcome secret = flow.input("sk-test-1234567890abcd", snap, false);
        assertEquals(ProviderConnectFlow.Kind.EXECUTE, secret.kind);
        assertEquals(ProviderConnectFlow.Command.CONNECT_TEMPLATE, secret.command);
        assertEquals("mistral", secret.providerId);
        assertEquals("sk-test-1234567890abcd", secret.secret);
        assertNull(secret.text); // texto só sai de credentialSaved

        ProviderConnectFlow.Outcome saved = flow.credentialSaved(
            true, "Credencial ••••abcd salva (criptografada).", snap);
        assertNotNull(saved.text);
        assertFalse("texto jamais deve conter o segredo bruto", saved.text.contains("sk-test"));
        assertTrue(saved.text.contains("••••abcd"));
        assertTrue(saved.text.contains("Testar conexão"));
        assertFalse(flow.awaitingSecret());
    }

    @Test
    public void testSpokenSecretRejectedAndFlowStays() {
        flow.beginConnect(snap, false);
        flow.input("2", snap, false);
        assertTrue(flow.awaitingSecret());
        ProviderConnectFlow.Outcome o = flow.input("sk-voce-falou-isso-1234", snap, true);
        assertEquals(ProviderConnectFlow.Kind.NONE, o.kind);
        assertNull(o.secret);
        assertNotNull(o.text);
        assertTrue(o.text.contains("voz"));
        assertTrue(flow.awaitingSecret()); // continua aguardando digitação
    }

    @Test
    public void testCancelAtSecretDiscards() {
        flow.beginConnect(snap, false);
        flow.input("2", snap, false);
        ProviderConnectFlow.Outcome o = flow.input("cancelar", snap, false);
        assertFalse(flow.isActive());
        assertFalse(flow.awaitingSecret());
        assertNotNull(o.text);
    }

    @Test
    public void testCredentialFailureAllowsRetry() {
        flow.beginConnect(snap, false);
        flow.input("2", snap, false);
        ProviderConnectFlow.Outcome saved = flow.credentialSaved(
            false, "falha ao salvar a credencial", snap);
        assertTrue(flow.awaitingSecret()); // permite nova tentativa
        assertNotNull(saved.text);
        assertTrue(saved.text.contains("falha"));
    }

    // ==================== números por extenso (voz) ====================

    @Test
    public void testNumberWords() {
        assertEquals(Integer.valueOf(1), ProviderConnectFlow.number("um"));
        assertEquals(Integer.valueOf(2), ProviderConnectFlow.number("dois"));
        assertEquals(Integer.valueOf(3), ProviderConnectFlow.number("três"));
        assertEquals(Integer.valueOf(3), ProviderConnectFlow.number("tres"));
        assertEquals(Integer.valueOf(10), ProviderConnectFlow.number("dez"));
        assertEquals(Integer.valueOf(2), ProviderConnectFlow.number("two"));
        assertEquals(Integer.valueOf(0), ProviderConnectFlow.number("zero"));
        assertNull(ProviderConnectFlow.number("abc"));
        assertEquals(Integer.valueOf(7), ProviderConnectFlow.number("7"));
    }

    @Test
    public void testVoiceSelectionUsesNumberWord() {
        flow.beginConnect(snap, true);
        ProviderConnectFlow.Outcome o = flow.input("um", snap, false); // groq configurado
        assertNotNull(o.text);
        assertTrue(o.text.contains("Contas")); // menu de ações do Groq
    }

    // ==================== contas multi-account ====================

    @Test
    public void testAddAccountFlow() {
        flow.beginConnect(snap, false);
        flow.input("groq", snap, false);
        ProviderConnectFlow.Outcome accounts = flow.input("1", snap, false);
        assertTrue(accounts.text.contains("Contas de Groq"));
        assertTrue(accounts.text.contains("padrão"));
        ProviderConnectFlow.Outcome add = flow.input("a", snap, false);
        assertTrue(add.text.contains("Rótulo"));
        ProviderConnectFlow.Outcome label = flow.input("trabalho", snap, false);
        assertTrue(flow.awaitingSecret());
        // O comando ADD_ACCOUNT (com rótulo e provedor) sai na captura da chave:
        ProviderConnectFlow.Outcome secret = flow.input("chave-falsa-1234567890-abcd", snap, false);
        assertEquals(ProviderConnectFlow.Kind.EXECUTE, secret.kind);
        assertEquals(ProviderConnectFlow.Command.ADD_ACCOUNT, secret.command);
        assertEquals("trabalho", secret.label);
        assertEquals("groq", secret.providerId);
        ProviderConnectFlow.Outcome saved = flow.credentialSaved(
            true, "Conta 'trabalho' salva — chave ••••wxyz (criptografada).", snap);
        assertTrue(saved.text.contains("trabalho"));
        assertFalse(saved.text.contains("chave-falsa"));
    }

    @Test
    public void testAccountActionsProduceCommands() {
        snap.providers.get(0).accounts.add(
            new ProviderConnectFlow.AccountView("trabalho", false, "••••efgh"));
        flow.beginConnect(snap, false);
        flow.input("groq", snap, false);   // ACTIONS
        flow.input("1", snap, false);      // ACCOUNTS
        ProviderConnectFlow.Outcome pick = flow.input("2", snap, false); // conta "trabalho"
        assertTrue(pick.text.contains("trabalho"));
        ProviderConnectFlow.Outcome activate = flow.input("1", snap, false);
        assertEquals(ProviderConnectFlow.Command.ACTIVATE_ACCOUNT, activate.command);
        assertEquals("trabalho", activate.label);
        // host executa e chama actionDone → volta a ACCOUNTS
        flow.actionDone(true, "conta 'trabalho' ativada", snap);

        flow.input("2", snap, false);      // ACCOUNT_ACTION (trabalho)
        flow.input("2", snap, false);      // renomear → ACCOUNT_LABEL
        ProviderConnectFlow.Outcome doRename = flow.input("pessoal", snap, false);
        assertEquals(ProviderConnectFlow.Command.RENAME_ACCOUNT, doRename.command);
        assertEquals("trabalho", doRename.label);
        assertEquals("pessoal", doRename.newLabel);
        flow.actionDone(true, "conta renomeada", snap); // → ACCOUNTS

        flow.input("2", snap, false);      // ACCOUNT_ACTION (trabalho — snap inalterado)
        flow.input("3", snap, false);      // remover → confirmação
        assertTrue(flow.isActive());
        ProviderConnectFlow.Outcome confirm = flow.input("sim", snap, false);
        assertEquals(ProviderConnectFlow.Command.REMOVE_ACCOUNT, confirm.command);
        assertEquals("trabalho", confirm.label);
    }

    // ==================== /models ====================

    @Test
    public void testModelsFlowSelectsModel() {
        String menu = flow.beginModels(snap, false);
        assertTrue(menu.contains("openai/gpt-oss-20b"));
        assertTrue(menu.contains("(padrão)"));
        ProviderConnectFlow.Outcome o = flow.input("1", snap, false);
        assertEquals(ProviderConnectFlow.Kind.EXECUTE, o.kind);
        assertEquals(ProviderConnectFlow.Command.SET_MODEL, o.command);
        assertEquals("groq", o.providerId);
        assertEquals("openai/gpt-oss-20b", o.model);
        assertTrue(o.finished);
        ProviderConnectFlow.Outcome done = flow.actionDone(true,
            "modelo openai/gpt-oss-20b definido para Groq (respostas online deste provedor)", snap);
        assertTrue(done.text.contains("online"));
        assertFalse(flow.isActive());
    }

    @Test
    public void testModelsDiscoverCommand() {
        flow.beginModels(snap, false);
        ProviderConnectFlow.Outcome o = flow.input("d1", snap, false);
        assertEquals(ProviderConnectFlow.Command.DISCOVER_MODELS, o.command);
        assertEquals("groq", o.providerId);
    }

    @Test
    public void testModelsWithoutCachePromptsDiscovery() {
        snap.providers.get(0).hasCachedModels = false;
        snap.providers.get(0).models.clear();
        flow.beginModels(snap, false);
        ProviderConnectFlow.Outcome o = flow.input("1", snap, false);
        assertEquals(ProviderConnectFlow.Kind.NONE, o.kind);
        assertTrue(o.text.contains("cache"));
    }

    // ==================== personalizado ====================

    @Test
    public void testCustomProviderFlow() {
        flow.beginConnect(snap, false);
        ProviderConnectFlow.Outcome start = flow.input("personalizado", snap, false);
        assertTrue(start.text.contains("Nome"));
        flow.input("Meu Proxy", snap, false);
        ProviderConnectFlow.Outcome bad = flow.input("http://inseguro.com", snap, false);
        assertTrue(bad.text.contains("inválido"));
        ProviderConnectFlow.Outcome endpoint = flow.input("https://api.meu.dev/v1/chat/completions", snap, false);
        assertTrue(endpoint.text.contains("autenticação") || endpoint.text.contains("Autenticação"));
        ProviderConnectFlow.Outcome auth = flow.input("1", snap, false);
        assertTrue(flow.awaitingSecret());
        ProviderConnectFlow.Outcome secret = flow.input("chave-1234567890-abcd", snap, false);
        assertEquals(ProviderConnectFlow.Command.CONNECT_CUSTOM, secret.command);
        flow.assignProvider("meu-proxy");
        ProviderConnectFlow.Outcome saved = flow.credentialSaved(
            true, "Credencial ••••-abcd salva (criptografada).", snap);
        assertTrue(saved.text.contains("Meu Proxy"));
    }

    // ==================== ações do provedor ====================

    @Test
    public void testPriorityValidation() {
        flow.beginConnect(snap, false);
        flow.input("groq", snap, false);
        flow.input("5", snap, false);
        ProviderConnectFlow.Outcome bad = flow.input("abc", snap, false);
        assertTrue(bad.text.contains("inválido"));
        ProviderConnectFlow.Outcome out = flow.input("1001", snap, false);
        assertTrue(out.text.contains("Fora do intervalo"));
        ProviderConnectFlow.Outcome ok = flow.input("250", snap, false);
        assertEquals(ProviderConnectFlow.Command.SET_PRIORITY, ok.command);
        assertEquals(250, ok.priority);
    }

    @Test
    public void testRemoveProviderRequiresConfirm() {
        flow.beginConnect(snap, false);
        flow.input("groq", snap, false);
        flow.input("7", snap, false);
        assertTrue(flow.isActive());
        ProviderConnectFlow.Outcome back = flow.input("não", snap, false);
        assertTrue(flow.isActive());
        assertTrue(back.text.contains("cancelada") || back.text.contains("Contas"));
        flow.input("7", snap, false);
        ProviderConnectFlow.Outcome yes = flow.input("sim", snap, false);
        assertEquals(ProviderConnectFlow.Command.REMOVE_PROVIDER, yes.command);
        assertTrue(yes.finished);
        ProviderConnectFlow.Outcome done = flow.actionDone(true, "provedor removido", snap);
        assertFalse(flow.isActive());
        assertTrue(done.text.contains("removido"));
    }

    @Test
    public void testToggleAndTestCommands() {
        flow.beginConnect(snap, false);
        flow.input("groq", snap, false);
        ProviderConnectFlow.Outcome toggle = flow.input("4", snap, false);
        assertEquals(ProviderConnectFlow.Command.TOGGLE_PROVIDER, toggle.command);
        ProviderConnectFlow.Outcome test = flow.input("2", snap, false);
        assertEquals(ProviderConnectFlow.Command.TEST_PROVIDER, test.command);
        ProviderConnectFlow.Outcome done = flow.actionDone(true, "Conexão OK", snap);
        assertTrue(done.text.contains("Conexão OK"));
        assertTrue(done.text.contains("Contas")); // re-exibe menu de ações
    }

    @Test
    public void testPostSecretTestThenFinish() {
        flow.beginConnect(snap, false);
        flow.input("2", snap, false);
        ProviderConnectFlow.Outcome saved = flow.credentialSaved(
            true, "Credencial ••••abcd salva (criptografada).", snap);
        assertTrue(saved.text.contains("Testar"));
        ProviderConnectFlow.Outcome test = flow.input("s", snap, false);
        assertEquals(ProviderConnectFlow.Command.TEST_PROVIDER, test.command);
        ProviderConnectFlow.Outcome done = flow.actionDone(true, "Conexão OK", snap);
        assertFalse(flow.isActive());
        assertTrue(done.text.contains("/models"));
    }

    // ==================== painel e cancelamento ====================

    @Test
    public void testOpenPanelCommand() {
        flow.beginConnect(snap, false);
        ProviderConnectFlow.Outcome o = flow.input("painel", snap, false);
        assertEquals(ProviderConnectFlow.Command.OPEN_PANEL, o.command);
        assertTrue(o.finished);
        assertFalse(flow.isActive());
    }

    @Test
    public void testCancelFromEveryPhase() {
        flow.beginConnect(snap, false);
        flow.input("groq", snap, false);   // ACTIONS
        flow.input("1", snap, false);      // ACCOUNTS
        flow.input("a", snap, false);      // ACCOUNT_LABEL
        flow.input("temp", snap, false);   // SECRET (ADD_ACCOUNT)
        assertTrue(flow.awaitingSecret());
        ProviderConnectFlow.Outcome o = flow.input("cancelar", snap, false);
        assertFalse(flow.isActive());
        assertNotNull(o.text);
    }

    @Test
    public void testUnknownOptionReRenders() {
        flow.beginConnect(snap, false);
        ProviderConnectFlow.Outcome o = flow.input("999", snap, false);
        assertEquals(ProviderConnectFlow.Kind.NONE, o.kind);
        assertNotNull(o.text);
        assertTrue(flow.isActive());
    }
}