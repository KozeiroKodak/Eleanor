// ProvidersModule.java - Android side OTA modular provider configuration
// Mirrors the Supabase gateway providers module schema

package io.github.kozeirokodak.eleanor;

import org.json.*;
import java.util.*;

final class ProvidersModule {
    final int schema;
    final long version;
    final List<ProviderConfig> providers;
    final DiscoveryConfig discovery;
    final RoutingConfig routing;

    ProvidersModule(JSONObject d) throws JSONException {
        schema = d.getInt("schema");
        if (schema != 1) throw new JSONException("Schema inválido: " + schema);
        version = d.getLong("version");
        providers = new ArrayList<>();
        JSONArray arr = d.getJSONArray("providers");
        for (int i = 0; i < arr.length(); i++) {
            providers.add(new ProviderConfig(arr.getJSONObject(i)));
        }
        discovery = new DiscoveryConfig(d.getJSONObject("discovery"));
        routing = new RoutingConfig(d.getJSONObject("routing"));
    }

    static ProvidersModule defaults() {
        try {
            return new ProvidersModule(new JSONObject(DEFAULT_JSON));
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final String DEFAULT_JSON = "{\"schema\":1,\"version\":1,\"providers\":[],\"discovery\":{\"enabled\":true,\"intervalHours\":24,\"timeoutSeconds\":15,\"cacheTtlHours\":168},\"routing\":{\"fallbackOrder\":[],\"autoSelect\":true,\"preferFree\":true,\"maxRetries\":3,\"timeoutSeconds\":30}}";

    static class ProviderConfig {
        final String id;
        final String name;
        final String type;
        final String endpoint;
        final String authType;
        final String authHeader;
        final String modelsEndpoint;
        final String defaultModel;
        final boolean enabled;
        final int priority;
        final JSONObject metadata;

        ProviderConfig(JSONObject o) throws JSONException {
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
    }

    static class DiscoveryConfig {
        final boolean enabled;
        final int intervalHours;
        final int timeoutSeconds;
        final int cacheTtlHours;

        DiscoveryConfig(JSONObject o) throws JSONException {
            enabled = o.getBoolean("enabled");
            intervalHours = o.getInt("intervalHours");
            timeoutSeconds = o.getInt("timeoutSeconds");
            cacheTtlHours = o.getInt("cacheTtlHours");
        }
    }

    static class RoutingConfig {
        final String defaultProvider;
        final List<String> fallbackOrder;
        final boolean autoSelect;
        final boolean preferFree;
        final int maxRetries;
        final int timeoutSeconds;

        RoutingConfig(JSONObject o) throws JSONException {
            defaultProvider = o.optString("defaultProvider", "");
            fallbackOrder = new ArrayList<>();
            JSONArray arr = o.getJSONArray("fallbackOrder");
            for (int i = 0; i < arr.length(); i++) {
                fallbackOrder.add(arr.getString(i));
            }
            autoSelect = o.getBoolean("autoSelect");
            preferFree = o.getBoolean("preferFree");
            maxRetries = o.getInt("maxRetries");
            timeoutSeconds = o.getInt("timeoutSeconds");
        }
    }
}
