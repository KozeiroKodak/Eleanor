package io.github.kozeirokodak.eleanor;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Pure continuity rules shared by every recognizer. No Android framework types here so the
 * retry, stop-command, echo and interruption policies are testable on the host JVM.
 */
final class VoiceContinuity {
    private VoiceContinuity() {}
    static final int MAX_AUTOMATIC_RETRIES=5;
    static final long FIRST_RETRY_MS=800;
    static final long MAX_RETRY_MS=4000;
    static final long MAX_BARGE_MONITOR_MS=300000;
    static final long ECHO_WINDOW_MS=6000;
    static final int PRE_ROLL_MS=1200;
    static final int PREAMBLE_MS=8000;
    private static final Set<String> STOP= new HashSet<>(Arrays.asList(
        "pare","parar","cala a boca","cala boca","cale a boca","silencio","chega"));

    enum Interruption { ACTIVE, NOT_SPEAKING, OFF_SETTING, NO_FILTERS, NO_AEC, SCREEN_RECORDING, NO_PERMISSION }

    static boolean retryable(SpeechFailure kind,String detail){
        if(kind==null)return false;
        if(kind==SpeechFailure.UNAVAILABLE)return CapturePolicy.recoverable(detail);
        return kind.retryable;
    }

    /** 1-based automatic attempt. Delays grow, stay bounded and never become a busy loop. */
    static long retryDelayMs(int attempt){
        if(attempt<=1)return FIRST_RETRY_MS;
        long delay=FIRST_RETRY_MS<<Math.min(attempt-1,3);
        return Math.min(delay,MAX_RETRY_MS);
    }

    static boolean resume(boolean autoListen,boolean confirming,boolean busy,boolean pending,
                          SpeechFailure kind,String detail,int attempts){
        return autoListen&&!confirming&&!busy&&!pending&&attempts<MAX_AUTOMATIC_RETRIES
            &&retryable(kind,detail);
    }

    static boolean monitorActive(boolean speaking,boolean enabled,boolean filters,boolean recording,boolean permission){
        return interruption(speaking,enabled,filters,true,recording,permission)==Interruption.ACTIVE;
    }

    static Interruption interruption(boolean speaking,boolean enabled,boolean filters,boolean aec,
                                     boolean recording,boolean permission){
        if(!speaking)return Interruption.NOT_SPEAKING;
        if(!permission)return Interruption.NO_PERMISSION;
        if(!enabled)return Interruption.OFF_SETTING;
        if(!filters)return Interruption.NO_FILTERS;
        if(recording)return Interruption.SCREEN_RECORDING;
        if(!aec)return Interruption.NO_AEC;
        return Interruption.ACTIVE;
    }

    static String interruptionLabel(Interruption value){
        switch(value){
            case ACTIVE:return "Interrupção por voz ativa";
            case OFF_SETTING:return "Interrupção por voz desligada";
            case NO_FILTERS:return "Interrupção por voz indisponível: ative os filtros de áudio (AEC/NS)";
            case NO_AEC:return "Interrupção por voz indisponível: o aparelho não ativou o cancelamento de eco (AEC)";
            case SCREEN_RECORDING:return "Interrupção por voz pausada: compatibilidade com gravação de tela ativa; use Interromper fala";
            case NO_PERMISSION:return "Interrupção por voz indisponível: permissão de microfone ausente";
            default:return "";
        }
    }

    /** Explicit conflict text; empty when the settings can work together. */
    static String configurationConflict(boolean bargeIn,boolean filters,boolean recording){
        if(bargeIn&&recording)return "Conflito: gravação de tela + interrupção por voz. O Android pode devolver o próprio TTS à captura; a interrupção por voz fica pausada e o botão Interromper fala continua disponível.";
        if(bargeIn&&!filters)return "Conflito: interrupção por voz exige os filtros de áudio (AEC/NS).";
        return "";
    }

    static boolean monitorExpired(long started,long now){
        return started>0&&now-started>=MAX_BARGE_MONITOR_MS;
    }

    /** Lowercase, strip accents, punctuation and repeated spaces. */
    static String normalize(String text){
        if(text==null)return "";
        String value=Normalizer.normalize(text,Normalizer.Form.NFD).replaceAll("\\p{M}+","");
        value=value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+"," ").trim();
        return value.replaceAll("\\s+"," ");
    }

    private static String stripPrefix(String text,String prefix){
        return text.startsWith(prefix+" ")?text.substring(prefix.length()+1).trim():text;
    }

    private static String stripSuffix(String text,String suffix){
        return text.endsWith(" "+suffix)?text.substring(0,text.length()-suffix.length()-1).trim():text;
    }

    private static String cleanCommand(String value){
        value=stripPrefix(value,"por favor");
        value=stripPrefix(value,"ei");
        value=stripPrefix(value,"eleonor");
        value=stripPrefix(value,"eleanor");
        value=stripSuffix(value,"por favor");
        value=stripSuffix(value,"eleonor");
        value=stripSuffix(value,"eleanor");
        return value;
    }

    /**
     * Returns the canonical command only when the whole utterance is a stop command.
     * Substring matching is deliberately forbidden: "parece" must never stop speech.
     */
    static String stopCommand(String text){
        String value=cleanCommand(normalize(text));
        return STOP.contains(value)?value:"";
    }

    static boolean isStopCommand(String text){
        return !stopCommand(text).isEmpty();
    }

    /**
     * Echo can only be produced while the speaker tail is still audible or when the capture
     * started from the barge-in pre-roll. A later user turn must not be discarded.
     */
    static boolean echoWindow(boolean hadPreamble,long sinceSpeechMs){
        return hadPreamble||(sinceSpeechMs>=0&&sinceSpeechMs<=ECHO_WINDOW_MS);
    }

    static boolean looksLikeEcho(String transcript,String spoken){
        List<String> heard=tokens(transcript),said=tokens(spoken);
        if(heard.size()<4||said.size()<4)return false;
        String h=" "+join(heard)+" ",s=" "+join(said)+" ";
        return h.length()>=20&&s.contains(h);
    }

    private static List<String> tokens(String text){
        List<String> out=new ArrayList<>();String value=normalize(text);
        if(value.isEmpty())return out;
        for(String token:value.split(" "))if(!token.isEmpty())out.add(token);
        return out;
    }

    private static String join(List<String> tokens){
        StringBuilder b=new StringBuilder();for(String token:tokens){if(b.length()>0)b.append(' ');b.append(token);}return b.toString();
    }

    /** Fixed-memory PCM window used to preserve the start of a barge-in utterance. */
    static final class PcmWindow {
        private final short[] data;private int size,start;
        PcmWindow(int capacity){
            if(capacity<1)throw new IllegalArgumentException("capacidade inválida");
            data=new short[capacity];
        }
        void add(short[] source,int count){
            if(source==null||count<=0)return;
            count=Math.min(count,source.length);
            for(int i=0;i<count;i++){
                if(size<data.length){data[(start+size)%data.length]=source[i];size++;}
                else{data[start]=source[i];start=(start+1)%data.length;}
            }
        }
        int size(){return size;}
        int copyTo(short[] out){
            int n=Math.min(size,out.length);
            int skip=size-n;
            for(int i=0;i<n;i++)out[i]=data[(start+skip+i)%data.length];
            return n;
        }
        void clear(){Arrays.fill(data,(short)0);size=0;start=0;}
    }
}
