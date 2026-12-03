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
    static String officialMarkdown(String url){
        try{
            URI u=new URI(url);String path=u.getRawPath();
            if(!"https".equals(u.getScheme())||!"supabase.com".equalsIgnoreCase(u.getHost())||u.getUserInfo()!=null||u.getPort()!=-1||u.getRawQuery()!=null||u.getRawFragment()!=null||path==null||!path.matches("/docs/(?:reference|guides)/[a-zA-Z0-9_-]+(?:/[a-zA-Z0-9_-]+)*(?:\\.md)?"))return "";
            return "https://supabase.com"+(path.endsWith(".md")?path:path+".md");
        }catch(Exception e){return "";}
    }
    static Assessment assess(String question,OnlineResearch.Result result){return assess(question,result,url->"");}
    static Assessment assess(String question,OnlineResearch.Result result,SourceReader reader){
        String subject=key(SearchPolicy.query(question));
        if(!learnableQuestion(question)||!reusableQuestion(subject)||result==null||!result.ok||result.evidence.isEmpty())return reject(subject,"Consulta sem evidência reutilizável.");
        String candidate=key(result.text).replaceFirst("^Síntese auxiliar \\([A-Za-z0-9_.:/-]{1,120}\\):\\s*","");
        if(candidate.length()<40||candidate.length()>800||SessionContext.unsafe(candidate))return reject(subject,"Afirmação não elegível para citação direta.");
        if(Collections.disjoint(VerificationPolicy.meaningful(subject),VerificationPolicy.meaningful(candidate)))return reject(subject,"Trecho sem relação lexical mínima com a pergunta.");
        // At most one additional fetch, never an arbitrary URL. Similarity only
        // filters irrelevant notes; it is not used as a proof.
        for(OnlineResearch.Evidence e:result.evidence){
            String url=officialMarkdown(e.url);
            if(url.isEmpty()||!candidate.equals(key(e.excerpt)))continue;
            String document=reader.read(url);
            if(!containsParagraph(document,candidate))return inconclusive(subject,"O trecho não foi confirmado diretamente na documentação.");
            OnlineResearch.Evidence proof=new OnlineResearch.Evidence(1,"Documentação oficial Supabase",url,candidate);
            return new Assessment(Status.SUPPORTED,subject,candidate,"Citação literal conferida; não confirma afirmações adicionais.",Collections.singletonList(proof));
        }
        return inconclusive(subject,"Síntese ou fonte sem confirmação literal independente.");
    }
    // Persist an attributed reference, never an inferred answer.
    static Assessment referenceNote(String question,OnlineResearch.Result result,SourceReader reader){
        String subject=key(SearchPolicy.query(question));
        if(result==null||!result.ok||!learnableQuestion(question)||!reusableQuestion(subject))return reject(subject,"Sem pesquisa elegível.");
        for(OnlineResearch.Evidence e:result.evidence){
            String quote=key(e.excerpt),url=officialMarkdown(e.url);
            if(url.isEmpty()||quote.length()<40||quote.length()>800||SessionContext.unsafe(quote)||Collections.disjoint(VerificationPolicy.meaningful(subject),VerificationPolicy.meaningful(quote)))continue;
            if(!containsParagraph(reader.read(url),quote))return inconclusive(subject,"Trecho não confirmado diretamente na documentação.");
            return new Assessment(Status.SUPPORTED,subject,quote,"Citação literal conferida; não confirma a síntese.",Collections.singletonList(new OnlineResearch.Evidence(1,"Documentação oficial Supabase",url,quote)));
        }
        return inconclusive(subject,"Sem citação literal de fonte oficial compatível.");
    }
    static boolean containsParagraph(String document,String candidate){
        if(document==null||document.isEmpty()||document.length()>262144)return false;
        boolean fenced=false;StringBuilder paragraph=new StringBuilder();
        for(String line:document.split("\\r?\\n",-1)){
            String trimmed=line.trim();
            if(trimmed.startsWith("\u0060\u0060\u0060")||trimmed.startsWith("~~~")){if(!fenced&&matches(paragraph,candidate))return true;paragraph.setLength(0);fenced=!fenced;continue;}
            if(fenced)continue;
            if(trimmed.isEmpty()||trimmed.startsWith("#")||trimmed.startsWith(">")||trimmed.startsWith("<")||trimmed.startsWith("|")||trimmed.startsWith("- ")||trimmed.startsWith("* ")||trimmed.matches("\\d+\\. .*")){
                if(matches(paragraph,candidate))return true;paragraph.setLength(0);continue;
            }
            if(paragraph.length()>0)paragraph.append(' ');paragraph.append(trimmed);
        }
        return !fenced&&matches(paragraph,candidate);
    }
    private static boolean matches(StringBuilder p,String c){return p.length()>0&&key(p.toString()).equals(c);}
    private static Assessment reject(String q,String why){return new Assessment(Status.REJECTED,key(q),"",why,Collections.emptyList());}
    private static Assessment inconclusive(String q,String why){return new Assessment(Status.INCONCLUSIVE,key(q),"",why,Collections.emptyList());}
}
