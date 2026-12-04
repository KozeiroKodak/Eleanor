package io.github.kozeirokodak.eleanor;
import org.junit.Test;import static org.junit.Assert.*;import java.util.*;
public class EvidenceSupervisorTest {
 private static final String Q="Como invocar Edge Function no SDK Kotlin?";
 private static final String URL="https://supabase.com/docs/reference/kotlin/functions-invoke";
 private static final String GOOD="No SDK Kotlin, functions.invoke chama uma Edge Function.";
 private OnlineResearch.Result result(String claim,String excerpt,String url){OnlineResearch.Evidence e=new OnlineResearch.Evidence(1,"Documentação Supabase",url,excerpt);return new OnlineResearch.Result("Pesquisa externa",claim,url,"",true,Collections.singletonList(e));}
 private EvidenceSupervisor.Assessment check(String candidate,String snippet,String doc){return EvidenceSupervisor.assess(Q,result(candidate,snippet,URL),url->doc);}
 @Test public void independentlyConfirmsLiteralParagraph(){assertTrue(check(GOOD,GOOD,"# Kotlin\n\n"+GOOD+"\n\nOutro texto.").promotable());}
 @Test public void snippetAloneIsNotProof(){assertFalse(EvidenceSupervisor.assess(Q,result(GOOD,GOOD,URL)).promotable());}
 @Test public void inventedMethodWithoutBogusNumber(){assertFalse(check("No SDK Kotlin, supabase.deposit chama uma Edge Function.",GOOD,GOOD).promotable());}
 @Test public void contradictedClaim(){assertFalse(check("No SDK Kotlin, functions.invoke não chama uma Edge Function.",GOOD,GOOD).promotable());}
 @Test public void numberSubstringIsNotProof(){String good="O SDK Kotlin aceita um limite de 100 itens nesta operação.";String bad="O SDK Kotlin aceita um limite de 10 itens nesta operação.";assertFalse(check(bad,bad,good).promotable());}
 @Test public void fabricatedSnippetRejectedByOriginal(){assertFalse(check(GOOD,GOOD,"O documento não contém a afirmação.").promotable());}
 @Test public void noPartialParagraphOrCodeBlock(){assertFalse(check(GOOD,GOOD,GOOD+" Esta frase tem uma exceção.").promotable());assertFalse(check(GOOD,GOOD,"~~~\n"+GOOD+"\n~~~").promotable());}
 @Test public void arbitraryHostsAndRedirectLikeUrlsRejected(){for(String url:Arrays.asList("https://supabase.com.evil.test/docs/reference/kotlin/x","https://supabase.com@evil.test/docs/reference/kotlin/x","https://supabase.com/docs/reference/kotlin/x?redirect=evil","https://supabase.com/docs/reference/kotlin/%2e%2e/x"))assertEquals("",EvidenceSupervisor.officialMarkdown(url));}
 @Test public void noModelAgreementWithoutEvidence(){assertFalse(EvidenceSupervisor.assess(Q,new OnlineResearch.Result("Gemini","Dois modelos concordaram.","","",true)).promotable());}
 @Test public void neverReuseFreshOrPrivateOrExplicit(){assertFalse(EvidenceSupervisor.reusableQuestion("Qual a versão mais nova?"));assertFalse(EvidenceSupervisor.reusableQuestion("Meu projeto privado"));assertFalse(EvidenceSupervisor.reusableQuestion("Pesquise Kotlin"));assertTrue(EvidenceSupervisor.reusableQuestion(Q));}
 @Test public void referenceNoteNeverCopiesFabricatedSynthesis(){EvidenceSupervisor.Assessment a=EvidenceSupervisor.referenceNote(Q,result("No SDK Kotlin, supabase.deposit chama uma Edge Function.",GOOD,URL),url->GOOD);assertTrue(a.promotable());assertEquals(GOOD,a.claim);assertFalse(a.claim.contains("deposit"));}
 @Test public void rejectsHiddenAndNestedMarkdownExamples(){
  for(String doc:Arrays.asList("    "+GOOD,"\t"+GOOD,"<!--\n"+GOOD+"\n-->","- example\n  "+GOOD,"+ example\n"+GOOD,"1) example\n"+GOOD,"<div>\n"+GOOD+"\n</div>","~~~\n```\n"+GOOD+"\n~~~","~~~~\n~~~\n"+GOOD+"\n~~~~",GOOD+"\n---"))
   assertFalse(doc,check(GOOD,GOOD,doc).promotable());
 }
 @Test public void proseAfterClosedExampleStillEligible(){
  assertTrue(check(GOOD,GOOD,"~~~\nexample\n~~~\n\n"+GOOD).promotable());
  assertTrue(check(GOOD,GOOD,"<!-- hidden -->\n\n"+GOOD).promotable());
 }

 @Test public void reviewsEachParagraphWithoutPromotingUnsupportedSynthesis(){
  String bad="No SDK Kotlin, functions.invoke também garante execução sem autenticação.";
  OnlineResearch.Result r=result(GOOD+"\n\n"+bad,GOOD,URL);
  EvidenceSupervisor.ClaimReview review=EvidenceSupervisor.review(Q,r,url->GOOD);
  assertEquals(2,review.units.size());assertEquals(1,review.confirmed());
  assertTrue(review.units.get(0).promotable());assertFalse(review.units.get(1).promotable());
  assertEquals(GOOD,review.note.claim);
 }
 @Test public void reviewReusesFetchAndDoesNotClaimUnreviewedLongAnswer(){
  int[] calls={0};
  EvidenceSupervisor.ClaimReview review=EvidenceSupervisor.review(Q,result(GOOD+"\n\n"+GOOD,GOOD,URL),url->{calls[0]++;return GOOD;});
  assertEquals(1,calls[0]);assertEquals(2,review.confirmed());
  review=EvidenceSupervisor.review(Q,result(GOOD+"\n\n"+GOOD+"\n\n"+GOOD+"\n\n"+GOOD,GOOD,URL),url->GOOD);
  assertTrue(review.units.isEmpty());assertTrue(review.note.promotable());
 }
 @Test public void secondOfficialSourceCanConfirmWhenFirstUnavailable(){
  String second="https://supabase.com/docs/guides/functions";
  List<OnlineResearch.Evidence> refs=Arrays.asList(new OnlineResearch.Evidence(1,"first",URL,GOOD),new OnlineResearch.Evidence(2,"second",second,GOOD));
  OnlineResearch.Result r=new OnlineResearch.Result("Pesquisa externa",GOOD,"","",true,refs);
  List<String> calls=new ArrayList<>();
  EvidenceSupervisor.Assessment a=EvidenceSupervisor.assess(Q,r,url->{calls.add(url);return url.equals(EvidenceSupervisor.officialMarkdown(second))?GOOD:"";});
  assertTrue(a.promotable());assertEquals(2,calls.size());assertEquals(EvidenceSupervisor.officialMarkdown(second),a.evidence.get(0).url);
 }
 @Test public void duplicateSourcesCannotExhaustOrExtendBudget(){
  List<OnlineResearch.Evidence> refs=new ArrayList<>();
  for(String url:Arrays.asList(URL,URL,"https://supabase.com/docs/guides/functions","https://supabase.com/docs/guides/database"))refs.add(new OnlineResearch.Evidence(1,"source",url,GOOD));
  OnlineResearch.Result r=new OnlineResearch.Result("Pesquisa externa",GOOD,"","",true,refs);
  List<String> calls=new ArrayList<>();
  assertFalse(EvidenceSupervisor.assess(Q,r,url->{calls.add(url);return url.contains("database")?GOOD:"";}).promotable());
  assertEquals(2,calls.size());
 }
}
