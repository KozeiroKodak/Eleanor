package io.github.kozeirokodak.eleanor;
import org.junit.Test;import static org.junit.Assert.*;
public class EvidenceSourcePolicyTest {
 private static final String SHA="0123456789abcdef0123456789abcdef01234567";
 @Test public void permitsOnlyPinnedAllowlistedMarkdown(){
   String prefix="https://raw.githubusercontent.com/ggml-org/whisper.cpp/"+SHA+"/";
   assertEquals(prefix+"README.md",EvidenceSourcePolicy.canonical("https://github.com/ggml-org/whisper.cpp/blob/"+SHA+"/README.md"));
   assertEquals(prefix+"README.md",EvidenceSourcePolicy.canonical(prefix+"README.md"));
   assertEquals("",EvidenceSourcePolicy.canonical("https://github.com/ggml-org/whisper.cpp/blob/main/README.md"));
   assertEquals("",EvidenceSourcePolicy.canonical("https://github.com/unknown/repo/blob/"+SHA+"/README.md"));
   assertEquals("",EvidenceSourcePolicy.canonical(prefix+"docs/../README.md"));
   assertEquals("",EvidenceSourcePolicy.canonical(prefix+"README.md?x=1"));
   assertEquals("",EvidenceSourcePolicy.canonical(prefix+"docs/%2e%2e/README.md"));
   assertEquals("",EvidenceSourcePolicy.canonical(prefix+"src/main.cpp"));
 }
 @Test public void captureArbitrationIsUnavailableNotWrongTranscript(){assertEquals(SpeechFailure.UNAVAILABLE,CaptureAvailability.failure("IllegalStateException: "+CaptureAvailability.MESSAGE));assertEquals(SpeechFailure.TECHNICAL,CaptureAvailability.failure("Other failure"));}
}
