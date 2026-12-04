package io.github.kozeirokodak.eleanor;
import java.util.*;
/** Conservative, local, reproducible recommendations; never changes a recognizer or its weights. */
final class SpeechCalibration {
    static final int MIN_TRIALS=30;
    private final Map<String,Map<String,Sample>> groups=new TreeMap<>();
    static final class Sample {
        int attempts,success;long errors,words;
        final List<Long> latency=new ArrayList<>();
        final Map<String,Integer> phrases=new HashMap<>();
        void add(String reference,boolean delivered,long strictErrors,long strictWords,long elapsed){
            if(reference==null||reference.isEmpty())return;
            attempts++;phrases.merge(reference,1,Integer::sum);
            if(!delivered||strictWords<=0||strictErrors<0||elapsed<=0)return;
            success++;errors+=strictErrors;words+=strictWords;latency.add(elapsed);
        }
        boolean eligible(){return attempts>=MIN_TRIALS&&success==attempts&&words>0&&latency.size()==success;}
        long p95(){if(latency.isEmpty())return Long.MAX_VALUE;List<Long> x=new ArrayList<>(latency);Collections.sort(x);return x.get((int)Math.ceil(.95*x.size())-1);}
        double wer(){return words==0?Double.NaN:(double)errors/words;}
    }
    void add(String scenario,String engine,String reference,String outcome,long errors,long words,long elapsed){
        if(scenario==null||engine==null||scenario.contains("legacy-v1")||scenario.contains("Não informado")||scenario.contains("não informado")||scenario.isEmpty()||engine.isEmpty())return;
        if(!Arrays.asList("SUCCESS","NO_MATCH","TIMEOUT","TECHNICAL").contains(outcome))return;
        groups.computeIfAbsent(scenario,k->new TreeMap<>()).computeIfAbsent(engine,k->new Sample()).add(reference,"SUCCESS".equals(outcome),errors,words,elapsed);
    }
    static boolean improves(Sample candidate,Sample baseline){
        return candidate.eligible()&&baseline.eligible()&&candidate.phrases.equals(baseline.phrases)&&baseline.errors>0&&candidate.wer()<=baseline.wer()*.9&&candidate.p95()<=baseline.p95();
    }
    String report(){
        StringBuilder out=new StringBuilder("\nCalibração assistida (não aplicada automaticamente):\n");
        int count=0;
        for(Map.Entry<String,Map<String,Sample>> group:groups.entrySet()){
            for(Map.Entry<String,Sample> a:group.getValue().entrySet())for(Map.Entry<String,Sample> b:group.getValue().entrySet()){
                if(a==b||!improves(a.getValue(),b.getValue()))continue;
                if(count++>=12)continue;
                out.append(group.getKey()).append("\n").append(a.getKey()).append(" é candidato frente a ").append(b.getKey()).append(String.format(Locale.US," | WER estrito %.1f%% vs %.1f%% | p95 %d vs %d ms\n",a.getValue().wer()*100,b.getValue().wer()*100,a.getValue().p95(),b.getValue().p95()));
            }
        }
        if(count==0)out.append("Sem evidência comparável suficiente: 30 tentativas por motor, mesmas frases e configuração, todas entregues, redução WER >=10% e p95 sem piora. Nenhuma mudança de perfil.\n");
        else out.append("Revisão humana e teste físico necessários antes de alterar qualquer seleção.\n");
        return out.toString();
    }
}
