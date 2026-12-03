package io.github.kozeirokodak.eleanor;
import java.util.Locale;
final class VisionBenchmark {
    final long started,basePss; long last,frames,hits,total,max,peak,first=-1;
    private long window,windowFrames,windowHits,windowLatency,windowMax;
    VisionBenchmark(long now,long pss){started=now;window=now;basePss=pss;peak=pss;}
    void record(long now,long elapsed,long pss,boolean face){
        last=now;frames++;if(face)hits++;total+=elapsed;max=Math.max(max,elapsed);peak=Math.max(peak,pss);
        windowFrames++;if(face)windowHits++;windowLatency+=elapsed;windowMax=Math.max(windowMax,elapsed);
        if(first<0)first=elapsed;
    }
    String summaryNative(){return summary(false);}
    String summary(){return summary(true);}
    private String summary(boolean measured){
        long duration=last-window;
        double fps=duration>=1000?windowFrames*1000d/duration:0;
        String rate=duration>=1000?String.format(Locale.US,"%.1f FPS recentes",fps):"FPS: amostrando";
        String delay=measured?String.format(Locale.US,"Latência média %.0f ms | máx %d ms | 1º %d ms",windowFrames==0?0:windowLatency/(double)windowFrames,windowMax,Math.max(first,0)):"Latência do detector nativo não mensurada";
        String result=String.format(Locale.US,"%s | %d/%d quadros com rosto\n%s\nPSS do app base/pico amostrado %d/%d MiB",rate,windowHits,windowFrames,delay,basePss,peak);
        if(duration>=1000){window=last;windowFrames=windowHits=windowLatency=windowMax=0;}
        return result;
    }
}
