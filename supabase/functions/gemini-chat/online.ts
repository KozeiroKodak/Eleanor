import {remoteGenerate,finalContent} from "./remote_models.ts";
import {type Generate} from "./auxiliary.ts";
import {type JsonReader} from "./web_providers.ts";
import {generalQuery,generalPrompt} from "./general.ts";
import {loadProviderRegistry,generateWithRegisteredProvider,type ProviderSelection} from "./provider_manager.ts";
import type {DnsResolver} from "./universal_provider.ts";
type Env=(name:string)=>string|undefined;
export const ONLINE_PROVIDERS=["auto","openrouter","gemini","groq","perplexity","oss-auto","oss-20b","oss-120b"];
/** Only owner-selected public APIs; no extracted mobile-app endpoint or client-supplied URL/key. */
export async function onlineAnswer(query:string,language:string,provider:string,gemini:Generate,read:JsonReader,env:Env,request=fetch,now=Date.now,onInvalid:()=>void=()=>{},selection?:ProviderSelection,resolveDns?:DnsResolver){
 if(!generalQuery(query))return null;
 if(!ONLINE_PROVIDERS.includes(provider)){
  if(!/^[a-z][a-z0-9_.:-]{0,80}$/.test(provider))return null;
  const registry=selection?.registry||loadProviderRegistry(env);
  const selected=await generateWithRegisteredProvider(registry,provider,selection,env,generalPrompt(query,language),request,resolveDns);
  if(selected&&selected.text.trim()&&selected.text.length<=4000&&/^[A-Za-z0-9][A-Za-z0-9_./:-]{0,120}$/.test(selected.model))return {answer_kind:"online",provider,model:selected.model,answer:selected.text.trim()};
  return null;
 }
 const start=now(),prompt=generalPrompt(query,language);
 if(provider.startsWith("oss-"))return ossAnswer(provider,prompt,read,env,request,onInvalid);
 // Perplexity is explicitly selected and explicitly enabled; never an automatic paid fallback.
 for(const id of provider==="auto"?["openrouter","gemini","groq"]:[provider]){
  const left=(provider==="openrouter"?30000:provider==="auto"?28000:18000)-(now()-start);if(left<1200)break;
  try{
   let result:null|{model:string;text:string}=null;
   if(id==="gemini")result=await gemini(prompt,Math.min(left,6000));
   else if(id==="perplexity"){
    const key=env("PERPLEXITY_API_KEY")?.trim(),model=env("PERPLEXITY_MODEL")?.trim();
    if(env("ELEANOR_ENABLE_PERPLEXITY_PAID")!=="true"||!key||!model||! /^[A-Za-z0-9][A-Za-z0-9_./:-]{0,100}$/.test(model))continue;
    const r=await request("https://api.perplexity.ai/v1/agent",{method:"POST",headers:{"Content-Type":"application/json",Authorization:"Bearer "+key},body:JSON.stringify({model,input:prompt,tools:[],max_output_tokens:1024,stream:false}),redirect:"error",signal:AbortSignal.timeout(Math.min(left,6000))});
    if(!r.ok){await r.body?.cancel();continue;}
    const j=await read(r,262144);
    if(j.status!=="completed"||typeof j.model!=="string"||!Array.isArray(j.output)||j.output.some((x:any)=>x.type!=="message"))continue;
    const text=j.output.filter((x:any)=>x.role==="assistant"&&x.status==="completed").flatMap((x:any)=>Array.isArray(x.content)?x.content:[]).filter((x:any)=>x.type==="output_text"&&typeof x.text==="string").map((x:any)=>x.text).join("\n");
    result={model:j.model,text};
   }else{
    // Reuse the existing bounded OpenAI-compatible adapters. Mask all other providers.
    const selected:Env=name=>name.startsWith("ELEANOR_ENABLE_")?name==="ELEANOR_ENABLE_"+id.toUpperCase()?env(name):"false":env(name);
    result=await remoteGenerate(async()=>null,read,selected,request,now,false,onInvalid)(prompt,Math.min(left,id==="openrouter"?(provider==="auto"?20000:30000):6000));
   }
   if(result&&result.text.trim()&&result.text.length<=4000&&/^[A-Za-z0-9][A-Za-z0-9_./:-]{0,120}$/.test(result.model))return {answer_kind:"online",provider:id,model:result.model,answer:result.text.trim()};
  }catch{ /* Missing key, network failure, timeout, malformed response: try next or local client fallback. */ }
 }
 return null;
}

async function ossAnswer(id:string,prompt:string,read:JsonReader,env:Env,request:typeof fetch,onInvalid:()=>void){
 const key=env("OPENROUTER_API_KEY")?.trim();
 if(!key||env("ELEANOR_ENABLE_OPENROUTER")!=="true")return null;
 const small="openai/gpt-oss-20b:free",large="openai/gpt-oss-120b:free";
 const models=id==="oss-auto"?[small,large]:[id==="oss-120b"?large:small];
 for(const model of models){
  try{
   const r=await request("https://openrouter.ai/api/v1/chat/completions",{
    method:"POST",redirect:"error",signal:AbortSignal.timeout(22000/models.length),
    headers:{"Content-Type":"application/json",Authorization:"Bearer "+key},
    body:JSON.stringify({model,stream:false,messages:[{role:"user",content:prompt}],
     max_tokens:1536,reasoning:{effort:"low",exclude:true},
     provider:{max_price:{prompt:0,completion:0,request:0}}})
   });
   if(!r.ok){
    console.warn("oss_http",model,r.status);
    await r.body?.cancel().catch(()=>{});
    if(![404,408,502,503,504].includes(r.status))return null;
    continue;
   }
   const j=await read(r,262144),choice=j.choices?.[0],msg=choice?.message;
   if(j.model!==model&&j.model!==model.slice(0,-5)){onInvalid();return null;}
   if(j.error||choice?.finish_reason!=="stop"||msg?.tool_calls||msg?.refusal){onInvalid();return null;}
   const answer=finalContent(msg?.content);
   if(answer&&answer.length<=4000)return {answer_kind:"online",provider:"openrouter",model:j.model,answer};
   onInvalid();console.warn("oss_invalid_output",model);
  }catch{console.warn("oss_transport_or_decode",model);}
 }
 return null;
}
