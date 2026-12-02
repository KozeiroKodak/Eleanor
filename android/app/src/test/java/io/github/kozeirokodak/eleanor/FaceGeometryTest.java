package io.github.kozeirokodak.eleanor;
import org.junit.Test;
import static org.junit.Assert.*;
public class FaceGeometryTest{
    @Test public void rotate(){assertEquals(90,FaceGeometry.rotation(90,0,false));assertEquals(0,FaceGeometry.rotation(90,90,false));assertEquals(0,FaceGeometry.rotation(270,90,true));}
    @Test public void mirror(){assertTrue(FaceGeometry.x(.25f,true)>0);assertTrue(FaceGeometry.x(.25f,false)<0);assertEquals(0,FaceGeometry.x(.5f,true),.001f);}
    @Test public void clamp(){assertEquals(1,FaceGeometry.x(1,false),.001f);assertEquals(-1,FaceGeometry.y(0),.001f);}
    @Test public void noMutation(){float[] p={.2f,.3f};float[] q=FaceGeometry.debug(p,true);assertEquals(.2f,p[0],.001f);assertEquals(.8f,q[0],.001f);}
    @Test public void benchmark(){VisionBenchmark b=new VisionBenchmark(1000,80);b.record(1200,100,90,true);b.record(1400,150,95,false);assertTrue(b.summary().contains("1/2"));assertTrue(b.summary().contains("125 ms"));assertTrue(b.summary().contains("80/95"));}
}
