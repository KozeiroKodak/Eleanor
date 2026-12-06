package io.github.kozeirokodak.eleanor;

import java.net.URI;
import java.text.Normalizer;
import java.util.*;

/** Literal attribution, not a general semantic truth oracle. A model cannot
 * promote its own synthesis merely by attaching search results.
 */
final class EvidenceSupervisor {
    enum Status { SUPPORTED, INCONCLUSIVE, REJECTED }
    interface SourceReader {String read(String officialMarkdownUrl);}
    static final String POLICY="official-doc-extract-v2";
    static final long TTL_MS=24*60*60*1000L;
    static final class Assessment {
        final Status status;final String subject,claim,reason;final List<OnlineResearch.Evidence> evidence;
        private Assessment(Status status,String subject,String claim,String reason,List<OnlineResearch.Evidence> evidence){this.status=status;this.subject=subject;this.claim=claim;this.reason=reason;this.evidence=Collections.unmodifiableList(new ArrayList<>(evidence));}
        boolean promotable(){return status==Status.SUPPORTED;}
    }
    private EvidenceSupervisor(){}
    static String key(String s){return Normalizer.normalize(s==null?"":s,Normalizer.Form.NFC).trim().replaceAll("\\s+"," ");}
    static boolean learnableQuestion(String q){return !key(q).isEmpty()&&!SessionContext.unsafe(q)&&!SearchPolicy.sensitive(q)&&!SearchPolicy.live(q)&&!CognitiveTurn.followup(q);}
    static boolean reusableQuestion(String q){return learnableQuestion(q)&&!SearchPolicy.explicit(q)&&!SearchPolicy.directGemini(q);}
    static String officialMarkdown(String url){return EvidenceSourcePolicy.canonical(url);}
    static Assessment assess(String question,OnlineResearch.Result result){return assess(question,result,url->"");}
    static Assessment assess(String question,OnlineResearch.Result result,SourceReader reader){
        String subject=key(SearchPolicy.query(question));
        if(!learnableQuestion(question)||!reusableQuestion(subject)||result==null||!result.ok||result.evidence.isEmpty())return reject(subject,"Consulta sem evidência reutilizável.");
        String candidate=key(result.text).replaceFirst("^Síntese auxiliar \\([A-Za-z0-9_.:/-]{1,120}\\):\\s*","");
        if(candidate.length()<40||candidate.length()>800||SessionContext.unsafe(candidate))return reject(subject,"Afirmação não elegível para citação direta.");
        if(Collections.disjoint(VerificationPolicy.meaningful(subject),VerificationPolicy.meaningful(candidate)))return reject(subject,"Trecho sem relação lexical mínima com a pergunta.");
        // At most two distinct official documents, never an arbitrary URL. Similarity only
        // filters irrelevant notes; it is not used as a proof.
        Set<String> attempted=new HashSet<>();
        for(OnlineResearch.Evidence e:result.evidence){
            String url=officialMarkdown(e.url);
            if(url.isEmpty()||!candidate.equals(key(e.excerpt)))continue;
            if(attempted.size()>=2)break;
            if(!attempted.add(url))continue;
            String document=reader.read(url);
            if(!containsParagraph(document,candidate))continue;
            OnlineResearch.Evidence proof=new OnlineResearch.Evidence(1,EvidenceSourcePolicy.label(url),url,candidate);
            return new Assessment(Status.SUPPORTED,subject,candidate,"Citação literal conferida; não confirma afirmações adicionais.",Collections.singletonList(proof));
        }
        return inconclusive(subject,"Síntese ou fonte sem confirmação literal independente.");
    }
    /** Per-paragraph literal attribution. No semantic decomposition or aggregate
     * truth claim: unsupported units remain visible as unconfirmed, never learned.
     * One shared budget of two official documents, including the fallback note.
     */
    static final class ClaimReview {
        final List<Assessment> units;
        final Assessment note;
        ClaimReview(List<Assessment> units,Assessment note){
            this.units=Collections.unmodifiableList(new ArrayList<>(units));this.note=note;
        }
        int confirmed(){int n=0;for(Assessment a:units)if(a.promotable())n++;return n;}
    }
    static ClaimReview review(String question,OnlineResearch.Result result,SourceReader reader){
        Map<String,String> fetched=new HashMap<>();
        SourceReader bounded=url->{
            if(fetched.containsKey(url))return fetched.get(url);
            if(fetched.size()>=2)return "";
            String content=reader.read(url);
            fetched.put(url,content==null?"":content);
            return fetched.get(url);
        };
        List<Assessment> units=new ArrayList<>();
        if(result!=null&&result.ok&&learnableQuestion(question)){
            String raw=result.text.replaceFirst("^Síntese auxiliar \\([A-Za-z0-9_.:/-]{1,120}\\):\\s*","");
            String[] parts=raw.trim().split("\\r?\\n[ \\t]*\\r?\\n",-1);
            // Do not truncate a long response into a misleading complete review.
            if(parts.length<=3&&raw.length()<=2400){
                for(String part:parts){
                    OnlineResearch.Result single=new OnlineResearch.Result(result.provider,part,"","",true,result.evidence);
                    units.add(assess(question,single,bounded));
                }
            }
        }
        for(Assessment a:units)if(a.promotable())return new ClaimReview(units,a);
        return new ClaimReview(units,referenceNote(question,result,bounded));
    }
    // Persist an attributed reference, never an inferred answer.
    static Assessment referenceNote(String question,OnlineResearch.Result result,SourceReader reader){
        String subject=key(SearchPolicy.query(question));
        if(result==null||!result.ok||!learnableQuestion(question)||!reusableQuestion(subject))return reject(subject,"Sem pesquisa elegível.");
        for(OnlineResearch.Evidence e:result.evidence){
            String quote=key(e.excerpt),url=officialMarkdown(e.url);
            if(url.isEmpty()||quote.length()<40||quote.length()>800||SessionContext.unsafe(quote)||Collections.disjoint(VerificationPolicy.meaningful(subject),VerificationPolicy.meaningful(quote)))continue;
            if(!containsParagraph(reader.read(url),quote))return inconclusive(subject,"Trecho não confirmado diretamente na documentação.");
            return new Assessment(Status.SUPPORTED,subject,quote,"Citação literal conferida; não confirma a síntese.",Collections.singletonList(new OnlineResearch.Evidence(1,EvidenceSourcePolicy.label(url),url,quote)));
        }
        return inconclusive(subject,"Sem citação literal de fonte oficial compatível.");
    }
    static boolean containsParagraph(String document,String candidate){
        if(document==null||document.isEmpty()||document.length()>262144)return false;
        // Conservative Markdown subset: never treat examples, comments or
        // nested blocks as standalone factual prose. Ambiguous blocks abstain.
        char fence=0; int fenceLength=0; boolean comment=false, excluded=false;
        StringBuilder paragraph=new StringBuilder();
        for(String line:document.split("\\r?\\n",-1)){
            String trimmed=line.trim();
            if(comment||line.contains("<!--")){
                paragraph.setLength(0); excluded=true;
                int open=line.lastIndexOf("<!--"), close=line.lastIndexOf("-->");
                comment=close<0||(open>=0&&open>close);
                continue;
            }
            char first=trimmed.isEmpty()?0:trimmed.charAt(0);
            int run=0;
            if(first=='~'||first==96)while(run<trimmed.length()&&trimmed.charAt(run)==first)run++;
            if(fence!=0){
                if(first==fence&&run>=fenceLength&&trimmed.substring(run).trim().isEmpty()){fence=0;excluded=true;}
                continue;
            }
            if(run>=3){
                paragraph.setLength(0);fence=first;fenceLength=run;excluded=true;continue;
            }
            if(trimmed.isEmpty()){
                if(!excluded&&matches(paragraph,candidate))return true;
                paragraph.setLength(0);excluded=false;continue;
            }
            if(line.startsWith("    ")||line.startsWith("\t")||trimmed.startsWith(">")||
                trimmed.startsWith("<")||trimmed.startsWith("|")||
                trimmed.matches("(?:[-+*]|\\d+[.)])\\s+.*")||
                trimmed.matches("(?:=+|-+|\\*{3,}|_{3,})")){
                paragraph.setLength(0);excluded=true;continue;
            }
            if(trimmed.startsWith("#")){
                paragraph.setLength(0);excluded=false;continue;
            }
            if(excluded)continue;
            if(paragraph.length()>0)paragraph.append(' ');paragraph.append(trimmed);
        }
        return fence==0&&!comment&&!excluded&&matches(paragraph,candidate);
    }
    private static boolean matches(StringBuilder p,String c){return p.length()>0&&key(p.toString()).equals(c);}
    private static Assessment reject(String q,String why){return new Assessment(Status.REJECTED,key(q),"",why,Collections.emptyList());}
    private static Assessment inconclusive(String q,String why){return new Assessment(Status.INCONCLUSIVE,key(q),"",why,Collections.emptyList());}
}
