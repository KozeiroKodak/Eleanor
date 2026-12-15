import {onlineAnswer} from "./online.ts";
const eq=(a:unknown,b:unknown)=>{if(JSON.stringify(a)!==JSON.stringify(b))throw Error(JSON.stringify({a,b}));};
const read=async(r:Response)=>await r.json();
const configured=(key:string)=>({OPENROUTER_API_KEY:"test",ELEANOR_ENABLE_OPENROUTER:"true",GROQ_API_KEY:"test",ELEANOR_ENABLE_GROQ:"true"} as Record<string,string>)[key];
const response=()=>Response.json({model:"vendor/model",choices:[{finish_reason:"stop",message:{content:"Uma resposta."}}]});
const never=async()=>{throw Error("unexpected remote");};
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
Deno.test("OSS free fallback and actual model",async()=>{
 const bodies:any[]=[];
 const r=await onlineAnswer("Escreva um poema","pt-BR","oss-auto",never,read,configured,async(_,init)=>{
  bodies.push(JSON.parse(String((init as RequestInit).body)));
  return bodies.length===1?new Response(null,{status:503}):Response.json({model:"openai/gpt-oss-120b",choices:[{finish_reason:"stop",message:{content:"Oi",reasoning:"private"}}]});
 });
 eq(bodies.map(b=>b.model),["openai/gpt-oss-20b:free","openai/gpt-oss-120b:free"]);
 for(const b of bodies)eq(b.provider.max_price,{prompt:0,completion:0,request:0});
 eq(r?.answer,"Oi");eq(r?.model,"openai/gpt-oss-120b");
});
Deno.test("OSS no paid or unbounded retries",async()=>{
 for(const [id,status,count] of [["oss-auto",429,1],["oss-auto",401,1],["oss-auto",503,2],["oss-120b",503,1],["oss-20b",503,1],["oss-paid",503,0]] as const){
  let calls=0;
  eq(await onlineAnswer("Escreva um poema","pt-BR",id,never,read,configured,async()=>{calls++;return new Response(null,{status});}),null);
  eq(calls,count);
 }
});
Deno.test("OTA registry selects custom provider through online gateway",async()=>{
 const registry:import("./provider_manager.ts").ProviderRegistry={version:1,providers:[{id:"custom-provider",name:"Custom",type:"openai-compatible",endpoint:"https://api.example.com/v1/chat/completions",authType:"bearer",authHeader:"Authorization",defaultModel:"vendor/model",enabled:true,priority:100}],updatedAt:0};
 const result=await onlineAnswer("Escreva um poema","pt-BR","custom-provider",never,read,()=>undefined,async(_url,init)=>{
  eq(new Headers(init?.headers).get("authorization"),"Bearer secret");
  return Response.json({model:"vendor/model",choices:[{finish_reason:"stop",message:{content:"Poema"}}]});
 },Date.now,()=>{}, {model:"vendor/model",credentials:{"custom-provider":{providerId:"custom-provider",apiKey:"secret"}},registry}, async()=>["93.184.216.34"]);
 eq(result?.provider,"custom-provider");eq(result?.model,"vendor/model");eq(result?.answer,"Poema");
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
