package io.github.kozeirokodak.eleanor;
import java.util.Locale;
final class VisionBenchmark {
    final long started,basePss; long last,frames,hits,total,max,peak,first=-1;
    VisionBenchmark(long now,long pss){started=now;basePss=pss;peak=pss;}
    void record(long now,long elapsed,long pss,boolean face){
        last=now;frames++;if(face)hits++;total+=elapsed;max=Math.max(max,elapsed);peak=Math.max(peak,pss);
        if(first<0)first=elapsed;
    }
    String summary(){
        double fps=frames>0?frames*1000d/Math.max(1,last-started):0;
        return String.format(Locale.US,"%.1f FPS efetivos | %d/%d quadros com rosto\nLatência média %.0f ms | máx %d ms | 1º %d ms\nPSS base/pico amostrado %d/%d MiB",fps,hits,frames,frames==0?0:total/(double)frames,max,Math.max(first,0),basePss,peak);
    }
}
