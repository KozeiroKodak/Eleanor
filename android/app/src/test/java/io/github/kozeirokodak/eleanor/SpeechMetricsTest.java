package io.github.kozeirokodak.eleanor;

import org.junit.Test;
import static org.junit.Assert.*;

public class SpeechMetricsTest {
    @Test public void accentsCaseAndPunctuationNormalize(){
        SpeechMetrics.Result r=SpeechMetrics.compare("Eleonor, está me ouvindo?","eleonor esta me ouvindo");
        assertEquals(0,r.wordErrors);assertEquals(0,r.characterErrors);assertEquals(0d,r.wer,0d);assertEquals(0d,r.cer,0d);
    }
    @Test public void substitutionsInsertionsAndDeletionsCount(){
        SpeechMetrics.Result r=SpeechMetrics.compare("um dois três","um quatro três agora");
        assertEquals(2,r.wordErrors);assertEquals(3,r.referenceWords);assertEquals(2d/3d,r.wer,1e-9);
    }
    @Test public void unicodeCharactersAreComparedByCodePoint(){
        SpeechMetrics.Result r=SpeechMetrics.compare("ação","asa");
        assertEquals(1,r.wordErrors);assertTrue(r.referenceCharacters>0);assertTrue(r.characterErrors>0);
    }
    @Test public void strictPreservesAccentErrors(){
        assertEquals(0,SpeechMetrics.compare("avó","avô").wordErrors);
        assertEquals(1,SpeechMetrics.compareStrict("avó","avô").wordErrors);
        assertEquals(0,SpeechMetrics.compareStrict("AÇÃO","ação").wordErrors);
    }
}
