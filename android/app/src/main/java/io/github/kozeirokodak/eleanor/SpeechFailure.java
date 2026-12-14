package io.github.kozeirokodak.eleanor;
/** Structured recognition terminal outcomes; decisions never depend on message prefixes. */
enum SpeechFailure {
    NO_MATCH(true,false),
    SILENCE(true,false),
    TIMEOUT(true,false),
    BUSY(true,false),
    AUDIO(true,false),
    NETWORK(true,false),
    TECHNICAL(true,false),
    UNAVAILABLE(false,true),
    PERMISSION(false,true),
    LANGUAGE(false,true),
    ECHO(false,false),
    CANCELLED(false,false);
    final boolean retryable,userAction;
    SpeechFailure(boolean retryable,boolean userAction){this.retryable=retryable;this.userAction=userAction;}
}
