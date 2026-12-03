package io.github.kozeirokodak.eleanor;
import org.junit.Test;import static org.junit.Assert.*;
public class VerificationPolicyTest {
 @Test public void selectivelyVerifiesTechnicalClaims(){assertEquals(VerificationPolicy.Decision.VERIFY,VerificationPolicy.decide("Essa API do Supabase existe no SDK Kotlin?","Sim, existe.",true));assertEquals(VerificationPolicy.Decision.ABSTAIN,VerificationPolicy.decide("Essa API do Supabase existe no SDK Kotlin?","Sim, existe.",false));}
 @Test public void allowsSimpleConversationLocally(){assertEquals(VerificationPolicy.Decision.LOCAL,VerificationPolicy.decide("Olá, tudo bem?","Tudo bem.",true));}
 @Test public void genericSupabaseIsTechnicalAndPrivateQueriesStayLocal(){assertTrue(VerificationPolicy.requiresEvidence("Como integrar Supabase?"));assertEquals(VerificationPolicy.Decision.VERIFY,VerificationPolicy.decide("Como integrar Supabase?","Use funções inventadas.",true));assertEquals(VerificationPolicy.Decision.ABSTAIN,VerificationPolicy.decide("Como integrar meu Supabase?","Use funções inventadas.",true));}
}
