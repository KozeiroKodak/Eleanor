package io.github.kozeirokodak.eleanor;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.Arrays;
public class TranscriptContextTest{
    @Test public void hearingChecksAreDirectAndDoNotAssumeThirdPartyIdentity(){
        for(String q:new String[]{"Eleonor, está me ouvindo?","Eleonor, can you hear me?","Are you listening?","você está me escutando?","tu me ouve","consegue me ouvir?","Leonardo está me ouvindo?","Eleonor, João está me ouvindo?"}){
            boolean expected=!q.startsWith("Leonardo")&&!q.contains("João");
            assertEquals(q,expected,TranscriptContext.hearingCheck(q));
        }
    }
    @Test public void alternativesKeepActualNamesAndConfidence(){
        String s=TranscriptContext.alternatives(Arrays.asList("Leonardo está me ouvindo","Eleonor está me ouvindo","Leonardo está me ouvindo"),new float[]{.8f,.6f,.5f});
        assertTrue(s.contains("Eleonor está me ouvindo (60%)"));
        assertEquals("Leonardo está me ouvindo",TranscriptContext.suggest("Leonardo está me ouvindo"));
        assertEquals("Eleonor está me ouvindo",TranscriptContext.suggest("Eleanor está me ouvindo"));
        assertEquals("",TranscriptContext.alternatives(Arrays.asList("oi","oi"),null));
    }
}
