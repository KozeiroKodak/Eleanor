package io.github.kozeirokodak.eleanor;
final class DeviceProfile {
    final int threads,batchThreads,context,batch,limit;
    final boolean keep,allowed;
    final long minMiB;
    final String name;
    private DeviceProfile(String name,int t,int bt,int c,int b,int l,boolean keep,boolean allowed,long min){
        this.name=name;threads=t;batchThreads=bt;context=c;batch=b;limit=l;this.keep=keep;this.allowed=allowed;minMiB=min;
    }
    static DeviceProfile choose(long total,long available,int cores,int fastCores,boolean low,boolean saver,int thermal,boolean q8,boolean is64){
        int cpu=Math.max(1,Math.min(8,cores));
        int fast=Math.max(1,Math.min(cpu,fastCores));
        long floor=q8?560:480;
        boolean blocked=low||available<floor||thermal>=4;
        boolean eco=total<3072||available<950||!is64||saver||thermal>=2;
        if(eco||blocked)return new DeviceProfile("Econômico",Math.min(cpu,2),Math.min(cpu,2),512,32,48,false,!blocked,floor);
        boolean ample=total>=6144&&available>=1800&&thermal<2;
        if(ample)return new DeviceProfile("Desempenho",Math.min(6,fast),Math.min(6,cpu),2048,256,128,true,true,floor);
        return new DeviceProfile("Equilibrado",Math.min(4,fast),Math.min(4,cpu),1024,128,96,available>=1250&&total>=4096,true,floor);
    }
    static DeviceProfile chooseQwen(long total,long available,int cores,int fastCores,boolean low,boolean saver,int thermal,boolean is64){
        int cpu=Math.max(1,Math.min(8,cores)), fast=Math.max(1,Math.min(cpu,fastCores));
        long floor=1600;
        // Conservative cache only on ample 64-bit devices. The speech path releases it before STT.
        boolean blocked=low||total<3072||available<floor||thermal>=4||!is64;
        if(blocked||saver||thermal>=2||available<1900)
            return new DeviceProfile("Qwen econômico",Math.min(cpu,2),Math.min(cpu,2),512,32,64,false,!blocked,floor);
        if(total>=6144&&available>=2400)
            return new DeviceProfile("Qwen desempenho",Math.min(fast,4),Math.min(cpu,6),2048,128,128,available>=2600,true,floor);
        return new DeviceProfile("Qwen equilibrado",Math.min(fast,4),Math.min(cpu,4),1024,64,96,false,true,floor);
    }
    DeviceProfile constrained(RuntimeSpec s,boolean qwen){
        int ctx=Math.min(context,s.context);
        return new DeviceProfile(name,Math.min(threads,s.threads),Math.min(batchThreads,s.batchThreads),ctx,Math.min(batch,s.batch),Math.min(limit,s.output),keep&&(qwen?s.qwenCacheMs:s.gemmaCacheMs)>0,allowed,minMiB);
    }
    DeviceProfile withKeep(boolean value){return new DeviceProfile(name,threads,batchThreads,context,batch,limit,value&&allowed,allowed,minMiB);}
    String label(){return name+" | "+threads+"/"+batchThreads+" threads | "+context+" contexto | "+batch+" batch | "+limit+" saída"+(keep?" | cache":" | descarrega");}
}
