package io.github.kozeirokodak.eleanor;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.BatteryManager;
import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.util.*;

/**
 * Provedores concretos de SystemToolRegistry (MTP-056).
 * Leituras diretas em Android: identidade (PackageInfo, core = versionCode, como em ModuleStore), memoria, rede e bateria.
 * Modulos, motores, conectores e OTA vem de fontes injetadas pela camada de app, para nao depender de APIs ainda nao verificadas.
 */
final class SystemToolProviders {
    private SystemToolProviders() {}

    /** Fonte injetada. Retorna null se ainda nao carregada. Chaves 'configured' e 'operational' sao booleanas. */
    interface Source {
        Map<String,Object> read();
    }

    static Map<String,SystemToolRegistry.Provider> build(final Context c, final Source modules, final Source engines,
                                                          final Source integrations, final Source ota) {
        Map<String,SystemToolRegistry.Provider> m = new HashMap<>();
        m.put(SystemToolRegistry.IDENTITY, t -> identity(c));
        m.put(SystemToolRegistry.MEMORY, t -> memory(c));
        m.put(SystemToolRegistry.NETWORK, t -> network(c));
        m.put(SystemToolRegistry.BATTERY, t -> battery(c));
        m.put(SystemToolRegistry.MODULES, t -> fromSource(t, modules));
        m.put(SystemToolRegistry.ENGINES, t -> fromSource(t, engines));
        m.put(SystemToolRegistry.INTEGRATIONS, t -> fromSource(t, integrations));
        m.put(SystemToolRegistry.OTA, t -> fromSource(t, ota));
        return m;
    }

    static SystemToolRegistry.Result identity(Context c) throws Exception {
        PackageInfo p = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
        Map<String,Object> d = new HashMap<>();
        d.put("version_name", p.versionName);
        d.put("version_code", p.getLongVersionCode());
        d.put("core", p.getLongVersionCode());
        return new SystemToolRegistry.Result(SystemToolRegistry.IDENTITY, SystemToolRegistry.State.OPERATIONAL, d, "installed");
    }

    static SystemToolRegistry.Result memory(Context c) {
        ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        Map<String,Object> d = new HashMap<>();
        d.put("device_available_mib", mi.availMem / 1048576L);
        d.put("device_low_memory", mi.lowMemory);
        d.put("process_rss_mib", processRssMib());
        return new SystemToolRegistry.Result(SystemToolRegistry.MEMORY, SystemToolRegistry.State.OPERATIONAL, d, "runtime");
    }

    static long processRssMib() {
        try (BufferedReader r = new BufferedReader(new FileReader("/proc/self/status"))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (line.startsWith("VmRSS:")) return Long.parseLong(line.replaceAll("\\D", "")) / 1024L;
            }
        } catch (IOException | NumberFormatException e) {
            return -1L;
        }
        return -1L;
    }

    /** Requer permissao ACCESS_NETWORK_STATE; verificar no manifesto antes de integrar. */
    static SystemToolRegistry.Result network(Context c) {
        ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        Network n = cm.getActiveNetwork();
        NetworkCapabilities caps = n == null ? null : cm.getNetworkCapabilities(n);
        boolean internet = caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        Map<String,Object> d = new HashMap<>();
        d.put("internet", internet);
        d.put("wifi", caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI));
        d.put("cellular", caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR));
        return new SystemToolRegistry.Result(SystemToolRegistry.NETWORK,
                internet ? SystemToolRegistry.State.OPERATIONAL : SystemToolRegistry.State.UNAVAILABLE, d,
                internet ? "connected" : "offline");
    }

    static SystemToolRegistry.Result battery(Context c) {
        Intent i = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (i == null) return new SystemToolRegistry.Result(SystemToolRegistry.BATTERY, SystemToolRegistry.State.UNKNOWN, null, "no_battery_intent");
        int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        int status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        Map<String,Object> d = new HashMap<>();
        d.put("percent", scale > 0 && level >= 0 ? level * 100 / scale : -1);
        d.put("charging", status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL);
        return new SystemToolRegistry.Result(SystemToolRegistry.BATTERY,
                level >= 0 ? SystemToolRegistry.State.OPERATIONAL : SystemToolRegistry.State.UNKNOWN, d, "sticky_intent");
    }

    /** Fonte injetada: null => ainda nao carregada (UNKNOWN); configured=false => UNAVAILABLE; configured e nao operacional => CONFIGURED. */
    static SystemToolRegistry.Result fromSource(String tool, Source s) {
        if (s == null) return new SystemToolRegistry.Result(tool, SystemToolRegistry.State.UNAVAILABLE, null, "source_missing");
        Map<String,Object> d = s.read();
        if (d == null) return new SystemToolRegistry.Result(tool, SystemToolRegistry.State.UNKNOWN, null, "not_loaded");
        boolean configured = Boolean.TRUE.equals(d.get("configured"));
        boolean operational = Boolean.TRUE.equals(d.get("operational"));
        SystemToolRegistry.State st = operational ? SystemToolRegistry.State.OPERATIONAL
                : (configured ? SystemToolRegistry.State.CONFIGURED : SystemToolRegistry.State.UNAVAILABLE);
        String reason = operational ? "operational" : (configured ? "configured_not_running" : "not_configured");
        return new SystemToolRegistry.Result(tool, st, d, reason);
    }
}
