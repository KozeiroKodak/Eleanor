package io.github.kozeirokodak.eleanor;

import java.util.*;

/**
 * Registro central de ferramentas internas somente leitura (MTP-056).
 * Sem dependencias Android: os provedores concretos ficam em SystemToolProviders.
 * Nomes fora da lista fixa sao bloqueados. Valores com aparencia de segredo sao removidos antes da resposta.
 */
final class SystemToolRegistry {
    static final String IDENTITY = "system.identity";
    static final String MODULES = "system.modules";
    static final String ENGINES = "system.engines";
    static final String MEMORY = "system.memory";
    static final String NETWORK = "system.network";
    static final String BATTERY = "system.battery";
    static final String INTEGRATIONS = "system.integrations";
    static final String OTA = "system.ota";
    static final String HEALTH = "system.health";

    static final Set<String> TOOLS = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(
            IDENTITY, MODULES, ENGINES, MEMORY, NETWORK, BATTERY, INTEGRATIONS, OTA, HEALTH)));

    private static final String[] SECRET_HINTS = {"key", "token", "secret", "password", "auth", "cookie", "credential"};

    /** Estados distintos: desconhecido, indisponivel, configurado e efetivamente operacional. */
    enum State { OPERATIONAL, CONFIGURED, UNAVAILABLE, UNKNOWN }

    static final class Result {
        final String tool;
        final State state;
        final Map<String,Object> data;
        final String reason;

        Result(String tool, State state, Map<String,Object> data, String reason) {
            this.tool = tool;
            this.state = state;
            this.data = data == null ? Collections.<String,Object>emptyMap() : data;
            this.reason = reason == null ? "" : reason;
        }
    }

    /** Provedor somente leitura. Nao expõe metodos de escrita. */
    interface Provider {
        Result read(String tool) throws Exception;
    }

    private final Map<String,Provider> providers = new HashMap<>();

    SystemToolRegistry(Map<String,Provider> registered) {
        for (Map.Entry<String,Provider> e : registered.entrySet()) {
            if (!TOOLS.contains(e.getKey())) throw new IllegalArgumentException("tool_not_allowed:" + e.getKey());
            this.providers.put(e.getKey(), e.getValue());
        }
    }

    Result call(String tool) {
        if (tool == null || !TOOLS.contains(tool)) {
            return new Result(String.valueOf(tool), State.UNKNOWN, null, "tool_not_allowed");
        }
        if (HEALTH.equals(tool)) return health();
        Provider p = providers.get(tool);
        if (p == null) return new Result(tool, State.UNAVAILABLE, null, "provider_not_registered");
        try {
            Result r = p.read(tool);
            if (r == null) return new Result(tool, State.UNAVAILABLE, null, "empty_result");
            return new Result(tool, r.state, sanitize(r.data), r.reason);
        } catch (Exception e) {
            // Sem detalhes da excecao: mensagens podem conter caminhos ou dados sensiveis.
            return new Result(tool, State.UNAVAILABLE, null, "provider_error");
        }
    }

    private Result health() {
        int ok = 0, bad = 0;
        for (String t : TOOLS) {
            if (HEALTH.equals(t)) continue;
            State s = call(t).state;
            if (s == State.OPERATIONAL) ok++;
            else if (s == State.UNAVAILABLE || s == State.UNKNOWN) bad++;
        }
        Map<String,Object> d = new HashMap<>();
        d.put("operational", ok);
        d.put("unavailable_or_unknown", bad);
        d.put("total", TOOLS.size() - 1);
        State st = bad == 0 ? State.OPERATIONAL : (ok > 0 ? State.CONFIGURED : State.UNAVAILABLE);
        return new Result(HEALTH, st, d, bad == 0 ? "all_operational" : "partial");
    }

    static Map<String,Object> sanitize(Map<String,Object> in) {
        Map<String,Object> out = new LinkedHashMap<>();
        if (in == null) return out;
        for (Map.Entry<String,Object> e : in.entrySet()) {
            if (looksSecret(e.getKey())) continue;
            Object v = e.getValue();
            if (v instanceof Map) v = sanitize(castMap(v));
            out.put(e.getKey(), v);
        }
        return out;
    }

    private static boolean looksSecret(String key) {
        String k = key.toLowerCase(Locale.ROOT);
        for (String h : SECRET_HINTS) if (k.contains(h)) return true;
        return false;
    }

    @SuppressWarnings("unchecked")
    private static Map<String,Object> castMap(Object o) {
        return (Map<String,Object>) o;
    }
}
