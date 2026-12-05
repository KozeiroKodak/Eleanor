package io.github.kozeirokodak.eleanor;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class CognitiveBindingsTest {
    @Test public void arithmeticRoutedDeterministically() {
        Map<String,Object> ctx = new HashMap<>();
        ctx.put("question", "quanto e 2+2?");
        CognitiveInterpreter.Outcome r = new CognitiveInterpreter(CognitiveBindings.standard(null)).run(
                Arrays.asList("route.deterministic"), ctx, 1000L, 4, null);
        assertEquals(CognitiveInterpreter.Status.OK, r.status);
        assertEquals("Calculadora local", r.ctx.get("answer_source"));
    }

    @Test public void acbeUnboundWithoutStore() {
        assertFalse(CognitiveBindings.standard(null).containsKey("acbe.verify"));
    }

    @Test public void everyBoundNameIsWhitelisted() {
        for (String k : CognitiveBindings.standard(null).keySet()) {
            assertTrue(k, CognitiveModule.OPS.contains(k));
        }
    }

    @Test public void unboundToolFailsClosed() {
        CognitiveInterpreter.Outcome r = new CognitiveInterpreter(CognitiveBindings.standard(null)).run(
                Arrays.asList("tool.search"), new HashMap<String,Object>(), 1000L, 4, null);
        assertEquals(CognitiveInterpreter.Status.UNBOUND, r.status);
    }
}
