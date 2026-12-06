package io.github.kozeirokodak.eleanor;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class CognitiveRuntimeBindingsTest {
    @Test public void memoryQueryWithEmptySessionKeepsQuestion() {
        String q = "Qual e a capital do Brasil?";
        Map<String,Object> ctx = new HashMap<>();
        ctx.put("question", q);
        ctx.put("now", 1000L);
        CognitiveInterpreter.Outcome r = new CognitiveInterpreter(
                CognitiveRuntimeBindings.bind(null, new SessionContext(), true, 1024, null)).run(
                Arrays.asList("memory.query"), ctx, 1000L, 4, null);
        assertEquals(CognitiveInterpreter.Status.OK, r.status);
        assertEquals(q, r.ctx.get("model_input"));
        assertEquals(q, r.ctx.get("research_query"));
    }

    @Test public void toolSearchWithoutContextFailsClosed() {
        CognitiveInterpreter.Outcome r = new CognitiveInterpreter(
                CognitiveRuntimeBindings.bind(null, new SessionContext(), true, 1024, null)).run(
                Arrays.asList("tool.search"), new HashMap<String,Object>(), 1000L, 4, null);
        assertEquals(CognitiveInterpreter.Status.FAILED, r.status);
        assertEquals("op_failed:tool.search", r.reason);
    }
}
