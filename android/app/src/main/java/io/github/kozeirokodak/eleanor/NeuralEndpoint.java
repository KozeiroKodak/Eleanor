package io.github.kozeirokodak.eleanor;
// Window scores at 320 ms intervals. Keep capture pre-roll in the caller's PCM buffer.
final class NeuralEndpoint {
    private final int startLimit,endLimit;
    private final float threshold;
    private int elapsed,lastSpeech,positive;
    private boolean started;
    NeuralEndpoint(float threshold,int startMs,int endMs){this.threshold=threshold;startLimit=startMs*16;endLimit=endMs*16;}
    boolean add(int samples,float score){
        elapsed+=samples;
        if(score>=0){
            if(score>=threshold){positive++;if(positive>=2)started=true;if(started)lastSpeech=elapsed;}
            else positive=0;
        }
        return started?elapsed-lastSpeech>=endLimit:elapsed>=startLimit;
    }
    boolean hasSpeech(){return started;}
}
