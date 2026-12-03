package io.github.kozeirokodak.eleanor;

/** Shared microphone arbitration policy; independent of recognizer and Android framework. */
final class CapturePolicy {
    static final String BLOCKED="Microfone silenciado pelo Android";
    static final String SERVICE_BUSY="Microfone indisponível no serviço de voz";
    static final long GRACE_MS=1500;
    static final int MAX_RETRIES=2;
    enum Decision { ACCEPT, WAIT, ABORT }
    private long silencedSince=-1;
    private boolean accepted;
    Decision inspect(boolean silenced,long now){
        if(!silenced){silencedSince=-1;return Decision.ACCEPT;}
        // Do not transmit a partial utterance after the OS silences a live capture.
        if(accepted)return Decision.ABORT;
        if(silencedSince<0)silencedSince=now;
        return now-silencedSince>=GRACE_MS?Decision.ABORT:Decision.WAIT;
    }
    void accepted(){accepted=true;}
    static boolean recoverable(String detail){
        return detail!=null&&(detail.contains(BLOCKED)||detail.contains(SERVICE_BUSY));
    }
    static boolean retry(boolean automatic,boolean compatible,int previous,String detail){
        return automatic&&compatible&&previous<MAX_RETRIES&&recoverable(detail);
    }
}
