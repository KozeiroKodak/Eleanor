package io.github.kozeirokodak.eleanor;
import org.json.*;
/** Plain-text rendering for bounded results from registered server diagnostics. */
final class DiagnosticResult {
    static String format(JSONObject j){
        String kind=j.optString("diagnostic_kind");
        String model=j.optString("model");
        String prefix=model.matches("gemini-[A-Za-z0-9.-]{1,60}")?"\nModelo: "+model:"";
        if("catalog".equals(kind)){
            JSONArray a=j.optJSONArray("models");StringBuilder b=new StringBuilder(j.optBoolean("ok")?"Catálogo verificado (não testa geração).":"Catálogo inconclusivo.");
            if(a!=null)for(int i=0;i<Math.min(20,a.length());i++){String s=a.optString(i);if(s.matches("gemini-[A-Za-z0-9.-]{1,60}"))b.append("\n").append(s);}
            return b.toString();
        }
        if("generation".equals(kind)){
            String answer=j.optString("answer").trim();boolean ok=j.optBoolean("ok")&&"ELEANOR_OK".equals(answer);
            return (ok?"Geração real aprovada":"Geração inconclusiva")+prefix+"\nResposta: "+answer.substring(0,Math.min(answer.length(),200))+SupabaseSession.attemptSummary(j)+"\nSem Google Search ou outros plugins.";
        }
        if("search".equals(kind)){
            OnlineResearch.Result r=OnlineResearch.parseGateway(j);
            return r.ok?"Google Search aprovado"+prefix+"\n"+r.display():"Google Search inconclusivo: "+r.text;
        }
        String summary=j.optString("summary").trim();
        if(!"report".equals(kind)||summary.isEmpty()||summary.length()>2000)return "Diagnóstico não reconhecido.";
        return (j.optBoolean("ok")?"Aprovado":"Inconclusivo")+prefix+"\n"+summary+SupabaseSession.attemptSummary(j);
    }
}
