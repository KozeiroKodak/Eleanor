package io.github.kozeirokodak.eleanor;
import org.junit.Test;
import static org.junit.Assert.*;
public class VisionPerformanceTest {
 @Test public void cadences(){VisionPerformance p=VisionPerformance.defaults();
  assertEquals(60,p.fps(false,false));assertEquals(30,p.fps(true,false));assertEquals(30,p.fps(false,true));
  assertEquals(500,p.interval(200,false,false,false,false));assertEquals(200,p.interval(200,true,false,false,false));assertEquals(333,p.interval(200,true,true,false,false));assertEquals(1000,p.interval(200,true,false,true,false));
  assertEquals(1000,p.interval(200,true,false,false,true));assertEquals(1500,p.interval(1500,true,false,false,false));
 }
 @Test public void smoothingAndRotation(){
  float a=VisionPerformance.interpolation(.24f,20);assertEquals(.24f,1-(1-a)*(1-a),.0001f);
  assertTrue(VisionPerformance.sizeScore(480,360,480)<VisionPerformance.sizeScore(640,480,480));
  assertTrue(VisionPerformance.sizeScore(480,360,480)<VisionPerformance.sizeScore(320,240,480));
  for(int rot:new int[]{0,90,180,270}){boolean[] seen=new boolean[6];for(int y=0;y<2;y++)for(int x=0;x<3;x++){int i=VisionPerformance.rotatedIndex(x,y,3,2,rot);assertFalse(seen[i]);seen[i]=true;}}
  assertEquals(1,VisionPerformance.rotatedIndex(0,0,3,2,90));assertEquals(4,VisionPerformance.rotatedIndex(0,0,3,2,270));
 }
}
