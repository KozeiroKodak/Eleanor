package io.github.kozeirokodak.eleanor;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Test;
import static org.junit.Assert.*;

public class CognitiveInterpreterTest {
    private static Map<String,Object> empty() { return new HashMap<>(); }

    @Test public void runsStepsInOrder() {
        Map<String,CognitiveInterpreter.Op> reg = new HashMap<>();
        reg.put("route.deterministic", c -> { Map<String,Object> o = new HashMap<>(); o.put("a", 1); return o; });
        reg.put("engine.generate", c -> { Map<String,Object> o = new HashMap<>(); o.put("b", c.get("a")); return o; });
        CognitiveInterpreter.Outcome r = new CognitiveInterpreter(reg).run(
                Arrays.asList("route.deterministic", "engine.generate"), empty(), 1000L, 4, null);
        assertEquals(CognitiveInterpreter.Status.OK, r.status);
        assertEquals(1, r.ctx.get("b"));
    }

    @Test public void unboundOpFailsClosed() {
        CognitiveInterpreter.Outcome r = new CognitiveInterpreter(new HashMap<>()).run(
                Arrays.asList("tool.search"), empty(), 1000L, 4, null);
        assertEquals(CognitiveInterpreter.Status.UNBOUND, r.status);
    }

    @Test public void stepLimitEnforced() {
        CognitiveInterpreter.Outcome r = new CognitiveInterpreter(new HashMap<>()).run(
                Arrays.asList("route.deterministic", "route.deterministic"), empty(), 1000L, 1, null);
        assertEquals(CognitiveInterpreter.Status.STEP_LIMIT, r.status);
    }

    @Test public void cancellationStopsBeforeNextStep() {
        AtomicBoolean cancel = new AtomicBoolean(true);
        Map<String,CognitiveInterpreter.Op> reg = new HashMap<>();
        reg.put("engine.generate", c -> new HashMap<>());
        CognitiveInterpreter.Outcome r = new CognitiveInterpreter(reg).run(
                Arrays.asList("engine.generate"), empty(), 1000L, 4, cancel);
        assertEquals(CognitiveInterpreter.Status.CANCELLED, r.status);
    }

    @Test public void timeoutStopsBetweenSteps() {
        Map<String,CognitiveInterpreter.Op> reg = new HashMap<>();
        reg.put("engine.generate", c -> { Thread.sleep(30); return null; });
        reg.put("route.deterministic", c -> new HashMap<>());
        CognitiveInterpreter.Outcome r = new CognitiveInterpreter(reg).run(
                Arrays.asList("engine.generate", "route.deterministic"), empty(), 5L, 4, null);
        assertEquals(CognitiveInterpreter.Status.TIMEOUT, r.status);
    }

    @Test public void timeoutAfterLastOperationDoesNotSucceed() {
        Map<String,CognitiveInterpreter.Op> reg = new HashMap<>();
        reg.put("engine.generate", c -> { Thread.sleep(30); return null; });
        assertEquals(CognitiveInterpreter.Status.TIMEOUT, new CognitiveInterpreter(reg).run(
                Arrays.asList("engine.generate"), empty(), 5L, 4, null).status);
    }

    @Test public void cancellationDuringLastOperationDoesNotSucceed() {
        AtomicBoolean stop = new AtomicBoolean();
        Map<String,CognitiveInterpreter.Op> reg = new HashMap<>();
        reg.put("engine.generate", c -> { stop.set(true); return null; });
        assertEquals(CognitiveInterpreter.Status.CANCELLED, new CognitiveInterpreter(reg).run(
                Arrays.asList("engine.generate"), empty(), 1000L, 4, stop).status);
    }

    @Test public void toolFailureFailsClosedWithReason() {
        Map<String,CognitiveInterpreter.Op> reg = new HashMap<>();
        reg.put("tool.search", c -> { throw new IllegalStateException("provider down"); });
        CognitiveInterpreter.Outcome r = new CognitiveInterpreter(reg).run(
                Arrays.asList("tool.search"), empty(), 1000L, 4, null);
        assertEquals(CognitiveInterpreter.Status.FAILED, r.status);
        assertEquals("op_failed:tool.search", r.reason);
    }

    @Test public void abstainStopsSequence() {
        Map<String,CognitiveInterpreter.Op> reg = new HashMap<>();
        reg.put("verify.decide", c -> { Map<String,Object> o = new HashMap<>(); o.put("decision", "ABSTAIN"); return o; });
        reg.put("engine.generate", c -> { throw new AssertionError("must not run"); });
        CognitiveInterpreter.Outcome r = new CognitiveInterpreter(reg).run(
                Arrays.asList("verify.decide", "engine.generate"), empty(), 1000L, 4, null);
        assertEquals(CognitiveInterpreter.Status.ABSTAIN, r.status);
    }

    @Test(expected = IllegalArgumentException.class) public void nonWhitelistedRegistrationRejected() {
        Map<String,CognitiveInterpreter.Op> reg = new HashMap<>();
        reg.put("shell.exec", c -> null);
        new CognitiveInterpreter(reg);
    }
}
