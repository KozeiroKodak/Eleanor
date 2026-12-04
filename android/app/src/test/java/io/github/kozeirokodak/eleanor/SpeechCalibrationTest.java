package io.github.kozeirokodak.eleanor;
import org.junit.Test;import static org.junit.Assert.*;
public class SpeechCalibrationTest {
    private SpeechCalibration.Sample sample(int count,int errors,long ms,String reference){SpeechCalibration.Sample s=new SpeechCalibration.Sample();for(int i=0;i<count;i++)s.add(reference,true,errors,10,ms);return s;}
    @Test public void requiresMatchedCorpusAndEnoughTrials(){assertTrue(SpeechCalibration.improves(sample(30,1,100,"a"),sample(30,2,110,"a")));assertFalse(SpeechCalibration.improves(sample(29,1,100,"a"),sample(29,2,110,"a")));assertFalse(SpeechCalibration.improves(sample(30,1,100,"b"),sample(30,2,110,"a")));assertFalse(SpeechCalibration.improves(sample(30,1,120,"a"),sample(30,2,110,"a")));}
    @Test public void cannotPromoteWithMissingTranscriptionOrUncalibratedBaseline(){SpeechCalibration.Sample s=sample(30,1,100,"a");s.add("a",false,0,0,0);assertFalse(SpeechCalibration.improves(s,sample(31,2,110,"a")));assertFalse(SpeechCalibration.improves(sample(30,0,100,"a"),sample(30,0,110,"a")));}
}
