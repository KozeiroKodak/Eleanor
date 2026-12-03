package io.github.kozeirokodak.eleanor;
import android.media.AudioRecord;
import android.media.AudioRecordingConfiguration;
import android.os.SystemClock;
import java.io.IOException;
import java.util.Arrays;

/** Common PCM boundary for local speech engines; never infer from OS-silenced frames. */
final class CaptureInput {
    private final CapturePolicy policy=new CapturePolicy();
    int read(AudioRecord audio,short[] pcm,int count)throws IOException{
        int n=audio.read(pcm,0,count);
        if(n<0)return n;
        AudioRecordingConfiguration config=null;
        try{config=audio.getActiveRecordingConfiguration();}catch(RuntimeException ignored){}
        if(config==null){if(n>0)policy.accepted();return n;}
        CapturePolicy.Decision d=policy.inspect(config.isClientSilenced(),SystemClock.elapsedRealtime());
        if(d==CapturePolicy.Decision.ACCEPT){if(n>0)policy.accepted();return n;}
        Arrays.fill(pcm,0,Math.max(0,n),(short)0);
        if(d==CapturePolicy.Decision.ABORT)throw new IOException(CapturePolicy.BLOCKED+" — outro aplicativo pode estar captando áudio. Use somente áudio interno no gravador ou tente novamente.");
        if(n==0)SystemClock.sleep(20);
        return 0;
    }
}
