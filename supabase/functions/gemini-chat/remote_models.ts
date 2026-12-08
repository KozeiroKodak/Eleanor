import {type Generate} from "./auxiliary.ts";
import {type JsonReader} from "./web_providers.ts";
type Env=(name:string)=>string|undefined;
// Explicit activation is required even when credentials happen to exist. xAI is never assumed free.
const SPECS=[
 {id:"groq",key:"GROQ_API_KEY",flag:"ELEANOR_ENABLE_GROQ",model:"GROQ_MODEL",url:"https://api.groq.com/openai/v1/chat/completions",defaultModel:"openai/gpt-oss-20b"},
 {id:"openrouter",key:"OPENROUTER_API_KEY",flag:"ELEANOR_ENABLE_OPENROUTER",model:"OPENROUTER_MODEL",url:"https://openrouter.ai/api/v1/chat/completions",defaultModel:"openrouter/free"},
 {id:"xai",key:"XAI_API_KEY",flag:"ELEANOR_ENABLE_XAI_PAID",model:"XAI_MODEL",url:"https://api.x.ai/v1/chat/completions",defaultModel:""}
];
export function remoteStatus(env:Env){return SPECS.map(s=>({id:s.id,configured:!!env(s.key)?.trim(),enabled:env(s.flag)==="true"&&!!env(s.key)?.trim()&&!!(env(s.model)?.trim()||s.defaultModel)}));}
export function remoteGenerate(primary:Generate,read:JsonReader,env:Env,request=fetch,now=Date.now,json=true):Generate{
 return async(prompt,budget)=>{
  const start=now();let result=null;
  try{result=await primary(prompt,Math.min(budget,Math.max(2000,Math.floor(budget*0.6))));}catch{}
  if(result)return result;
  for(const s of SPECS){
    const left=budget-(now()-start),key=env(s.key)?.trim(),model=env(s.model)?.trim()||s.defaultModel;
    if(left<1200||env(s.flag)!=="true"||!key||!model||! /^[A-Za-z0-9][A-Za-z0-9_./:-]{0,100}$/.test(model))continue;
    if(s.id==="openrouter"&&model!=="openrouter/free"&&!model.endsWith(":free"))continue;
    try{
      const r=await request(s.url,{method:"POST",headers:{"Content-Type":"application/json",Authorization:"Bearer "+key},body:JSON.stringify({model,messages:[{role:"user",content:prompt}],max_tokens:1024,...(json?{response_format:{type:"json_object"}}:{}),stream:false}),signal:AbortSignal.timeout(Math.min(left,6000)),redirect:"error"});
      console.log(JSON.stringify({event:"eleanor_remote_model",provider:s.id,status:r.status}));
      if(!r.ok){await r.body?.cancel();continue;}
      const data=await read(r,262144),choice=data?.choices?.[0],actual=data?.model;
      const text=choice?.message?.content;
      if(choice?.finish_reason!=="stop"||typeof text!=="string"||!text.trim()||text.length>4000||typeof actual!=="string"||! /^[A-Za-z0-9][A-Za-z0-9_./:-]{0,100}$/.test(actual))continue;
      return {model:s.id+":"+actual,text};
    }catch{}
  }
  return null;
 };
}
