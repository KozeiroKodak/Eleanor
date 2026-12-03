package io.github.kozeirokodak.eleanor;
import java.util.Locale;
/** Shared, bounded 16 kHz front end. Not a neural denoiser or speaker separator. */
final class AudioSignal {
    private double previous,highpass,noise=120,gain=1;
    private final boolean enabled;
    AudioSignal(boolean enabled){this.enabled=enabled;}
    void process(short[] pcm,int n){
        if(!enabled||n<=0)return;
        double energy=0,peak=0;
        for(int i=0;i<n;i++){
            double v=pcm[i],y=.973*(highpass+v-previous);
            previous=v;highpass=y;
            pcm[i]=(short)Math.max(-32768,Math.min(32767,Math.round(y)));
            energy+=(double)pcm[i]*pcm[i];peak=Math.max(peak,Math.abs((int)pcm[i]));
        }
        double rms=Math.sqrt(energy/n);
        // Learn quiet noise conservatively; never boost silence or saturate the signal.
        if(rms<Math.max(180,noise*1.5))noise=.95*noise+.05*rms;
        double target=rms>Math.max(180,noise*2.5)?Math.min(2.0,Math.max(.75,2500/Math.max(1,rms))):1;
        gain+= (target-gain)*(target<gain?.5:.12);
        double actual=Math.min(gain,30000/Math.max(1,peak));
        for(int i=0;i<n;i++)pcm[i]=(short)Math.round(pcm[i]*actual);
    }
    String label(){return enabled?String.format(Locale.US,"Filtro passa-altas / ganho %.2fx",gain):"DSP desativado";}
}
