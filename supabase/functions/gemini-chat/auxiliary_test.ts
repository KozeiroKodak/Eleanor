import {auxiliaryResearch,parseEvidence,planQuery,reviewAnswer,tavilySearch} from "./auxiliary.ts";
function check(x:unknown){if(!x)throw Error("assertion failed");}
const allowed=(s:string)=>s.length>2&&!/senha|https?:|@/.test(s);
const raw={results:[{url:"https://fastapi.tiangolo.com/tutorial/response-model/",title:"Response Model",content:"A response model validates and serializes the output returned by a FastAPI path operation."},{url:"http://bad.example",title:"insecure",content:"a".repeat(60)},{url:"https://127.0.0.1/",title:"private",content:"a".repeat(60)}]};
Deno.test("real sources only, no fabricated IDs or unregistered tool",()=>{
 const evidence=parseEvidence(raw);check(evidence.length===1);
 check(planQuery('{"tool":"web_search","query":"FastAPI response model"}',allowed)==="FastAPI response model");
 check(planQuery('{"tool":"execute","query":"FastAPI"}',allowed)===null);
 check(planQuery('{"tool":"web_search","query":"senha privada"}',allowed)===null);
 check(reviewAnswer('{"answer":"x","source_ids":[7]}',evidence)===null);
 check(reviewAnswer('{"answer":"x","source_ids":[1]}',evidence)?.selected[0].url===evidence[0].url);
});
Deno.test("bounded complete research: Gemini plan, actual search adapter, Gemini review",async()=>{
 let calls=0,searches=0;
 const result=await auxiliaryResearch("FastAPI response model",allowed,async(p,b)=>{
   check(b>0&&b<=23000);calls++;
   return {model:"gemini-3.5-flash-lite",text:calls===1?'{"tool":"web_search","query":"FastAPI response model"}':'{"answer":"Valida a saída da operação.","source_ids":[1]}'};
 },async(q,t)=>{searches++;check(q==="FastAPI response model"&&t<=7000);return parseEvidence(raw);},()=>100);
 check(result.ok&&result.sources.length===1&&result.evidence.length===1&&calls===2&&searches===1);
});
Deno.test("no evidence never causes fabricated synthesis or retries",async()=>{
 let calls=0;
 const r=await auxiliaryResearch("FastAPI response model",allowed,async()=>{calls++;return {model:"x",text:'{"tool":"web_search","query":"FastAPI"}'}},async()=>[],()=>100);
 check(!r.ok&&r.error==="WEB_SEARCH_NO_EVIDENCE"&&calls===1);
});
Deno.test("keyless fixed endpoint and bounded response",async()=>{
 const r=await tavilySearch("FastAPI",1000,async x=>await x.json(),async(url,init)=>{
   check(url==="https://api.tavily.com/search"&&init?.redirect==="error");
   const h=new Headers(init?.headers);check(h.get("X-Tavily-Access-Mode")==="keyless"&&!h.has("Authorization"));
   const b=JSON.parse(String(init?.body));check(b.search_depth==="basic"&&b.include_answer===false&&b.max_results===4);
   return Response.json(raw);
 });check(r.length===1);
});
Deno.test("provider quota is not Gemini quota",async()=>{
 const r=await auxiliaryResearch("FastAPI",allowed,async()=>({model:"x",text:'{"tool":"web_search","query":"FastAPI"}'}),async()=>{throw Error("WEB_SEARCH_LIMIT")},()=>100);
 check(!r.ok&&r.error==="WEB_SEARCH_LIMIT");
});
