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
        check(!SearchPolicy.weather("Qual o tempo de existência do universo?"),"duration not weather");
        check(!SearchPolicy.weather("Qual a previsão financeira?"),"financial prediction not weather");
        check(SearchPolicy.query("Pesquise").isEmpty(),"empty explicit query");
        System.out.println("Search policy host checks passed");
    }
}
