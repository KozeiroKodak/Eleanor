package io.github.kozeirokodak.eleanor;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.Collections;
import android.speech.SpeechRecognizer;
public class SystemSpeechTest{
    @Test public void brazilianLocaleMatchesOnlyExplicitLocale(){
        assertTrue(SystemSpeech.hasPortugueseBrazil(Arrays.asList("en-US","pt-BR")));
        assertTrue(SystemSpeech.hasPortugueseBrazil(Arrays.asList("pt_br")));
        assertFalse(SystemSpeech.hasPortugueseBrazil(Arrays.asList("pt-PT","pt")));
        assertFalse(SystemSpeech.hasPortugueseBrazil(Collections.emptyList()));
    }
    @Test public void terminalErrorsAreStructuredAndNeverTextual(){
        assertEquals(SpeechFailure.NO_MATCH,SystemSpeech.errorKind(SpeechRecognizer.ERROR_NO_MATCH));
        assertEquals(SpeechFailure.SILENCE,SystemSpeech.errorKind(SpeechRecognizer.ERROR_SPEECH_TIMEOUT));
        assertEquals(SpeechFailure.NETWORK,SystemSpeech.errorKind(SpeechRecognizer.ERROR_NETWORK));
        assertEquals(SpeechFailure.BUSY,SystemSpeech.errorKind(SpeechRecognizer.ERROR_RECOGNIZER_BUSY));
        assertEquals(SpeechFailure.BUSY,SystemSpeech.errorKind(SpeechRecognizer.ERROR_AUDIO));
        assertEquals(SpeechFailure.PERMISSION,SystemSpeech.errorKind(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS));
        assertEquals(SpeechFailure.LANGUAGE,SystemSpeech.errorKind(SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE));
        assertEquals(SpeechFailure.TECHNICAL,SystemSpeech.errorKind(SpeechRecognizer.ERROR_CLIENT));
    }
    @Test public void labelsDoNotPromiseAnyAutomaticRetryBeyondThePolicy(){
        assertFalse(SystemSpeech.errorLabel(SpeechRecognizer.ERROR_SPEECH_TIMEOUT).isEmpty());
        assertFalse(SystemSpeech.errorLabel(SpeechRecognizer.ERROR_NO_MATCH).isEmpty());
        assertTrue(SystemSpeech.errorLabel(SpeechRecognizer.ERROR_NO_MATCH).contains("tentativa"));
    }
}
