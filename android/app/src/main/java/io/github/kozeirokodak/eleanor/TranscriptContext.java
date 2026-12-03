package io.github.kozeirokodak.eleanor;
import java.util.regex.Pattern;
final class TranscriptContext{
    private static final Pattern NAME=Pattern.compile("^(?:e\\s+leon[oa]r|eleanor|eleonor)(?=\\s|[,!?]|$)",Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);
    // Conservative name-only correction. Do not change numbers, arbitrary words or speaker intent.
    static String suggest(String raw){return NAME.matcher(raw).replaceFirst("Eleonor");}
    // An operational fact, valid only when called after an actual successful voice turn.
    static boolean hearingCheck(String raw){
        String q=AnswerRouter.normalize(CognitiveTurn.clean(raw)).replaceAll("[?!.,]+$","").trim();
        if(q.matches("(?:(?:can|could|do) you hear me|are you listening(?: to me)?|are you hearing me)"))return true;
        return q.matches("(?:(?:voce|tu) )?(?:(?:esta|estas|ta|tas) me ouvindo|(?:esta|estas|ta|tas) me escutando|(?:consegue|consegues|pode|podes) me ouvir|(?:consegue|consegues|pode|podes) me escutar|me ouve|me ouves|me escuta|me escutas)");
    }
    // Preserve n-best evidence without guessing a different person's name.
    static String alternatives(java.util.List<String> values,float[] scores){
        if(values==null||values.size()<2)return "";
        StringBuilder out=new StringBuilder();
        String first=values.get(0);
        for(int i=1;i<Math.min(3,values.size());i++){
            String value=values.get(i);
            if(value==null||value.trim().isEmpty()||value.equals(first))continue;
            value=value.trim().replaceAll("[\\p{Cntrl}\\p{Cf}]"," ");
            if(value.length()>140)value=value.substring(0,140);
            if(out.length()>0)out.append(" | ");
            out.append(value);
            if(scores!=null&&scores.length>i&&Float.isFinite(scores[i])&&scores[i]>=0&&scores[i]<=1)out.append(" (").append(Math.round(scores[i]*100)).append("%)");
        }
        return out.length()==0?"":"Alternativas do serviço: "+out;
    }
}
