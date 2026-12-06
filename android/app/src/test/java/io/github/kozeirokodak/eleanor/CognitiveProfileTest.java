package io.github.kozeirokodak.eleanor;

import org.junit.Test;
import static org.junit.Assert.*;

public class CognitiveProfileTest {
    @Test public void lowMemoryDisablesMemoryAndReduces() {
        CognitiveProfile p = CognitiveProfile.select(200, 0);
        assertEquals(0, p.memoryTurns);
        assertEquals(1, p.threads);
    }

    @Test public void criticalThermalIsMinimal() {
        assertEquals(0, CognitiveProfile.select(4096, 3).memoryTurns);
    }

    @Test public void normalConditionsAllowMoreThanLegacyGlobalLimit() {
        CognitiveProfile p = CognitiveProfile.select(2048, 0);
        assertTrue(p.outputTokens > 96);
        assertEquals(2, p.memoryTurns);
    }
}
