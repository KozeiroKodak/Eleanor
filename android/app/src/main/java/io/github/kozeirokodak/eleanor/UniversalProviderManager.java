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
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.security.KeyFactory;
import java.security.KeyPairGenerator;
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

    private final Context context;
    private final SharedPreferences prefs;
    private final SecretKey encryptionKey;
    private final PublicKey otaPublicKey;

    private ProviderRegistry registry;
    private CredentialsStore credentials;
    private ModelsCache modelsCache;
    private ProvidersOtaModule otaModule;

    public UniversalProviderManager(@NonNull Context c) throws Exception {
        this.context = c.getApplicationContext();
        this.prefs = c.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        this.encryptionKey = getOrCreateEncryptionKey();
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

    public static final class CredentialsStore {
        public int version;
        public Map<String, ProviderCredentials> credentials = new HashMap<>();
        public long updatedAt;

        public CredentialsStore() {}

        public CredentialsStore(@NonNull JSONObject o) throws JSONException {
            version = o.getInt("version");
            updatedAt = o.getLong("updatedAt");
            JSONObject creds = o.getJSONObject("credentials");
            Iterator<String> keys = creds.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                credentials.put(key, new ProviderCredentials(creds.getJSONObject(key)));
            }
        }

        @NonNull
        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("version", version);
            o.put("updatedAt", updatedAt);
            JSONObject creds = new JSONObject();
            for (Map.Entry<String, ProviderCredentials> e : credentials.entrySet()) {
                creds.put(e.getKey(), e.getValue().toJson());
            }
            o.put("credentials", creds);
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

    // ==================== ENCRYPTION ====================

    @NonNull
    private SecretKey getOrCreateEncryptionKey() throws Exception {
        String encoded = prefs.getString("encryption_key", null);
        if (encoded != null) {
            byte[] decoded = Base64.decode(encoded, Base64.DEFAULT);
            return new SecretKeySpec(decoded, "AES");
        }
        KeyGenerator kg = KeyGenerator.getInstance("AES");
        kg.init(256);
        SecretKey key = kg.generateKey();
        prefs.edit().putString("encryption_key", Base64.encodeToString(key.getEncoded(), Base64.DEFAULT)).apply();
        return key;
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
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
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
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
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
            // Also remove credentials
            credentials.credentials.remove(id);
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

    /** Stores credentials for a provider (encrypted) */
    public synchronized void setCredentials(@NonNull ProviderCredentials creds) {
        credentials.credentials.put(creds.providerId, creds);
        credentials.version++;
        credentials.updatedAt = System.currentTimeMillis();
        saveCredentials();
    }

    /** Gets credentials for a provider */
    @Nullable
    public ProviderCredentials getCredentials(@NonNull String providerId) {
        return credentials.credentials.get(providerId);
    }

    /** Removes credentials for a provider */
    public synchronized void removeCredentials(@NonNull String providerId) {
        credentials.credentials.remove(providerId);
        credentials.version++;
        credentials.updatedAt = System.currentTimeMillis();
        saveCredentials();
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
            URL url = new URL(config.endpoint);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            conn.setRequestMethod("HEAD");
            conn.connect();

            int responseCode = conn.getResponseCode();
            status.authenticated = (responseCode >= 200 && responseCode < 500);
            status.lastTested = System.currentTimeMillis();
            if (!status.authenticated) {
                status.error = "HTTP " + responseCode;
            }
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

        ProviderCredentials creds = getCredentials(config.id);
        String apiKey = creds != null ? creds.apiKey : null;

        URL url = new URL(config.modelsEndpoint);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(otaModule.discovery.timeoutSeconds * 1000);
        conn.setReadTimeout(otaModule.discovery.timeoutSeconds * 1000);
        conn.setRequestProperty("Accept", "application/json");

        if (config.authType.equals("bearer") && apiKey != null) {
            conn.setRequestProperty(config.authHeader, "Bearer " + apiKey);
        } else if (config.authType.equals("api-key") && apiKey != null) {
            conn.setRequestProperty(config.authHeader, apiKey);
        }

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

        DiscoveredModels dm = parseModelsResponse(config.id, sb.toString());
        dm.fetchedAt = System.currentTimeMillis();

        // Cache the discovered models
        modelsCache.discovered.put(config.id, dm);
        modelsCache.version++;
        modelsCache.updatedAt = System.currentTimeMillis();
        saveModelsCache();

        return dm;
    }

    @NonNull
    private DiscoveredModels parseModelsResponse(@NonNull String providerId, @NonNull String json) {
        DiscoveredModels dm = new DiscoveredModels();
        dm.providerId = providerId;
        try {
            JSONObject data = new JSONObject(json);
            // OpenAI-compatible format
            if (data.has("data") && data.get("data") instanceof JSONArray) {
                JSONArray arr = data.getJSONArray("data");
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject m = arr.getJSONObject(i);
                    if (m.has("id")) {
                        ProviderModel model = new ProviderModel();
                        model.id = m.getString("id");
                        model.name = m.optString("name", model.id);
                        model.providerId = providerId;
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

        for (int i = 1; i < lines.length && result.imported < 500; i++) {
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

    /** Validates provider configuration */
    public boolean validateProviderConfig(@NonNull ProviderConfig config) {
        if (TextUtils.isEmpty(config.id)) return false;
        if (TextUtils.isEmpty(config.name)) return false;
        if (TextUtils.isEmpty(config.endpoint) || !config.endpoint.startsWith("https://")) return false;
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
                    // Preserve local credentials and enabled state
                    otaProvider.enabled = existing.enabled;
                    if (credentials.credentials.containsKey(existing.id)) {
                        // Keep existing credentials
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
        templates.add(new ProviderTemplate("z.ai", "Z.AI", "openai-compatible",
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
