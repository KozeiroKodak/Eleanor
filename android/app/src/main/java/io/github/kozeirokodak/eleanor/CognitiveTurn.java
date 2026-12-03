package io.github.kozeirokodak.eleanor;

import java.util.regex.Pattern;
import java.nio.charset.StandardCharsets;

// Session-local context. No disk, no weights, no learned facts, no hidden history.
final class CognitiveTurn {
    private static final long TTL_MS=300000;
    private static final Pattern VOCATIVE=Pattern.compile("(?iu)^(?:eleanor|eleonor|e leon[oa]r)(?:[,!:]+\\s*|\\s+(?=(?:o que|qual|quais|como|por que|quanto|quando|onde|quem|me diz|me diga|me fala|me fale|calcule|explique|vai|esta|está|você|voce|can|could|would|are|do|did|what|who|where|when|why|how|search|look up|research|investigate|hello|hi|puedes|como|cómo|que|qué|quien|quién|donde|dónde|busca|investiga|hola)\\b))");
    private static final Pattern FILLER=Pattern.compile("(?iu)^(?:me (?:diz|diga|fala|fale)(?: a[ií])?|por favor)[, :]+");
    private String previous="",verified="";
    private final java.util.ArrayDeque<String> dialogue=new java.util.ArrayDeque<>();
    private long at,revision;
    private String model="";
    static String clean(String raw){return VOCATIVE.matcher(raw.trim()).replaceFirst("").trim();}
    static String simplified(String raw){
        String q=clean(raw);
        String candidate=FILLER.matcher(q).replaceFirst("").trim();
        return candidate.isEmpty()?q:candidate;
    }
    static boolean followup(String q){
        String s=AnswerRouter.normalize(clean(q));
        String stripped=s.replaceFirst("^(?:e|entao|mas)[, ]+","");
        return stripped.matches("^(?:por que[?!. ]*$|porque[?!. ]*$|como assim\\b|explique melhor\\b|me explica melhor\\b|qual deles\\b|qual delas\\b|para que (?:ele|ela|isso)\\b|como (?:ele|ela|isso)\\b|o que (?:ele|ela|isso)\\b|onde (?:ele|ela|isso)\\b|quant[oa]s?\\b.{0,60}\\b(?:ele|ela|isso)\\b|qual (?:a|o)\\b.{0,60}\\b(?:dele|dela|disso)\\b).*");
    }
    static boolean privateOrUnknown(String q){
        String s=AnswerRouter.normalize(q);
        return Pattern.compile("\\b(?:meu|minha|meus|minhas|senha|segredo|cpf|rg|cartao|vizinh[oa]|credencial|chave privada|token de acesso|inventei|ontem|amanha|agora|hoje|atual(?:mente)?|ultim[oa]s?|previsao|noticias|cotacao|placar)\\b").matcher(s).find();
    }
    static boolean general(String q){
        String s=AnswerRouter.normalize(simplified(q));
        return !privateOrUnknown(s)&&s.matches("^(?:o que|qual|quais|quem|como|por que|porque|para que|explique|defina|quanto|quantos|quantas|quando|onde)\\b.*");
    }
    static boolean weak(String answer,String question){
        String s=AnswerRouter.normalize(answer).replaceAll("[\\p{Punct}\\p{P}]+"," ").trim().replaceAll("\\s+"," ");
        String q=AnswerRouter.normalize(question).replaceAll("[\\p{Punct}\\p{P}]+"," ").trim().replaceAll("\\s+"," ");
        if(s.isEmpty()||s.equals(q))return true;
        if(s.equals("pergunta "+q)||s.equals("resposta "+q))return true;
        if(q.matches("^(?:para que serve|como funciona|por que|explique)\\b.*")&&s.matches("\\S+"))return true;
        // Do not discard useful partial answers merely because they begin with uncertainty.
        return s.matches("(?:eu )?(?:nao sei|nao tenho certeza|nao consigo responder|nao entendi)(?: a (?:pergunta|resposta))?")
            ||s.matches("(?:desculp[ea] )?(?:eu )?nao sei(?: responder)?(?: (?:a )?(?:essa|esta) pergunta)?")
            ||s.matches("(?:com certeza|claro|vamos la|sim posso ajudar|com certeza vamos la)");
    }
    static boolean shouldRetry(String question,String input,String answer,boolean firstFailed,boolean qwen){
        boolean context=!question.equals(input);
        if(context)return firstFailed;
        return general(question)&&(firstFailed||weak(answer,question))&&(firstFailed||!qwen||!simplified(question).equals(question));
    }
    static boolean acceptRecovery(String candidate,String original,String alternative){
        return !weak(candidate,alternative)&&!weak(candidate,original);
    }
    static boolean wantsResearch(String answer){return answer!=null&&answer.trim().matches("(?is)^PESQUISA_NECESSARIA(?:\\s*[:.!].*)?$");}
    void clear(){previous="";verified="";at=0;revision=0;model="";dialogue.clear();}
    String contextualize(String q,long now,String selected,long rev,boolean enabled){
        if(!enabled||!followup(q)||previous.isEmpty()||now<at||now-at>TTL_MS||revision!=rev||!model.equals(selected)||privateOrUnknown(q))return q;
        // Restrict context size; never cut UTF-8 or silently replace the original question.
        String joined="Pergunta anterior: "+previous+(verified.isEmpty()?"":"\nResposta local verificada: "+verified)+"\nPergunta atual: "+q;
        return joined.getBytes(StandardCharsets.UTF_8).length<=700?joined:q;
    }
    String contextualize(String q,long now,String selected,long rev,boolean enabled,boolean conversation){
        String normal=contextualize(q,now,selected,rev,enabled);
        if(!normal.equals(q)||!conversation||!enabled||dialogue.isEmpty()||now<at||now-at>TTL_MS||revision!=rev||!model.equals(selected)||privateOrUnknown(q))return normal;
        StringBuilder b=new StringBuilder("Conversa anterior (contexto, não fatos verificados):\n");
        for(String line:dialogue)b.append(line).append('\n');
        String joined=b+"Pergunta atual: "+q;
        return joined.getBytes(StandardCharsets.UTF_8).length<=700?joined:normal;
    }
    void rememberDialogue(String q,String answer,long now,String selected,long rev,boolean enabled){
        remember(q,null,now,selected,rev,enabled);
        if(!enabled||previous.isEmpty()||privateOrUnknown(q)||SearchPolicy.sensitive(q)||answer==null||answer.isEmpty()||weak(answer,q)||wantsResearch(answer))return;
        String entry="Usuário: "+q+" | Eleonor (não verificada): "+answer.replaceAll("[\\p{Cntrl}\\p{Cf}]"," ").trim();
        if(entry.getBytes(StandardCharsets.UTF_8).length>260)return;
        while(dialogue.size()>=2)dialogue.removeFirst();
        dialogue.addLast(entry);
    }
    void remember(String q,String localAnswer,long now,String selected,long rev,boolean enabled){
        if(!enabled||privateOrUnknown(q)||SearchPolicy.sensitive(q)||q.getBytes(StandardCharsets.UTF_8).length>300){clear();return;}
        // A chain of pronouns must not replace the last explicit subject. Do not store unverified model output.
        boolean valid=!previous.isEmpty()&&now>=at&&now-at<=TTL_MS&&revision==rev&&model.equals(selected);
        if(!valid)dialogue.clear();
        if(followup(q)&&!valid){clear();return;}
        if(!followup(q)){
            previous=q;verified=localAnswer!=null&&localAnswer.getBytes(StandardCharsets.UTF_8).length<=250?localAnswer:"";
        }
        at=now;revision=rev;model=selected;
    }
    static String body(String response){int i=response.indexOf("\n\n");return i<0?response:response.substring(i+2);}
}
