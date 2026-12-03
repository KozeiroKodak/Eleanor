package io.github.kozeirokodak.eleanor;

import java.util.*;

/** Deterministic evidence policy. Confidence or model agreement never counts as verification. */
final class VerificationPolicy {
    enum Decision { LOCAL, VERIFY, ABSTAIN }
    private VerificationPolicy(){}
    static Decision decide(String question,String candidate,boolean onlineAuthorized){
        boolean risk=requiresEvidence(question);
        boolean uncertain=CognitiveTurn.weak(candidate==null?"":candidate,question)||CognitiveTurn.wantsResearch(candidate);
        if(!risk&&!uncertain)return Decision.LOCAL;
        if(SessionContext.unsafe(question)||SearchPolicy.sensitive(question))return Decision.ABSTAIN;
        return onlineAuthorized?Decision.VERIFY:Decision.ABSTAIN;
    }
    static boolean requiresEvidence(String question){
        String q=AnswerRouter.normalize(question);
        return SearchPolicy.live(question)||SessionPolicy.technical(question)||q.matches("(?s).*\\b(?:medic[oa]|saude|remedio|dose|juridic[oa]|lei|financeir[oa]|investimento|seguranca|api|sdk|versao|compatibilidade|viavel|implementar|medical|health|dosage|legal|investment|security|version|feasible|implement|salud|medicamento|dosis|juridico|inversion|seguridad|compatibilidad|viabilidad)\\b.*");
    }
    static Set<String> meaningful(String text){
        Set<String> out=new HashSet<>();
        for(String token:AnswerRouter.normalize(text).split("[^\\p{L}\\p{N}]+"))if(token.length()>=4&&!STOP.contains(token))out.add(token);
        return out;
    }
    private static final Set<String> STOP=new HashSet<>(Arrays.asList("para","como","qual","quais","essa","esse","isso","uma","este","esta","com","sem","mais","pela","pelo","from","that","this","with","para","como","esto","esta","sobre"));
}
