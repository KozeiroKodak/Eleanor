package io.github.kozeirokodak.eleanor;

import java.util.Arrays;
import java.util.concurrent.Callable;
import java.util.function.BooleanSupplier;

/** Pure routing boundary: OFF must not even invoke the remote supplier. */
final class OnlineMode {
    static final String KEY="eleonor.online", PROVIDER="eleonor.provider";
    static final String[] PROVIDERS={"auto","openrouter","gemini","groq","perplexity"};
    private static volatile String lastError="";
    static String lastError(){return lastError;}
    static void clearError(){lastError="";}
    static String provider(String value){return Arrays.asList(PROVIDERS).contains(value)?value:"auto";}
    static <T> T attempt(BooleanSupplier enabled,BooleanSupplier ready,BooleanSupplier cancelled,Callable<T> remote){
        if(cancelled.getAsBoolean()||!enabled.getAsBoolean())return null;
        try{
            if(!ready.getAsBoolean()||cancelled.getAsBoolean()||!enabled.getAsBoolean())return null;
            T value=remote.call();
            return cancelled.getAsBoolean()||!enabled.getAsBoolean()?null:value;
        }catch(Exception unavailable){lastError=unavailable.getClass().getSimpleName();return null;}
    }
}
