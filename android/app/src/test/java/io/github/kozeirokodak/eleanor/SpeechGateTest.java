package io.github.kozeirokodak.eleanor;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.Arrays;
public class SpeechGateTest{
    @Test public void silenceNeverDecoded(){SpeechGate g=new SpeechGate(-43,2000,1600);short[] s=new short[1600];for(int i=0;i<19;i++)assertFalse(g.add(s,s.length));assertTrue(g.add(s,s.length));assertFalse(g.hasSpeech());}
    @Test public void pauseAndEndpoint(){SpeechGate g=new SpeechGate(-43,5000,1600);short[] a=new short[1600],s=new short[1600];Arrays.fill(a,(short)2000);assertFalse(g.add(a,1600));assertFalse(g.add(a,1600));assertTrue(g.hasSpeech());for(int i=0;i<15;i++)assertFalse(g.add(s,1600));assertTrue(g.add(s,1600));}
    @Test public void spikeNotSpeech(){SpeechGate g=new SpeechGate(-43,5000,1600);short[] a=new short[1600];Arrays.fill(a,(short)30000);g.add(a,1600);assertFalse(g.hasSpeech());}
    @Test public void unknownModelDefaultsToVosk(){assertEquals(SpeechModels.Choice.VOSK,SpeechModels.choice("invalid"));}
}
