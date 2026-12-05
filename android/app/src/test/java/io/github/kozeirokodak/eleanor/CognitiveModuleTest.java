package io.github.kozeirokodak.eleanor;

import org.junit.Test;
import static org.junit.Assert.*;

public class CognitiveModuleTest {
    private static final String VALID = "{\"contract\":\"eleanor.cognitive.module\",\"contract_version\":1,\"module_id\":\"cognitive-orchestrator\",\"revision\":1,\"compat\":{\"min_core\":30,\"max_core\":40,\"required_ops\":[\"route.deterministic\",\"engine.generate\"]},\"steps\":[{\"op\":\"route.deterministic\"},{\"op\":\"engine.generate\",\"args\":{}}],\"limits\":{\"threads\":4,\"context\":1024,\"output_tokens\":256},\"rollback\":{\"keep_previous_verified\":true}}";

    @Test public void validModuleAccepted() {
        assertEquals("cognitive-orchestrator", CognitiveModule.validate(VALID, true, 36).get("module_id"));
    }

    @Test(expected = IllegalArgumentException.class) public void unsignedRejected() {
        CognitiveModule.validate(VALID, false, 36);
    }

    @Test(expected = IllegalArgumentException.class) public void unknownOpRejected() {
        CognitiveModule.validate(VALID.replace("\"op\":\"engine.generate\"", "\"op\":\"shell.exec\""), true, 36);
    }

    @Test(expected = IllegalArgumentException.class) public void unknownTopKeyRejected() {
        CognitiveModule.validate(VALID.replace("\"module_id\"", "\"script\":\"x\",\"module_id\""), true, 36);
    }

    @Test(expected = IllegalArgumentException.class) public void outOfRangeLimitRejected() {
        CognitiveModule.validate(VALID.replace("\"threads\":4", "\"threads\":64"), true, 36);
    }

    @Test(expected = IllegalArgumentException.class) public void coreOutsideRangeRejected() {
        CognitiveModule.validate(VALID, true, 29);
    }

    @Test(expected = IllegalArgumentException.class) public void malformedJsonRejected() {
        CognitiveModule.validate("{", true, 36);
    }

    @Test(expected = IllegalArgumentException.class) public void duplicateKeyRejected() {
        CognitiveModule.validate(VALID.replace("\"revision\":1", "\"revision\":1,\"revision\":2"), true, 36);
    }

    @Test(expected = IllegalArgumentException.class) public void tooManyStepsRejected() {
        CognitiveModule.validate(VALID.replace("[{\"op\":\"route.deterministic\"},", "[{\"op\":\"route.deterministic\"},{\"op\":\"route.deterministic\"},{\"op\":\"route.deterministic\"},{\"op\":\"route.deterministic\"},{\"op\":\"route.deterministic\"},"), true, 36);
    }

    @Test(expected = IllegalArgumentException.class) public void missingRollbackRejected() {
        CognitiveModule.validate(VALID.replace(",\"rollback\":{\"keep_previous_verified\":true}", ""), true, 36);
    }
}
