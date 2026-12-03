package io.github.kozeirokodak.eleanor;
import android.app.ActivityManager;
import android.content.Context;
import android.os.PowerManager;
import android.os.Process;
import java.io.*;
import java.util.ArrayList;
final class DeviceStats {
    static int cores(){return Math.max(1,Runtime.getRuntime().availableProcessors());}
    private static final int FAST=detectFastCores();
    static int fastCores(){return FAST;}
    private static int detectFastCores(){
        int n=cores();ArrayList<Long> freqs=new ArrayList<>();long max=0;
        for(int i=0;i<n;i++){
            try(BufferedReader r=new BufferedReader(new FileReader("/sys/devices/system/cpu/cpu"+i+"/cpufreq/cpuinfo_max_freq"))){
                long v=Long.parseLong(r.readLine().trim());freqs.add(v);max=Math.max(max,v);
            }catch(Exception ignored){}
        }
        if(freqs.size()!=n||max<=0)return Math.min(n,4);
        int fast=0;for(long v:freqs)if(v>=max*0.85)fast++;
        return Math.max(1,fast);
    }
    static boolean retain(Context c,RuntimeSpec cfg,long extra){return retain(c,cfg,cfg.sessionMode,extra);}
    static boolean retain(Context c,RuntimeSpec cfg,String mode,long extra){
        ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();
        ((ActivityManager)c.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(m);
        PowerManager p=(PowerManager)c.getSystemService(Context.POWER_SERVICE);
        return SessionPolicy.retain(mode,m.availMem/1048576,m.lowMemory,p.getCurrentThermalStatus(),p.isPowerSaveMode(),Math.max(cfg.reserveMiB,extra));
    }
    static int slots(Context c,RuntimeSpec cfg,String mode,File file){
        ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();((ActivityManager)c.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(m);
        PowerManager p=(PowerManager)c.getSystemService(Context.POWER_SERVICE);
        return SessionPolicy.slots(mode,m.totalMem/1048576,m.availMem/1048576,m.lowMemory,p.getCurrentThermalStatus(),p.isPowerSaveMode(),cfg.reserveMiB,file.length()/1048576,NativeEngine.isResident(file.getAbsolutePath()));
    }
    static DeviceProfile profile(Context c,Models.Quant model){return profile(c,model,0,1200);}
    static DeviceProfile profile(Context c,Models.Quant model,long residentMiB,long reserve){
        ActivityManager a=(ActivityManager)c.getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();a.getMemoryInfo(m);
        PowerManager p=(PowerManager)c.getSystemService(Context.POWER_SERVICE);
        long available=SessionPolicy.effectiveAvailable(m.availMem/1048576,residentMiB,reserve,m.lowMemory,p.getCurrentThermalStatus());
        if(model.qwen())return DeviceProfile.chooseQwen(m.totalMem/1048576,available,cores(),fastCores(),m.lowMemory,p.isPowerSaveMode(),p.getCurrentThermalStatus(),Process.is64Bit());
        return DeviceProfile.choose(m.totalMem/1048576,available,cores(),fastCores(),m.lowMemory,p.isPowerSaveMode(),p.getCurrentThermalStatus(),model.heavy(),Process.is64Bit());
    }
}
