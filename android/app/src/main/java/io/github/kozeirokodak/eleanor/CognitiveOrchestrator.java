package io.github.kozeirokodak.eleanor;

/** Keeps routing, context budgeting and verification decisions outside model implementations. */
final class CognitiveOrchestrator {
    private CognitiveOrchestrator(){}
    static String routingInput(SessionContext session,String question,long now,boolean enabled){return session.routingInput(question,now,enabled);}
    static String modelInput(SessionContext session,String question,long now,boolean enabled,int contextTokens){return session.modelInput(question,now,enabled,contextTokens);}
    static boolean mayUseKnowledge(String question){return !SessionContext.unsafe(question)&&!SearchPolicy.live(question)&&!SearchPolicy.explicit(question);}
}
