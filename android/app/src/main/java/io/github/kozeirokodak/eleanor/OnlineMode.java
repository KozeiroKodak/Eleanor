package io.github.kozeirokodak.eleanor;

import java.util.Arrays;
import java.util.concurrent.Callable;
import java.util.function.BooleanSupplier;

/** Pure routing boundary: OFF must not even invoke the remote supplier. */
final class OnlineMode {
    static final String KEY="eleonor.online", PROVIDER="eleonor.provider";
    static final String[] PROVIDERS={"auto","openrouter","gemini","groq","perplexity"};
    static final String DISABLED="disabled", CANCELLED="cancelled", AUTH="auth", CONNECTIVITY="connectivity", UPSTREAM="provider", INVALID="invalid", ROUTING="routing";
    private static volatile String lastError="";
    static String lastError(){return lastError;}
    static void clearError(){lastError="";}
    static void note(String code){lastError=code==null?"":code;}
    static String classify(Throwable e){
        if(e==null)return UPSTREAM;
        String m=e.getMessage()==null?"":e.getMessage().toLowerCase(java.util.Locale.ROOT);
        String n=e.getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT);
        if(m.contains("401")||m.contains("403")||m.contains("auth")||m.contains("sess")||m.contains("jwt")||m.contains("owner"))return AUTH;
        if(n.contains("unknownhost")||n.contains("socket")||n.contains("connect")||m.contains("timeout")||m.contains("network")||m.contains("internet")||m.contains("wifi")||m.contains("connect"))return CONNECTIVITY;
        if(m.contains("429")||m.contains("503")||m.contains("502")||m.contains("unavailable")||m.contains("setup"))return UPSTREAM;
        if(m.contains("invalid")||m.contains("422")||m.contains("no text")||m.contains("vazia")||m.contains("empty"))return INVALID;
        return UPSTREAM;
    }
    static String describe(String code){
        if(AUTH.equals(code))return "autenticação: sessão ausente ou rejeitada.";
        if(CONNECTIVITY.equals(code))return "conectividade: sem internet validada em Wi-Fi ou dados móveis.";
        if(ROUTING.equals(code))return "roteamento: a pergunta não foi aceita para envio online.";
        if(UPSTREAM.equals(code))return "provedor indisponível.";
        if(INVALID.equals(code))return "resposta inválida ou vazia do provedor.";
        if(CANCELLED.equals(code))return "cancelado.";
        if(DISABLED.equals(code))return "motor online desligado.";
        return code==null||code.isEmpty()?"motivo não classificado.":code;
    }
    static String fallbackNotice(String reason){
        String why=reason==null||reason.trim().isEmpty()?describe(lastError()):reason.trim();
        return "Fallback explícito: o motor online não respondeu.\nMotivo: "+why+"\nA resposta a seguir vem do motor local e não foi verificada online.";
    }
    static String provider(String value){return Arrays.asList(PROVIDERS).contains(value)?value:"auto";}
    static <T> T attempt(BooleanSupplier enabled,BooleanSupplier ready,BooleanSupplier cancelled,Callable<T> remote){
        if(cancelled.getAsBoolean()){lastError=CANCELLED;return null;}
        if(!enabled.getAsBoolean()){lastError=DISABLED;return null;}
        try{
            if(!ready.getAsBoolean()||cancelled.getAsBoolean()||!enabled.getAsBoolean()){lastError=!ready.getAsBoolean()?CONNECTIVITY:cancelled.getAsBoolean()?CANCELLED:DISABLED;return null;}
            T value=remote.call();
            if(cancelled.getAsBoolean()||!enabled.getAsBoolean()){lastError=cancelled.getAsBoolean()?CANCELLED:DISABLED;return null;}
            if(value==null)lastError=INVALID;
            else lastError="";
            return value;
        }catch(Exception unavailable){lastError=classify(unavailable);return null;}
    }
}
