package io.github.kozeirokodak.eleanor;
import android.media.AudioRecord;
import android.media.AudioRecordingConfiguration;
/** Android 10+ public API; diagnose OS capture arbitration, never bypass it. */
final class CaptureAvailability {
    static final String MESSAGE="Microfone silenciado pelo Android durante captura concorrente.";
    private CaptureAvailability(){}
    static boolean silenced(AudioRecord record){
        try{AudioRecordingConfiguration cfg=record.getActiveRecordingConfiguration();return cfg!=null&&cfg.isClientSilenced();}
        catch(RuntimeException e){return false;}
    }
    static SpeechFailure failure(String error){return error!=null&&error.contains(MESSAGE)?SpeechFailure.UNAVAILABLE:SpeechFailure.TECHNICAL;}
}
