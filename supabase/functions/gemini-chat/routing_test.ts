import {candidates,ModelRouter} from "./routing.ts";
import {parseGenerateGrounded,parseSynthesis} from "./grounding.ts";
function check(x:unknown,msg="assertion failed"){if(!x)throw Error(msg);}
Deno.test("free search excludes paid models and preference cannot override",()=>{
 check(candidates("research",false,"gemini-3.8-flash").join()==="gemini-2.5-flash-lite");
 check(candidates("synthesize",false).includes("gemini-4-hydrogen"));
 check(candidates("research",true).includes("gemini-3.8-flash"));
 check(!candidates("synthesize",false,"gemini-4-carbon").includes("gemini-4-carbon"));
});
Deno.test("429 fallback and cooldown; stop on first success",async()=>{
 const r=new ModelRouter(),calls:string[]=[];
 const a=await r.route("synthesize",["a","b","c"],async(m)=>{calls.push(m);return m==="a"?{status:429}:{status:200,value:"ok"};},()=>100);
 check("value" in a&&a.model==="b"&&calls.join()==="a,b");
 calls.length=0;await r.route("synthesize",["a","b"],async(m)=>{calls.push(m);return {status:200,value:"ok"};},()=>1000);
 check(calls.join()==="b");
});
Deno.test("authorization failure doesn't fan out",async()=>{
 const r=new ModelRouter();const a=await r.route("research",["a","b"],async()=>({status:403}));
 check("status" in a&&a.status===403&&a.attempted.length===1);
});
Deno.test("time budget bounded and no duplicate generation",async()=>{
 let time=0;const a=await new ModelRouter().route("research",["a","b","c","d"],async(_m,t)=>{check(t<=8000);time+=t;return {status:503};},()=>time,16000);
 check(a.attempted.length===2);
});
Deno.test("grounding must have referenced source and genuine search suggestions",()=>{
 const raw={candidates:[{finishReason:"STOP",content:{parts:[{text:"Resposta"}]},groundingMetadata:{groundingChunks:[{web:{uri:"https://example.org"}}],groundingSupports:[{groundingChunkIndices:[0]}],searchEntryPoint:{renderedContent:"<div>Search</div>"}}}]};
 check(parseGenerateGrounded(raw)?.sources.length===1);
 raw.candidates[0].groundingMetadata.groundingSupports=[];check(parseGenerateGrounded(raw)===null);
 check(parseSynthesis(raw)?.answer==="Resposta");
 raw.candidates[0].finishReason="MAX_TOKENS";check(parseSynthesis(raw)===null);
});

Deno.test("direct generation test rotates models and validates actual response",async()=>{
 const attempts:string[]=[];
 const result=await new ModelRouter().route("synthesize",["gemini-3.5-flash-lite","gemini-3.6-flash"],async model=>{
   attempts.push(model);
   if(model==="gemini-3.5-flash-lite")return {status:429};
   const answer=parseSynthesis({candidates:[{finishReason:"STOP",content:{parts:[{text:"ELEANOR_OK"}]}}]});
   return answer?{status:200,value:answer}:{status:422,stop:true};
 });
 check("value" in result&&result.model==="gemini-3.6-flash"&&result.value.answer==="ELEANOR_OK"&&attempts.length===2);
});

Deno.test("cooldown preserves 404 and never misreports quota",async()=>{
 const r=new ModelRouter();let calls=0;
 const call=async()=>{calls++;return {status:404}};
 const a=await r.route("research",["legacy"],call,()=>100);
 const b=await r.route("research",["legacy"],call,()=>200);
 check("status" in a&&a.status===404&&"status" in b&&b.status===404&&b.attempted.length===0&&calls===1);
});
Deno.test("empty catalog is unavailable, not quota",async()=>{
 const a=await new ModelRouter().route("research",[],async()=>({status:429}));
 check("status" in a&&a.status===503);
});
