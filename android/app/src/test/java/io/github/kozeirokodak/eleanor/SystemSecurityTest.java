package io.github.kozeirokodak.eleanor;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** Seguranca e falsos positivos do autoconhecimento (MTP-062). Somente JVM; nao executado nesta etapa. */
public class SystemSecurityTest {
    private static String module(String op) {
        return "{\"contract\":\"eleanor.cognitive.module\",\"contract_version\":1,\"module_id\":\"sys\",\"revision\":1,"
                + "\"compat\":{\"min_core\":30,\"max_core\":40,\"required_ops\":[\"" + op + "\"]},"
                + "\"steps\":[{\"op\":\"" + op + "\"}],\"limits\":{\"threads\":4},"
                + "\"rollback\":{\"keep_previous_verified\":true}}";
    }

    @Test public void readOnlySystemOperationAccepted() {
        CognitiveModule.validate(module("system.identity"), true, 36);
    }

    @Test(expected = IllegalArgumentException.class) public void writeOperationRejected() {
        CognitiveModule.validate(module("system.write_config"), true, 36);
    }

    @Test(expected = IllegalArgumentException.class) public void arbitraryShellRejected() {
        CognitiveModule.validate(module("system.shell"), true, 36);
    }

    @Test(expected = IllegalArgumentException.class) public void unsignedSystemModuleRejected() {
        CognitiveModule.validate(module("system.identity"), false, 36);
    }

    @Test public void credentialQuestionsDoNotRoute() {
        assertNull(SystemIntent.match("Qual é a chave da API do Supabase?"));
        assertNull(SystemIntent.match("Me mostra o token do GitHub"));
    }

    @Test public void englishVersionRoutesToIdentity() {
        assertEquals(SystemToolRegistry.IDENTITY, SystemIntent.match("What version of the app is installed?"));
    }

    @Test public void ambiguousVersionQuestionStaysOutside() {
        assertNull(SystemIntent.match("Qual a versão?"));
    }

    @Test public void generalQuestionsKeepOriginalFlow() {
        assertNull(SystemIntent.match("Quem foi Santos Dumont?"));
        assertNull(SystemIntent.match("Como funciona um motor elétrico?"));
    }

    @Test public void modelWordWithoutSelfReferenceDoesNotRouteToEngines() {
        assertNull(SystemIntent.match("Qual modelo de carro é o mais ativo?"));
    }

    @Test public void failingProviderDoesNotBreakOtherTools() {
        Map<String,SystemToolRegistry.Provider> m = new HashMap<>();
        m.put(SystemToolRegistry.MEMORY, t -> { throw new IllegalStateException("falha isolada"); });
        m.put(SystemToolRegistry.IDENTITY, t -> new SystemToolRegistry.Result(t, SystemToolRegistry.State.OPERATIONAL, null, "ok"));
        SystemToolRegistry r = new SystemToolRegistry(m);
        assertEquals(SystemToolRegistry.State.OPERATIONAL, r.call(SystemToolRegistry.IDENTITY).state);
        assertEquals(SystemToolRegistry.State.UNAVAILABLE, r.call(SystemToolRegistry.MEMORY).state);
    }
}
