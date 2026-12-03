package io.github.kozeirokodak.eleanor;

import java.net.URI;
import java.util.*;

/** Validates structured evidence before KnowledgeStore can persist a reusable claim. */
final class EvidenceSupervisor {
    enum Status { SUPPORTED, INCONCLUSIVE, REJECTED }
    static final class Assessment {
        final Status status;final String subject,claim,reason;final List<OnlineResearch.Evidence> evidence;
        Assessment(Status status,String subject,String claim,String reason,List<OnlineResearch.Evidence> evidence){this.status=status;this.subject=subject;this.claim=claim;this.reason=reason;this.evidence=Collections.unmodifiableList(new ArrayList<>(evidence));}
        boolean promotable(){return status==Status.SUPPORTED;}
    }
    private EvidenceSupervisor(){}
    static Assessment assess(String question,OnlineResearch.Result result){
        if(result==null||!result.ok||result.evidence.isEmpty())return reject(question,"Sem evidência estruturada.");
        String claim=clean(result.text);
        if(claim.isEmpty()||claim.length()>2400||SessionContext.unsafe(question)||SessionContext.unsafe(claim)||claim.matches("(?is).*\\b(?:não verificada|nao verificada|possível resposta|possivel resposta|não tenho certeza|nao tenho certeza)\\b.*"))return reject(question,"Conteúdo não verificável ou sensível.");
        Set<String> urls=new HashSet<>(),evidenceTerms=new HashSet<>();StringBuilder all=new StringBuilder();
        for(OnlineResearch.Evidence e:result.evidence){
            if(e.title.isEmpty()||e.excerpt.length()<40||!urls.add(e.url)||!https(e.url))return reject(question,"Fonte inválida.");
            all.append(' ').append(e.title).append(' ').append(e.excerpt);evidenceTerms.addAll(VerificationPolicy.meaningful(e.title+" "+e.excerpt));
        }
        Set<String> claimTerms=VerificationPolicy.meaningful(claim),questionTerms=VerificationPolicy.meaningful(question);
        int shared=0;for(String term:claimTerms)if(evidenceTerms.contains(term))shared++;
        int topic=0;for(String term:questionTerms)if(evidenceTerms.contains(term))topic++;
        if(shared<2||(!questionTerms.isEmpty()&&topic==0)||!numbersSupported(claim,all.toString()))return new Assessment(Status.INCONCLUSIVE,clean(question),claim,"As fontes não sustentam termos ou números suficientes da afirmação.",result.evidence);
        return new Assessment(Status.SUPPORTED,clean(question),claim,"Evidência estruturada compatível.",result.evidence);
    }
    private static Assessment reject(String q,String why){return new Assessment(Status.REJECTED,clean(q),"",why,Collections.emptyList());}
    private static boolean https(String raw){try{URI u=new URI(raw);return "https".equalsIgnoreCase(u.getScheme())&&u.getHost()!=null&&u.getUserInfo()==null;}catch(Exception e){return false;}}
    private static boolean numbersSupported(String claim,String evidence){java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?<![\\p{L}])\\d+(?:[.,]\\d+)?").matcher(claim);while(m.find())if(!evidence.contains(m.group()))return false;return true;}
    private static String clean(String s){return s==null?"":s.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]"," ").trim();}
}
