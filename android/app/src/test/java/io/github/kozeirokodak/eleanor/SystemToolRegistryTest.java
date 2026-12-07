package io.github.kozeirokodak.eleanor;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class SystemToolRegistryTest {
    private static SystemToolRegistry.Provider ok(final SystemToolRegistry.State s, final Map<String,Object> d) {
        return t -> new SystemToolRegistry.Result(t, s, d, "test");
    }

    @Test(expected = IllegalArgumentException.class) public void unauthorizedToolCannotBeRegistered() {
        Map<String,SystemToolRegistry.Provider> m = new HashMap<>();
        m.put("shell.exec", t -> null);
        new SystemToolRegistry(m);
    }

    @Test public void unknownToolIsBlocked() {
        SystemToolRegistry.Result r = new SystemToolRegistry(new HashMap<String,SystemToolRegistry.Provider>()).call("shell.exec");
        assertEquals(SystemToolRegistry.State.UNKNOWN, r.state);
        assertEquals("tool_not_allowed", r.reason);
    }

    @Test public void missingProviderIsUnavailable() {
        SystemToolRegistry.Result r = new SystemToolRegistry(new HashMap<String,SystemToolRegistry.Provider>()).call(SystemToolRegistry.MEMORY);
        assertEquals(SystemToolRegistry.State.UNAVAILABLE, r.state);
        assertEquals("provider_not_registered", r.reason);
    }

    @Test public void providerErrorDoesNotLeakDetails() {
        Map<String,SystemToolRegistry.Provider> m = new HashMap<>();
        m.put(SystemToolRegistry.MEMORY, t -> { throw new IllegalStateException("/data/user/0/secret"); });
        SystemToolRegistry.Result r = new SystemToolRegistry(m).call(SystemToolRegistry.MEMORY);
        assertEquals(SystemToolRegistry.State.UNAVAILABLE, r.state);
        assertEquals("provider_error", r.reason);
        assertTrue(r.data.isEmpty());
    }

    @Test public void nullResultIsUnavailable() {
        Map<String,SystemToolRegistry.Provider> m = new HashMap<>();
        m.put(SystemToolRegistry.NETWORK, t -> null);
        assertEquals(SystemToolRegistry.State.UNAVAILABLE, new SystemToolRegistry(m).call(SystemToolRegistry.NETWORK).state);
    }

    @Test public void secretsAreRemovedRecursively() {
        Map<String,Object> inner = new HashMap<>();
        inner.put("secret_key", "x");
        inner.put("name", "ok");
        Map<String,Object> d = new HashMap<>();
        d.put("api_token", "abc");
        d.put("nested", inner);
        d.put("version_name", "0.1.35-alpha");
        Map<String,SystemToolRegistry.Provider> m = new HashMap<>();
        m.put(SystemToolRegistry.IDENTITY, ok(SystemToolRegistry.State.OPERATIONAL, d));
        SystemToolRegistry.Result r = new SystemToolRegistry(m).call(SystemToolRegistry.IDENTITY);
        assertFalse(r.data.containsKey("api_token"));
        assertEquals("0.1.35-alpha", r.data.get("version_name"));
        Map<?,?> n = (Map<?,?>) r.data.get("nested");
        assertFalse(n.containsKey("secret_key"));
        assertEquals("ok", n.get("name"));
    }

    @Test public void healthAllOperational() {
        Map<String,SystemToolRegistry.Provider> m = new HashMap<>();
        for (String t : SystemToolRegistry.TOOLS) {
            if (!SystemToolRegistry.HEALTH.equals(t)) m.put(t, ok(SystemToolRegistry.State.OPERATIONAL, null));
        }
        SystemToolRegistry.Result r = new SystemToolRegistry(m).call(SystemToolRegistry.HEALTH);
        assertEquals(SystemToolRegistry.State.OPERATIONAL, r.state);
        assertEquals(8, r.data.get("total"));
    }

    @Test public void healthPartialWhenOneToolMissing() {
        Map<String,SystemToolRegistry.Provider> m = new HashMap<>();
        for (String t : SystemToolRegistry.TOOLS) {
            if (!SystemToolRegistry.HEALTH.equals(t) && !SystemToolRegistry.MEMORY.equals(t)) m.put(t, ok(SystemToolRegistry.State.OPERATIONAL, null));
        }
        assertEquals(SystemToolRegistry.State.CONFIGURED, new SystemToolRegistry(m).call(SystemToolRegistry.HEALTH).state);
    }

    @Test public void sourceStatesAreDistinct() {
        assertEquals(SystemToolRegistry.State.UNKNOWN, SystemToolProviders.fromSource(SystemToolRegistry.OTA, () -> null).state);
        assertEquals(SystemToolRegistry.State.UNAVAILABLE, SystemToolProviders.fromSource(SystemToolRegistry.OTA, () -> new HashMap<String,Object>()).state);
        Map<String,Object> conf = new HashMap<>();
        conf.put("configured", true);
        assertEquals(SystemToolRegistry.State.CONFIGURED, SystemToolProviders.fromSource(SystemToolRegistry.OTA, () -> conf).state);
        conf.put("operational", true);
        assertEquals(SystemToolRegistry.State.OPERATIONAL, SystemToolProviders.fromSource(SystemToolRegistry.OTA, () -> conf).state);
    }

    @Test public void versionQuestionRoutesToIdentity() {
        assertEquals(SystemToolRegistry.IDENTITY, SystemIntent.match("Qual é a versão do aplicativo instalada?"));
    }

    @Test public void externalProductVersionIsNotSystem() {
        assertNull(SystemIntent.match("Qual a versão atual do Supabase?"));
    }

    @Test public void ramQuestionRoutesToMemory() {
        assertEquals(SystemToolRegistry.MEMORY, SystemIntent.match("Quanto de RAM você tem livre agora?"));
    }

    @Test public void batteryQuestionRoutesToBattery() {
        assertEquals(SystemToolRegistry.BATTERY, SystemIntent.match("Qual o nível da bateria do celular?"));
    }

    @Test public void arithmeticStaysOutside() {
        assertNull(SystemIntent.match("Quanto é 2+2?"));
    }
}
