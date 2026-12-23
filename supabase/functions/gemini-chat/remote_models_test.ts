import {remoteGenerate} from "./remote_models.ts";
const check=(x:unknown)=>{if(!x)throw Error("assertion failed");};
const env=(k:string)=>({OPENROUTER_API_KEY:"fake",ELEANOR_ENABLE_OPENROUTER:"true",OPENROUTER_MODEL:"example/model:free"} as Record<string,string>)[k];
for(const [status,header,count] of [[503,null,2],[503,"60",1],[404,null,2],[400,null,1],[429,null,1],[401,null,1]] as const){
 Deno.test("OpenRouter bounded fallback "+status+" "+header,async()=>{
  const models:string[]=[];
  const request=async(_url:unknown,init?:RequestInit)=>{
   models.push(JSON.parse(String(init?.body)).model);
   return new Response("{}",{status,headers:header===null?{}:{"Retry-After":header}});
  };
  const result=await remoteGenerate(async()=>null,async(r)=>await r.json(),env,request as typeof fetch,()=>0,false)("test",30000);
  check(result===null&&models.length===count);
  check(models[0]==="example/model:free");
  if(count===2)check(models[1]==="openrouter/free");
 });
}

const dns=async()=>["93.184.216.34"];
const nimRegistry=(defaultModel:string)=>({version:1,providers:[{id:"nim",name:"NVIDIA NIM",type:"openai-compatible",endpoint:"https://integrate.api.nvidia.com/v1/chat/completions",authType:"bearer",authHeader:"Authorization",enabled:true,priority:50,defaultModel}],updatedAt:0});
const nimEnv=(registry:unknown)=>(name:string)=>name==="ELEANOR_PROVIDERS_REGISTRY_JSON"?JSON.stringify(registry):name==="NIM_API_KEY"?"test-key":name==="ELEANOR_ENABLE_NIM"?"true":undefined;
Deno.test("remoteGenerate registry path honors validated model override",async()=>{
 let sent="";
 const request=async(_url:unknown,init?:RequestInit)=>{sent=JSON.parse(String(init?.body)).model;return Response.json({model:sent,choices:[{finish_reason:"stop",message:{content:"ok"}}]});};
 const generate=remoteGenerate(async()=>null,async(r:Response)=>await r.json(),nimEnv(nimRegistry("nvidia/default-model")),request as typeof fetch,()=>0,false,()=>{},dns,"nvidia/custom-model");
 const result=await generate("teste",10000);
 if(sent!=="nvidia/custom-model")throw Error("override ignored: "+sent);
 if(result?.model!=="nim:nvidia/custom-model")throw Error("model mismatch: "+JSON.stringify(result));
});
Deno.test("remoteGenerate registry path falls back for invalid model override",async()=>{
 let sent="";
 const request=async(_url:unknown,init?:RequestInit)=>{sent=JSON.parse(String(init?.body)).model;return Response.json({model:sent,choices:[{finish_reason:"stop",message:{content:"ok"}}]});};
 const generate=remoteGenerate(async()=>null,async(r:Response)=>await r.json(),nimEnv(nimRegistry("nvidia/default-model")),request as typeof fetch,()=>0,false,()=>{},dns,"bad model!");
 const result=await generate("teste",10000);
 if(sent!=="nvidia/default-model")throw Error("invalid override not rejected: "+sent);
 if(result?.model!=="nim:nvidia/default-model")throw Error("model mismatch: "+JSON.stringify(result));
});
