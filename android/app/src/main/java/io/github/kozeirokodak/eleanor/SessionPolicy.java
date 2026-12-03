package io.github.kozeirokodak.eleanor;
import java.io.File;
import java.util.Locale;
/** All model families share a resource policy; per-model admission remains conservative. */
final class SessionPolicy {
    static boolean retain(String mode,long available,boolean low,int thermal,boolean saver,long reserve){
        return !"economy".equals(mode)&&!low&&!saver&&thermal<2&&available>=reserve;
    }
    static boolean technical(String query){
        String q=AnswerRouter.normalize(query);
        return q.matches("(?s).*\\b(?:codigo|programacao|programar|python|java|javascript|kotlin|sql|debug|bug|algoritmo|compilar|github|repositorio|analise detalhada|compare|investigue)\\b.*");
    }
    static boolean compactResearch(String query){
        String q=AnswerRouter.normalize(query);
        return q.length()<=180&&!technical(q)&&q.matches("(?s).*\\b(?:placar|horario|hora|quanto|quando|onde|temperatura|clima|ainda existe|disponivel|jogo|preco|cotacao)\\b.*");
    }
    static Models.Quant choose(Models.Quant[] models,Models.Quant preferred,File dir,String query,boolean spoken,java.util.function.Predicate<Models.Quant> admitted){
        Models.Quant best=null;long score=Long.MIN_VALUE;
        boolean complex=technical(query)||query.length()>240;
        for(Models.Quant m:models){
            if(!Models.file(dir,m).isFile()||!admitted.test(m))continue;
            long points;
            if(complex)points=(m.qwen()?1000:0)+(m.heavy()?80:0);
            else if(spoken)points=(m.qwen()?0:700)+(m.heavy()?0:120);
            else points=(m==preferred?700:0)+(m.qwen()?80:0);
            // Favor the current engine among comparable candidates; never force a switch.
            if(m.id.equals(preferred.id))points+=100;
            if(points>score){score=points;best=m;}
        }
        return best==null?preferred:best;
    }
}
