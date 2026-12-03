package io.github.kozeirokodak.eleanor;
import org.json.*;
import java.util.*;
final class RuntimeSpec{
    final int threads,batchThreads,context,batch,output,qwenCacheMs,gemmaCacheMs;
    final String sessionMode;final int reserveMiB,compactTokens;
    RuntimeSpec(JSONObject o)throws JSONException{
        String[] keys={"version","threads_max","batch_threads_max","context_max","batch_max","output_max","qwen_cache_ms","gemma_cache_ms"};
        if(o.length()!=keys.length+(o.has("session")?1:0))throw new JSONException("Campos runtime inválidos");
        if(o.has("session")){
            number(o,"version",2,2100000000);JSONObject a=o.getJSONObject("session");
            if(a.length()!=3||!a.has("mode")||!a.has("reserve_mib")||!a.has("compact_tokens"))throw new JSONException("Sessão inválida");
            sessionMode=a.getString("mode");if(!Arrays.asList("economy","adaptive","continuous").contains(sessionMode))throw new JSONException("Modo inválido");
            reserveMiB=number(a,"reserve_mib",700,2400);compactTokens=number(a,"compact_tokens",16,64);
        }else{sessionMode="adaptive";reserveMiB=1200;compactTokens=32;}
        for(String key:keys)if(!o.has(key))throw new JSONException("Campo runtime ausente");
        number(o,"version",0,2100000000);
        threads=number(o,"threads_max",1,6);batchThreads=number(o,"batch_threads_max",1,6);
        context=number(o,"context_max",512,2048);if(context!=512&&context!=1024&&context!=2048)throw new JSONException("Contexto inválido");
        batch=number(o,"batch_max",32,256);if(batch!=32&&batch!=64&&batch!=128&&batch!=256)throw new JSONException("Batch inválido");
        output=number(o,"output_max",16,128);qwenCacheMs=number(o,"qwen_cache_ms",0,15000);gemmaCacheMs=number(o,"gemma_cache_ms",0,45000);
    }
    static RuntimeSpec defaults(){try{return new RuntimeSpec(new JSONObject("{\"version\":0,\"threads_max\":6,\"batch_threads_max\":6,\"context_max\":2048,\"batch_max\":256,\"output_max\":128,\"qwen_cache_ms\":15000,\"gemma_cache_ms\":45000}"));}catch(JSONException e){throw new IllegalStateException(e);}}
    private static int number(JSONObject o,String k,int min,int max)throws JSONException{
        Object x=o.get(k);if(!(x instanceof Integer||x instanceof Long))throw new JSONException("Inteiro runtime inválido");
        long n=((Number)x).longValue();if(n<min||n>max)throw new JSONException("Limite runtime "+k);return (int)n;
    }
}