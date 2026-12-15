package io.github.kozeirokodak.eleanor;
import org.junit.Test;
import static org.junit.Assert.*;
public class SpeechLabTrialTest {
    private SpeechLabTrial trial(){return new SpeechLabTrial("Eleonor", "VOSK", "Vosk","v1","pt-BR","silêncio","p",100,10);}
    @Test public void immutableAndTerminalOnce(){SpeechLabTrial t=trial();assertEquals("Eleonor",t.reference);assertTrue(t.finish(SpeechLabTrial.Outcome.SUCCESS));assertFalse(t.finish(SpeechLabTrial.Outcome.TIMEOUT));assertEquals(SpeechLabTrial.Outcome.SUCCESS,t.outcome());assertFalse(t.pending());}
    @Test public void cancelRejectsLateSuccess(){SpeechLabTrial t=trial();assertTrue(t.finish(SpeechLabTrial.Outcome.CANCELLED));assertFalse(t.finish(SpeechLabTrial.Outcome.SUCCESS));assertEquals(0,t.elapsed(99));assertEquals(50,t.elapsed(150));}
    @Test public void structuredFailure(){assertEquals(SpeechLabTrial.Outcome.NO_MATCH,SpeechLabTrial.outcome(SpeechFailure.NO_MATCH));assertEquals(SpeechLabTrial.Outcome.UNAVAILABLE,SpeechLabTrial.outcome(SpeechFailure.UNAVAILABLE));for(SpeechFailure value:SpeechFailure.values())assertNotNull(SpeechLabTrial.outcome(value));}
}
