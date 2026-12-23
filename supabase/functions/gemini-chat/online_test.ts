import {onlineAnswer,type OnlineFailure} from "./online.ts";
const eq=(a:unknown,b:unknown)=>{if(JSON.stringify(a)!==JSON.stringify(b))throw Error(JSON.stringify({a,b}));};
const read=async(r:Response)=>await r.json();
const configured=(key:string)=>({OPENROUTER_API_KEY:"test",ELEANOR_ENABLE_OPENROUTER:"true",GROQ_API_KEY:"test",ELEANOR_ENABLE_GROQ:"true"} as Record<string,string>)[key];
const response=()=>Response.json({model:"vendor/model",choices:[{finish_reason:"stop",message:{content:"Uma resposta."}}]});
const groqResponse=(model:string,content="Uma resposta.")=>Response.json({model,choices:[{finish_reason:"stop",message:{content}}]});
const never=async()=>{throw Error("unexpected remote");};
const run=(provider:string,request:typeof fetch,env:(key:string)=>string|undefined=configured,onInvalid:()=>void=()=>{},onFailure:(failure:OnlineFailure)=>void=()=>{})=>
 onlineAnswer("Escreva um poema","pt-BR",provider,never,read,env,request,Date.now,onInvalid,onFailure);
function recorder(respond:(body:any,index:number)=>Response|Promise<Response>){
 const calls:{url:string,body:any}[]=[];
 const request:typeof fetch=async(url,init)=>{
  const body=JSON.parse(String((init as RequestInit)?.body));
  calls.push({url:String(url),body});
  return respond(body,calls.length-1);
 };
 return {calls,request};
}
Deno.test("online auto prioritizes public OpenRouter and sends only isolated prompt",async()=>{
 const urls:string[]=[];
 const request:typeof fetch=async(url,init)=>{urls.push(String(url));const b=JSON.parse(String((init as RequestInit)?.body));eq(b.model,"openrouter/free");eq(b.messages.length,1);eq(b.stream,false);eq("response_format" in b,false);eq("tools" in b,false);eq((init as RequestInit)?.redirect,"error");return response();};
 const r=await onlineAnswer("Escreva um poema sobre estrelas","pt-BR","auto",never,read,configured,request);
 eq(r?.provider,"openrouter");eq(urls,["https://openrouter.ai/api/v1/chat/completions"]);
});
Deno.test("online no keys or disabled never calls providers",async()=>{
 let calls=0;
 eq(await onlineAnswer("Escreva um poema","pt-BR","openrouter",never,read,()=>undefined,async()=>{calls++;throw Error();}),null);eq(calls,0);
 eq(await onlineAnswer("Escreva um poema","pt-BR","groq",never,read,k=>k==="GROQ_API_KEY"?"test":undefined,never),null);
});
Deno.test("online selected provider cannot silently switch vendor",async()=>{
 for(const status of [401,429,500,503]){
  let calls=0;
  eq(await onlineAnswer("Escreva um poema","pt-BR","openrouter",never,read,configured,async()=>{calls++;return new Response("",{status});}),null);eq(calls,1);
 }
 const r=await onlineAnswer("Escreva um poema","pt-BR","auto",async()=>({model:"gemini-test",text:"Texto"}),read,configured,async()=>new Response("",{status:429}));eq(r?.provider,"gemini");
});
Deno.test("online Groq selection, missing Gemini, network and malformed output",async()=>{
 const r=await onlineAnswer("Escreva um poema","en-US","groq",never,read,configured,async url=>{eq(String(url),"https://api.groq.com/openai/v1/chat/completions");return response();});eq(r?.provider,"groq");
 eq(await onlineAnswer("Escreva um poema","pt-BR","gemini",async()=>null,read,configured,never),null);
 eq(await onlineAnswer("Escreva um poema","pt-BR","auto",async()=>null,read,configured,async()=>{throw new TypeError("offline");}),null);
 eq(await onlineAnswer("Escreva um poema","pt-BR","openrouter",never,read,configured,async()=>Response.json({choices:[]})),null);
});
Deno.test("online rejects private/current queries and arbitrary vendors without calls",async()=>{
 for(const [q,p] of [["minha senha abc","auto"],["Notícias hoje","auto"],["Escreva um poema","https://private.example"]])eq(await onlineAnswer(q,"pt-BR",p,never,read,configured,never),null);
});
Deno.test("Perplexity public Agent API is explicit opt-in and has no tools",async()=>{
 const env=(k:string)=>({PERPLEXITY_API_KEY:"test",PERPLEXITY_MODEL:"vendor/model",ELEANOR_ENABLE_PERPLEXITY_PAID:"true"} as Record<string,string>)[k];
 const r=await onlineAnswer("Escreva um poema","pt-BR","perplexity",never,read,env,async(url,init)=>{eq(String(url),"https://api.perplexity.ai/v1/agent");eq(JSON.parse(String((init as RequestInit)?.body)).tools,[]);return Response.json({status:"completed",model:"vendor/model",output:[{type:"message",role:"assistant",status:"completed",content:[{type:"output_text",text:"Poema"}]}]});});eq(r?.provider,"perplexity");
 eq(await onlineAnswer("Escreva um poema","pt-BR","auto",async()=>null,read,env,never),null);
});

Deno.test("explicit free model failure falls back to free router",async()=>{
 const models:string[]=[];
 const env=(k:string)=>k==="OPENROUTER_MODEL"?"vendor/model:free":configured(k);
 const r=await onlineAnswer("Explique o que é fotossíntese.","pt-BR","openrouter",never,read,env,async(_url,init)=>{models.push(JSON.parse(String(init?.body)).model);return models.length===1?new Response("",{status:503}):response();});
 eq(models,["vendor/model:free","openrouter/free"]);eq(r?.provider,"openrouter");
});
Deno.test("OSS auto tries Groq 120B then 20B and reports the actual model",async()=>{
 const {calls,request}=recorder((body,index)=>index===0
  ?new Response(JSON.stringify({error:{message:"model_not_found"}}),{status:404})
  :groqResponse("openai/gpt-oss-20b","Resposta 20B"));
 const r=await run("oss-auto",request);
 eq(calls.map(c=>c.body.model),["openai/gpt-oss-120b","openai/gpt-oss-20b"]);
 eq(calls.map(c=>c.url),["https://api.groq.com/openai/v1/chat/completions","https://api.groq.com/openai/v1/chat/completions"]);
 for(const call of calls){eq(call.body.stream,false);eq(call.body.reasoning_effort,"low");eq(call.body.include_reasoning,false);eq("provider" in call.body,false);eq("max_price" in call.body,false);}
 eq(r?.provider,"groq");eq(r?.model,"openai/gpt-oss-20b");eq(r?.answer,"Resposta 20B");
});
Deno.test("OSS auto stops after Groq 120B succeeds",async()=>{
 const {calls,request}=recorder(()=>groqResponse("openai/gpt-oss-120b","Resposta 120B"));
 const r=await run("oss-auto",request);
 eq(calls.length,1);eq(calls[0].body.model,"openai/gpt-oss-120b");
 eq(r?.provider,"groq");eq(r?.model,"openai/gpt-oss-120b");eq(r?.answer,"Resposta 120B");
});
Deno.test("explicit OSS models never substitute another model",async()=>{
 for(const [id,model] of [["oss-20b","openai/gpt-oss-20b"],["oss-120b","openai/gpt-oss-120b"]] as const){
  let calls=0,failure:OnlineFailure|undefined;
  const r=await run(id,async(_url,init)=>{calls++;eq(JSON.parse(String((init as RequestInit).body)).model,model);return new Response(JSON.stringify({error:{message:"model_not_found"}}),{status:404});},configured,()=>{},f=>{failure=f;});
  eq(r,null);eq(calls,1);eq(failure?.code,"MODEL_UNAVAILABLE");eq(failure?.status,503);eq(failure?.provider,"groq");eq(failure?.model,model);
 }
});
Deno.test("explicit OSS models return success with the real model",async()=>{
 for(const [id,model] of [["oss-20b","openai/gpt-oss-20b"],["oss-120b","openai/gpt-oss-120b"]] as const){
  const {calls,request}=recorder(()=>groqResponse(model,"Ok"));
  const r=await run(id,request);
  eq(calls.length,1);eq(calls[0].body.model,model);eq(r?.provider,"groq");eq(r?.model,model);eq(r?.answer,"Ok");
 }
});
Deno.test("OSS requires explicit Groq activation and never calls without it",async()=>{
 for(const env of [
  (k:string)=>k==="ELEANOR_ENABLE_GROQ"?"true":undefined,
  (k:string)=>k==="GROQ_API_KEY"?"test":undefined
 ]){
  let calls=0,failure:OnlineFailure|undefined;
  const r=await run("oss-20b",async()=>{calls++;return groqResponse("openai/gpt-oss-20b");},env,()=>{},f=>{failure=f;});
  eq(r,null);eq(calls,0);eq(failure?.code,"PROVIDER_UNAVAILABLE");eq(failure?.status,503);
 }
});
Deno.test("OSS distinguishes auth, quota, unavailable, timeout and invalid response",async()=>{
 const cases:[number,string,number][]=[
  [401,"PROVIDER_AUTH",502],[403,"PROVIDER_AUTH",502],[402,"PROVIDER_QUOTA",429],[429,"PROVIDER_QUOTA",429],
  [404,"MODEL_UNAVAILABLE",503],[408,"PROVIDER_TIMEOUT",504],[504,"PROVIDER_TIMEOUT",504],
  [500,"PROVIDER_UNAVAILABLE",503],[400,"INVALID_PROVIDER_RESPONSE",422]
 ];
 for(const [upstream,code,status] of cases){
  let calls=0,failure:OnlineFailure|undefined;
  const r=await run("oss-20b",async()=>{calls++;return new Response(JSON.stringify({error:{message:"upstream"}}),{status:upstream});},configured,()=>{},f=>{failure=f;});
  eq(r,null);eq(calls,1);eq(failure?.code,code);eq(failure?.status,status);
 }
 let calls=0,failure:OnlineFailure|undefined;
 const r=await run("oss-20b",async()=>{calls++;throw new DOMException("timed out","TimeoutError");},configured,()=>{},f=>{failure=f;});
 eq(r,null);eq(calls,1);eq(failure?.code,"PROVIDER_TIMEOUT");eq(failure?.status,504);
});
Deno.test("OSS auto retries only a retryable Groq failure",async()=>{
 for(const [upstream,count] of [[404,2],[500,2],[408,2],[429,1],[402,1],[401,1],[400,1]] as const){
  let calls=0;
  eq(await run("oss-auto",async()=>{calls++;return new Response("{}",{status:upstream});}),null);
  eq(calls,count);
 }
});
Deno.test("OSS invalid output is distinct and never trusted",async()=>{
 for(const payload of [
  {model:"openai/gpt-oss-20b",choices:[{finish_reason:"length",message:{content:"x"}}]},
  {model:"openai/gpt-oss-20b",choices:[{finish_reason:"stop",message:{content:""}}]},
  {model:"other/model",choices:[{finish_reason:"stop",message:{content:"x"}}]},
  {model:"openai/gpt-oss-20b",choices:[{finish_reason:"stop",message:{content:[{type:"reasoning",text:"hidden"}]}}]}
 ]){
  let invalid=false,failure:OnlineFailure|undefined;
  const r=await run("oss-20b",async()=>Response.json(payload),configured,()=>{invalid=true;},f=>{failure=f;});
  eq(r,null);eq(invalid,true);eq(failure?.code,"INVALID_PROVIDER_RESPONSE");eq(failure?.status,422);
 }
});
Deno.test("OSS auto may move to 20B after an invalid 120B response",async()=>{
 const {calls,request}=recorder(body=>body.model==="openai/gpt-oss-120b"
  ?Response.json({model:"openai/gpt-oss-120b",choices:[{finish_reason:"length",message:{content:"x"}}]})
  :groqResponse("openai/gpt-oss-20b","Ok"));
 let invalid=false;
 const r=await run("oss-auto",request,configured,()=>{invalid=true;});
 eq(calls.length,2);eq(r?.model,"openai/gpt-oss-20b");eq(invalid,true);
});
Deno.test("OSS does not call OpenRouter or any paid fallback",async()=>{
 const {calls,request}=recorder(()=>new Response("{}",{status:404}));
 await run("oss-auto",request);
 eq(calls.length,2);
 for(const call of calls){eq(call.url,"https://api.groq.com/openai/v1/chat/completions");eq(call.body.model.startsWith("openai/gpt-oss-"),true);eq("provider" in call.body,false);eq("max_price" in call.body,false);}
});
Deno.test("OSS logs preserve code, model and HTTP status without upstream details",async()=>{
 const messages:string[]=[];
 const original=console.warn;
 console.warn=(...args:any[])=>{messages.push(args.map(String).join(" "));};
 try{
  const result=await run("oss-20b",async()=>new Response(JSON.stringify({error:{message:"SECRET_UPSTREAM_DETAIL"}}),{status:500}));
  eq(result,null);
  const logs=messages.join("\n");
  eq(logs.includes("SECRET_UPSTREAM_DETAIL"),false);
  eq(logs.includes('"code":"PROVIDER_UNAVAILABLE"'),true);
  eq(logs.includes('"status":500'),true);
  eq(logs.includes('"model":"openai/gpt-oss-20b"'),true);
 }finally{console.warn=original;}
});
Deno.test("OSS JSON decoding failure is an invalid response, not a transport failure",async()=>{
 let failure:OnlineFailure|undefined;
 const result=await run("oss-20b",async()=>new Response("not-json",{status:200}),configured,()=>{},f=>{failure=f;});
 eq(result,null);
 eq(failure?.code,"INVALID_PROVIDER_RESPONSE");
 eq(failure?.status,422);
});
Deno.test("OSS auto retries JSON decoding failure as an invalid response",async()=>{
 const {calls,request}=recorder(index=>index===0?new Response("not-json",{status:200}):groqResponse("openai/gpt-oss-20b","Ok"));
 const result=await run("oss-auto",request);
 eq(calls.length,2);
 eq(result?.model,"openai/gpt-oss-20b");
});
Deno.test("OSS auto fallback is limited to explicitly recoverable failures",async()=>{
 let calls=0,failure:OnlineFailure|undefined;
 const result=await run("oss-auto",async()=>{calls++;throw new TypeError("offline");},configured,()=>{},f=>{failure=f;});
 eq(calls,1);
 eq(result,null);
 eq(failure?.code,"PROVIDER_UNAVAILABLE");
 let timeoutCalls=0;
 const timeoutResult=await run("oss-auto",async()=>{timeoutCalls++;throw new DOMException("timed out","TimeoutError");});
 eq(timeoutCalls,2);
 eq(timeoutResult,null);
});
Deno.test("OSS body read timeout returns PROVIDER_TIMEOUT and preserves fallback contract",async()=>{
 let failure:OnlineFailure|undefined;
 const body=new ReadableStream({pull(controller){controller.error(new DOMException("timed out","TimeoutError"));}});
 const result=await run("oss-20b",async()=>new Response(body,{status:200}),configured,()=>{},f=>{failure=f;});
 eq(result,null);
 eq(failure?.code,"PROVIDER_TIMEOUT");
 eq(failure?.status,504);

 const {calls,request}=recorder(index=>index===0?new Response(body,{status:200}):groqResponse("openai/gpt-oss-20b","Ok"));
 const auto=await run("oss-auto",request);
 eq(calls.length,2);
 eq(auto?.model,"openai/gpt-oss-20b");
});
Deno.test("OSS cancels unsuccessful HTTP response bodies",async()=>{
 let cancelled=false;
 const response=new Response("{}",{status:500});
 response.body!.cancel=async()=>{cancelled=true;};
 const result=await run("oss-20b",async()=>response);
 eq(result,null);
 eq(cancelled,true);
});
Deno.test("structured final text only; no reasoning, partial or tool output",async()=>{
 for(const id of ["openrouter","oss-20b"]){
  for(const [content,finish,expected] of [
   [[{type:"text",text:"Bom "},{type:"text",text:"dia"}],"stop","Bom dia"],
   [[{type:"reasoning",text:"hidden"}],"stop",null],
   ["truncated","length",null],["  ","stop",null]
  ] as const){
   let invalid=false;
   const result=await onlineAnswer("Escreva um poema","pt-BR",id,never,read,configured,
    async()=>Response.json({model:"openai/gpt-oss-20b",choices:[{finish_reason:finish,message:{content,reasoning:"hidden"}}]}),
    Date.now,()=>{invalid=true;});
   eq(result?.answer??null,expected);eq(invalid,expected===null);
  }
 }
});
Deno.test("online nim routes through registry provider with validated model",async()=>{
 const registry={version:1,providers:[{id:"nim",name:"NVIDIA NIM",type:"openai-compatible",endpoint:"https://integrate.api.nvidia.com/v1/chat/completions",authType:"bearer",authHeader:"Authorization",enabled:true,priority:50,defaultModel:"nvidia/default-model"}],updatedAt:0};
 const env=(name:string)=>name==="ELEANOR_PROVIDERS_REGISTRY_JSON"?JSON.stringify(registry):name==="NIM_API_KEY"?"test":name==="ELEANOR_ENABLE_NIM"?"true":undefined;
 const {calls,request}=recorder(()=>Response.json({model:"nvidia/custom-model",choices:[{finish_reason:"stop",message:{content:"Resposta."}}]}));
 const dns=async()=>["93.184.216.34"];
 const r=await onlineAnswer("Escreva um poema","pt-BR","nim",never,read,env,request,Date.now,()=>{},()=>{},"nvidia/custom-model",dns);
 eq(r?.provider,"nim");
 if(calls.length!==1)throw Error("expected 1 call, got "+calls.length);
 eq(calls[0].body.model,"nvidia/custom-model");
 if(!String(calls[0].url).startsWith("https://integrate.api.nvidia.com/"))throw Error("wrong endpoint: "+calls[0].url);
});
