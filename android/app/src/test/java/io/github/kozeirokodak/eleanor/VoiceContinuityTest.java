package io.github.kozeirokodak.eleanor;
import org.junit.Test;
import static org.junit.Assert.*;

public class VoiceContinuityTest {
    @Test public void stopCommandsRequireTheWholeUtterance(){
        assertTrue(VoiceContinuity.isStopCommand("pare"));
        assertTrue(VoiceContinuity.isStopCommand("Pare!"));
        assertTrue(VoiceContinuity.isStopCommand("parar"));
        assertTrue(VoiceContinuity.isStopCommand("cala a boca"));
        assertTrue(VoiceContinuity.isStopCommand("Silêncio"));
        assertTrue(VoiceContinuity.isStopCommand("chega"));
        assertTrue(VoiceContinuity.isStopCommand("Eleonor, pare"));
        assertTrue(VoiceContinuity.isStopCommand("pare, por favor"));
        assertTrue(VoiceContinuity.isStopCommand("por favor, pare"));
        assertTrue(VoiceContinuity.isStopCommand("cala a boca, Eleonor"));
        assertTrue(VoiceContinuity.isStopCommand("Ei, Eleonor: silêncio!"));
        assertFalse(VoiceContinuity.isStopCommand("parece"));
        assertFalse(VoiceContinuity.isStopCommand("chega de notícias"));
        assertFalse(VoiceContinuity.isStopCommand("silenciosamente"));
        assertFalse(VoiceContinuity.isStopCommand("não pare"));
        assertFalse(VoiceContinuity.isStopCommand("para"));
        assertFalse(VoiceContinuity.isStopCommand("vou parar"));
        assertFalse(VoiceContinuity.isStopCommand(""));
        assertFalse(VoiceContinuity.isStopCommand(null));
    }
    @Test public void normalizationRemovesAccentsAndPunctuation(){
        assertEquals("cala a boca",VoiceContinuity.normalize("  CÁLÁ,  a   BOCA!! "));
        assertEquals("eleonor silencio",VoiceContinuity.normalize("Eleonor — silêncio."));
    }
    @Test public void retryDelaysGrowAndStayBounded(){
        assertEquals(800,VoiceContinuity.retryDelayMs(0));
        assertEquals(800,VoiceContinuity.retryDelayMs(1));
        assertEquals(1600,VoiceContinuity.retryDelayMs(2));
        assertEquals(3200,VoiceContinuity.retryDelayMs(3));
        assertEquals(4000,VoiceContinuity.retryDelayMs(4));
        assertEquals(4000,VoiceContinuity.retryDelayMs(99));
    }
    @Test public void transientFailuresResumeUntilTheLimit(){
        for(int attempt=0;attempt<VoiceContinuity.MAX_AUTOMATIC_RETRIES;attempt++)
            assertTrue(VoiceContinuity.resume(true,false,false,false,SpeechFailure.NO_MATCH,"",attempt));
        assertFalse(VoiceContinuity.resume(true,false,false,false,SpeechFailure.NO_MATCH,"",VoiceContinuity.MAX_AUTOMATIC_RETRIES));
        assertTrue(VoiceContinuity.resume(true,false,false,false,SpeechFailure.SILENCE,"",0));
        assertTrue(VoiceContinuity.resume(true,false,false,false,SpeechFailure.TIMEOUT,"",0));
        assertFalse(VoiceContinuity.resume(false,false,false,false,SpeechFailure.NO_MATCH,"",0));
        assertFalse(VoiceContinuity.resume(true,true,false,false,SpeechFailure.NO_MATCH,"",0));
        assertFalse(VoiceContinuity.resume(true,false,true,false,SpeechFailure.NO_MATCH,"",0));
        assertFalse(VoiceContinuity.resume(true,false,false,true,SpeechFailure.NO_MATCH,"",0));
    }
    @Test public void permanentFailuresDoNotLoop(){
        assertFalse(VoiceContinuity.retryable(SpeechFailure.PERMISSION,"Permissão de microfone necessária."));
        assertFalse(VoiceContinuity.retryable(SpeechFailure.LANGUAGE,"Idioma indisponível."));
        assertFalse(VoiceContinuity.retryable(SpeechFailure.CANCELLED,"Cancelado."));
        assertFalse(VoiceContinuity.retryable(SpeechFailure.UNAVAILABLE,"Eleonor online desativada."));
        assertTrue(VoiceContinuity.retryable(SpeechFailure.UNAVAILABLE,"Audição: "+CapturePolicy.BLOCKED));
        assertFalse(VoiceContinuity.retryable(SpeechFailure.ECHO,"Eco"));
    }
    @Test public void interruptionNeedsOptInFiltersAecAndNoScreenRecording(){
        assertEquals(VoiceContinuity.Interruption.ACTIVE,VoiceContinuity.interruption(true,true,true,true,false,true));
        assertEquals(VoiceContinuity.Interruption.NOT_SPEAKING,VoiceContinuity.interruption(false,true,true,true,false,true));
        assertEquals(VoiceContinuity.Interruption.NO_PERMISSION,VoiceContinuity.interruption(true,true,true,true,false,false));
        assertEquals(VoiceContinuity.Interruption.OFF_SETTING,VoiceContinuity.interruption(true,false,true,true,false,true));
        assertEquals(VoiceContinuity.Interruption.NO_FILTERS,VoiceContinuity.interruption(true,true,false,true,false,true));
        assertEquals(VoiceContinuity.Interruption.SCREEN_RECORDING,VoiceContinuity.interruption(true,true,true,true,true,true));
        assertEquals(VoiceContinuity.Interruption.NO_AEC,VoiceContinuity.interruption(true,true,true,false,false,true));
        assertFalse(VoiceContinuity.interruptionLabel(VoiceContinuity.Interruption.NO_AEC).isEmpty());
    }
    @Test public void configurationConflictIsExplicit(){
        assertTrue(VoiceContinuity.configurationConflict(false,true,false).isEmpty());
        assertTrue(VoiceContinuity.configurationConflict(true,true,false).isEmpty());
        assertFalse(VoiceContinuity.configurationConflict(true,true,true).isEmpty());
        assertTrue(VoiceContinuity.configurationConflict(true,true,true).contains("gravação de tela"));
        assertFalse(VoiceContinuity.configurationConflict(true,false,false).isEmpty());
        assertTrue(VoiceContinuity.configurationConflict(false,false,true).isEmpty());
    }
    @Test public void echoWindowIsLimitedAndIncludesTheBargeInPreamble(){
        assertTrue(VoiceContinuity.echoWindow(false,0));
        assertTrue(VoiceContinuity.echoWindow(false,VoiceContinuity.ECHO_WINDOW_MS));
        assertFalse(VoiceContinuity.echoWindow(false,VoiceContinuity.ECHO_WINDOW_MS+1));
        assertTrue(VoiceContinuity.echoWindow(true,VoiceContinuity.ECHO_WINDOW_MS+1));
        assertFalse(VoiceContinuity.echoWindow(false,Long.MAX_VALUE));
    }

    @Test public void echoNeedsAContiguousLongPhrase(){
        String spoken="A capital do Brasil é Brasília e fica no Planalto Central.";
        assertTrue(VoiceContinuity.looksLikeEcho("a capital do brasil",spoken));
        assertTrue(VoiceContinuity.looksLikeEcho("capital do brasil é brasília",spoken));
        assertFalse(VoiceContinuity.looksLikeEcho("qual é a capital do brasil",spoken));
        assertFalse(VoiceContinuity.looksLikeEcho("sim",spoken));
        assertFalse(VoiceContinuity.looksLikeEcho("a capital do brasil",null));
        assertFalse(VoiceContinuity.looksLikeEcho(null,spoken));
    }
    @Test public void pcmWindowKeepsTheChronologicalTail(){
        VoiceContinuity.PcmWindow window=new VoiceContinuity.PcmWindow(5);
        short[] input={1,2,3,4,5,6,7};
        window.add(input,input.length);
        assertEquals(5,window.size());
        short[] all=new short[5];
        assertEquals(5,window.copyTo(all));
        assertArrayEquals(new short[]{3,4,5,6,7},all);
        short[] last=new short[3];
        assertEquals(3,window.copyTo(last));
        assertArrayEquals(new short[]{5,6,7},last);
        window.clear();
        assertEquals(0,window.size());
    }
    @Test public void monitorAllowsTtsLongerThanThirtySeconds(){
        assertFalse(VoiceContinuity.monitorExpired(1000,31000));
        assertFalse(VoiceContinuity.monitorExpired(1000,300999));
        assertTrue(VoiceContinuity.monitorExpired(1000,301001));
        assertFalse(VoiceContinuity.monitorExpired(0,999999));
    }
}
