import {youSearch,parseYou,webSearch,configuredSearchIds,parseCrossref} from "./web_providers.ts";
import {remoteGenerate} from "./remote_models.ts";
import {multiResearch} from "./multi_research.ts";
const check=(x:unknown)=>{if(!x)throw Error("assertion failed");};
const raw={results:{web:[{url:"https://fastapi.tiangolo.com/tutorial/response-model/",title:"FastAPI",snippets:["Official documentation explains response model output validation and serialization."]}]}};
const read=async(r:Response,_max:number)=>await r.json();
Deno.test("MCP handshake, keyless fixed endpoint, SSE and source parsing",async()=>{
 const calls:string[]=[];
 const request=async(u:any,i?:RequestInit)=>{
  check(u==="https://api.you.com/mcp/free"&&!new Headers(i?.headers).has("Authorization"));
  if(i?.method==="DELETE")return new Response(null,{status:204});
  const b=JSON.parse(String(i?.body));calls.push(b.method);
  if(b.method==="initialize")return Response.json({jsonrpc:"2.0",id:1,result:{protocolVersion:"2025-06-18"}},{headers:{"Mcp-Session-Id":"test"}});
  if(b.method==="notifications/initialized")return new Response(null,{status:202});
  check(b.params.name==="you-search"&&b.params.arguments.count===4);
  return new Response("data: "+JSON.stringify({jsonrpc:"2.0",id:2,result:{structuredContent:raw}})+"\n\n",{headers:{"Content-Type":"text/event-stream"}});
 };
 const v=await youSearch("FastAPI",3000,request as typeof fetch);check(v.length===1&&calls.join()==="initialize,notifications/initialized,tools/call");
 check(parseYou({content:[{type:"text",text:JSON.stringify(raw)}]}).length===1);
 check(parseYou({content:[{type:"text",text:"invented source"}]}).length===0);
});
Deno.test("search fallback and no credentials or paid calls by default",async()=>{
 const hit=await webSearch("FastAPI",9000,read,()=>undefined,async(u:any)=>{
  if(String(u).includes("you.com"))return new Response(null,{status:503});
  check(u==="https://api.tavily.com/search");return Response.json({results:[{url:"https://fastapi.tiangolo.com/",title:"Docs",content:"Official documentation explains response models and output validation."}]});
 });
 check(hit.provider==="tavily_keyless"&&hit.evidence.length===1);
 check(configuredSearchIds(()=>undefined).length===0);
});
Deno.test("fallback to raw evidence with no remote model",async()=>{
 const v=await multiResearch("FastAPI",()=>true,async()=>null,async()=>({provider:"you",evidence:parseYou({structuredContent:raw})}),()=>100);
 check(v.ok&&v.model==="local-evidence"&&v.planner_model==="local-query"&&v.sources.length===1);
});
Deno.test("Groq prepared, xAI and paid OpenRouter never called by default",async()=>{
 let calls=0;
 const request=async(u:any,i?:RequestInit)=>{calls++;check(u==="https://api.groq.com/openai/v1/chat/completions");check(new Headers(i?.headers).get("Authorization")==="Bearer test");return Response.json({model:"openai/gpt-oss-20b",choices:[{finish_reason:"stop",message:{content:'{"answer":"ok","source_ids":[1]}'}}]});};
 const env=(k:string)=>({GROQ_API_KEY:"test",XAI_API_KEY:"test",OPENROUTER_API_KEY:"test"} as Record<string,string>)[k];
 check(await remoteGenerate(async()=>null,read,env,request as typeof fetch)("test",5000)===null&&calls===0);
 const x=await remoteGenerate(async()=>null,read,k=>k==="ELEANOR_ENABLE_GROQ"?"true":env(k),request as typeof fetch)("test",5000);
 check(x?.model==="groq:openai/gpt-oss-20b"&&calls===1);
});
Deno.test("crossref returns real DOI only",()=>{
 check(parseCrossref({message:{items:[{DOI:"10.1234/test",title:["A long research paper title about a real topic"],published:{"date-parts":[[2025]]}}]}}).length===1);
});

Deno.test("simple status query searches first, one review, measured timings",async()=>{
 let calls=0,clock=100;
 const q="O canal do YouTube do Yoda ainda existe?";
 const v=await multiResearch(q,()=>true,async()=>{calls++;clock+=350;return {model:"gemini-3.5-flash-lite",text:'{"answer":"Não é possível confirmar com estes trechos.","source_ids":[1]}'}},async(actual)=>{check(calls===0&&actual===q);clock+=700;return {provider:"you",evidence:parseYou({structuredContent:raw})};},()=>clock);
 check(v.ok&&calls===1&&v.timing.plan_skipped&&v.timing.plan_ms===0&&v.timing.search_ms===700&&v.timing.review_ms===350&&v.timing.total_ms===1050);
});
Deno.test("complex query retains bounded planning",async()=>{
 let calls=0;
 const v=await multiResearch("Compare diferentes fontes sobre FastAPI",()=>true,async()=>({model:"gemini-3.5-flash-lite",text:++calls===1?'{"tool":"web_search","query":"FastAPI fontes"}':'{"answer":"Trechos limitados.","source_ids":[1]}'}),async(q)=>{check(q==="FastAPI fontes");return {provider:"you",evidence:parseYou({structuredContent:raw})};},()=>100);
 check(v.ok&&calls===2&&!v.timing.plan_skipped);
});
