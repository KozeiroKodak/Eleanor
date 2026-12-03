package io.github.kozeirokodak.eleanor;

import java.util.*;

/** Deterministic evidence policy. Confidence or model agreement never counts as verification. */
final class VerificationPolicy {
    enum Decision { LOCAL, VERIFY, ABSTAIN }
    private VerificationPolicy(){}
    static Decision decide(String question,String candidate,boolean onlineAuthorized){
        if(SessionContext.unsafe(question)||SearchPolicy.sensitive(question))return Decision.ABSTAIN;
        String q=AnswerRouter.normalize(question);
        boolean risk=SearchPolicy.live(question)||SessionPolicy.technical(question)||q.matches("(?s).*\\b(?:medic[oa]|saude|remedio|dose|juridic[oa]|lei|financeir[oa]|investimento|seguranca|api|sdk|versao|compatibilidade|viavel|implementar)\\b.*");
        boolean uncertain=CognitiveTurn.weak(candidate==null?"":candidate,question)||CognitiveTurn.wantsResearch(candidate);
        if((risk||uncertain)&&onlineAuthorized)return Decision.VERIFY;
        return risk||uncertain?Decision.ABSTAIN:Decision.LOCAL;
    }
    static Set<String> meaningful(String text){
        Set<String> out=new HashSet<>();
        for(String token:AnswerRouter.normalize(text).split("[^\\p{L}\\p{N}]+"))if(token.length()>=4&&!STOP.contains(token))out.add(token);
        return out;
    }
    private static final Set<String> STOP=new HashSet<>(Arrays.asList("para","como","qual","quais","essa","esse","isso","uma","este","esta","com","sem","mais","pela","pelo","from","that","this","with","para","como","esto","esta","sobre"));
}
