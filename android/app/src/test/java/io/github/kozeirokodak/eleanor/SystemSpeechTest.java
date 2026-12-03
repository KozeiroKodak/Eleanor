package io.github.kozeirokodak.eleanor;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.Collections;
public class SystemSpeechTest{
    @Test public void brazilianLocaleMatchesOnlyExplicitLocale(){
        assertTrue(SystemSpeech.hasPortugueseBrazil(Arrays.asList("en-US","pt-BR")));
        assertTrue(SystemSpeech.hasPortugueseBrazil(Arrays.asList("pt_br")));
        assertFalse(SystemSpeech.hasPortugueseBrazil(Arrays.asList("pt-PT","pt")));
        assertFalse(SystemSpeech.hasPortugueseBrazil(Collections.emptyList()));
    }
}
