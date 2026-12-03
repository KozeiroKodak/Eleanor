package io.github.kozeirokodak.eleanor;
import org.junit.Test;import static org.junit.Assert.*;
public class ResearchSpeechTest {
 @Test public void localizesHonestResearchState(){assertTrue(ResearchSpeech.started("pt-BR",true).startsWith("Preciso"));assertTrue(ResearchSpeech.started("en-US",false).startsWith("I am"));assertTrue(ResearchSpeech.started("es-ES",false).startsWith("Aún"));}
}
