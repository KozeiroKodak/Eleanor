package io.github.kozeirokodak.eleanor;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.BooleanSupplier;

/**
 * Declarative bindings for local engine operations, reusing NativeEngine.
 * Additive: no existing class is modified. cache.configure is intentionally NOT bound until native support is safe.
 * Limits come from CognitiveProfile (already bounded by the native ceilings). Cancellation is forwarded to NativeEngine.cancel().
 */
final class CognitiveEngineBindings {
    private CognitiveEngineBindings() {}

    static Map<String,CognitiveInterpreter.Op> bind(final CognitiveProfile profile, final BooleanSupplier cancel) {
        final BooleanSupplier stop = cancel != null ? cancel : () -> false;
        Map<String,CognitiveInterpreter.Op> r = new HashMap<>();
        r.put("engine.generate", c -> {
            String path = str(c, "model_path");
            String prompt = str(c, "prompt");
            if (path.isEmpty() || prompt.isEmpty()) throw new IllegalStateException("missing_model_or_prompt");
            NativeEngine.reset();
            byte[] out = NativeEngine.run(
                    path.getBytes(StandardCharsets.UTF_8),
                    prompt.getBytes(StandardCharsets.UTF_8),
                    str(c, "policy").getBytes(StandardCharsets.UTF_8),
                    profile.threads, profile.threads, profile.context, profile.batch, profile.outputTokens,
                    Boolean.TRUE.equals(c.get("keep")),
                    Boolean.TRUE.equals(c.get("qwen")),
                    Boolean.TRUE.equals(c.get("plain_gemma")),
                    bytes -> { if (stop.getAsBoolean()) NativeEngine.cancel(); });
            Map<String,Object> o = new HashMap<>();
            if (stop.getAsBoolean()) {
                // Partial output after cancellation is never presented as a complete answer.
                o.put("decision", "ABSTAIN");
                o.put("engine_cancelled", Boolean.TRUE);
                return o;
            }
            o.put("engine_text", out == null ? "" : new String(out, StandardCharsets.UTF_8));
            return o;
        });
        r.put("engine.release", c -> {
            NativeEngine.release();
            return null;
        });
        return r;
    }

    // The live Android path keeps the already validated DeviceProfile, cache slots and streaming callback.
    static Map<String,CognitiveInterpreter.Op> live(final java.util.concurrent.Callable<byte[]> generate) {
        Map<String,CognitiveInterpreter.Op> r = new HashMap<>();
        r.put("engine.generate", c -> {
            byte[] bytes = generate.call();
            if (bytes == null) throw new IllegalStateException("Model produced no text");
            return Collections.singletonMap("engine_bytes", bytes);
        });
        r.put("engine.release", c -> { NativeEngine.release(); return null; });
        return r;
    }

    private static String str(Map<String,Object> c, String k) {
        Object v = c.get(k);
        return v instanceof String ? (String) v : "";
    }
}
