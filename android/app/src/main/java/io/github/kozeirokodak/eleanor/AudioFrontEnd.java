package io.github.kozeirokodak.eleanor;
import android.media.AudioRecord;
import android.media.audiofx.AcousticEchoCanceler;
import android.media.audiofx.NoiseSuppressor;
import android.media.audiofx.AudioEffect;

final class AudioFrontEnd implements AutoCloseable {
    private AcousticEchoCanceler echo;
    private NoiseSuppressor noise;
    private boolean aec,ns;
    AudioFrontEnd(AudioRecord record,boolean enabled){
        if(!enabled)return;
        int session=record.getAudioSessionId();
        try{if(AcousticEchoCanceler.isAvailable()){echo=AcousticEchoCanceler.create(session);if(echo!=null){echo.setEnabled(true);aec=echo.getEnabled();}}}catch(RuntimeException ignored){}
        try{if(NoiseSuppressor.isAvailable()){noise=NoiseSuppressor.create(session);if(noise!=null){noise.setEnabled(true);ns=noise.getEnabled();}}}catch(RuntimeException ignored){}
    }
    boolean echoEnabled(){return aec;}
    String label(){return "AEC "+(aec?"ativo":"não ativo")+" | NS "+(ns?"ativo":"não ativo");}
    @Override public void close(){release(echo);release(noise);}
    private static void release(AudioEffect effect){if(effect!=null)try{effect.release();}catch(RuntimeException ignored){}}
}
