package io.github.kozeirokodak.eleanor;
// Energy-based endpoint, not neural VAD. Sample counts are independent of scheduling.
final class SpeechGate {
    private final double floor;
    private final int startLimit,endLimit;
    private int total,quiet,voiced;
    private boolean started;
    private double noise;
    SpeechGate(float db,int startMs,int endMs){
        floor=32768.0*Math.pow(10,db/20.0);
        startLimit=startMs*16;endLimit=endMs*16;
    }
    boolean add(short[] a,int n){
        double sum=0;for(int i=0;i<n;i++)sum+=(double)a[i]*a[i];
        total+=n;
        double rms=n>0?Math.sqrt(sum/n):0;
        if(!started&&rms<floor)noise=noise==0?rms:noise*.9+rms*.1;
        double threshold=Math.max(floor,Math.min(floor*2.5,noise*2.2));
        if(n>0&&rms>=threshold){voiced+=n;quiet=0;if(voiced>=3200)started=true;}
        else {quiet+=n;if(!started&&quiet>=3200)voiced=0;}
        return started?quiet>=endLimit:total>=startLimit;
    }
    boolean hasSpeech(){return started;}
}
