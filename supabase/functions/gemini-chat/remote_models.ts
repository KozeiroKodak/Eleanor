import {type Generate} from "./auxiliary.ts";
import {type JsonReader} from "./web_providers.ts";
import {findProvider,generateWithRegisteredProvider,loadProviderRegistry} from "./provider_manager.ts";
import type {DnsResolver} from "./universal_provider.ts";
type Env=(name:string)=>string|undefined;
// Explicit activation is required even when credentials happen to exist. xAI is never assumed free.
const SPECS=[
 {id:"groq",key:"GROQ_API_KEY",flag:"ELEANOR_ENABLE_GROQ",model:"GROQ_MODEL",url:"https://api.groq.com/openai/v1/chat/completions",defaultModel:"openai/gpt-oss-20b"},
 {id:"openrouter",key:"OPENROUTER_API_KEY",flag:"ELEANOR_ENABLE_OPENROUTER",model:"OPENROUTER_MODEL",url:"https://openrouter.ai/api/v1/chat/completions",defaultModel:"openrouter/free"},
 {id:"xai",key:"XAI_API_KEY",flag:"ELEANOR_ENABLE_XAI_PAID",model:"XAI_MODEL",url:"https://api.x.ai/v1/chat/completions",defaultModel:""}
];
export function remoteStatus(env:Env){
 const registry=loadProviderRegistry(env);
 const base=SPECS.map(s=>{
  const provider=findProvider(registry,s.id);
  if(provider)return {id:s.id,configured:true,enabled:provider.enabled&&env(s.flag)==="true"&&!!env(s.key)?.trim()};
  return {id:s.id,configured:!!env(s.key)?.trim(),enabled:env(s.flag)==="true"&&!!env(s.key)?.trim()&&!!(env(s.model)?.trim()||s.defaultModel)};
 });
 const extra=registry.providers.filter(p=>!SPECS.some(s=>s.id===p.id)).map(p=>({
  id:p.id,
  configured:true,
  enabled:p.enabled&&env("ELEANOR_ENABLE_"+p.id.toUpperCase())==="true"&&(p.authType==="none"||!!env(p.id.toUpperCase()+"_API_KEY")?.trim())
 }));
 return [...base,...extra];
}
export function finalContent(value:unknown):string{
  if(typeof value==="string")return value.trim();
  if(!Array.isArray(value)||!value.every(x=>x?.type==="text"&&typeof x.text==="string"))return "";
  return value.map(x=>x.text).join("").trim();
}
export function remoteGenerate(primary:Generate,read:JsonReader,env:Env,request=fetch,now=Date.now,json=true,onInvalid:()=>void=()=>{},resolveDns?:DnsResolver,modelOverride?:string):Generate{
 return async(prompt,budget)=>{
  const start=now();let result=null;
  try{result=await primary(prompt,Math.min(budget,Math.max(2000,Math.floor(budget*0.6))));}catch{}
  if(result)return result;
  const registry=loadProviderRegistry(env);
  for(const s of SPECS){
    const left=budget-(now()-start),key=env(s.key)?.trim();
    const otaProvider=findProvider(registry,s.id);
    const model=env(s.model)?.trim()||otaProvider?.defaultModel||s.defaultModel;
    if(left<1200||!key||!model||! /^[A-Za-z0-9][A-Za-z0-9_./:-]{0,100}$/.test(model))continue;
    if(s.id==="openrouter"&&model!=="openrouter/free"&&!model.endsWith(":free"))continue;
    if(otaProvider){
      if(!otaProvider.enabled||env(s.flag)!=="true")continue;
      const generated=await generateWithRegisteredProvider(registry,s.id,{model,credentials:{[s.id]:{providerId:s.id,apiKey:key}}},env,prompt,request,resolveDns,budget-(now()-start));
      if(generated)return {model:s.id+":"+generated.model,text:generated.text};
      continue;
    }
    if(env(s.flag)!=="true")continue;
    const models=s.id==="openrouter"&&!json&&model!=="openrouter/free"?[model,"openrouter/free"]:[model];
    for(const candidate of models){
    const remaining=budget-(now()-start);if(remaining<1200)break;
    const timeout=s.id==="openrouter"&&!json?Math.min(remaining,models.length>1&&candidate===model?12000:30000):Math.min(remaining,6000);
    const started=now();
    try{
      const r=await request(s.url,{method:"POST",headers:{"Content-Type":"application/json",Authorization:"Bearer "+key},body:JSON.stringify({model:candidate,messages:[{role:"user",content:prompt}],max_tokens:1024,...(json?{response_format:{type:"json_object"}}:{}),stream:false}),signal:AbortSignal.timeout(timeout),redirect:"error"});
      console.log(JSON.stringify({event:"eleanor_remote_model",provider:s.id,status:r.status}));
      if(!r.ok){
        const retryAfter=r.headers.get("Retry-After");
        await r.body?.cancel();
        if(s.id==="openrouter"){
          const reason=r.status===503?"provider_unavailable":r.status===404?"model_unavailable":r.status===429?"rate_limited":"http_error";
          console.log(JSON.stringify({event:"eleanor_remote_model",provider:s.id,reason,status:r.status,retry_after_present:retryAfter!==null}));
          if(retryAfter!==null||![404,408,502,503,504].includes(r.status))break;
        }else if([401,403,402,429].includes(r.status))break;
        continue;
      }
      const data=await read(r,262144),choice=data?.choices?.[0],actual=data?.model;
      const text=finalContent(choice?.message?.content);
      const reason=data.error||choice?.message?.refusal||choice?.message?.tool_calls?"non_text":
        choice?.finish_reason!=="stop"?"incomplete":!text?"empty":text.length>4000?"oversize":
        typeof actual!=="string"||! /^[A-Za-z0-9][A-Za-z0-9_./:-]{0,100}$/.test(actual)?"invalid_model":"";
      if(reason){onInvalid();console.log(JSON.stringify({event:"eleanor_remote_model",provider:s.id,reason}));continue;}
      return {model:s.id+":"+actual,text};
    }catch(e){console.log(JSON.stringify({event:"eleanor_remote_model",provider:s.id,reason:e instanceof Error&&["TimeoutError","AbortError"].includes(e.name)?"timeout":"request_failed",elapsed_ms:now()-started}));}
    }
  }
  for(const provider of registry.providers){
   if(SPECS.some(s=>s.id===provider.id)||budget-(now()-start)<1200)continue;
   const key=env(provider.id.toUpperCase()+"_API_KEY")?.trim();
   if(!provider.enabled||env("ELEANOR_ENABLE_"+provider.id.toUpperCase())!=="true"||(provider.authType!=="none"&&!key))continue;
   const model=modelOverride&&/^[A-Za-z0-9][A-Za-z0-9_./:-]{0,100}$/.test(modelOverride)?modelOverride:provider.defaultModel;
   if(!model||!/^[A-Za-z0-9][A-Za-z0-9_./:-]{0,100}$/.test(model))continue;
   const generated=await generateWithRegisteredProvider(registry,provider.id,{model,credentials:{[provider.id]:{providerId:provider.id,apiKey:key}}},env,prompt,request,resolveDns,budget-(now()-start));
   if(generated)return {model:provider.id+":"+generated.model,text:generated.text};
  }
  return null;
 };
}
