package io.github.kozeirokodak.eleanor;

/** Adaptive processing limits chosen from measured free RAM and thermal level (0 normal, 1 warm, 2 hot, 3 critical). */
final class CognitiveProfile {
    final int threads;
    final int context;
    final int batch;
    final int outputTokens;
    final int memoryTurns;
    final int evidenceBytes;
    final long timeoutMs;

    private CognitiveProfile(int threads, int context, int batch, int outputTokens, int memoryTurns, int evidenceBytes, long timeoutMs) {
        this.threads = threads;
        this.context = context;
        this.batch = batch;
        this.outputTokens = outputTokens;
        this.memoryTurns = memoryTurns;
        this.evidenceBytes = evidenceBytes;
        this.timeoutMs = timeoutMs;
    }

    static CognitiveProfile select(int freeRamMib, int thermalLevel) {
        if (thermalLevel >= 3 || freeRamMib < 256) return new CognitiveProfile(1, 512, 32, 64, 0, 128, 5000L);
        if (thermalLevel == 2 || freeRamMib < 768) return new CognitiveProfile(2, 512, 64, 160, 1, 240, 20000L);
        return new CognitiveProfile(4, 1024, 128, 256, 2, 480, 60000L);
    }
}
