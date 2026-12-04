package io.github.kozeirokodak.eleanor;
import org.junit.Test;
import org.junit.Assume;
import static org.junit.Assert.*;
import java.util.Collections;

/** Real public HTTPS path, no credentials; opt-in outside CI. */
public class LiveEvidenceTest {
 @Test public void realDocumentAttributionAndNegativeControl(){
  Assume.assumeTrue("Live probe enabled in PR CI","1".equals(System.getenv("ELEONOR_LIVE_EVIDENCE")));
  // Same immutable upstream revision as build.gradle; the Supabase .md endpoint returned HTTP 404 in CI.
  String url="https://raw.githubusercontent.com/ggml-org/whisper.cpp/a8d002cfd879315632a579e73f0148d06959de36/README.md";
  StringBuilder diagnostic=new StringBuilder();
  String doc=OfficialEvidenceReader.read(url,()->false,diagnostic::append);
  assertFalse("Official Markdown unavailable or rejected by production reader: "+diagnostic,doc.isEmpty());
  String quote="";
  for(String block:doc.split("\\r?\\n[ \\t]*\\r?\\n")){
   String candidate=EvidenceSupervisor.key(block);
   if(candidate.length()>=40&&candidate.length()<=760&&!SessionContext.unsafe(candidate)&&candidate.toLowerCase(java.util.Locale.ROOT).contains("whisper")&&EvidenceSupervisor.containsParagraph(doc,candidate)){quote=candidate;break;}
  }
  assertFalse("No eligible Whisper paragraph in live document",quote.isEmpty());
  String q="Whisper speech recognition";
  OnlineResearch.Evidence e=new OnlineResearch.Evidence(1,"whisper.cpp",url,quote);
  OnlineResearch.Result r=new OnlineResearch.Result("Pesquisa externa",quote,url,"",true,Collections.singletonList(e));
  final String fetched=doc;
  EvidenceSupervisor.Assessment assessment=EvidenceSupervisor.assess(q,r,u->u.equals(url)?fetched:"");
  assertTrue("Literal attribution of live document failed: "+assessment.reason,assessment.promotable());
  assertFalse("Cancellation must prevent fetch",!OfficialEvidenceReader.read(url,()->true).isEmpty());
  String altered=quote+" Fabricated additional statement.";
  OnlineResearch.Evidence fake=new OnlineResearch.Evidence(1,"whisper.cpp",url,altered);
  OnlineResearch.Result bad=new OnlineResearch.Result("Pesquisa externa",altered,url,"",true,Collections.singletonList(fake));
  assertFalse(EvidenceSupervisor.assess(q,bad,u->fetched).promotable());
 }
}
