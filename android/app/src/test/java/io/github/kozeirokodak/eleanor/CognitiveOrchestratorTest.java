package io.github.kozeirokodak.eleanor;

import org.junit.Test;
import static org.junit.Assert.*;

public class CognitiveOrchestratorTest {
    @Test public void realDeterministicRouteHandlesArithmetic() {
        AnswerRouter.Answer answer=CognitiveOrchestrator.route("2+2");
        assertNotNull(answer);
        assertEquals("Calculadora local",answer.source);
        assertTrue(answer.text.contains("4"));
    }
    @Test public void realMemoryPathPreservesMonotonicSessionAndExpiry() {
        SessionContext session=new SessionContext();
        session.remember("Meu assunto é uma formiga","", "pt-BR",false,false,1000L,true);
        String question="E como ela vive?";
        assertTrue(CognitiveOrchestrator.modelInput(session,question,2000L,true,1024).contains("formiga"));
        assertEquals(question,CognitiveOrchestrator.modelInput(session,question,1_000_000L,true,1024));
        assertEquals(question,CognitiveOrchestrator.modelInput(session,question,2000L,false,1024));
    }
    @Test public void realVerificationRejectsUnverifiedFactsOffline() {
        assertEquals(VerificationPolicy.Decision.ABSTAIN,CognitiveOrchestrator.verify("Qual a versão atual da API?","Não sei",false));
    }
}
