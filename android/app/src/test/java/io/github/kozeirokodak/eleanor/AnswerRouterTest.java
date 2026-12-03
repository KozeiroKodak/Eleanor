package io.github.kozeirokodak.eleanor;
import java.time.ZonedDateTime;
import org.junit.Test;
import static org.junit.Assert.*;
public class AnswerRouterTest {
    private final ZonedDateTime now=ZonedDateTime.parse("2026-12-01T21:39:00-03:00");
    private AnswerRouter.Answer a(String q){return AnswerRouter.route(q,now);}
    @Test public void actualReportedWeather(){assertEquals("Limite de informação",a("qual o clima de hoje?").source);assertTrue(a("vai chover amanhã?").text.contains("offline"));}
    @Test public void generalWeatherNotBlocked(){assertNull(a("Por que chove?"));assertNull(a("O que é clima?"));}
    @Test public void weatherExplanations(){
        for(String q:new String[]{"Como a chuva se forma?","Como funciona a temperatura?","Como ocorre a condensação da chuva?","Eleonor, como se forma a chuva?","Me explique o clima."}) assertNull(q,a(q));
        for(String q:new String[]{"Como está o tempo hoje?","Qual a temperatura em Porto Alegre?","Vai chover amanhã?","Me explique a previsão do tempo de amanhã?"}) assertEquals(q,"Limite de informação",a(q).source);
    }
    @Test public void reportedArithmetic(){assertEquals("O resultado é -530.",a("quanto é 27-557").text);}
    @Test public void precedence(){assertEquals("O resultado é 14.",a("calcule 2+3*4").text);assertEquals("O resultado é 20.",a("calcule (2+3)*4").text);}
    @Test public void spokenOps(){assertEquals("O resultado é 4.",a("quanto é 8 dividido por 2").text);}
    @Test public void decimals(){assertEquals("O resultado é 4,5.",a("quanto é 1,5 + 3").text);}
    @Test public void noInventedPrecision(){assertTrue(a("1/3").text.contains("aproximadamente"));assertEquals("O resultado é 0,125.",a("1/8").text);}
    @Test public void durationNotWeather(){assertNull(a("quanto tempo demora para carregar?"));}
    @Test public void divideZero(){assertTrue(a("10/0").text.contains("zero"));}
    @Test public void invalid(){assertTrue(a("calcule 1++").text.contains("interpretar"));assertNull(a("Tenho 2 filhos e 3 cães"));}
    @Test public void clock(){assertEquals("Agora são 21:39.",a("que horas são?").text);assertTrue(a("que dia é hoje?").text.contains("1 de dezembro de 2026"));}
    @Test public void vision(){assertEquals("Limite de visão",a("o que você vê?").source);}
    @Test public void generic(){assertNull(a("Qual a capital do Brasil?"));}
    @Test public void personalMemoryNeverInventsNames(){assertEquals("Memória local",a("Qual é o nome do meu vizinho?").source);assertTrue(a("O nome da minha cachorra?").text.contains("Não vou inventar"));}
    @Test public void stableKnowledgeKeys(){assertEquals("qual e a capital do brasil",AnswerRouter.knowledgeKey("Eleonor, Qual é a capital do Brasil?!"));}
    @Test public void vocativeRouting(){assertEquals("O resultado é -783.",a("Eleonor, quanto é 200-983").text);assertEquals("Calculadora local",a("E Leonor, quanto é 2+3").source);assertNull(a("Quem é Eleanor?"));}
}
