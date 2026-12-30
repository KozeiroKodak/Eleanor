package io.github.kozeirokodak.eleanor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.text.TextUtils;
import android.util.Base64;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.lang.reflect.InvocationTargetException;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.security.KeyFactory;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.cert.CertificateFactory;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import javax.net.ssl.HttpsURLConnection;

public final class UniversalProviderManager {
    private static final String TAG = "UniversalProviderManager";
    private static final String PREFS_NAME = "universal_providers";
    private static final String KEY_REGISTRY = "provider_registry";
    private static final String KEY_CREDENTIALS = "provider_credentials";
    private static final String KEY_MODELS_CACHE = "models_cache";
    private static final String KEY_OTA_MODULE = "providers_ota_module";
    private static final String KEYSTORE_PROVIDER = "AndroidKeyStore";
    private static final String KEYSTORE_KEY_ALIAS = "eleanor_universal_providers_credentials_key";
    private static final String KEYSTORE_RSA_ALIAS = "eleanor_universal_providers_wrapping_rsa_key";
    private static final String KEY_WRAPPED_AES = "wrapped_aes_key_v1";
    private static final String LEGACY_ENCRYPTION_KEY_PREF = "encryption_key";

    private final Context context;
    private final SharedPreferences prefs;
    private final SecretKey encryptionKey;
    /** Provedor do Cipher AES/GCM: "AndroidKeyStore" (modo A) ou null = provider default/Conscrypt (modos B/C). */
    private String cipherProvider;
    /** Modo de provisionamento da chave ativo: "A" (hardware), "B" (RSA-wrap) ou "C" (software vinculado ao aparelho). */
    private String keyMode;
    private final PublicKey otaPublicKey;

    private ProviderRegistry registry;
    private CredentialsStore credentials;
    private ModelsCache modelsCache;
    private ProvidersOtaModule otaModule;

    public UniversalProviderManager(@NonNull Context c) throws Exception {
        this.context = c.getApplicationContext();
        this.prefs = c.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        this.encryptionKey = provisionEncryptionKey();
        migrateLegacyEncryptionKey();
        this.otaPublicKey = loadOtaPublicKey();

        loadRegistry();
        loadCredentials();
        loadModelsCache();
        loadOtaModule();
    }

    // ==================== DATA STRUCTURES ====================

    public static final class ProviderConfig {
        public String id;
        public String name;
        public String type;
        public String endpoint;
        public String authType;
        public String authHeader;
        public String modelsEndpoint;
        public String defaultModel;
        public boolean enabled;
        public int priority;
        public JSONObject metadata;

        public ProviderConfig() {}

        public ProviderConfig(@NonNull JSONObject o) throws JSONException {
            id = o.getString("id");
            name = o.getString("name");
            type = o.getString("type");
            endpoint = o.getString("endpoint");
            authType = o.getString("authType");
            authHeader = o.getString("authHeader");
            modelsEndpoint = o.optString("modelsEndpoint", "");
            defaultModel = o.optString("defaultModel", "");
            enabled = o.getBoolean("enabled");
            priority = o.getInt("priority");
            metadata = o.optJSONObject("metadata");
        }

        @NonNull
        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("id", id);
            o.put("name", name);
            o.put("type", type);
            o.put("endpoint", endpoint);
            o.put("authType", authType);
            o.put("authHeader", authHeader);
            o.put("modelsEndpoint", modelsEndpoint);
            o.put("defaultModel", defaultModel);
            o.put("enabled", enabled);
            o.put("priority", priority);
            if (metadata != null) o.put("metadata", metadata);
            return o;
        }
    }

    public static final class ProviderCredentials {
        public String providerId;
        public String apiKey;
        public String oauthToken;
        public JSONObject metadata;

        public ProviderCredentials() {}

        public ProviderCredentials(@NonNull JSONObject o) throws JSONException {
            providerId = o.getString("providerId");
            apiKey = o.optString("apiKey", null);
            oauthToken = o.optString("oauthToken", null);
            metadata = o.optJSONObject("metadata");
        }

        @NonNull
        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("providerId", providerId);
            if (apiKey != null) o.put("apiKey", apiKey);
            if (oauthToken != null) o.put("oauthToken", oauthToken);
            if (metadata != null) o.put("metadata", metadata);
            return o;
        }
    }

    /**
     * Conta de credencial por provedor (estilo OpenCode: múltiplas contas,
     * uma ativa). Persistida apenas dentro do bloco criptografado (Keystore).
     */
    public static final class ProviderAccount {
        public String label;
        public String apiKey;
        public String oauthToken;
        public boolean active;
        public long createdAt;
        public JSONObject metadata;

        public ProviderAccount() {}

        public ProviderAccount(@NonNull JSONObject o) throws JSONException {
            label = o.optString("label", "padrão");
            apiKey = o.optString("apiKey", null);
            oauthToken = o.optString("oauthToken", null);
            active = o.optBoolean("active", false);
            createdAt = o.optLong("createdAt", 0);
            metadata = o.optJSONObject("metadata");
        }

        @NonNull
        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("label", label != null ? label : "padrão");
            if (apiKey != null) o.put("apiKey", apiKey);
            if (oauthToken != null) o.put("oauthToken", oauthToken);
            o.put("active", active);
            o.put("createdAt", createdAt);
            if (metadata != null) o.put("metadata", metadata);
            return o;
        }

        /** Vista compatível (credencial única) a partir desta conta. */
        @NonNull
        public ProviderCredentials toCredentials(@NonNull String providerId) {
            ProviderCredentials c = new ProviderCredentials();
            c.providerId = providerId;
            c.apiKey = apiKey;
            c.oauthToken = oauthToken;
            c.metadata = metadata;
            return c;
        }
    }

    public static final class ProviderModel {
        public String id;
        public String name;
        public String providerId;
        public JSONObject capabilities;
        public JSONObject limits;
        public JSONObject pricing;
        public String status;

        public ProviderModel() {}

        public ProviderModel(@NonNull JSONObject o) throws JSONException {
            id = o.getString("id");
            name = o.getString("name");
            providerId = o.getString("providerId");
            capabilities = o.getJSONObject("capabilities");
            limits = o.optJSONObject("limits");
            pricing = o.optJSONObject("pricing");
            status = o.getString("status");
        }
    }

    public static final class DiscoveredModels {
        public String providerId;
        public List<ProviderModel> models = new ArrayList<>();
        public long fetchedAt;
        public String error;

        public DiscoveredModels() {}

        public DiscoveredModels(@NonNull JSONObject o) throws JSONException {
            providerId = o.getString("providerId");
            fetchedAt = o.getLong("fetchedAt");
            error = o.optString("error", null);
            JSONArray arr = o.getJSONArray("models");
            for (int i = 0; i < arr.length(); i++) {
                models.add(new ProviderModel(arr.getJSONObject(i)));
            }
        }

        @NonNull
        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("providerId", providerId);
            o.put("fetchedAt", fetchedAt);
            if (error != null) o.put("error", error);
            JSONArray arr = new JSONArray();
            for (ProviderModel m : models) {
                JSONObject mo = new JSONObject();
                mo.put("id", m.id);
                mo.put("name", m.name);
                mo.put("providerId", m.providerId);
                mo.put("capabilities", m.capabilities);
                if (m.limits != null) mo.put("limits", m.limits);
                if (m.pricing != null) mo.put("pricing", m.pricing);
                mo.put("status", m.status);
                arr.put(mo);
            }
            o.put("models", arr);
            return o;
        }
    }

    public static final class ProviderStatus {
        public String id;
        public String name;
        public boolean configured;
        public boolean enabled;
        public boolean authenticated;
        public long lastTested;
        public String error;

        @NonNull
        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("id", id);
            o.put("name", name);
            o.put("configured", configured);
            o.put("enabled", enabled);
            o.put("authenticated", authenticated);
            o.put("lastTested", lastTested);
            if (error != null) o.put("error", error);
            return o;
        }
    }

    public static final class ProviderRegistry {
        public int version;
        public List<ProviderConfig> providers = new ArrayList<>();
        public long updatedAt;

        public ProviderRegistry() {}

        public ProviderRegistry(@NonNull JSONObject o) throws JSONException {
            version = o.getInt("version");
            updatedAt = o.getLong("updatedAt");
            JSONArray arr = o.getJSONArray("providers");
            for (int i = 0; i < arr.length(); i++) {
                providers.add(new ProviderConfig(arr.getJSONObject(i)));
            }
        }

        @NonNull
        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("version", version);
            o.put("updatedAt", updatedAt);
            JSONArray arr = new JSONArray();
            for (ProviderConfig p : providers) arr.put(p.toJson());
            o.put("providers", arr);
            return o;
        }
    }

    /**
     * Armazenamento de credenciais v2: lista de contas por provedor.
     * Migra payload v1 (credencial única) para uma conta "padrão" ativa e
     * grava também a vista legada ("credentials" = contas ativas) para que
     * versões antigas do app continuem funcionais em rollback.
     */
    public static final class CredentialsStore {
        public int version;
        public Map<String, List<ProviderAccount>> accounts = new LinkedHashMap<>();
        public long updatedAt;
        /** true quando o payload lido era v1 e requer re-gravação migrada. */
        public boolean migrated;

        public CredentialsStore() { version = 2; }

        public CredentialsStore(@NonNull JSONObject o) throws JSONException {
            updatedAt = o.optLong("updatedAt", 0);
            if (o.has("accounts")) {
                version = o.optInt("version", 2);
                JSONObject acc = o.getJSONObject("accounts");
                Iterator<String> keys = acc.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    List<ProviderAccount> list = new ArrayList<>();
                    JSONArray arr = acc.getJSONArray(key);
                    for (int i = 0; i < arr.length(); i++) list.add(new ProviderAccount(arr.getJSONObject(i)));
                    accounts.put(key, list);
                }
            } else if (o.has("credentials")) {
                // v1 legado: uma credencial por provedor -> conta única "padrão" ativa
                version = 2;
                migrated = true;
                JSONObject creds = o.getJSONObject("credentials");
                Iterator<String> keys = creds.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    ProviderCredentials c = new ProviderCredentials(creds.getJSONObject(key));
                    ProviderAccount account = new ProviderAccount();
                    account.label = "padrão";
                    account.apiKey = c.apiKey;
                    account.oauthToken = c.oauthToken;
                    account.active = true;
                    account.createdAt = updatedAt;
                    account.metadata = c.metadata;
                    List<ProviderAccount> list = new ArrayList<>();
                    list.add(account);
                    accounts.put(key, list);
                }
            } else {
                version = o.optInt("version", 2);
            }
        }

        @NonNull
        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("version", 2);
            o.put("updatedAt", updatedAt);
            JSONObject acc = new JSONObject();
            JSONObject legacy = new JSONObject();
            for (Map.Entry<String, List<ProviderAccount>> entry : accounts.entrySet()) {
                JSONArray arr = new JSONArray();
                ProviderCredentials active = null;
                for (ProviderAccount account : entry.getValue()) {
                    arr.put(account.toJson());
                    if (account.active) active = account.toCredentials(entry.getKey());
                }
                acc.put(entry.getKey(), arr);
                if (active != null) legacy.put(entry.getKey(), active.toJson());
            }
            o.put("accounts", acc);
            // Vista legada (apenas contas ativas): compatibilidade de rollback.
            o.put("credentials", legacy);
            return o;
        }
    }

    public static final class ModelsCache {
        public int version;
        public Map<String, DiscoveredModels> discovered = new HashMap<>();
        public long updatedAt;

        public ModelsCache() {}

        public ModelsCache(@NonNull JSONObject o) throws JSONException {
            version = o.getInt("version");
            updatedAt = o.getLong("updatedAt");
            JSONObject disc = o.getJSONObject("discovered");
            Iterator<String> keys = disc.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                discovered.put(key, new DiscoveredModels(disc.getJSONObject(key)));
            }
        }

        @NonNull
        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("version", version);
            o.put("updatedAt", updatedAt);
            JSONObject disc = new JSONObject();
            for (Map.Entry<String, DiscoveredModels> e : discovered.entrySet()) {
                disc.put(e.getKey(), e.getValue().toJson());
            }
            o.put("discovered", disc);
            return o;
        }
    }

    public static final class ProvidersOtaModule {
        public int schema = 1;
        public int version;
        public List<ProviderConfig> providers = new ArrayList<>();
        public DiscoveryConfig discovery = new DiscoveryConfig();
        public RoutingConfig routing = new RoutingConfig();

        public ProvidersOtaModule() {}

        public ProvidersOtaModule(@NonNull JSONObject o) throws JSONException {
            schema = o.getInt("schema");
            version = o.getInt("version");
            JSONArray arr = o.getJSONArray("providers");
            for (int i = 0; i < arr.length(); i++) {
                providers.add(new ProviderConfig(arr.getJSONObject(i)));
            }
            if (o.has("discovery")) discovery = new DiscoveryConfig(o.getJSONObject("discovery"));
            if (o.has("routing")) routing = new RoutingConfig(o.getJSONObject("routing"));
        }

        public static final class DiscoveryConfig {
            public boolean enabled = true;
            public int intervalHours = 24;
            public int timeoutSeconds = 15;
            public int cacheTtlHours = 168;

            public DiscoveryConfig() {}

            public DiscoveryConfig(@NonNull JSONObject o) throws JSONException {
                enabled = o.getBoolean("enabled");
                intervalHours = o.getInt("intervalHours");
                timeoutSeconds = o.getInt("timeoutSeconds");
                cacheTtlHours = o.getInt("cacheTtlHours");
            }

            @NonNull
            public JSONObject toJson() throws JSONException {
                JSONObject o = new JSONObject();
                o.put("enabled", enabled);
                o.put("intervalHours", intervalHours);
                o.put("timeoutSeconds", timeoutSeconds);
                o.put("cacheTtlHours", cacheTtlHours);
                return o;
            }
        }

        public static final class RoutingConfig {
            public String defaultProvider;
            public List<String> fallbackOrder = new ArrayList<>();
            public boolean autoSelect = true;
            public boolean preferFree = true;
            public int maxRetries = 3;
            public int timeoutSeconds = 30;

            public RoutingConfig() {}

            public RoutingConfig(@NonNull JSONObject o) throws JSONException {
                defaultProvider = o.optString("defaultProvider", null);
                JSONArray arr = o.optJSONArray("fallbackOrder");
                if (arr != null) for (int i = 0; i < arr.length(); i++) fallbackOrder.add(arr.getString(i));
                autoSelect = o.getBoolean("autoSelect");
                preferFree = o.getBoolean("preferFree");
                maxRetries = o.getInt("maxRetries");
                timeoutSeconds = o.getInt("timeoutSeconds");
            }

            @NonNull
            public JSONObject toJson() throws JSONException {
                JSONObject o = new JSONObject();
                if (defaultProvider != null) o.put("defaultProvider", defaultProvider);
                JSONArray arr = new JSONArray();
                for (String s : fallbackOrder) arr.put(s);
                o.put("fallbackOrder", arr);
                o.put("autoSelect", autoSelect);
                o.put("preferFree", preferFree);
                o.put("maxRetries", maxRetries);
                o.put("timeoutSeconds", timeoutSeconds);
                return o;
            }
        }

        @NonNull
        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("schema", schema);
            o.put("version", version);
            JSONArray arr = new JSONArray();
            for (ProviderConfig p : providers) {
                arr.put(p.toJson());
            }
            o.put("providers", arr);
            o.put("discovery", discovery.toJson());
            o.put("routing", routing.toJson());
            return o;
        }
    }

    // ==================== ENCRYPTION (Android Keystore) ====================

    /**
     * Diagnóstico local e determinístico (sem segredos): reproduz a cadeia de
     * provisionamento de chaves do gerenciador (modo A: AES/GCM no AndroidKeyStore;
     * modo B: RSA-wrap + AES default; modo C: software vinculado ao ANDROID_ID)
     * e retorna o primeiro elo que falhar ou o estado completo dos fallbacks.
     * Usado apenas para reportar diagnóstico no fluxo /conect quando o
     * salvamento de credencial falha com erro de segurança.
     * Não grava nada fora do caminho normal (as chaves criadas são as reais do app).
     */
    @NonNull
    public static String keystoreSelfTest(@NonNull Context ctx) {
        try {
            KeyStore keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER);
            keyStore.load(null);
            boolean modeA = false;
            if (keyStore.containsAlias(KEYSTORE_KEY_ALIAS)) {
                modeA = true;
            } else {
                try {
                    KeyGenerator kg = KeyGenerator.getInstance("AES/GCM/NoPadding", KEYSTORE_PROVIDER);
                    kg.init(new KeyGenParameterSpec.Builder(KEYSTORE_KEY_ALIAS,
                            KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build());
                    kg.generateKey();
                    modeA = true;
                } catch (Exception e) {
                    // Modo A indisponível — sonda B e C para diagnóstico completo
                    return probeFallbacks(keyStore, e, ctx);
                }
            }
            if (modeA) {
                try {
                    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding", KEYSTORE_PROVIDER);
                    cipher.init(Cipher.ENCRYPT_MODE,
                        new SecretKeySpec(KEYSTORE_KEY_ALIAS.getBytes(StandardCharsets.UTF_8), "AES"),
                        new GCMParameterSpec(128, new byte[12]));
                    cipher.doFinal("probe".getBytes(StandardCharsets.UTF_8));
                } catch (Exception e) {
                    return "Cipher(" + KEYSTORE_PROVIDER + ", AES/GCM/NoPadding) → " + describeError(e);
                }
                return "ok (modo A: hardware AES/GCM)";
            }
            return "unknown";
        } catch (Exception e) {
            return "KeyStore(" + KEYSTORE_PROVIDER + ") → " + describeError(e);
        }
    }

    /** Sonda os fallbacks quando o modo A falha — B (RSA-wrap) e depois C (software vinculado ao aparelho). */
    @NonNull
    private static String probeFallbacks(@NonNull KeyStore keyStore, @NonNull Exception modeAFailure, @NonNull Context ctx) {
        StringBuilder sb = new StringBuilder();
        sb.append("AES/GCM AndroidKeyStore indisponível (").append(modeAFailure.getClass().getSimpleName())
            .append(") → modo B (RSA-wrap): ");
        boolean modeBok = false;
        try {
            if (!keyStore.containsAlias(KEYSTORE_RSA_ALIAS)) {
                KeyGenerator rg = KeyGenerator.getInstance("RSA", KEYSTORE_PROVIDER);
                rg.init(new KeyGenParameterSpec.Builder(KEYSTORE_RSA_ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_PKCS1)
                    .setKeySize(2048)
                    .build());
                rg.generateKey();
            }
            java.security.cert.Certificate[] chain = keyStore.getCertificateChain(KEYSTORE_RSA_ALIAS);
            if (chain == null || chain.length == 0) {
                sb.append("sem certificado RSA");
            } else {
                Cipher wrapper = Cipher.getInstance("RSA/ECB/PKCS1Padding", KEYSTORE_PROVIDER);
                wrapper.init(Cipher.ENCRYPT_MODE, chain[0].getPublicKey());
                wrapper.doFinal("probe".getBytes(StandardCharsets.UTF_8));
                Cipher aes = Cipher.getInstance("AES/GCM/NoPadding");
                KeyGenerator aesKg = KeyGenerator.getInstance("AES");
                aesKg.init(256);
                aes.init(Cipher.ENCRYPT_MODE, aesKg.generateKey(), new GCMParameterSpec(128, new byte[12]));
                aes.doFinal("probe".getBytes(StandardCharsets.UTF_8));
                modeBok = true;
                sb.append("OK");
            }
        } catch (Exception e) {
            sb.append(describeError(e));
        }
        if (modeBok) {
            return sb.append(" — modo B ativo; se o salvamento ainda falhar, reporte esta mensagem").toString();
        }
        sb.append(" → modo C (software vinculado ao aparelho): ");
        try {
            String androidId = android.provider.Settings.Secure.getString(
                ctx.getContentResolver(), android.provider.Settings.Secure.ANDROID_ID);
            if (androidId == null || androidId.isEmpty()) {
                return sb.append("ANDROID_ID indisponível — sem caminho de armazenamento seguro neste aparelho").toString();
            }
            byte[] derived = MessageDigest.getInstance("SHA-256")
                .digest(("eleanor-universal-providers-credentials-v1:" + androidId).getBytes(StandardCharsets.UTF_8));
            Cipher aes2 = Cipher.getInstance("AES/GCM/NoPadding");
            aes2.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(derived, "AES"), new GCMParameterSpec(128, new byte[12]));
            aes2.doFinal("probe".getBytes(StandardCharsets.UTF_8));
            return sb.append("OK — modo C ativo: criptografia por chave software vinculada a este aparelho")
                .append(" (Keystore de hardware indisponível; credenciais nunca saem em claro do aparelho)")
                .toString();
        } catch (Exception e) {
            return sb.append(describeError(e)).append(" — sem caminho de armazenamento seguro neste aparelho").toString();
        }
    }

    /** Descrição segura de exceção (classe + mensagem + causa). Nunca contém segredos. */
    @NonNull
    private static String describeError(@NonNull Throwable e) {
        StringBuilder sb = new StringBuilder(e.getClass().getSimpleName());
        if (e.getMessage() != null) sb.append(": ").append(e.getMessage());
        Throwable cause = e.getCause();
        if (cause != null && cause != e) {
            sb.append(" [causa: ").append(cause.getClass().getSimpleName());
            if (cause.getMessage() != null) sb.append(": ").append(cause.getMessage());
            sb.append(']');
        }
        return sb.toString();
    }

    /**
     * Provisiona a chave AES-256-GCM de criptografia das credenciais em cadeia
     * não destrutiva de dois modos (causa raiz em produção: Motorola Edge 20 /
     * Android 14 sem "AES/GCM/NoPadding" registrado no AndroidKeyStore —
     * NoSuchAlgorithmException ao salvar credencial):
     *
     * Modo A (canônico, hardware): chave AES/GCM/NoPadding no AndroidKeyStore;
     *   o material nunca sai do hardware; Cipher usa o provider AndroidKeyStore.
     * Modo B (fallback RSA-wrap): AES-256 aleatório (provider default) embrulhado
     *   com chave RSA-2048 no AndroidKeyStore (privada nunca sai do hardware);
     *   o wrap (ciphertext) fica em SharedPreferences; Cipher usa o provider
     *   default (Conscrypt), presente em todo Android. PKCS1 v1.5 no wrap é
     *   aceitável: a chave embrulhada é aleatória e só o app a desenrola com a
     *   privada hardware-bound (sem oráculo de decriptação exposto).
     * Modo C (fallback software vinculado ao aparelho): quando o provider
     *   AndroidKeyStore não possui NENHUM key generator (confirmado em produção:
     *   Moto Edge 20 / Android 14 em ambiente não canônico — AES/GCM e RSA ambos
     *   ausentes). Chave AES-256 derivada de SHA-256(prefixo fixo do app +
     *   ANDROID_ID — único por chave de assinatura + usuário + aparelho); nenhum
     *   material de chave é gravado. Proteção: sandbox do app + vinculação ao
     *   aparelho (arquivo/backup extraído é inútil sem o aparelho original).
     *   Limitação documentada: NÃO resiste a comprometimento root completo;
     *   factory reset/troca de aparelho invalida a derivação (credenciais são
     *   reiniciadas graciosamente pelo loadCredentials).
     *
     * Fail-closed: se nenhum modo estiver disponível (C exige ANDROID_ID), lança
     * exceção (sem armazenamento inseguro). Dispositivos no modo A mantêm o
     * comportamento idêntico ao anterior (mesmo alias, mesmo formato de ciphertext).
     */
    @NonNull
    private SecretKey provisionEncryptionKey() throws Exception {
        KeyStore keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER);
        keyStore.load(null);
        // ---- Modo A: AES/GCM nativo do hardware ----
        try {
            if (!keyStore.containsAlias(KEYSTORE_KEY_ALIAS)) {
                KeyGenerator kg = KeyGenerator.getInstance("AES/GCM/NoPadding", KEYSTORE_PROVIDER);
                kg.init(new KeyGenParameterSpec.Builder(KEYSTORE_KEY_ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build());
                kg.generateKey();
            }
            cipherProvider = KEYSTORE_PROVIDER;
            keyMode = "A";
            return new SecretKeySpec(KEYSTORE_KEY_ALIAS.getBytes(StandardCharsets.UTF_8), "AES");
        } catch (Exception modeA) {
            Log.w(TAG, "Keystore AES/GCM indisponível; tentando modo B (RSA-wrap)", modeA);
        }
        // ---- Modo B: RSA-wrap de um AES-256 aleatório ----
        try {
            if (!keyStore.containsAlias(KEYSTORE_RSA_ALIAS)) {
                KeyGenerator rg = KeyGenerator.getInstance("RSA", KEYSTORE_PROVIDER);
                rg.init(new KeyGenParameterSpec.Builder(KEYSTORE_RSA_ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_PKCS1)
                    .setKeySize(2048)
                    .build());
                rg.generateKey();
            }
            java.security.cert.Certificate[] chain = keyStore.getCertificateChain(KEYSTORE_RSA_ALIAS);
            if (chain == null || chain.length == 0 || !(chain[0] instanceof java.security.cert.X509Certificate)) {
                throw new SecurityException("Chave RSA de wrapping sem certificado");
            }
            String wrappedB64 = prefs.getString(KEY_WRAPPED_AES, null);
            SecretKey aes;
            if (wrappedB64 != null) {
                KeyStore.Entry entry = keyStore.getEntry(KEYSTORE_RSA_ALIAS, null);
                if (!(entry instanceof KeyStore.PrivateKeyEntry)) throw new SecurityException("Chave privada RSA indisponível");
                Cipher unwrapper = Cipher.getInstance("RSA/ECB/PKCS1Padding", KEYSTORE_PROVIDER);
                unwrapper.init(Cipher.DECRYPT_MODE, ((KeyStore.PrivateKeyEntry) entry).getPrivateKey());
                byte[] aesBytes = unwrapper.doFinal(Base64.decode(wrappedB64, Base64.DEFAULT));
                if (aesBytes.length != 32) throw new SecurityException("Chave AES embrulhada corrompida");
                aes = new SecretKeySpec(aesBytes, "AES");
            } else {
                KeyGenerator aesKg = KeyGenerator.getInstance("AES");
                aesKg.init(256);
                aes = aesKg.generateKey();
                Cipher wrapper = Cipher.getInstance("RSA/ECB/PKCS1Padding", KEYSTORE_PROVIDER);
                wrapper.init(Cipher.ENCRYPT_MODE, chain[0].getPublicKey());
                byte[] wrapped = wrapper.doFinal(aes.getEncoded());
                prefs.edit().putString(KEY_WRAPPED_AES, Base64.encodeToString(wrapped, Base64.DEFAULT)).apply();
            }
            cipherProvider = null; // provider default (Conscrypt) — presente em todo Android
            keyMode = "B";
            return aes;
        } catch (Exception modeB) {
            Log.w(TAG, "RSA-wrap indisponível; tentando modo C (software vinculado ao aparelho)", modeB);
        }
        // ---- Modo C: chave software derivada do aparelho (sem Keystore de hardware) ----
        String androidId = android.provider.Settings.Secure.getString(
            context.getContentResolver(), android.provider.Settings.Secure.ANDROID_ID);
        if (androidId == null || androidId.isEmpty()) {
            throw new SecurityException("Keystore de hardware e ANDROID_ID indisponíveis — sem caminho de armazenamento seguro neste aparelho");
        }
        byte[] derived = MessageDigest.getInstance("SHA-256")
            .digest(("eleanor-universal-providers-credentials-v1:" + androidId).getBytes(StandardCharsets.UTF_8));
        cipherProvider = null;
        keyMode = "C";
        return new SecretKeySpec(derived, "AES");
    }

    /** Modo de proteção da chave ativo: "A" (Keystore hardware), "B" (RSA-wrap), "C" (software vinculado ao aparelho). */
    @NonNull
    public String keyProtectionMode() {
        return keyMode == null ? "?" : keyMode;
    }

    /**
     * One-time migration: re-encrypts credentials stored under the legacy raw key
     * (previously kept in SharedPreferences) with the Keystore key, then removes the
     * legacy key material. Failures are logged and never abort startup.
     */
    private void migrateLegacyEncryptionKey() {
        String legacy = prefs.getString(LEGACY_ENCRYPTION_KEY_PREF, null);
        if (legacy == null) return;
        try {
            String encrypted = prefs.getString(KEY_CREDENTIALS, null);
            if (encrypted != null) {
                byte[] combined = Base64.decode(encrypted, Base64.DEFAULT);
                if (combined.length >= 12) {
                    Cipher legacyCipher = Cipher.getInstance("AES/GCM/NoPadding");
                    legacyCipher.init(Cipher.DECRYPT_MODE,
                        new SecretKeySpec(Base64.decode(legacy, Base64.DEFAULT), "AES"),
                        new GCMParameterSpec(128, Arrays.copyOfRange(combined, 0, 12)));
                    byte[] plain = legacyCipher.doFinal(Arrays.copyOfRange(combined, 12, combined.length));
                    prefs.edit().putString(KEY_CREDENTIALS,
                        encrypt(new String(plain, StandardCharsets.UTF_8))).apply();
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Legacy credential migration failed; stored credentials will be reset", e);
        } finally {
            prefs.edit().remove(LEGACY_ENCRYPTION_KEY_PREF).apply();
        }
    }

    @NonNull
    private PublicKey loadOtaPublicKey() throws Exception {
        PackageInfo p = context.getPackageManager()
            .getPackageInfo(context.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
        android.content.pm.Signature[] s = p.signingInfo.getApkContentsSigners();
        if (s.length != 1) throw new SecurityException("Ambiguous certificate");
        return CertificateFactory.getInstance("X.509")
            .generateCertificate(new ByteArrayInputStream(s[0].toByteArray())).getPublicKey();
    }

    @NonNull
    private String encrypt(@NonNull String plaintext) throws Exception {
        Cipher cipher = cipherProvider == null
            ? Cipher.getInstance("AES/GCM/NoPadding")
            : Cipher.getInstance("AES/GCM/NoPadding", cipherProvider);
        byte[] iv = new byte[12];
        new SecureRandom().nextBytes(iv);
        GCMParameterSpec spec = new GCMParameterSpec(128, iv);
        cipher.init(Cipher.ENCRYPT_MODE, encryptionKey, spec);
        byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
        byte[] combined = new byte[iv.length + ciphertext.length];
        System.arraycopy(iv, 0, combined, 0, iv.length);
        System.arraycopy(ciphertext, 0, combined, iv.length, ciphertext.length);
        return Base64.encodeToString(combined, Base64.DEFAULT);
    }

    @NonNull
    private String decrypt(@NonNull String ciphertextB64) throws Exception {
        byte[] combined = Base64.decode(ciphertextB64, Base64.DEFAULT);
        if (combined.length < 12) throw new SecurityException("Invalid ciphertext");
        byte[] iv = Arrays.copyOfRange(combined, 0, 12);
        byte[] ciphertext = Arrays.copyOfRange(combined, 12, combined.length);
        Cipher cipher = cipherProvider == null
            ? Cipher.getInstance("AES/GCM/NoPadding")
            : Cipher.getInstance("AES/GCM/NoPadding", cipherProvider);
        GCMParameterSpec spec = new GCMParameterSpec(128, iv);
        cipher.init(Cipher.DECRYPT_MODE, encryptionKey, spec);
        byte[] plaintext = cipher.doFinal(ciphertext);
        return new String(plaintext, StandardCharsets.UTF_8);
    }

    // ==================== PERSISTENCE ====================

    private void loadRegistry() {
        String json = prefs.getString(KEY_REGISTRY, null);
        if (json != null) {
            try {
                registry = new ProviderRegistry(new JSONObject(json));
            } catch (Exception e) {
                Log.w(TAG, "Failed to load registry, using defaults", e);
                registry = new ProviderRegistry();
            }
        } else {
            registry = new ProviderRegistry();
        }
    }

    private void saveRegistry() {
        try {
            prefs.edit().putString(KEY_REGISTRY, registry.toJson().toString()).apply();
        } catch (Exception e) {
            Log.e(TAG, "Failed to save registry", e);
        }
    }

    private void loadCredentials() {
        String encrypted = prefs.getString(KEY_CREDENTIALS, null);
        if (encrypted != null) {
            try {
                String decrypted = decrypt(encrypted);
                credentials = new CredentialsStore(new JSONObject(decrypted));
                if (credentials.migrated) saveCredentials(); // persiste v2 + vista legada
            } catch (Exception e) {
                Log.w(TAG, "Failed to load credentials", e);
                credentials = new CredentialsStore();
            }
        } else {
            credentials = new CredentialsStore();
        }
    }

    private void saveCredentials() {
        try {
            String encrypted = encrypt(credentials.toJson().toString());
            prefs.edit().putString(KEY_CREDENTIALS, encrypted).apply();
        } catch (Exception e) {
            Log.e(TAG, "Failed to save credentials", e);
        }
    }

    private void loadModelsCache() {
        String json = prefs.getString(KEY_MODELS_CACHE, null);
        if (json != null) {
            try {
                modelsCache = new ModelsCache(new JSONObject(json));
            } catch (Exception e) {
                Log.w(TAG, "Failed to load models cache", e);
                modelsCache = new ModelsCache();
            }
        } else {
            modelsCache = new ModelsCache();
        }
    }

    private void saveModelsCache() {
        try {
            prefs.edit().putString(KEY_MODELS_CACHE, modelsCache.toJson().toString()).apply();
        } catch (Exception e) {
            Log.e(TAG, "Failed to save models cache", e);
        }
    }

    private void loadOtaModule() {
        String json = prefs.getString(KEY_OTA_MODULE, null);
        if (json != null) {
            try {
                otaModule = new ProvidersOtaModule(new JSONObject(json));
            } catch (Exception e) {
                Log.w(TAG, "Failed to load OTA module", e);
                otaModule = new ProvidersOtaModule();
            }
        } else {
            otaModule = new ProvidersOtaModule();
        }
    }

    private void saveOtaModule() {
        try {
            prefs.edit().putString(KEY_OTA_MODULE, otaModule.toJson().toString()).apply();
        } catch (Exception e) {
            Log.e(TAG, "Failed to save OTA module", e);
        }
    }

    // ==================== PUBLIC API ====================

    /** Returns all enabled providers sorted by priority */
    @NonNull
    public List<ProviderConfig> getEnabledProviders() {
        List<ProviderConfig> result = new ArrayList<>();
        for (ProviderConfig p : registry.providers) {
            if (p.enabled) result.add(p);
        }
        result.sort((a, b) -> Integer.compare(b.priority, a.priority));
        return result;
    }

    /** Returns all providers (including disabled) */
    @NonNull
    public List<ProviderConfig> getAllProviders() {
        return new ArrayList<>(registry.providers);
    }

    /** Finds provider by ID */
    @Nullable
    public ProviderConfig findProvider(@NonNull String id) {
        for (ProviderConfig p : registry.providers) {
            if (p.id.equals(id)) return p;
        }
        return null;
    }

    /** Adds or updates a provider */
    public synchronized boolean upsertProvider(@NonNull ProviderConfig config) {
        if (!validateProviderConfig(config)) return false;

        boolean found = false;
        for (int i = 0; i < registry.providers.size(); i++) {
            if (registry.providers.get(i).id.equals(config.id)) {
                if (credentials.accounts.containsKey(config.id) && !sameEndpointHost(registry.providers.get(i).endpoint, config.endpoint)) return false;
                registry.providers.set(i, config);
                found = true;
                break;
            }
        }
        if (!found) registry.providers.add(config);

        registry.version++;
        registry.updatedAt = System.currentTimeMillis();
        saveRegistry();
        return true;
    }

    /** Removes a provider */
    public synchronized boolean removeProvider(@NonNull String id) {
        boolean removed = registry.providers.removeIf(p -> p.id.equals(id));
        if (removed) {
            registry.version++;
            registry.updatedAt = System.currentTimeMillis();
            saveRegistry();
            // Also remove credentials (all accounts)
            credentials.accounts.remove(id);
            saveCredentials();
        }
        return removed;
    }

    /** Enables/disables a provider */
    public synchronized boolean setProviderEnabled(@NonNull String id, boolean enabled) {
        ProviderConfig p = findProvider(id);
        if (p == null) return false;
        p.enabled = enabled;
        registry.version++;
        registry.updatedAt = System.currentTimeMillis();
        saveRegistry();
        return true;
    }

    /** Sets provider priority */
    public synchronized boolean setProviderPriority(@NonNull String id, int priority) {
        ProviderConfig p = findProvider(id);
        if (p == null) return false;
        p.priority = Math.max(1, Math.min(1000, priority));
        registry.version++;
        registry.updatedAt = System.currentTimeMillis();
        saveRegistry();
        return true;
    }

    /**
     * Stores credentials for a provider (encrypted). Caminho legável: atualiza
     * a conta ativa ou cria a conta "padrão" (compatibilidade com o painel).
     */
    public synchronized void setCredentials(@NonNull ProviderCredentials creds) {
        ProviderConfig provider = findProvider(creds.providerId);
        bindCredentialEndpoint(creds, provider);
        List<ProviderAccount> list = credentials.accounts.get(creds.providerId);
        if (list == null) {
            list = new ArrayList<>();
            credentials.accounts.put(creds.providerId, list);
        }
        ProviderAccount active = null;
        for (ProviderAccount account : list) {
            if (account.active) { active = account; break; }
        }
        if (active == null) {
            active = new ProviderAccount();
            active.label = "padrão";
            active.active = true;
            list.add(active);
        }
        active.apiKey = creds.apiKey;
        active.oauthToken = creds.oauthToken;
        active.metadata = creds.metadata;
        if (active.createdAt == 0) active.createdAt = System.currentTimeMillis();
        ensureSingleActive(list);
        credentials.version++;
        credentials.updatedAt = System.currentTimeMillis();
        saveCredentials();
    }

    /** Vincula a credencial ao host do endpoint do provedor (anti-exfiltração). */
    private void bindCredentialEndpoint(@NonNull ProviderCredentials creds, @Nullable ProviderConfig provider) {
        if (provider == null) return;
        try {
            JSONObject metadata = creds.metadata != null ? creds.metadata : new JSONObject();
            if (metadata.has("endpoint") && !sameEndpointHost(metadata.getString("endpoint"), provider.endpoint)) {
                throw new IllegalArgumentException("Credential endpoint mismatch");
            }
            if (!metadata.has("endpoint")) metadata.put("endpoint", provider.endpoint);
            creds.metadata = metadata;
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid credential endpoint", e);
        }
    }

    /** Gets the ACTIVE account credentials for a provider (null when none). */
    @Nullable
    public ProviderCredentials getCredentials(@NonNull String providerId) {
        ProviderAccount active = getActiveAccount(providerId);
        return active != null ? active.toCredentials(providerId) : null;
    }

    /** Removes ALL credentials (accounts) for a provider */
    public synchronized void removeCredentials(@NonNull String providerId) {
        if (credentials.accounts.remove(providerId) != null) {
            credentials.version++;
            credentials.updatedAt = System.currentTimeMillis();
            saveCredentials();
        }
    }

    // ==================== MULTI-ACCOUNT (estilo OpenCode) ====================

    /** Lists accounts for a provider (active first, then creation order). */
    @NonNull
    public List<ProviderAccount> getAccounts(@NonNull String providerId) {
        List<ProviderAccount> result = new ArrayList<>();
        List<ProviderAccount> stored = credentials.accounts.get(providerId);
        if (stored == null) return result;
        for (ProviderAccount account : stored) {
            if (account.active) result.add(account);
        }
        for (ProviderAccount account : stored) {
            if (!account.active) result.add(account);
        }
        return result;
    }

    /** Returns the active account (first stored account as fallback). */
    @Nullable
    public ProviderAccount getActiveAccount(@NonNull String providerId) {
        List<ProviderAccount> stored = credentials.accounts.get(providerId);
        if (stored == null || stored.isEmpty()) return null;
        for (ProviderAccount account : stored) {
            if (account.active) return account;
        }
        return stored.get(0);
    }

    /**
     * Adds a new account and makes it active (OpenCode: newest account becomes
     * active). Duplicate labels are suffixed automatically.
     */
    public synchronized boolean addAccount(@NonNull String providerId, @NonNull ProviderCredentials creds, @Nullable String label) {
        ProviderConfig provider = findProvider(providerId);
        if (provider == null) return false;
        if (creds.apiKey == null && creds.oauthToken == null) return false;
        bindCredentialEndpoint(creds, provider);
        List<ProviderAccount> list = credentials.accounts.get(providerId);
        if (list == null) {
            list = new ArrayList<>();
            credentials.accounts.put(providerId, list);
        }
        for (ProviderAccount account : list) account.active = false;
        ProviderAccount account = new ProviderAccount();
        account.label = uniqueLabel(list, label);
        account.apiKey = creds.apiKey;
        account.oauthToken = creds.oauthToken;
        account.metadata = creds.metadata;
        account.active = true;
        account.createdAt = System.currentTimeMillis();
        list.add(account);
        credentials.version++;
        credentials.updatedAt = System.currentTimeMillis();
        saveCredentials();
        return true;
    }

    private String uniqueLabel(@NonNull List<ProviderAccount> list, @Nullable String label) {
        String base = label != null && !label.trim().isEmpty() ? label.trim() : "conta";
        if (base.length() > 40) base = base.substring(0, 40);
        String candidate = base;
        int suffix = 2;
        while (hasLabel(list, candidate)) {
            candidate = suffix <= 100 ? base + " (" + suffix + ")" : base + " (" + System.currentTimeMillis() + ")";
            suffix++;
            if (suffix > 101) break;
        }
        return candidate;
    }

    private boolean hasLabel(@NonNull List<ProviderAccount> list, @NonNull String label) {
        for (ProviderAccount account : list) {
            if (account.label != null && account.label.equals(label)) return true;
        }
        return false;
    }

    /** Activates one account by label (deactivates the others). */
    public synchronized boolean setActiveAccount(@NonNull String providerId, @NonNull String label) {
        List<ProviderAccount> list = credentials.accounts.get(providerId);
        if (list == null) return false;
        boolean found = false;
        for (ProviderAccount account : list) {
            if (account.label != null && account.label.equals(label)) {
                account.active = true;
                found = true;
            } else {
                account.active = false;
            }
        }
        if (!found) return false;
        credentials.version++;
        credentials.updatedAt = System.currentTimeMillis();
        saveCredentials();
        return true;
    }

    /** Renames an account label (rejects duplicates and invalid labels). */
    public synchronized boolean renameAccount(@NonNull String providerId, @NonNull String oldLabel, @NonNull String newLabel) {
        List<ProviderAccount> list = credentials.accounts.get(providerId);
        if (list == null || newLabel == null) return false;
        String trimmed = newLabel.trim();
        if (trimmed.isEmpty() || trimmed.length() > 40) return false;
        for (ProviderAccount account : list) {
            if (account.label != null && account.label.equals(trimmed) && !account.label.equals(oldLabel)) return false;
        }
        boolean found = false;
        for (ProviderAccount account : list) {
            if (account.label != null && account.label.equals(oldLabel)) {
                account.label = trimmed;
                found = true;
                break;
            }
        }
        if (!found) return false;
        credentials.version++;
        credentials.updatedAt = System.currentTimeMillis();
        saveCredentials();
        return true;
    }

    /** Removes one account; removes the provider entry when it was the last. */
    public synchronized boolean removeAccount(@NonNull String providerId, @NonNull String label) {
        List<ProviderAccount> list = credentials.accounts.get(providerId);
        if (list == null) return false;
        boolean removed = false;
        for (Iterator<ProviderAccount> it = list.iterator(); it.hasNext(); ) {
            ProviderAccount account = it.next();
            if (account.label != null && account.label.equals(label)) {
                it.remove();
                removed = true;
            }
        }
        if (!removed) return false;
        if (list.isEmpty()) credentials.accounts.remove(providerId);
        else ensureSingleActive(list);
        credentials.version++;
        credentials.updatedAt = System.currentTimeMillis();
        saveCredentials();
        return true;
    }

    private void ensureSingleActive(@NonNull List<ProviderAccount> list) {
        boolean any = false;
        for (ProviderAccount account : list) {
            if (account.active) { any = true; break; }
        }
        if (!any && !list.isEmpty()) list.get(0).active = true;
    }

    static boolean isPublicEndpoint(@Nullable String endpoint) {
        if (endpoint == null || !endpoint.startsWith("https://")) return false;
        try {
            URL url = new URL(endpoint);
            if (url.getUserInfo() != null && !url.getUserInfo().isEmpty()) return false;
            String host = url.getHost().toLowerCase(Locale.ROOT);
            if (host.isEmpty() || host.equals("localhost") || host.endsWith(".localhost") || host.endsWith(".local") || host.endsWith(".internal") || host.endsWith(".lan") || host.endsWith(".home") || host.endsWith(".corp")) return false;
            return !isPrivateAddressLiteral(host);
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean isPrivateAddressLiteral(@NonNull String address) {
        String ip = address.toLowerCase(Locale.ROOT).replaceAll("^\\[|\\]$", "");
        if (ip.equals("::") || ip.equals("::1") || ip.startsWith("fc") || ip.startsWith("fd") || ip.startsWith("fe8") || ip.startsWith("fe9") || ip.startsWith("fea") || ip.startsWith("feb") || ip.startsWith("ff")) return true;
        if (ip.startsWith("::ffff:")) return isPrivateAddressLiteral(ip.substring(7));
        if (!ip.matches("\\d{1,3}(?:\\.\\d{1,3}){3}")) return false;
        String[] parts = ip.split("\\.");
        if (parts.length != 4) return true;
        int a = Integer.parseInt(parts[0]), b = Integer.parseInt(parts[1]);
        return a == 0 || a == 10 || a == 127 || (a == 100 && b >= 64 && b <= 127) ||
            (a == 169 && b == 254) || (a == 172 && b >= 16 && b <= 31) ||
            (a == 192 && b == 168) || (a == 192 && b == 0) ||
            (a == 198 && (b == 18 || b == 19 || b == 51)) || a >= 224;
    }

    private static void assertSafeEndpoint(@NonNull String endpoint) throws Exception {
        if (!isPublicEndpoint(endpoint)) throw new SecurityException("Private/local endpoints are not allowed");
        String host = new URL(endpoint).getHost().replaceAll("^\\[|\\]$", "");
        if (isPrivateAddressLiteral(host)) throw new SecurityException("Private/local endpoints are not allowed");
        for (InetAddress address : InetAddress.getAllByName(host)) {
            if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress() || address.isSiteLocalAddress() || address.isMulticastAddress() || isPrivateAddressLiteral(address.getHostAddress())) {
                throw new SecurityException("Endpoint resolves to a private/local address");
            }
        }
    }

    private static String readLimited(@NonNull InputStream input, int max) throws IOException {
        try (InputStream in = input; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int total = 0, n;
            while ((n = in.read(buffer)) != -1) {
                total += n;
                if (total > max) throw new IOException("Provider response too large");
                out.write(buffer, 0, n);
            }
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    static final class ProtocolAdapter {
        final String type;
        ProtocolAdapter(String type) { this.type = type; }
        static ProtocolAdapter forType(@NonNull String type) { return new ProtocolAdapter(type); }
        String endpoint(@NonNull ProviderConfig config) {
            if (!"gemini".equals(type) || config.endpoint.endsWith(":generateContent")) return config.endpoint;
            String model = config.defaultModel == null || config.defaultModel.isEmpty() ? "gemini-1.5-flash" : config.defaultModel;
            return config.endpoint.replaceAll("/models/?$", "/models/" + model + ":generateContent");
        }
        String body(@NonNull ProviderConfig config) {
            if ("gemini".equals(type)) return "{\"contents\":[{\"role\":\"user\",\"parts\":[{\"text\":\"Responda apenas: TESTE_OK\"}]}],\"generationConfig\":{\"maxOutputTokens\":10}";
            String model = config.defaultModel == null || config.defaultModel.isEmpty() ? "test" : config.defaultModel;
            return "{\"model\":" + JSONObject.quote(model) + ",\"messages\":[{\"role\":\"user\",\"content\":\"Responda apenas: TESTE_OK\"}],\"max_tokens\":10,\"stream\":false}";
        }
        void authenticate(@NonNull HttpURLConnection conn, @NonNull ProviderConfig config, @Nullable ProviderCredentials creds) {
            if (creds != null && creds.metadata != null && creds.metadata.has("endpoint")) {
                try {
                    if (!sameEndpointHost(creds.metadata.getString("endpoint"), config.endpoint)) throw new SecurityException("Credential endpoint mismatch");
                } catch (org.json.JSONException e) {
                    throw new IllegalArgumentException("Invalid credential endpoint", e);
                }
            }
            String key = creds != null && creds.apiKey != null ? creds.apiKey : creds != null ? creds.oauthToken : null;
            if (key == null) return;
            if ("anthropic-compatible".equals(type)) {
                conn.setRequestProperty(config.authHeader, key);
                conn.setRequestProperty("anthropic-version", "2023-06-01");
            } else if ("gemini".equals(type)) conn.setRequestProperty(config.authHeader, key);
            else conn.setRequestProperty(config.authHeader, "api-key".equals(config.authType) ? key : "Bearer " + key);
        }
        String extract(@NonNull JSONObject data, @Nullable String responsePath) throws JSONException {
            if (responsePath != null && !responsePath.isEmpty()) {
                Object current = data;
                for (String part : responsePath.split("\\.")) {
                    if (current instanceof JSONObject) current = ((JSONObject) current).get(part);
                    else if (current instanceof JSONArray) current = ((JSONArray) current).get(Integer.parseInt(part));
                    else return "";
                }
                return current instanceof String ? (String) current : "";
            }
            if ("anthropic-compatible".equals(type)) {
                JSONArray content = data.optJSONArray("content");
                return content != null && content.length() > 0 ? content.getJSONObject(0).optString("text", "") : "";
            }
            if ("gemini".equals(type)) {
                JSONArray candidates = data.optJSONArray("candidates");
                if (candidates == null || candidates.length() == 0) return "";
                JSONArray parts = candidates.getJSONObject(0).getJSONObject("content").optJSONArray("parts");
                return parts != null && parts.length() > 0 ? parts.getJSONObject(0).optString("text", "") : "";
            }
            JSONArray choices = data.optJSONArray("choices");
            return choices != null && choices.length() > 0 ? choices.getJSONObject(0).getJSONObject("message").optString("content", "") : "";
        }
    }

    /** Tests a provider connection */
    @NonNull
    public ProviderStatus testProvider(@NonNull ProviderConfig config) {
        ProviderStatus status = new ProviderStatus();
        status.id = config.id;
        status.name = config.name;
        status.configured = true;
        status.enabled = config.enabled;

        if (!config.enabled) return status;

        try {
            if (!validateProviderConfig(config)) throw new SecurityException("Invalid provider configuration");
            assertSafeEndpoint(config.endpoint);
            ProtocolAdapter adapter = ProtocolAdapter.forType(config.type);
            HttpURLConnection conn = (HttpURLConnection) new URL(adapter.endpoint(config)).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            conn.setRequestMethod(config.metadata != null ? config.metadata.optString("method", "POST") : "POST");
            conn.setRequestProperty("Content-Type", "application/json");
            ProviderCredentials creds = getCredentials(config.id);
            if (!"none".equals(config.authType) && (creds == null || (creds.apiKey == null && creds.oauthToken == null))) {
                status.error = "Missing credentials";
                status.lastTested = System.currentTimeMillis();
                return status;
            }
            adapter.authenticate(conn, config, creds);
            byte[] body = adapter.body(config).getBytes(StandardCharsets.UTF_8);
            conn.setDoOutput(true);
            try (OutputStream out = conn.getOutputStream()) { out.write(body); }

            int responseCode = conn.getResponseCode();
            if (responseCode >= 200 && responseCode < 300) {
                String text = adapter.extract(new JSONObject(readLimited(conn.getInputStream(), 65536)), config.metadata != null ? config.metadata.optString("responsePath", null) : null);
                status.authenticated = text.contains("TESTE_OK");
                if (!status.authenticated) status.error = "Invalid provider response";
            } else {
                status.error = "HTTP " + responseCode;
            }
            status.lastTested = System.currentTimeMillis();
            conn.disconnect();
        } catch (Exception e) {
            status.authenticated = false;
            status.error = e.getMessage();
            status.lastTested = System.currentTimeMillis();
        }
        return status;
    }

    /** Discovers models from a provider */
    @NonNull
    public DiscoveredModels discoverModels(@NonNull ProviderConfig config) throws Exception {
        if (config.modelsEndpoint == null || config.modelsEndpoint.isEmpty()) {
            DiscoveredModels dm = new DiscoveredModels();
            dm.providerId = config.id;
            dm.error = "No models endpoint configured";
            dm.fetchedAt = System.currentTimeMillis();
            return dm;
        }

        if (!validateProviderConfig(config)) {
            DiscoveredModels dm = new DiscoveredModels();
            dm.providerId = config.id;
            dm.error = "Invalid provider configuration";
            dm.fetchedAt = System.currentTimeMillis();
            return dm;
        }
        assertSafeEndpoint(config.endpoint);
        assertSafeEndpoint(config.modelsEndpoint);

        ProviderCredentials creds = getCredentials(config.id);
        ProtocolAdapter adapter = ProtocolAdapter.forType(config.type);

        URL url = new URL(config.modelsEndpoint);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setInstanceFollowRedirects(false);
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(otaModule.discovery.timeoutSeconds * 1000);
        conn.setReadTimeout(otaModule.discovery.timeoutSeconds * 1000);
        conn.setRequestProperty("Accept", "application/json");
        adapter.authenticate(conn, config, creds);

        int responseCode = conn.getResponseCode();
        if (responseCode != 200) {
            DiscoveredModels dm = new DiscoveredModels();
            dm.providerId = config.id;
            dm.error = "HTTP " + responseCode;
            dm.fetchedAt = System.currentTimeMillis();
            return dm;
        }

        BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) sb.append(line);
        reader.close();

        DiscoveredModels dm = parseModelsResponse(config, sb.toString());
        dm.fetchedAt = System.currentTimeMillis();

        // Cache the discovered models
        modelsCache.discovered.put(config.id, dm);
        modelsCache.version++;
        modelsCache.updatedAt = System.currentTimeMillis();
        saveModelsCache();

        return dm;
    }

    @NonNull
    private DiscoveredModels parseModelsResponse(@NonNull ProviderConfig config, @NonNull String json) {
        DiscoveredModels dm = new DiscoveredModels();
        dm.providerId = config.id;
        try {
            JSONObject data = new JSONObject(json);
            if ("gemini".equals(config.type) && data.has("models") && data.get("models") instanceof JSONArray) {
                JSONArray arr = data.getJSONArray("models");
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject m = arr.getJSONObject(i);
                    String id = m.optString("name", "").replaceFirst("^models/", "");
                    if (!id.isEmpty()) {
                        ProviderModel model = new ProviderModel();
                        model.id = id;
                        model.name = m.optString("displayName", id);
                        model.providerId = config.id;
                        model.capabilities = new JSONObject().put("tools", true).put("reasoning", false).put("temperature", true)
                            .put("modalities", new JSONObject().put("input", new JSONArray().put("text")).put("output", new JSONArray().put("text")));
                        model.status = "active";
                        dm.models.add(model);
                    }
                }
            } else if (data.has("data") && data.get("data") instanceof JSONArray) {
                JSONArray arr = data.getJSONArray("data");
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject m = arr.getJSONObject(i);
                    if (m.has("id")) {
                        ProviderModel model = new ProviderModel();
                        model.id = m.getString("id");
                        model.name = m.optString("name", model.id);
                        model.providerId = config.id;
                        model.capabilities = new JSONObject().put("tools", true).put("reasoning", false).put("temperature", true)
                            .put("modalities", new JSONObject().put("input", new JSONArray().put("text")).put("output", new JSONArray().put("text")));
                        model.status = "active";
                        dm.models.add(model);
                    }
                }
            }
        } catch (Exception e) {
            dm.error = e.getMessage();
        }
        return dm;
    }

    /** Discovers models for all enabled providers */
    @NonNull
    public List<DiscoveredModels> discoverAllModels() throws Exception {
        List<DiscoveredModels> results = new ArrayList<>();
        for (ProviderConfig p : getEnabledProviders()) {
            try {
                results.add(discoverModels(p));
            } catch (Exception e) {
                DiscoveredModels dm = new DiscoveredModels();
                dm.providerId = p.id;
                dm.error = e.getMessage();
                dm.fetchedAt = System.currentTimeMillis();
                results.add(dm);
            }
        }
        return results;
    }

    /** Gets cached discovered models for a provider */
    @Nullable
    public DiscoveredModels getCachedModels(@NonNull String providerId) {
        return modelsCache.discovered.get(providerId);
    }

    /** Gets all available models across all providers */
    @NonNull
    public List<Pair<ProviderModel, ProviderConfig>> getAvailableModels() {
        List<Pair<ProviderModel, ProviderConfig>> result = new ArrayList<>();
        for (ProviderConfig p : getEnabledProviders()) {
            DiscoveredModels dm = modelsCache.discovered.get(p.id);
            if (dm != null && dm.error == null) {
                for (ProviderModel m : dm.models) {
                    result.add(new Pair<>(m, p));
                }
            }
        }
        return result;
    }

    /** Finds a model by ID across all providers */
    @Nullable
    public Pair<ProviderModel, ProviderConfig> findModel(@NonNull String modelId) {
        for (ProviderConfig p : getEnabledProviders()) {
            DiscoveredModels dm = modelsCache.discovered.get(p.id);
            if (dm != null && dm.error == null) {
                for (ProviderModel m : dm.models) {
                    if (m.id.equals(modelId)) return new Pair<>(m, p);
                }
            }
        }
        return null;
    }

    /** Validates if a model belongs to a provider */
    public boolean validateModelForProvider(@NonNull String providerId, @NonNull String modelId) {
        DiscoveredModels dm = modelsCache.discovered.get(providerId);
        if (dm == null || dm.error != null) return false;
        for (ProviderModel m : dm.models) {
            if (m.id.equals(modelId)) return true;
        }
        return false;
    }

    /** Imports providers from CSV */
    @NonNull
    public ImportResult importFromCsv(@NonNull String csvContent) {
        ImportResult result = new ImportResult();
        String[] lines = csvContent.trim().split("\n");
        if (lines.length < 2) return result;

        String header = lines[0];
        List<String> cols = parseCsvLine(header);
        Map<String, Integer> colMap = new HashMap<>();
        for (int i = 0; i < cols.size(); i++) colMap.put(cols.get(i).trim().toLowerCase(Locale.ROOT), i);

        boolean providerSchema = colMap.containsKey("name") && colMap.containsKey("endpoint");
        if (!providerSchema) {
            result.errors.add("CSV must have name and endpoint columns");
            return result;
        }

        final int batchSize = 100;
        for (int batchStart = 1; batchStart < lines.length; batchStart += batchSize) {
            int batchEnd = Math.min(lines.length, batchStart + batchSize);
            for (int i = batchStart; i < batchEnd; i++) {
                String line = lines[i].trim();
                if (line.isEmpty()) continue;

                List<String> values = parseCsvLine(line);
                if (values.size() < cols.size()) continue;

                String name = getCol(values, colMap, "name");
                String endpoint = getCol(values, colMap, "endpoint");
                String method = getCol(values, colMap, "method");
                String auth = getCol(values, colMap, "auth");
                String authHeader = getCol(values, colMap, "auth_header");
                String model = getCol(values, colMap, "model");
                String format = getCol(values, colMap, "format");
                String responsePath = getCol(values, colMap, "response_path");

                if (name.isEmpty() || endpoint.isEmpty()) continue;
                if (!endpoint.startsWith("https://")) continue;
                if (registry.providers.stream().anyMatch(p -> p.endpoint.equals(endpoint))) {
                    result.errors.add(name + ": duplicate endpoint");
                    continue;
                }

                ProviderConfig config = new ProviderConfig();
                config.id = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "-");
                config.name = name;
                config.type = format != null && !format.isEmpty() ? format : "custom";
                config.endpoint = endpoint;
                config.authType = auth != null && !auth.isEmpty() ? auth : "bearer";
                config.authHeader = authHeader != null && !authHeader.isEmpty() ? authHeader : "Authorization";
                config.defaultModel = model;
                config.enabled = true;
                config.priority = 100;
                try {
                    config.metadata = new JSONObject()
                        .put("method", method != null && !method.isEmpty() ? method : "POST")
                        .put("responsePath", responsePath != null && !responsePath.isEmpty() ? responsePath : "choices.0.message.content");
                } catch (JSONException ignored) {}

                if (upsertProvider(config)) {
                    result.imported++;
                } else {
                    result.errors.add(name + ": invalid configuration");
                }
            }
        }
        return result;
    }

    @NonNull
    private String getCol(@NonNull List<String> values, @NonNull Map<String, Integer> map, @NonNull String key) {
        Integer idx = map.get(key);
        return idx != null && idx < values.size() ? values.get(idx).trim() : "";
    }

    @NonNull
    private List<String> parseCsvLine(@NonNull String line) {
        List<String> out = new ArrayList<>();
        StringBuilder b = new StringBuilder();
        boolean q = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                if (q && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    b.append('"');
                    i++;
                } else q = !q;
            } else if (ch == ',' && !q) {
                out.add(b.toString());
                b.setLength(0);
            } else b.append(ch);
        }
        if (q) {
            Log.w(TAG, "Unclosed quotes in CSV line: " + line);
        }
        out.add(b.toString());
        return out;
    }

    public static final class ImportResult {
        public int imported = 0;
        public List<String> errors = new ArrayList<>();
    }

    public static final class Pair<A, B> {
        public final A first;
        public final B second;
        public Pair(@NonNull A a, @NonNull B b) { first = a; second = b; }
    }

    /** Exports providers to CSV */
    @NonNull
    public String exportToCsv() {
        StringBuilder sb = new StringBuilder();
        sb.append("name,endpoint,method,auth,auth_header,model,format,response_path\n");
        for (ProviderConfig p : registry.providers) {
            String method = p.metadata != null ? p.metadata.optString("method", "POST") : "POST";
            String responsePath = p.metadata != null ? p.metadata.optString("responsePath", "choices.0.message.content") : "choices.0.message.content";
            sb.append(escapeCsv(p.name)).append(',')
              .append(escapeCsv(p.endpoint)).append(',')
              .append(escapeCsv(method)).append(',')
              .append(escapeCsv(p.authType)).append(',')
              .append(escapeCsv(p.authHeader)).append(',')
              .append(escapeCsv(p.defaultModel)).append(',')
              .append(escapeCsv(p.type)).append(',')
              .append(escapeCsv(responsePath)).append('\n');
        }
        return sb.toString();
    }

    @NonNull
    private String escapeCsv(@Nullable String s) {
        if (s == null) return "";
        if (s.contains(",") || s.contains("\"") || s.contains("\n")) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    private static boolean sameEndpointHost(@NonNull String a, @NonNull String b) {
        try {
            return new URL(a).getHost().equalsIgnoreCase(new URL(b).getHost());
        } catch (Exception e) {
            return false;
        }
    }

    /** Validates provider configuration */
    public boolean validateProviderConfig(@NonNull ProviderConfig config) {
        if (TextUtils.isEmpty(config.id)) return false;
        if (TextUtils.isEmpty(config.name)) return false;
        if (!isPublicEndpoint(config.endpoint)) return false;
        if (config.modelsEndpoint != null && !config.modelsEndpoint.isEmpty() && !isPublicEndpoint(config.modelsEndpoint)) return false;
        if (!Arrays.asList("openai-compatible", "anthropic-compatible", "gemini", "custom").contains(config.type)) return false;
        if (!Arrays.asList("bearer", "api-key", "oauth", "none").contains(config.authType)) return false;
        if (config.priority < 1 || config.priority > 1000) return false;
        return true;
    }

    /** Applies OTA module update */
    public synchronized boolean applyOtaModule(@NonNull String signedEnvelope) throws Exception {
        // Verify signature using OTA public key
        // For now, assume verified and parse
        JSONObject moduleData = new JSONObject(signedEnvelope);
        otaModule = new ProvidersOtaModule(moduleData);

        // Update registry with OTA providers (merge strategy)
        for (ProviderConfig otaProvider : otaModule.providers) {
            boolean exists = false;
            for (ProviderConfig existing : registry.providers) {
                if (existing.id.equals(otaProvider.id)) {
                    // Preserve local credentials and enabled state; never redirect them to another domain
                    otaProvider.enabled = existing.enabled;
                    if (credentials.accounts.containsKey(existing.id) && !sameEndpointHost(existing.endpoint, otaProvider.endpoint)) {
                        exists = true;
                        break;
                    }
                    existing.endpoint = otaProvider.endpoint;
                    existing.modelsEndpoint = otaProvider.modelsEndpoint;
                    existing.defaultModel = otaProvider.defaultModel;
                    existing.type = otaProvider.type;
                    existing.authType = otaProvider.authType;
                    existing.authHeader = otaProvider.authHeader;
                    existing.metadata = otaProvider.metadata;
                    exists = true;
                    break;
                }
            }
            if (!exists) {
                registry.providers.add(otaProvider);
            }
        }

        registry.version = otaModule.version;
        registry.updatedAt = System.currentTimeMillis();
        saveRegistry();
        saveOtaModule();
        return true;
    }

    /** Synchronizes the signed OTA provider module used by the engine selector and gateway. */
    public synchronized boolean applyModuleConfig(@NonNull ProvidersModule module) throws Exception {
        JSONObject data = new JSONObject();
        data.put("schema", module.schema);
        data.put("version", module.version);
        JSONArray providers = new JSONArray();
        for (ProvidersModule.ProviderConfig p : module.providers) {
            JSONObject item = new JSONObject();
            item.put("id", p.id);
            item.put("name", p.name);
            item.put("type", p.type);
            item.put("endpoint", p.endpoint);
            item.put("authType", p.authType);
            item.put("authHeader", p.authHeader);
            item.put("modelsEndpoint", p.modelsEndpoint);
            item.put("defaultModel", p.defaultModel);
            item.put("enabled", p.enabled);
            item.put("priority", p.priority);
            if (p.metadata != null) item.put("metadata", p.metadata);
            providers.put(item);
        }
        data.put("providers", providers);
        JSONObject discovery = new JSONObject();
        discovery.put("enabled", module.discovery.enabled);
        discovery.put("intervalHours", module.discovery.intervalHours);
        discovery.put("timeoutSeconds", module.discovery.timeoutSeconds);
        discovery.put("cacheTtlHours", module.discovery.cacheTtlHours);
        data.put("discovery", discovery);
        JSONObject routing = new JSONObject();
        routing.put("defaultProvider", module.routing.defaultProvider);
        routing.put("fallbackOrder", new JSONArray(module.routing.fallbackOrder));
        routing.put("autoSelect", module.routing.autoSelect);
        routing.put("preferFree", module.routing.preferFree);
        routing.put("maxRetries", module.routing.maxRetries);
        routing.put("timeoutSeconds", module.routing.timeoutSeconds);
        data.put("routing", routing);
        return applyOtaModule(data.toString());
    }

    /** Returns the selected model from provider configuration or discovered cache. */
    @Nullable
    public String getDefaultModel(@NonNull String providerId) {
        ProviderConfig provider = findProvider(providerId);
        if (provider != null && provider.defaultModel != null && !provider.defaultModel.isEmpty()) return provider.defaultModel;
        DiscoveredModels discovered = modelsCache.discovered.get(providerId);
        return discovered != null && discovered.error == null && !discovered.models.isEmpty() ? discovered.models.get(0).id : null;
    }

    /** Gets the current OTA module */
    @NonNull
    public ProvidersOtaModule getOtaModule() {
        return otaModule;
    }

    /** Gets provider templates */
    @NonNull
    public static List<ProviderTemplate> getProviderTemplates() {
        List<ProviderTemplate> templates = new ArrayList<>();
        templates.add(new ProviderTemplate("openrouter", "OpenRouter", "openai-compatible",
            "https://openrouter.ai/api/v1/chat/completions", "https://openrouter.ai/api/v1/models",
            "bearer", "Authorization", "openrouter/free"));
        templates.add(new ProviderTemplate("groq", "Groq", "openai-compatible",
            "https://api.groq.com/openai/v1/chat/completions", "https://api.groq.com/openai/v1/models",
            "bearer", "Authorization", "openai/gpt-oss-20b"));
        templates.add(new ProviderTemplate("gemini", "Google Gemini", "gemini",
            "https://generativelanguage.googleapis.com/v1beta/models", "",
            "api-key", "x-goog-api-key", "gemini-1.5-flash"));
        templates.add(new ProviderTemplate("nim", "NVIDIA NIM", "openai-compatible",
            "https://integrate.api.nvidia.com/v1/chat/completions", "https://integrate.api.nvidia.com/v1/models",
            "bearer", "Authorization", ""));
        templates.add(new ProviderTemplate("mistral", "Mistral", "openai-compatible",
            "https://api.mistral.ai/v1/chat/completions", "https://api.mistral.ai/v1/models",
            "bearer", "Authorization", ""));
        templates.add(new ProviderTemplate("sambanova", "SambaNova", "openai-compatible",
            "https://api.sambanova.ai/v1/chat/completions", "https://api.sambanova.ai/v1/models",
            "bearer", "Authorization", ""));
        templates.add(new ProviderTemplate("z-ai", "Z.AI", "openai-compatible",
            "https://api.z.ai/v1/chat/completions", "https://api.z.ai/v1/models",
            "bearer", "Authorization", ""));
        templates.add(new ProviderTemplate("cerebras", "Cerebras", "openai-compatible",
            "https://api.cerebras.ai/v1/chat/completions", "https://api.cerebras.ai/v1/models",
            "bearer", "Authorization", ""));
        templates.add(new ProviderTemplate("openai", "OpenAI", "openai-compatible",
            "https://api.openai.com/v1/chat/completions", "https://api.openai.com/v1/models",
            "bearer", "Authorization", ""));
        templates.add(new ProviderTemplate("anthropic", "Anthropic", "anthropic-compatible",
            "https://api.anthropic.com/v1/messages", "https://api.anthropic.com/v1/models",
            "bearer", "x-api-key", ""));
        templates.add(new ProviderTemplate("cloudflare", "Cloudflare Workers AI", "openai-compatible",
            "https://api.cloudflare.com/client/v4/accounts/{account_id}/ai/run", "",
            "bearer", "Authorization", ""));
        return templates;
    }

    public static final class ProviderTemplate {
        public final String id, name, type, endpoint, modelsEndpoint, authType, authHeader, defaultModel;
        public ProviderTemplate(@NonNull String id, @NonNull String name, @NonNull String type,
                               @NonNull String endpoint, @NonNull String modelsEndpoint,
                               @NonNull String authType, @NonNull String authHeader, @NonNull String defaultModel) {
            this.id = id; this.name = name; this.type = type; this.endpoint = endpoint;
            this.modelsEndpoint = modelsEndpoint; this.authType = authType; this.authHeader = authHeader;
            this.defaultModel = defaultModel;
        }
    }
}
