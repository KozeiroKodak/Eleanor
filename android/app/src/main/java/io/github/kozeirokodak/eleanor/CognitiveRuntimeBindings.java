package io.github.kozeirokodak.eleanor;

import android.content.Context;
import java.util.*;
import java.util.function.BooleanSupplier;

/**
 * Runtime bindings for the declarative interpreter, using existing session and research components.
 * Additive: no existing class is modified. Failures are closed: a missing Context raises an error, which the interpreter reports as FAILED.
 * Contextual reformulation reuses SessionContext.publicResearchQuery; no previous message is sent to providers.
 */
final class CognitiveRuntimeBindings {
    private CognitiveRuntimeBindings() {}

    static Map<String,CognitiveInterpreter.Op> bind(final Context context, final SessionContext session,
                                                    final boolean memoryEnabled, final int contextTokens,
                                                    final BooleanSupplier cancel) {
        final BooleanSupplier stop = cancel != null ? cancel : () -> false;
        Map<String,CognitiveInterpreter.Op> r = new HashMap<>();
        r.put("memory.query", c -> {
            String q = str(c, "question");
            Object stamp = c.get("now");
            long now = stamp instanceof Number ? ((Number) stamp).longValue() : android.os.SystemClock.elapsedRealtime();
            Map<String,Object> o = new HashMap<>();
            o.put("model_input", session.modelInput(q, now, memoryEnabled, contextTokens));
            o.put("research_query", session.publicResearchQuery(q, now, memoryEnabled));
            return o;
        });
        r.put("tool.search", c -> {
            if (context == null) throw new IllegalStateException("no_context");
            String q = str(c, "question");
            IntegrationSpec spec = c.get("integrations") instanceof IntegrationSpec ? (IntegrationSpec)c.get("integrations") : IntegrationSpec.load(context);
            String language = LanguagePolicy.orDefault(str(c, "language"));
            OnlineResearch.Result hit = Boolean.TRUE.equals(c.get("direct_general")) ? OnlineResearch.general(context, q, spec, stop, language) : OnlineResearch.lookup(context, q, spec, stop, language);
            Map<String,Object> o = new HashMap<>();
            o.put("tool_result", hit);
            o.put("tool_ok", hit.ok);
            o.put("tool_provider", hit.provider);
            o.put("tool_text", hit.text);
            o.put("tool_sources", hit.sources);
            o.put("tool_input", hit.ok ? OnlineResearch.localInput(q, hit, contextTokens) : "");
            return o;
        });
        return r;
    }

    private static String str(Map<String,Object> c, String k) {
        Object v = c.get(k);
        return v instanceof String ? (String) v : "";
    }
}
