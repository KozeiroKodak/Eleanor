import {remoteGenerate,finalContent} from "./remote_models.ts";
import {type Generate} from "./auxiliary.ts";
import {type JsonReader} from "./web_providers.ts";
import {type DnsResolver} from "./universal_provider.ts";
import {generalQuery,generalPrompt} from "./general.ts";
type Env=(name:string)=>string|undefined;
export type OnlineFailureCode="PROVIDER_AUTH"|"PROVIDER_QUOTA"|"MODEL_UNAVAILABLE"|"PROVIDER_TIMEOUT"|"PROVIDER_UNAVAILABLE"|"INVALID_PROVIDER_RESPONSE";
export type OnlineFailure={code:OnlineFailureCode,status:number,provider:"groq",model?:string};
export const ONLINE_PROVIDERS=["auto","openrouter","gemini","groq","perplexity","oss-auto","oss-20b","oss-120b","nim"];
/** Only owner-selected public APIs; no extracted mobile-app endpoint or client-supplied URL/key. */
export async function onlineAnswer(query:string,language:string,provider:string,gemini:Generate,read:JsonReader,env:Env,request=fetch,now=Date.now,onInvalid:()=>void=()=>{},onFailure:(failure:OnlineFailure)=>void=()=>{},model?:string,resolveDns?:DnsResolver){
 if(!ONLINE_PROVIDERS.includes(provider)||!generalQuery(query))return null;
 const start=now(),prompt=generalPrompt(query,language);
 if(provider.startsWith("oss-"))return ossAnswer(provider,prompt,read,env,request,onInvalid,onFailure);
 // Perplexity is explicitly selected and explicitly enabled; never an automatic paid fallback.
 for(const id of provider==="auto"?["openrouter","gemini","groq"]:[provider]){
  // Kaizen latency: total budgets aligned with the app's 32 s read timeout (worst case: auth ≤7 s + generation ≤24 s < 32 s).
  const left=(provider==="openrouter"?24000:provider==="auto"?24000:18000)-(now()-start);if(left<1200)break;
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
    result=await remoteGenerate(async()=>null,read,selected,request,now,false,onInvalid,resolveDns,model)(prompt,Math.min(left,id==="openrouter"?(provider==="auto"?20000:30000):6000));
   }
   if(result&&result.text.trim()&&result.text.length<=4000&&/^[A-Za-z0-9][A-Za-z0-9_./:-]{0,120}$/.test(result.model))return {answer_kind:"online",provider:id,model:result.model,answer:result.text.trim()};
  }catch{ /* Missing key, network failure, timeout, malformed response: try next or local client fallback. */ }
 }
 return null;
}

function ossFailure(status:number):{code:OnlineFailureCode,status:number,retry:boolean}{
 if(status===401||status===403)return {code:"PROVIDER_AUTH",status:502,retry:false};
 if(status===402||status===429)return {code:"PROVIDER_QUOTA",status:429,retry:false};
 if(status===404)return {code:"MODEL_UNAVAILABLE",status:503,retry:true};
 if(status===408||status===504)return {code:"PROVIDER_TIMEOUT",status:504,retry:true};
 if(status===400||status===422)return {code:"INVALID_PROVIDER_RESPONSE",status:422,retry:false};
 return {code:"PROVIDER_UNAVAILABLE",status:503,retry:status>=500&&status<600};
}
async function ossAnswer(id:string,prompt:string,read:JsonReader,env:Env,request:typeof fetch,onInvalid:()=>void,onFailure:(failure:OnlineFailure)=>void){
 const key=env("GROQ_API_KEY")?.trim();
 if(!key||env("ELEANOR_ENABLE_GROQ")!=="true"){
  onFailure({code:"PROVIDER_UNAVAILABLE",status:503,provider:"groq"});
  return null;
 }
 // Groq is the only OSS transport. Explicit selections never switch model or vendor.
 const models=id==="oss-auto"?["openai/gpt-oss-120b","openai/gpt-oss-20b"]:[id==="oss-120b"?"openai/gpt-oss-120b":"openai/gpt-oss-20b"];
 let failure:OnlineFailure={code:"MODEL_UNAVAILABLE",status:503,provider:"groq"};
 for(const model of models){
  const timeout=id==="oss-auto"?9000:12000;
  try{
   const r=await request("https://api.groq.com/openai/v1/chat/completions",{
    method:"POST",redirect:"error",signal:AbortSignal.timeout(timeout),
    headers:{"Content-Type":"application/json",Authorization:"Bearer "+key},
    body:JSON.stringify({model,stream:false,messages:[{role:"user",content:prompt}],max_completion_tokens:2048,reasoning_effort:"low",include_reasoning:false})
   });
   if(!r.ok){
    const f=ossFailure(r.status);
    failure={code:f.code,status:f.status,provider:"groq",model};
    console.warn(JSON.stringify({event:"oss_groq_http",provider:"groq",model,status:r.status,code:f.code}));
    await r.body?.cancel().catch(()=>{});
    if(!(id==="oss-auto"&&f.retry))break;
    continue;
   }
   let data:any;
   try{data=await read(r,262144);}catch(e){
    const timedOut=e instanceof DOMException&&(e.name==="TimeoutError"||e.name==="AbortError");
    failure={code:timedOut?"PROVIDER_TIMEOUT":"INVALID_PROVIDER_RESPONSE",status:timedOut?504:422,provider:"groq",model};
    if(!timedOut)onInvalid();
    console.warn(JSON.stringify({event:timedOut?"oss_groq_transport":"oss_groq_decode",provider:"groq",model,status:timedOut?504:422,code:failure.code}));
    if(id==="oss-auto")continue;
    break;
   }
   const choice=data?.choices?.[0],msg=choice?.message,actual=data?.model;
   if(data?.error||choice?.finish_reason!=="stop"||(Array.isArray(msg?.tool_calls)&&msg.tool_calls.length>0)||msg?.refusal){
    onInvalid();
    failure={code:"INVALID_PROVIDER_RESPONSE",status:422,provider:"groq",model};
    console.warn(JSON.stringify({event:"oss_groq_invalid",provider:"groq",model,reason:"shape"}));
    if(id==="oss-auto")continue;
    break;
   }
   const answer=finalContent(msg?.content);
   if(typeof actual!=="string"||actual!==model||!answer||answer.length>4000){
    onInvalid();
    failure={code:"INVALID_PROVIDER_RESPONSE",status:422,provider:"groq",model};
    console.warn(JSON.stringify({event:"oss_groq_invalid",provider:"groq",model,reason:actual!==model?"model_mismatch":!answer?"empty":"oversize"}));
    if(id==="oss-auto")continue;
    break;
   }
   return {answer_kind:"online",provider:"groq",model:actual,answer};
  }catch(e){
   const timedOut=e instanceof DOMException&&(e.name==="TimeoutError"||e.name==="AbortError");
   failure={code:timedOut?"PROVIDER_TIMEOUT":"PROVIDER_UNAVAILABLE",status:timedOut?504:503,provider:"groq",model};
   console.warn(JSON.stringify({event:"oss_groq_transport",provider:"groq",model,code:failure.code}));
   if(id==="oss-auto"&&timedOut)continue;
   break;
  }
 }
 onFailure(failure);
 return null;
}
