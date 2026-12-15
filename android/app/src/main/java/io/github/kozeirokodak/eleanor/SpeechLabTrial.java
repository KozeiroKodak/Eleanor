package io.github.kozeirokodak.eleanor;
import java.util.UUID;
/** Main-thread state machine; input is immutable and terminal events are accepted once. */
final class SpeechLabTrial {
    enum Outcome { SUCCESS, NO_MATCH, SILENCE, TECHNICAL, TIMEOUT, BUSY, AUDIO, NETWORK, UNAVAILABLE, PERMISSION, LANGUAGE, ECHO, CANCELLED, INTERRUPTED }
    final String id=UUID.randomUUID().toString(),reference,engine,label,model,language,environment,profile;
    final long started,wallTime;
    private Outcome outcome;
    SpeechLabTrial(String ref,String engine,String label,String model,String language,String environment,String profile,long started,long wallTime){
        if(ref==null||ref.trim().isEmpty())throw new IllegalArgumentException("Referência vazia");
        this.reference=ref;this.engine=engine;this.label=label;this.model=model;this.language=language;this.environment=environment;this.profile=profile;this.started=started;this.wallTime=wallTime;
    }
    boolean finish(Outcome value){if(outcome!=null)return false;outcome=value;return true;}
    Outcome outcome(){return outcome;}
    boolean pending(){return outcome==null;}
    long elapsed(long now){return Math.max(0,now-started);}
    static Outcome outcome(SpeechFailure failure){return Outcome.valueOf(failure.name());}
}
