package io.github.kozeirokodak.eleanor;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.Arrays;
public class AudioSignalTest {
 @Test public void dcAndSilence(){
   AudioSignal s=new AudioSignal(true);short[] pcm=new short[1600];Arrays.fill(pcm,(short)2000);s.process(pcm,pcm.length);
   assertTrue(Math.abs(pcm[1599])<20);
   for(int i=0;i<10;i++){Arrays.fill(pcm,(short)0);s.process(pcm,pcm.length);}
   assertEquals(0,pcm[1599]);
 }
 @Test public void disabledDoesNotModify(){short[] pcm={100,200,-200};short[] expected=pcm.clone();new AudioSignal(false).process(pcm,pcm.length);assertArrayEquals(expected,pcm);}
 @Test public void whisperConfidenceIsExplicit(){
   VoiceTranscript a=VoiceTranscript.whisper("5 0.91 0.60\n\nOlá");
   assertEquals("Olá",a.text);assertTrue(a.tokenScores);assertFalse(a.uncertain(.75f));
   assertTrue(VoiceTranscript.whisper("0 0 0\n\nOlá").uncertain(.75f));
 }
}
