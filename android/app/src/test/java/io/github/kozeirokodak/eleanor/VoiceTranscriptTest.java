package io.github.kozeirokodak.eleanor;
import org.junit.Test;
import static org.junit.Assert.*;
public class VoiceTranscriptTest{
    @Test public void exactTextAndConfidence()throws Exception{
        VoiceTranscript t=VoiceTranscript.parse("{\"text\":\"bom dia eleonor\",\"result\":[{\"word\":\"bom\",\"conf\":0.95},{\"word\":\"dia\",\"conf\":0.85},{\"word\":\"eleonor\",\"conf\":0.9}]}");
        assertEquals("bom dia eleonor",t.text);assertEquals(.9,t.confidence,.001);assertFalse(t.uncertain(.75f));
    }
    @Test public void lowWordConfidence()throws Exception{
        VoiceTranscript t=VoiceTranscript.parse("{\"text\":\"uma palavra errada\",\"result\":[{\"conf\":1},{\"conf\":1},{\"conf\":0.3}]}");
        assertTrue(t.uncertain(.75f));
    }
    @Test public void noConfidenceNeverTrusted()throws Exception{assertTrue(VoiceTranscript.parse("{\"text\":\"oi\"}").uncertain(.75f));}
    @Test public void invalidConfNotUsed()throws Exception{assertTrue(VoiceTranscript.parse("{\"text\":\"oi\",\"result\":[{\"conf\":3}]}").uncertain(.75f));}
    @Test public void systemConfidenceIsPhraseLevelAndUnknownIsUncertain(){
        VoiceTranscript a=VoiceTranscript.system("bom dia",.9f);
        assertEquals("bom dia",a.text);assertEquals(0,a.words);assertFalse(a.uncertain(.75f));assertTrue(a.label().contains("frase"));
        for(float c:new float[]{-1,Float.NaN,Float.POSITIVE_INFINITY,2,.4f})assertTrue(VoiceTranscript.system("oi",c).uncertain(.75f));
    }
    @Test public void explicitReviewPreferenceAppliesToAllEngines()throws Exception{
        for(VoiceTranscript t:new VoiceTranscript[]{
            VoiceTranscript.parse("{\"text\":\"oi\"}"),
            VoiceTranscript.whisper("oi"),
            VoiceTranscript.system("oi",.77f),
            VoiceTranscript.system("oi",Float.NaN)
        }){
            assertFalse(t.requiresReview(false));assertTrue(t.requiresReview(true));
        }
    }
    @Test public void audioStats(){VoiceTranscript.AudioStats s=new VoiceTranscript.AudioStats();s.add(new short[]{0,32767,-32768,100},4);assertEquals(4,s.samples);assertEquals(2,s.clipped);assertTrue(s.label().contains("50.00%"));}
    @Test public void oldSchemaAndNew()throws Exception{
        ModuleConfig old=ModuleConfig.defaults();assertEquals(1600,old.endSilenceMs);
        org.json.JSONObject d=new org.json.JSONObject(old.data.toString());d.put("min_core",7);d.put("revision",2);
        d.getJSONObject("modules").remove("providers");
        d.getJSONObject("modules").getJSONObject("voice").put("version",2).put("start_silence_ms",5000).put("end_silence_ms",1800).put("confidence_min",.8);
        ModuleConfig next=ModuleConfig.parse(d.toString());assertEquals(1800,next.endSilenceMs);old.validateUpgrade(next);
    }
}
