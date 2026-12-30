package io.github.kozeirokodak.eleanor;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Testes comportamentais do fallback do motor local (missão OC-01, seção 4) — sem rede, sem Android. */
public class LocalEngineFallbackTest {

    @Test
    public void missingModelIsHonestAndActionable() {
        String m = LocalEngineFallback.missingModel("Gemma Q4_K_M");
        assertTrue(m.contains("Gemma Q4_K_M"));
        assertTrue(m.contains("Configurações > Inteligência"));
        assertTrue(m.contains("Prefiro ser honesta"));
    }

    @Test
    public void missingModelHandlesEmptyLabel() {
        String m = LocalEngineFallback.missingModel(null);
        assertTrue(m.contains("modelo local"));
        assertFalse(m.contains("null"));
    }

    @Test
    public void inferenceFailurePreservesRoutingPrefix() {
        String m = LocalEngineFallback.inferenceFailure("IllegalStateException: boom");
        assertTrue(m.startsWith(LocalEngineFallback.FAILURE_PREFIX));
        assertTrue(m.contains("IllegalStateException: boom"));
        assertTrue(m.contains("motor local"));
    }

    @Test
    public void inferenceFailureHandlesEmptyDetail() {
        String m = LocalEngineFallback.inferenceFailure(null);
        assertTrue(m.startsWith(LocalEngineFallback.FAILURE_PREFIX));
        assertTrue(m.contains("motivo não informado"));
    }
}