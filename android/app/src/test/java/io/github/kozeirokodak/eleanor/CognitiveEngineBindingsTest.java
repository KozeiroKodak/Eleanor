package io.github.kozeirokodak.eleanor;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class CognitiveEngineBindingsTest {
    @Test public void engineGenerateWithoutModelFailsClosedBeforeNative() {
        CognitiveInterpreter.Outcome r = new CognitiveInterpreter(
                CognitiveEngineBindings.bind(CognitiveProfile.select(2048, 0), null)).run(
                Arrays.asList("engine.generate"), new HashMap<String,Object>(), 1000L, 4, null);
        assertEquals(CognitiveInterpreter.Status.FAILED, r.status);
        assertEquals("op_failed:engine.generate", r.reason);
    }

    @Test public void cacheConfigureIsNotBound() {
        assertFalse(CognitiveEngineBindings.bind(CognitiveProfile.select(2048, 0), null).containsKey("cache.configure"));
    }
}
