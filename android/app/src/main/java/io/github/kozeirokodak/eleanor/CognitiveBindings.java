package io.github.kozeirokodak.eleanor;

import java.time.ZonedDateTime;
import java.util.*;

/**
 * Binds declarative operation names to existing deterministic components.
 * Additive only: existing classes are not modified. Operations without a binding stay UNBOUND and fail closed.
 * Ops still unbound: tool.search (OnlineResearch), memory.query (SessionContext), engine.* and cache.configure (native JNI), retry.once.
 */
final class CognitiveBindings {
    private CognitiveBindings() {}

    static Map<String,CognitiveInterpreter.Op> standard(final KnowledgeStore store) {
        Map<String,CognitiveInterpreter.Op> r = new HashMap<>();
        r.put("route.deterministic", c -> {
            AnswerRouter.Answer a = AnswerRouter.route(str(c, "question"), ZonedDateTime.now());
            if (a == null) return null;
            Map<String,Object> o = new HashMap<>();
            o.put("answer_object", a);
            o.put("answer", a.text);
            o.put("answer_source", a.source);
            return o;
        });
        r.put("verify.decide", c -> {
            boolean online = Boolean.TRUE.equals(c.get("online_authorized"));
            VerificationPolicy.Decision d = VerificationPolicy.decide(str(c, "question"), str(c, "candidate"), online);
            Map<String,Object> o = new HashMap<>();
            o.put("decision", d.name());
            return o;
        });
        r.put("assess.turn", c -> {
            String q = str(c, "question");
            String cand = str(c, "candidate");
            Map<String,Object> o = new HashMap<>();
            o.put("weak", CognitiveTurn.weak(cand, q));
            o.put("wants_research", CognitiveTurn.wantsResearch(cand));
            return o;
        });
        if (store != null) {
            r.put("acbe.verify", c -> {
                KnowledgeStore.Item it = store.findSupported(str(c, "question"), str(c, "language"), System.currentTimeMillis());
                if (it == null) return null;
                Map<String,Object> o = new HashMap<>();
                o.put("acbe_item", it);
                o.put("acbe_claim", it.claim);
                o.put("acbe_id", it.id);
                return o;
            });
        }
        return r;
    }

    private static String str(Map<String,Object> c, String k) {
        Object v = c.get(k);
        return v instanceof String ? (String) v : "";
    }
}
