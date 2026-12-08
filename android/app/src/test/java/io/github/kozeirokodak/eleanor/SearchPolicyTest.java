package io.github.kozeirokodak.eleanor;
import org.junit.Test;
import static org.junit.Assert.*;
public class SearchPolicyTest {
 @Test public void publicQueries(){assertTrue(SearchPolicy.explicit("Pesquise sobre fotossíntese"));assertTrue(SearchPolicy.explicit("Eleonor pesquise sobre fotossíntese"));assertFalse(SearchPolicy.sensitive("Eleonor pesquise sobre fotossíntese"));assertFalse(SearchPolicy.sensitive("Pesquise sobre fotossíntese"));assertEquals("fotossíntese",SearchPolicy.topic("Pesquise sobre fotossíntese"));assertTrue(SearchPolicy.live("notícias de hoje"));}
 @Test public void privacy(){for(String s:new String[]{"pesquise meu CPF","pesquise senha","procure meu Github","pesquise foo@example.com","pesquise https://site.com","procure token","pesquise 123456789"})assertTrue(s,SearchPolicy.sensitive(s));assertTrue(SearchPolicy.sensitive("pesquise AIzaABCDEFGHIJKLMNOPQRSTUV"));}
 @Test public void informativeInstallIsNotAnExecutionCommand(){
  assertFalse(SearchPolicy.sensitive("Como instalar o Windows 11?"));
  assertFalse(SearchPolicy.executionCommand("Como instalar o Windows 11?"));
  assertTrue(SearchPolicy.informative("Como instalar o Windows 11?"));
  assertTrue(SearchPolicy.generalRemote("Como instalar o Windows 11?"));
  assertFalse(SearchPolicy.sensitive("How to install Windows 11?"));
  assertTrue(SearchPolicy.generalRemote("How to install Windows 11?"));
  assertTrue(SearchPolicy.sensitive("Instale isso neste aparelho"));
  assertTrue(SearchPolicy.executionCommand("Execute este comando agora"));
  assertTrue(SearchPolicy.sensitive("apague minha senha"));
  assertTrue(SearchPolicy.sensitive("delete my password"));
  assertTrue(OnlineEngine.eligible("Como instalar o Windows 11?",true,false));
 }
 @Test public void offlineAndTransportPreference(){
  assertFalse(OnlineResearch.wifiOnly(false,true));
  assertTrue(OnlineResearch.wifiOnly(true,true));
  assertFalse(OnlineResearch.wifiOnly(true,false));
 }
 @Test public void weather(){assertTrue(SearchPolicy.weather("Qual a previsão em Porto Alegre, RS amanhã?"));assertFalse(SearchPolicy.weather("Como a chuva se forma?"));assertFalse(SearchPolicy.weather("Qual a temperatura do processador?"));assertEquals("Porto Alegre, RS",SearchPolicy.city("Qual a previsão em Porto Alegre, RS amanhã?",""));assertEquals("Curitiba, PR",SearchPolicy.city("Vai chover amanhã?","Curitiba, PR"));}
}
