package io.github.kozeirokodak.eleanor;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.concurrent.TimeUnit;

/**
 * Sequential, bounded executor for validated declarative steps.
 * Only whitelisted names can be registered; unknown or unbound operations fail closed.
 * Timeout and cancellation are checked between steps; long native calls must observe the cancel flag themselves.
 */
final class CognitiveInterpreter {
    interface Op {
        Map<String,Object> run(Map<String,Object> ctx) throws Exception;
    }

    enum Status { OK, ABSTAIN, CANCELLED, TIMEOUT, STEP_LIMIT, UNBOUND, FAILED }

    static final class Outcome {
        final Status status;
        final Map<String,Object> ctx;
        final String reason;
        final Exception failure;
        Outcome(Status status, Map<String,Object> ctx, String reason) {
            this(status, ctx, reason, null);
        }
        Outcome(Status status, Map<String,Object> ctx, String reason, Exception failure) {
            this.failure = failure;
            this.status = status;
            this.ctx = ctx;
            this.reason = reason;
        }
    }

    private final Map<String,Op> registry;

    CognitiveInterpreter(Map<String,Op> registry) {
        for (String k : registry.keySet()) {
            if (!CognitiveModule.OPS.contains(k)) throw new IllegalArgumentException("op_not_whitelisted:" + k);
        }
        this.registry = new HashMap<>(registry);
    }

    Outcome run(List<String> ops, Map<String,Object> initialCtx, long timeoutMs, int maxSteps, AtomicBoolean cancelled) {
        return runWithCancellation(ops, initialCtx, timeoutMs, maxSteps, cancelled == null ? () -> false : cancelled::get);
    }

    Outcome runWithCancellation(List<String> ops, Map<String,Object> initialCtx, long timeoutMs, int maxSteps, BooleanSupplier cancelled) {
        if (ops.size() > maxSteps) return new Outcome(Status.STEP_LIMIT, initialCtx, "max_steps");
        long start = System.nanoTime();
        long budget = TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        Map<String,Object> ctx = new HashMap<>(initialCtx);
        for (String name : ops) {
            if (cancelled.getAsBoolean()) return new Outcome(Status.CANCELLED, ctx, "cancelled");
            if (System.nanoTime() - start >= budget) return new Outcome(Status.TIMEOUT, ctx, "timeout");
            Op op = registry.get(name);
            if (op == null) return new Outcome(Status.UNBOUND, ctx, "unbound:" + name);
            try {
                Map<String,Object> out = op.run(ctx);
                if (out != null) ctx.putAll(out);
            } catch (Exception e) {
                return new Outcome(Status.FAILED, ctx, "op_failed:" + name, e);
            }
            if (cancelled.getAsBoolean()) return new Outcome(Status.CANCELLED, ctx, "cancelled");
            if (System.nanoTime() - start >= budget) return new Outcome(Status.TIMEOUT, ctx, "timeout");
            if ("ABSTAIN".equals(ctx.get("decision"))) return new Outcome(Status.ABSTAIN, ctx, "abstain");
        }
        return new Outcome(Status.OK, ctx, "ok");
    }
}
