package io.github.kozeirokodak.eleanor;
import org.junit.Test;
import static org.junit.Assert.*;
public class DeviceProfileTest {
    @Test public void e20(){DeviceProfile p=DeviceProfile.choose(1900,680,8,2,false,false,0,false,true);assertTrue(p.allowed);assertFalse(p.keep);assertEquals(512,p.context);assertEquals(2,p.threads);}
    @Test public void edge(){DeviceProfile p=DeviceProfile.choose(7377,2675,8,4,false,false,0,true,true);assertTrue(p.keep);assertEquals(4,p.threads);assertEquals(2048,p.context);}
    @Test public void thermal(){assertFalse(DeviceProfile.choose(8000,4000,8,4,false,false,4,false,true).allowed);assertFalse(DeviceProfile.choose(8000,4000,8,4,false,false,2,false,true).keep);}
    @Test public void lowRam(){assertFalse(DeviceProfile.choose(2000,500,8,2,false,false,0,true,true).allowed);assertTrue(DeviceProfile.choose(2000,500,8,2,false,false,0,false,true).allowed);}
    @Test public void saverAnd32Bit(){assertFalse(DeviceProfile.choose(8000,4000,8,4,false,true,0,false,true).keep);assertEquals(512,DeviceProfile.choose(8000,4000,8,4,false,false,0,false,false).context);}
    @Test public void oneCore(){assertEquals(1,DeviceProfile.choose(4000,1400,1,1,false,false,0,false,true).threads);}
}
