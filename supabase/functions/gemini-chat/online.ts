import {remoteGenerate} from "./remote_models.ts";
import {type Generate} from "./auxiliary.ts";
import {type JsonReader} from "./web_providers.ts";
import {generalQuery,generalPrompt} from "./general.ts";
type Env=(name:string)=>string|undefined;
export const ONLINE_PROVIDERS=["auto","openrouter","gemini","groq","perplexity"];
/** Only owner-selected public APIs; no extracted mobile-app endpoint or client-supplied URL/key. */
export async function onlineAnswer(query:string,language:string,provider:string,gemini:Generate,read:JsonReader,env:Env,request=fetch,now=Date.now){
 if(!ONLINE_PROVIDERS.includes(provider)||!generalQuery(query))return null;
 const start=now(),prompt=generalPrompt(query,language);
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
    result=await remoteGenerate(async()=>null,read,selected,request,now,false)(prompt,Math.min(left,id==="openrouter"?(provider==="auto"?20000:30000):6000));
   }
   if(result&&result.text.trim()&&result.text.length<=4000&&/^[A-Za-z0-9][A-Za-z0-9_./:-]{0,120}$/.test(result.model))return {answer_kind:"online",provider:id,model:result.model,answer:result.text.trim()};
  }catch{ /* Missing key, network failure, timeout, malformed response: try next or local client fallback. */ }
 }
 return null;
}
