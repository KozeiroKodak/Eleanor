package io.github.kozeirokodak.eleanor;

import android.content.Context;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Built-in whitelisted cognitive stages. Network remains governed by existing consent and evidence gates. */
final class CognitiveOrchestrator {
    private CognitiveOrchestrator(){}
    static String routingInput(SessionContext session,String question,long now,boolean enabled){return session.routingInput(question,now,enabled);}
    private static Map<String,Object> input(String question){
        Map<String,Object> c=new HashMap<>();c.put("question",question);return c;
    }
    private static CognitiveInterpreter.Outcome execute(Map<String,CognitiveInterpreter.Op> ops,String name,Map<String,Object> ctx,long timeout,BooleanSupplier stop){
        CognitiveInterpreter.Outcome out=new CognitiveInterpreter(ops).runWithCancellation(Collections.singletonList(name),ctx,timeout,CognitiveModule.MAX_STEPS,stop==null?()->false:stop);
        if(out.status==CognitiveInterpreter.Status.OK||out.status==CognitiveInterpreter.Status.ABSTAIN)return out;
        if(out.failure instanceof RuntimeException)throw (RuntimeException)out.failure;
        throw new IllegalStateException(out.reason,out.failure);
    }
    static String modelInput(SessionContext session,String question,long now,boolean enabled,int contextTokens){
        Map<String,Object> c=input(question);c.put("now",now);
        return (String)execute(CognitiveRuntimeBindings.bind(null,session,enabled,contextTokens,null),"memory.query",c,1000,null).ctx.get("model_input");
    }
    static AnswerRouter.Answer route(String q){
        return (AnswerRouter.Answer)execute(CognitiveBindings.standard(null),"route.deterministic",input(q),1000,null).ctx.get("answer_object");
    }
    static boolean mayUseKnowledge(String question){return EvidenceSupervisor.reusableQuestion(question);}
    static KnowledgeStore.Item knowledge(KnowledgeStore store,String q,String lang){
        Map<String,Object> c=input(q);c.put("language",lang);
        return (KnowledgeStore.Item)execute(CognitiveBindings.standard(store),"acbe.verify",c,5000,null).ctx.get("acbe_item");
    }
    static VerificationPolicy.Decision verify(String q,String candidate,boolean online){
        Map<String,Object> c=input(q);c.put("candidate",candidate);c.put("online_authorized",online);
        return VerificationPolicy.Decision.valueOf((String)execute(CognitiveBindings.standard(null),"verify.decide",c,1000,null).ctx.get("decision"));
    }
    static OnlineResearch.Result research(Context context,String q,IntegrationSpec spec,BooleanSupplier stop,String lang,boolean direct){
        Map<String,Object> c=input(q);c.put("integrations",spec);c.put("language",lang);c.put("direct_general",direct);
        return (OnlineResearch.Result)execute(CognitiveRuntimeBindings.bind(context,null,false,1024,stop),"tool.search",c,60000,stop).ctx.get("tool_result");
    }
    static byte[] generate(byte[] path,byte[] prompt,byte[] policy,int threads,int batchThreads,int context,int batch,int limit,boolean keep,boolean qwen,boolean plain,NativeEngine.Progress progress,int slots,BooleanSupplier stop){
        final long start=System.nanoTime();
        return (byte[])execute(CognitiveEngineBindings.live(()->NativeEngine.run(path,prompt,policy,threads,batchThreads,context,batch,limit,keep,qwen,plain,bytes->{
            if(stop.getAsBoolean()||System.nanoTime()-start>=60_000_000_000L)NativeEngine.cancel();
            else if(progress!=null)progress.onBytes(bytes);
        },slots)),"engine.generate",new HashMap<>(),60000,stop).ctx.get("engine_bytes");
    }
    static void release(){
        execute(CognitiveEngineBindings.live(null),"engine.release",new HashMap<>(),60000,null);
    }
    static OnlineResearch.Result online(Context context,String q,String lang,BooleanSupplier stop){
        Map<String,CognitiveInterpreter.Op> ops=new HashMap<>();
        ops.put("engine.generate",c->{Map<String,Object> result=new HashMap<>();result.put("online_result",OnlineEngine.generate(context,q,lang,stop));return result;});
        return (OnlineResearch.Result)execute(ops,"engine.generate",new HashMap<>(),60000,stop).ctx.get("online_result");
    }
}
