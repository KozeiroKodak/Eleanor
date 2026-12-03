package io.github.kozeirokodak.eleanor;
import org.junit.Test;
import static org.junit.Assert.*;
public class CapturePolicyTest {
    @Test public void initialConflictCanRecoverWithoutSubmittingMutedFrames(){
        CapturePolicy p=new CapturePolicy();
        assertEquals(CapturePolicy.Decision.WAIT,p.inspect(true,0));
        assertEquals(CapturePolicy.Decision.WAIT,p.inspect(true,1000));
        assertEquals(CapturePolicy.Decision.ACCEPT,p.inspect(false,1100));
        p.accepted();
        assertEquals(CapturePolicy.Decision.ABORT,p.inspect(true,1200));
    }
    @Test public void persistentBlockAborts(){
        CapturePolicy p=new CapturePolicy();
        assertEquals(CapturePolicy.Decision.WAIT,p.inspect(true,10));
        assertEquals(CapturePolicy.Decision.ABORT,p.inspect(true,1510));
    }
    @Test public void boundedRecoveryOnlyInOptInAutomaticMode(){
        String detail="Audição: IOException: "+CapturePolicy.BLOCKED;
        assertTrue(CapturePolicy.retry(true,true,0,detail));
        assertTrue(CapturePolicy.retry(true,true,1,detail));
        assertFalse(CapturePolicy.retry(true,true,2,detail));
        assertFalse(CapturePolicy.retry(false,true,0,detail));
        assertFalse(CapturePolicy.retry(true,false,0,detail));
        assertFalse(CapturePolicy.retry(true,true,0,"Erro de rede"));
        assertTrue(CapturePolicy.retry(true,true,0,CapturePolicy.SERVICE_BUSY));
    }
}
