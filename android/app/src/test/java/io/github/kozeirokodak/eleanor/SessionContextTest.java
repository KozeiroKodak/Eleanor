package io.github.kozeirokodak.eleanor;
import org.junit.Test;import static org.junit.Assert.*;
public class SessionContextTest {
 @Test public void preservesUserContextAcrossTextAndVoiceWithoutModelOutput(){SessionContext s=new SessionContext();s.remember("Meu marcador fictício é Azul","Gemma inventou uma API","pt-BR",false,false,1000,true);String routed=s.routingInput("Qual era o marcador?",1200,true);assertTrue(routed.contains("Azul"));assertFalse(routed.contains("inventou"));s.remember("Agora responda por voz","Resposta sustentada","pt-BR",true,true,1300,true);assertTrue(s.modelInput("Continue",1400,true,1024).contains("Resposta sustentada"));}
 @Test public void rejectsSecretsAndExpires(){SessionContext s=new SessionContext();s.remember("Meu token ghp_123456789abcdef","x","pt-BR",false,true,1000,true);assertEquals(0,s.size());s.remember("Assunto público sobre plantas","ok","pt-BR",false,true,1000,true);assertEquals("Pergunta",s.routingInput("Pergunta",1000+16*60*1000L,true));}
 @Test public void unrelatedTopicDoesNotRouteThroughOldTechnicalTurn(){SessionContext s=new SessionContext();s.remember("Estou programando Java","", "pt-BR",false,false,1000,true);assertEquals("Qual o significado de amizade?",s.routingInput("Qual o significado de amizade?",1200,true));}
}
