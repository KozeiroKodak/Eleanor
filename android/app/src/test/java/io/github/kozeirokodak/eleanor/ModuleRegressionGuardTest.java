package io.github.kozeirokodak.eleanor;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Regression guard for modular content: a new revision must not reduce, drop or silently change
 * anything already published. Baseline = published revision (resources/eleanor/published-r23.json).
 * Uses CognitiveModule.Json, so it needs no org.json at unit-test time.
 */
public class ModuleRegressionGuardTest {
    private static String read(String name) throws IOException {
        try (InputStream in = ModuleRegressionGuardTest.class.getResourceAsStream("/eleanor/" + name)) {
            assertNotNull("recurso ausente: " + name, in);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[4096];
            int n;
            while ((n = in.read(b)) != -1) out.write(b, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String,Object> load(String name) throws IOException {
        return (Map<String,Object>) CognitiveModule.Json.parse(read(name));
    }

    @SuppressWarnings("unchecked")
    private static Map<String,Object> mods(Map<String,Object> root) {
        return (Map<String,Object>) root.get("modules");
    }

    private static double num(Map<String,Object> m, String k) {
        Object v = m.get(k);
        assertTrue("numero ausente: " + k, v instanceof Number);
        return ((Number) v).doubleValue();
    }

    @Test public void revisionIsMonotonicAndSchemaUnchanged() throws IOException {
        Map<String,Object> base = load("published-r23.json");
        Map<String,Object> next = load("content-r24.json");
        assertTrue("revisao nao monotonica", num(next, "revision") > num(base, "revision"));
        assertEquals(num(base, "schema"), num(next, "schema"), 0.0);
        assertTrue("min_core reduzido", num(next, "min_core") >= num(base, "min_core"));
    }

    @Test public void moduleVersionsNeverDecreaseAndUnchangedVersionMeansUnchangedContent() throws IOException {
        Map<String,Object> base = load("published-r23.json");
        Map<String,Object> next = load("content-r24.json");
        for (String id : mods(base).keySet()) {
            assertTrue("modulo removido: " + id, mods(next).containsKey(id));
            Map<String,Object> b = (Map<String,Object>) mods(base).get(id);
            Map<String,Object> n = (Map<String,Object>) mods(next).get(id);
            double bv = num(b, "version"), nv = num(n, "version");
            assertTrue("versao reduzida: " + id, nv >= bv);
            if (nv == bv) assertEquals("alterado sem incremento de versao: " + id, b, n);
        }
    }

    @Test public void everyPublishedKnowledgeEntrySurvives() throws IOException {
        Map<String,Object> base = load("published-r23.json");
        Map<String,Object> next = load("content-r24.json");
        List<Object> bk = (List<Object>) ((Map<String,Object>) mods(base).get("knowledge")).get("entries");
        List<Object> nk = (List<Object>) ((Map<String,Object>) mods(next).get("knowledge")).get("entries");
        for (Object e : bk) assertTrue("entrada publicada removida: " + e, nk.contains(e));
    }

    @Test public void candidateStaysWithinSignedLimits() throws IOException {
        Map<String,Object> next = load("content-r24.json");
        String prompt = (String) ((Map<String,Object>) mods(next).get("brain")).get("prompt");
        int bytes = prompt.getBytes(StandardCharsets.UTF_8).length;
        assertTrue("prompt fora do limite", bytes >= 1 && bytes <= 1024);
        List<Object> phrases = (List<Object>) ((Map<String,Object>) mods(next).get("integrations")).get("live_phrases");
        assertTrue("regras de atualidade acima de 48", phrases.size() <= 48);
    }
}
