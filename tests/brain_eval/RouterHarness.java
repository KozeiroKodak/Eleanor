package io.github.kozeirokodak.eleanor;
import java.time.ZonedDateTime;
public final class RouterHarness {
    static void check(boolean ok,String q){if(!ok)throw new AssertionError(q);}
    public static void main(String[] args){
        if(args.length>0){
            String q=CognitiveTurn.clean(args[1]);
            if(q.isEmpty())q=args[1];
            switch(args[0]){
                case "prepare":System.out.println(q);System.out.println(CognitiveTurn.simplified(q));return;
                case "key":System.out.println(AnswerRouter.knowledgeKey(args[1]));return;
                case "local":AnswerRouter.Answer local=AnswerRouter.route(q,java.time.ZonedDateTime.now());System.out.println(local==null?"":local.text);return;
                case "retry":System.out.println(CognitiveTurn.shouldRetry(q,q,args[2],false,Boolean.parseBoolean(args[3]))&&CognitiveTurn.acceptRecovery(args[4],q,CognitiveTurn.simplified(q)));return;
                case "context":
                    CognitiveTurn c=new CognitiveTurn();c.remember(q,null,1,"Q4",8,true);
                    System.out.print(c.contextualize(args[2],2,"Q4",8,true).replace("\n"," "));return;
                default:throw new IllegalArgumentException("mode");
            }
        }
        ZonedDateTime now=ZonedDateTime.parse("2026-12-01T21:39:00-03:00");
        String[] general={"Como a chuva se forma?","Como se forma a chuva?","Me explique o clima.","Por que chove?","Como funciona a temperatura?","O que é vento?"};
        for(String q:general)check(AnswerRouter.route(q,now)==null,q);
        String[] dynamic={"Vai chover amanhã?","Qual o clima de hoje?","Como está o tempo?","Me explique a previsão de chuva amanhã?"};
        for(String q:dynamic){AnswerRouter.Answer a=AnswerRouter.route(q,now);check(a!=null&&a.source.equals("Limite de informação"),q);}
        check(AnswerRouter.route("quanto é 8 dividido por 2",now).text.equals("O resultado é 4."),"calculator regression");
        check(AnswerRouter.route("que horas são?",now).text.contains("21:39"),"clock regression");
        check(CognitiveTurn.simplified("Eleonor, me diz aí, qual a capital do Brasil?").equals("qual a capital do Brasil?"),"rephrase");
        check(CognitiveTurn.clean("Eleanor é um nome?").equals("Eleanor é um nome?"),"preserve subject");
        check(CognitiveTurn.general("Como se forma a chuva?")&&!CognitiveTurn.general("Qual é a minha senha?"),"retry eligibility");
        check(CognitiveTurn.weak("Não sei.","Como chove?")&&!CognitiveTurn.weak("Não sei o valor exato, mas depende da pressão.","Como chove?"),"weak answer");
        CognitiveTurn m=new CognitiveTurn();
        m.remember("O que é Arduino?",null,1,"Q4",8,true);
        check(m.contextualize("E para que ele serve?",2,"Q4",8,true).contains("Arduino"),"followup");
        check(m.contextualize("E qual a capital da França?",2,"Q4",8,true).equals("E qual a capital da França?"),"new subject");
        check(m.contextualize("E para que ele serve?",300002,"Q4",8,true).equals("E para que ele serve?"),"expiry");
        m.clear();check(m.contextualize("E para que ele serve?",2,"Q4",8,true).equals("E para que ele serve?"),"clear");
        check(CognitiveTurn.shouldRetry("Quantos lados tem um hexágono?","Quantos lados tem um hexágono?","Com certeza!",false,false),"retry eligible");
        check(!CognitiveTurn.shouldRetry("Qual é o nome do meu cachorro?","Qual é o nome do meu cachorro?","Não sei.",false,false),"no personal retry");
        check(!CognitiveTurn.acceptRecovery("Não sei.","Como chove?","Como chove?"),"reject nonanswer");
        System.out.println("Router and cognitive memory checks passed.");
    }
}
