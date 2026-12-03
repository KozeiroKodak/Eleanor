package io.github.kozeirokodak.eleanor;
import java.util.*;
import java.util.regex.*;
import java.text.Normalizer;

/** Language belongs to the session/turn, not to a particular intelligence engine. */
final class LanguagePolicy {
    static final String AUTO="auto",DEFAULT="pt-BR";
    static String tag(String raw){
        if(raw==null||!raw.matches("[A-Za-z]{2,3}(?:[-_][A-Za-z0-9]{2,8}){0,3}"))return "";
        Locale l=Locale.forLanguageTag(raw.replace('_','-'));
        String lang=l.getLanguage();if(lang.isEmpty()||"und".equals(lang))return "";
        if(l.getCountry().isEmpty()){
            if(lang.equals("pt"))return DEFAULT;
            if(lang.equals("en"))return "en-US";
            if(lang.equals("es"))return "es-ES";
        }
        return l.toLanguageTag();
    }
    static String orDefault(String raw){String t=tag(raw);return t.isEmpty()?DEFAULT:t;}
    static String base(String raw){return Locale.forLanguageTag(orDefault(raw)).getLanguage();}
    static boolean portuguese(String raw){return "pt".equals(base(raw));}
    static String norm(String text){return Normalizer.normalize(text,Normalizer.Form.NFD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT);}
    private static final String[][] NAMES={
        {"pt-BR","portuguese","portugues","portugais","portugiesisch","portoghese"},
        {"en-US","english","ingles","anglais","englisch","inglese"},
        {"es-ES","spanish","espanhol","espanol","espagnol","spanisch","spagnolo"},
        {"fr-FR","french","frances","francais","franzosisch"},
        {"de-DE","german","alemao","aleman","deutsch","allemand","tedesco"},
        {"it-IT","italian","italiano","italien","italienisch"},
        {"ja-JP","japanese","japones","japonais"},
        {"ko-KR","korean","coreano","coreen"},
        {"zh-CN","mandarin","chinese","chines","chinois"},
        {"ru-RU","russian","russo","ruso","russe"},
        {"ar","arabic","arabe"},{"hi-IN","hindi"}
    };
    // Explicit output requests only; "what is English?" is not an output request.
    private static final Pattern REQUEST=Pattern.compile("\\b(?:answer|respond|reply|speak|responda|responder|responde|respondes|fale|falar|fala|hable|habla|contesta|contestame|repondez|reponds|parlez|parle|rispondi|parla|antworte|sprich)(?:\\s+(?:me|comigo|conmigo|to me|with me|por favor|please|bitte))*\\s+(?:in|em|en|auf)\\s+([a-z]+)\\b");
    static String requested(String text){
        Matcher m=REQUEST.matcher(norm(text));String result="";
        while(m.find())for(String[] row:NAMES)for(int i=1;i<row.length;i++)if(row[i].equals(m.group(1)))result=row[0];
        return result;
    }
    // Conservative text fallback for short PT/EN/ES turns when the provider has no language metadata.
    // Not an acoustic or general-purpose language classifier.
    static String textHint(String text){
        String s=" "+norm(text).replaceAll("[^\\p{L} ]+"," ").replaceAll("\\s+"," ")+" ";
        String[][] lex={{"pt-BR","voce","estou","esta","ouvindo","obrigado","bom","boa","tudo","quero","responda","como","qual","meu","minha","hoje","nao","sim"},
                        {"en-US","you","your","are","how","what","where","when","why","please","answer","respond","can","could","would","thanks","hello","good","morning","listening","hear","today","english","the"},
                        {"es-ES","hola","puedes","quieres","estoy","estas","gracias","buenos","dias","usted","quiero","escuchando","donde","espanol","respuesta","hablar","hoy"}};
        // Exact common greetings carry enough evidence on their own; don't let a prior
        // Portuguese turn force English "hello" or Spanish "hola" back to Portuguese.
        String single=s.trim();
        if(single.matches("hello|hi|hey|thanks|thank you|goodbye"))return "en-US";
        if(single.matches("hola|gracias|adios"))return "es-ES";
        if(single.matches("oi|ola|obrigado|obrigada|tchau"))return DEFAULT;
        if(single.matches("bonjour|merci|bonsoir"))return "fr-FR";
        if(single.matches("hallo|danke|guten tag"))return "de-DE";
        int best=0,second=0;String lang="";
        for(String[] a:lex){int n=0;for(int i=1;i<a.length;i++)if(s.contains(" "+a[i]+" "))n++;
            if(n>best){second=best;best=n;lang=a[0];}else second=Math.max(second,n);}
        return best>=2&&best>second?lang:"";
    }
    static String input(String text,String reported,String fixed,String previous){
        if(!AUTO.equals(fixed))return orDefault(fixed);
        String observed=tag(reported);if(!observed.isEmpty())return observed;
        String hint=textHint(text);return hint.isEmpty()?orDefault(previous):hint;
    }
    static String output(String text,String input){String explicit=requested(text);return explicit.isEmpty()?orDefault(input):explicit;}
    static String instruction(String policy,String target){
        // Keep signed safety and identity instructions while replacing the legacy fixed language.
        String clean=policy.replaceAll("(?iu)em português brasileiro","no idioma solicitado").replaceAll("(?iu)em português\\b","no idioma solicitado");
        return clean+" Idioma obrigatório da resposta: "+orDefault(target)+". Responda nesse idioma, sem traduzir a pergunta, salvo se o usuário pedir tradução. Mantenha PESQUISA_NECESSARIA literalmente quando necessário.";
    }
    static boolean supportsVosk(String tag){return AUTO.equals(tag)||portuguese(tag);}
}
