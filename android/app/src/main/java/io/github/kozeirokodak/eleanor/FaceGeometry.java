package io.github.kozeirokodak.eleanor;
final class FaceGeometry {
    private FaceGeometry(){}
    static int rotation(int sensor,int display,boolean front){return (sensor+(front?display:-display)+360)%360;}
    static float clamp(float x){return Math.max(-1f,Math.min(1f,x));}
    // Both inputs are already in the upright unmirrored camera coordinate system.
    static float x(float normalized,boolean front){return clamp((front?1-2*normalized:2*normalized-1)*1.6f);}
    static float y(float normalized){return clamp((2*normalized-1)*1.6f);}
    static float[] debug(float[] points,boolean front){
        float[] out=points.clone();if(front)for(int i=0;i<out.length;i+=2)out[i]=1-out[i];return out;
    }
}
