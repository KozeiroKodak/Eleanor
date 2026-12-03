package io.github.kozeirokodak.eleanor;
import org.junit.Test;
import static org.junit.Assert.*;
public class CognitiveTurnTest {
    @Test public void simplifyPreservesIntent(){
        assertEquals("qual a capital do Brasil?",CognitiveTurn.simplified("Eleonor, me diz aí, qual a capital do Brasil?"));
        assertEquals("Eleanor é um nome?",CognitiveTurn.clean("Eleanor é um nome?"));
        assertEquals("Como não quebrar isso?",CognitiveTurn.simplified("Como não quebrar isso?"));
        assertFalse(CognitiveTurn.general("Qual a senha que inventei?"));
        assertFalse(CognitiveTurn.general("Qual a temperatura hoje?"));
        assertTrue(CognitiveTurn.general("Como a chuva se forma?"));
    }
    @Test public void weakOnly(){
        assertTrue(CognitiveTurn.weak("Não sei.","Como chove?"));
        assertTrue(CognitiveTurn.weak("Como chove?","Como chove?"));
        assertTrue(CognitiveTurn.weak("Com certeza! Vamos lá!","Como chove?"));
        assertFalse(CognitiveTurn.weak("Não sei o valor exato, mas ele varia.","Como chove?"));
        assertFalse(CognitiveTurn.weak("A chuva vem de nuvens.","Como chove?"));
    }
    @Test public void recoverySelection(){
        assertTrue(CognitiveTurn.shouldRetry("Quantos lados tem um hexágono?","Quantos lados tem um hexágono?","Com certeza!",false,false));
        assertFalse(CognitiveTurn.shouldRetry("Qual é o nome do meu cachorro?","Qual é o nome do meu cachorro?","Não sei.",false,false));
        assertFalse(CognitiveTurn.shouldRetry("Como funciona a chuva?","Como funciona a chuva?","Não sei o detalhe, mas envolve água.",false,false));
        assertTrue(CognitiveTurn.acceptRecovery("Seis lados.","Quantos lados tem um hexágono?","Quantos lados tem um hexágono?"));
        assertFalse(CognitiveTurn.acceptRecovery("Não sei.","Como chove?","Como chove?"));
    }
    @Test public void sharedVoiceDialogue(){
        CognitiveTurn c=new CognitiveTurn();c.rememberDialogue("O que é Arduino?","Uma placa.",100,"eleonor-session",19,true);
        assertTrue(c.contextualize("Me explique sensores",110,"eleonor-session",19,true,true).contains("Arduino"));
        assertEquals("Me explique sensores",c.contextualize("Me explique sensores",110,"other",19,true,true));
        assertTrue(CognitiveTurn.wantsResearch("PESQUISA_NECESSARIA"));
        assertFalse(CognitiveTurn.wantsResearch("Não é PESQUISA_NECESSARIA"));
        c.clear();assertEquals("Me explique sensores",c.contextualize("Me explique sensores",110,"eleonor-session",19,true,true));
    }
    @Test public void memoryIsBoundedAndIsolated(){
        CognitiveTurn c=new CognitiveTurn();
        c.remember("O que é Arduino?",null,100,"Q4",8,true);
        assertTrue(c.contextualize("E para que ele serve?",110,"Q4",8,true).contains("Arduino"));
        assertEquals("E para que ele serve?",c.contextualize("E para que ele serve?",400000,"Q4",8,true));
        assertEquals("E para que ele serve?",c.contextualize("E para que ele serve?",110,"Q8",8,true));
        assertEquals("E para que ele serve?",c.contextualize("E para que ele serve?",110,"Q4",9,true));
        assertEquals("E qual a capital da França?",c.contextualize("E qual a capital da França?",110,"Q4",8,true));
        assertEquals("O que é chuva?",c.contextualize("O que é chuva?",110,"Q4",8,true));
        assertEquals("E para que ele serve?",c.contextualize("E para que ele serve?",110,"Q4",8,false));
        c.remember("Qual minha senha?",null,120,"Q4",8,true);
        assertEquals("E para que ele serve?",c.contextualize("E para que ele serve?",130,"Q4",8,true));
    }
}
