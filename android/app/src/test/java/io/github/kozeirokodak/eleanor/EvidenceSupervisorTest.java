package io.github.kozeirokodak.eleanor;
import org.junit.Test;import static org.junit.Assert.*;import java.util.*;
public class EvidenceSupervisorTest {
 private OnlineResearch.Result result(String claim,String excerpt){OnlineResearch.Evidence e=new OnlineResearch.Evidence(1,"Documentação oficial Supabase","https://supabase.com/docs/reference/kotlin/functions-invoke",excerpt);return new OnlineResearch.Result("Pesquisa externa — teste",claim,e.url,"",true,Collections.singletonList(e));}
 @Test public void promotesOnlyClaimSupportedByStructuredEvidence(){EvidenceSupervisor.Assessment a=EvidenceSupervisor.assess("Como invocar Edge Function no SDK Kotlin?",result("No SDK Kotlin, functions.invoke chama uma Edge Function.","A referência do SDK Kotlin documenta functions.invoke para invocar uma Edge Function com corpo serializável."));assertEquals(EvidenceSupervisor.Status.SUPPORTED,a.status);}
 @Test public void refusesInventedApiAndUnsupportedNumbers(){EvidenceSupervisor.Assessment a=EvidenceSupervisor.assess("Existe supabase.create deposit?",result("Use supabase.create e deposit versão 99.","A documentação descreve functions.invoke para chamar funções remotas."));assertFalse(a.promotable());}
 @Test public void modelAgreementWithoutEvidenceNeverPromotes(){OnlineResearch.Result r=new OnlineResearch.Result("Gemini","Dois modelos concordaram.","","",true);assertFalse(EvidenceSupervisor.assess("Isso é verdade?",r).promotable());}
}
