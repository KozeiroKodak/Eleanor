package io.github.kozeirokodak.eleanor;
import org.junit.Test;
import org.junit.Assume;
import static org.junit.Assert.*;
import java.util.Collections;

/** Real public HTTPS path, no credentials; opt-in outside CI. */
public class LiveEvidenceTest {
 @Test public void realDocumentAttributionAndNegativeControl(){
  Assume.assumeTrue("Live probe enabled in PR CI","1".equals(System.getenv("ELEONOR_LIVE_EVIDENCE")));
  String url="https://supabase.com/docs/reference/kotlin/functions-invoke.md";
  StringBuilder diagnostic=new StringBuilder();
  String doc=OfficialEvidenceReader.read(url,()->false,diagnostic::append);
  assertFalse("Official Markdown unavailable or rejected by production reader: "+diagnostic,doc.isEmpty());
  String quote="";
  for(String block:doc.split("\\r?\\n[ \\t]*\\r?\\n")){
   String candidate=EvidenceSupervisor.key(block);
   if(candidate.length()>=40&&candidate.length()<=800&&candidate.toLowerCase(java.util.Locale.ROOT).contains("function")&&EvidenceSupervisor.containsParagraph(doc,candidate)){quote=candidate;break;}
  }
  assertFalse("No eligible function paragraph in live document",quote.isEmpty());
  String q="Como invocar Edge Function no SDK Kotlin?";
  OnlineResearch.Evidence e=new OnlineResearch.Evidence(1,"Supabase",url,quote);
  OnlineResearch.Result r=new OnlineResearch.Result("Pesquisa externa",quote,url,"",true,Collections.singletonList(e));
  final String fetched=doc;
  assertTrue("Literal attribution of live document failed",EvidenceSupervisor.assess(q,r,u->u.equals(url)?fetched:"").promotable());
  assertFalse("Cancellation must prevent fetch",!OfficialEvidenceReader.read(url,()->true).isEmpty());
  String altered=quote+" Fabricated additional statement.";
  OnlineResearch.Evidence fake=new OnlineResearch.Evidence(1,"Supabase",url,altered);
  OnlineResearch.Result bad=new OnlineResearch.Result("Pesquisa externa",altered,url,"",true,Collections.singletonList(fake));
  assertFalse(EvidenceSupervisor.assess(q,bad,u->fetched).promotable());
 }
}
