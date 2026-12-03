package io.github.kozeirokodak.eleanor;

/** Pure policy: independent render cadence and detector cadence. No hardware assumptions. */
final class VisionPerformance {
    final int eyesFps,reducedFps,idleMs,voiceMs,busyMs,captureFps,cameraWidth,metricsMs;
    VisionPerformance(int eyes,int reduced,int idle,int voice,int busy,int capture,int width,int metrics){
        eyesFps=eyes;reducedFps=reduced;idleMs=idle;voiceMs=voice;busyMs=busy;captureFps=capture;cameraWidth=width;metricsMs=metrics;
    }
    static VisionPerformance defaults(){return new VisionPerformance(60,30,500,333,1000,15,480,1000);}
    int fps(boolean thinking,boolean constrained){return thinking||constrained?reducedFps:eyesFps;}
    int interval(int trackingMs,boolean face,boolean voice,boolean thinking,boolean constrained){
        if(thinking||constrained)return Math.max(trackingMs,busyMs);
        if(voice)return Math.max(trackingMs,voiceMs);
        return face?trackingMs:Math.max(trackingMs,idleMs);
    }
    static float interpolation(float base,float elapsedMs){
        // Preserve the original 40 ms smoothing response at any frame rate.
        return (float)(1-Math.pow(1-base,Math.min(200,Math.max(0,elapsedMs))/40d));
    }
    static long sizeScore(int w,int h,int width){
        int longer=Math.max(w,h),shorter=Math.min(w,h);
        long target=(long)width*width*3/4;
        // ML Kit recommends at least 480x360; choose closest supported 4:3 format.
        return Math.abs((long)w*h-target)+Math.abs(3L*longer-4L*shorter)*100
            +(longer<480||shorter<360?100000000L:0)+(longer>1280||shorter>960?10000000L:0);
    }
    static int rotatedIndex(int x,int y,int w,int h,int rotation){
        switch(rotation){case 90:return x*h+h-1-y;case 180:return (h-1-y)*w+w-1-x;case 270:return (w-1-x)*h+y;default:return y*w+x;}
    }
}
