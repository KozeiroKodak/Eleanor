package io.github.kozeirokodak.eleanor;
import org.junit.Test;
import static org.junit.Assert.*;
public class LanguagePolicyTest{
    @Test public void inputAndOutputIndependent(){
        assertEquals("en-US",LanguagePolicy.input("How are you today?","en-US","auto","pt-BR"));
        assertEquals("pt-BR",LanguagePolicy.output("Can you answer me in Portuguese?","en-US"));
        assertEquals("en-US",LanguagePolicy.output("Responda em inglês, por favor","pt-BR"));
        assertEquals("es-ES",LanguagePolicy.output("¿Puedes responder en español?","es-ES"));
        assertEquals("en-US",LanguagePolicy.output("What is Portuguese?","en-US"));
        assertEquals("fr-FR",LanguagePolicy.output("Bonjour","fr-FR"));
    }
    @Test public void fallbackAndExplicitInput(){
        assertEquals("en-US",LanguagePolicy.input("How are you?","","auto","pt-BR"));
        assertEquals("pt-BR",LanguagePolicy.input("Oi","","auto","pt-BR"));
        assertEquals("en-US",LanguagePolicy.input("Hello","","en-US","pt-BR"));
        assertFalse(LanguagePolicy.supportsVosk("en-US"));
        assertTrue(LanguagePolicy.supportsVosk("auto"));
        assertTrue(LanguagePolicy.instruction("Responda em português brasileiro. Não invente fatos.","en-US").contains("en-US"));
        assertFalse(LanguagePolicy.instruction("Responda em português brasileiro.","en-US").contains("em português brasileiro"));
    }
    @Test public void whisperLanguageMetadata(){
        VoiceTranscript t=VoiceTranscript.whisper("4 0.9 0.8 en\n\nHow are you?");
        assertEquals("en-US",t.language);assertEquals("How are you?",t.text);
        assertEquals("",VoiceTranscript.whisper("4 0.9 0.8\n\nOi").language);
    }
}
