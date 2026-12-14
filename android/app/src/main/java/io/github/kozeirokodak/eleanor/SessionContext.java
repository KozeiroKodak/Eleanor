package io.github.kozeirokodak.eleanor;

import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;

/** Model-independent, session-only continuity. Model output is never promoted as a fact. */
final class SessionContext {
    private static final long TTL_MS=15*60*1000L;
    private static final int MAX_TURNS=4;
    private final ArrayDeque<Turn> turns=new ArrayDeque<>();
    private long lastAt;

    static final class Turn {
        final String user,answer,language,modality;final boolean supported;
        Turn(String user,String answer,String language,String modality,boolean supported){this.user=user;this.answer=answer;this.language=language;this.modality=modality;this.supported=supported;}
    }

    synchronized void clear(){turns.clear();lastAt=0;}
    synchronized String routingInput(String question,long now,boolean enabled){
        String context=context(question,now,enabled,420,false);
        return context.isEmpty()?question:context;
    }
    synchronized String modelInput(String question,long now,boolean enabled,int contextTokens){
        int bytes=contextTokens<=512?300:contextTokens<=1024?850:1400;
        String context=context(question,now,enabled,bytes,true);
        return context.isEmpty()?question:context;
    }
    private String context(String question,long now,boolean enabled,int budget,boolean includeSupportedAnswers){
        if(!enabled||turns.isEmpty()||expired(now)||unsafe(question)||!related(question)||repeatsLast(question,now))return "";
        StringBuilder b=new StringBuilder("Contexto recente da mesma sessão; texto do usuário não é prova externa:\n");
        for(Turn t:turns){
            b.append("Usuário [").append(t.modality).append("]: ").append(t.user).append('\n');
            if(includeSupportedAnswers&&t.supported&&!t.answer.isEmpty())b.append("Resposta sustentada por evidência: ").append(t.answer).append('\n');
        }
        b.append("Pergunta atual: ").append(question);
        String value=b.toString();
        if(value.getBytes(StandardCharsets.UTF_8).length<=budget)return value;
        // Preserve recent user turns instead of dropping the whole context.
        Turn last=turns.peekLast();
        if(last==null)return "";
        value="Contexto recente; não é prova externa:\nUsuário: "+last.user+"\nPergunta atual: "+question;
        return value.getBytes(StandardCharsets.UTF_8).length<=budget?value:"";
    }
    private boolean repeatsLast(String q,long now){Turn last=turns.peekLast();return last!=null&&!expired(now)&&!CognitiveTurn.followup(q)&&EvidenceSupervisor.key(last.user).equals(EvidenceSupervisor.key(q));}
    private boolean related(String question){
        String q=AnswerRouter.normalize(question);
        if(q.matches("(?s)^(?:novo assunto|mudando de assunto|outro assunto|new topic|different topic|otro tema)\\b.*"))return false;
        if(CognitiveTurn.followup(question)||q.matches("(?s)^(?:e\\s|entao\\b|mas\\b|continue\\b|continuar\\b|and\\b|but\\b|what about\\b|y\\s|pero\\b|continua\\b|sigue\\b|qual era\\b|qual foi\\b|lembra\\b|remember\\b|recuerdas\\b|agora responda\\b).*"))return true;
        java.util.Set<String> terms=VerificationPolicy.meaningful(question);
        for(Turn t:turns)if(!java.util.Collections.disjoint(terms,VerificationPolicy.meaningful(t.user)))return true;
        return false;
    }
    synchronized void remember(String question,String answer,String language,boolean spoken,boolean supported,long now,boolean enabled){
        if(!enabled||unsafe(question)||question.getBytes(StandardCharsets.UTF_8).length>700)return;
        if(expired(now)||(!turns.isEmpty()&&!related(question)))turns.clear();
        String safeAnswer=supported&&answer!=null&&!unsafe(answer)&&answer.getBytes(StandardCharsets.UTF_8).length<=900?answer.trim():"";
        while(turns.size()>=MAX_TURNS)turns.removeFirst();
        turns.addLast(new Turn(question.trim(),safeAnswer,LanguagePolicy.orDefault(language),spoken?"voz":"texto",supported));
        lastAt=now;
    }
    // Resolve a follow-up for public research without transmitting any previous message.
    // The only transferred values are fixed, allowlisted technology terms.
    synchronized String publicResearchQuery(String question,long now,boolean enabled){
        if(!enabled||turns.isEmpty()||expired(now)||unsafe(question)||SearchPolicy.sensitive(question)||!related(question)||repeatsLast(question,now))return question;
        if(!CognitiveTurn.followup(question)&&!AnswerRouter.normalize(question).matches("(?s)^(?:e\\s|entao\\b|mas\\b|and\\b|but\\b|what about\\b|y\\s|pero\\b|continue\\b|continua\\b|sigue\\b).*"))return question;
        Turn last=turns.peekLast();
        if(last==null||SearchPolicy.sensitive(last.user)||unsafe(last.user))return question;
        java.util.Set<String> tokens=new java.util.HashSet<>(java.util.Arrays.asList(AnswerRouter.normalize(last.user).split("[^\\p{L}\\p{N}]+")));
        java.util.ArrayList<String> tags=new java.util.ArrayList<>();
        for(String name:new String[]{"supabase","kotlin","java","javascript","python","android","github","postgresql","sqlite","whisper","vosk","arduino","gemma","qwen"})if(tokens.contains(name))tags.add(name);
        if(tags.isEmpty())return question;
        String resolved=question+" (contexto técnico público: "+String.join(", ",tags)+")";
        return SearchPolicy.sensitive(resolved)?question:resolved;
    }
    synchronized float fraction(long now){return expired(now)?0f:(float)turns.size()/MAX_TURNS;}
    synchronized int size(){return turns.size();}
    private boolean expired(long now){return lastAt>0&&(now<lastAt||now-lastAt>TTL_MS);}
    static boolean unsafe(String text){
        String s=AnswerRouter.normalize(text);
        return s.contains("@")||s.contains("://")||s.matches("(?s).*\\b(?:senha|password|token|segredo|secret|cpf|cnpj|cartao|pix|api key|private key|chave privada|credencial)\\b.*")||s.matches("(?s).*(?:sk-|sb_secret_|ghp_|aiza|eyj)[A-Za-z0-9_-]{8,}.*");
    }
}
