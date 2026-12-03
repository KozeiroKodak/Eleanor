package io.github.kozeirokodak.eleanor;
public class SearchPolicyHarness {
    private static void check(boolean v,String msg){if(!v)throw new AssertionError(msg);}
    public static void main(String[] args){
        check(SearchPolicy.explicit("Eleonor pesquise sobre fotossíntese"),"vocative");
        check(!SearchPolicy.sensitive("Eleonor pesquise sobre fotossíntese"),"public query");
        check(SearchPolicy.topic("Pesquise sobre fotossíntese").equals("fotossíntese"),"topic");
        for(String q:new String[]{"pesquise meu CPF","pesquise senha","pesquise foo@example.com","pesquise AIzaABCDEFGHIJKLMNOPQRSTUV","pesquise https://example.org","procure meu Github"})check(SearchPolicy.sensitive(q),"privacy");
        check(SearchPolicy.weather("Qual a previsão em Porto Alegre, RS amanhã?"),"weather");
        check(!SearchPolicy.weather("Como a chuva se forma?"),"explanation");
        check(!SearchPolicy.weather("Qual a temperatura da CPU?"),"device");
        check(SearchPolicy.city("Qual a previsão em Porto Alegre, RS amanhã?","").equals("Porto Alegre, RS"),"city");
        check(SearchPolicy.city("Qual a previsão em Porto Alegre, RS amanhã?","").equals("Porto Alegre, RS"),"accented date suffix");
        check(SearchPolicy.city("Vai chover amanhã?","Curitiba, PR").equals("Curitiba, PR"),"default");
        check(SearchPolicy.city("Qual a previsão em Paris às 17:00?","Curitiba, PR").isEmpty(),"do not substitute default");
        check(SearchPolicy.live("notícias de hoje"),"live");
        check(SearchPolicy.explicit("Eleonor please search for FastAPI") || SearchPolicy.explicit("Eleonor search for FastAPI"),"English public search");
        check(SearchPolicy.explicit("Please search for FastAPI"),"English politeness");
        check(SearchPolicy.query("Please search for FastAPI").equals("FastAPI"),"query without command");
        check(!SearchPolicy.sensitive("Eleonor search for FastAPI"),"English vocative");
        for(String q:new String[]{"Search my password","Search for delete credentials","Busca mi contraseña"})check(SearchPolicy.sensitive(q),"multilingual privacy: "+q);
        for(String q:new String[]{"How is the game?","Latest weather forecast","Como va el partido?"})check(SearchPolicy.live(q)&&!SearchPolicy.generalRemote(q),"multilingual current: "+q);
        check(!SearchPolicy.weather("Qual o tempo de existência do universo?"),"duration not weather");
        check(!SearchPolicy.weather("Qual a previsão financeira?"),"financial prediction not weather");
        check(SearchPolicy.query("Pesquise").isEmpty(),"empty explicit query");
        check(SearchPolicy.directGemini("Gemini: Explique fotossíntese"),"direct");
        check(SearchPolicy.geminiQuestion("Eleonor, Gemini: Explique fotossíntese").equals("Explique fotossíntese"),"strip direct");
        check(SearchPolicy.generalRemote("Explique fotossíntese"),"general");
        check(SearchPolicy.generalRemote("Crie uma história sobre um robô"),"creative");
        for(String q:new String[]{"Como está o clima hoje?","Quem é o presidente do Brasil?","Pesquise fotossíntese","Qual o preço do dólar?","Leia meu CPF","Acesse GitHub","Envie uma mensagem","Qual a notícia de ontem?"})check(!SearchPolicy.generalRemote(q),"no general: "+q);
        for(String q:new String[]{"Eleonor, o canal do YouTube do Yoda ainda existe?","A loja continua funcionando?","O produto está disponível?","Qual o preço, quanto custa?","A lei está em vigor?"}){check(SearchPolicy.live(q),"current: "+q);check(!SearchPolicy.generalRemote(q),"no ungrounded answer: "+q);}
        check(SearchPolicy.live("O pacote recebeu suporte?",java.util.Arrays.asList("recebeu suporte")),"modular phrase");
        check(!SearchPolicy.live("Como funciona a fotossíntese?"),"timeless");
        check(SearchPolicy.live("Eleonor, como está o jogo do Grêmio?",java.util.Arrays.asList("como esta o jogo")),"live sports modular");
        ResearchTrace trace=new ResearchTrace();trace.record(ResearchTrace.Status.REMOTE_TEXT);
        check(ResearchTrace.asks("chegou a procurar online antes de responder?"),"provenance question");
        check(trace.answer().contains("não usei"),"actual remote text status");
        trace.record(ResearchTrace.Status.SOURCES);check(trace.answer().startsWith("Sim."),"source status");
        System.out.println("Search policy host checks passed");
    }
}
