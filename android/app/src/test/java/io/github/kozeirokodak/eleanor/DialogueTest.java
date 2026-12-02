package io.github.kozeirokodak.eleanor;
import org.junit.Test;
import static org.junit.Assert.*;
public class DialogueTest{
    @Test public void nameOnly(){assertEquals("Eleonor está me ouvindo",TranscriptContext.suggest("e leonor está me ouvindo"));assertEquals("amor está me ouvindo",TranscriptContext.suggest("amor está me ouvindo"));assertEquals("quanto custa 200",TranscriptContext.suggest("quanto custa 200"));}
    @Test public void neuralSilence(){NeuralEndpoint g=new NeuralEndpoint(.55f,2000,1600);for(int i=0;i<19;i++)assertFalse(g.add(1600,0));assertTrue(g.add(1600,0));assertFalse(g.hasSpeech());}
    @Test public void neuralSpeechAndPause(){NeuralEndpoint g=new NeuralEndpoint(.55f,5000,1600);assertFalse(g.add(5120,.8f));assertFalse(g.hasSpeech());assertFalse(g.add(5120,.8f));assertTrue(g.hasSpeech());for(int i=0;i<4;i++)assertFalse(g.add(5120,0));assertTrue(g.add(5120,0));}
}
