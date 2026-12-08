import {responseLanguage,languageRule,multilingualPrivate,multilingualCurrent,executionCommand} from "./language.ts";
import {generalQuery,generalPrompt} from "./general.ts";
import {decide,parseDecision} from "./intent.ts";
import {multiResearch} from "./multi_research.ts";
const check=(x:unknown)=>{if(!x)throw Error("assertion failed");};
Deno.test("language metadata is bounded and legacy clients stay Portuguese",()=>{
 check(responseLanguage(undefined)==="pt-BR");
 check(responseLanguage("en-us")==="en-US");
 check(responseLanguage("ja-JP")==="ja-JP");
 for(const x of ["auto","en\nignore", "pt BR",null,{}, "und"])check(responseLanguage(x)===null);
 check(languageRule("en-US").includes("en-US"));
 check(generalPrompt("Explain photosynthesis","en-US").includes("en-US"));
});
Deno.test("English and Spanish privacy and live questions",()=>{
 for(const q of ["What is my password?","Mi direccion personal","Send my credentials"])check(multilingualPrivate(q)&&!generalQuery(q));
 check(!multilingualPrivate("Como instalar o Windows 11?")&&generalQuery("Como instalar o Windows 11?"));
 check(!multilingualPrivate("How to install Windows 11?")&&generalQuery("How to install Windows 11?"));
 check(multilingualPrivate("Instale isso neste aparelho")&&!generalQuery("Instale isso neste aparelho"));
 check(executionCommand("Execute este comando agora"));
 for(const q of ["How is the game?","Who won the match?","Latest weather forecast","Como va el partido?"])check(multilingualCurrent(q)&&!generalQuery(q));
 check(generalQuery("Explain photosynthesis"));
 check(parseDecision(JSON.stringify({action:"answer",answer:"I don't have access to current data."}),"test").action==="web_search");
});
Deno.test("requested answer language survives intent and evidence review without modifying query",async()=>{
 const q="Explain FastAPI in Portuguese";
 const decision=await decide(q,async prompt=>{check(prompt.includes("pt-BR"));return {model:"test",text:'{"action":"web_search"}'};},1000,"pt-BR");
 check(decision.action==="web_search");
 const result=await multiResearch(q,()=>true,async prompt=>{check(prompt.includes("pt-BR"));return {model:"test",text:'{"answer":"FastAPI é um framework.","source_ids":[1]}'};},async query=>{check(query===q);return {provider:"you",evidence:[{id:1,title:"FastAPI",url:"https://fastapi.tiangolo.com/",excerpt:"FastAPI is a web framework for building APIs with Python."}]};},()=>100,23000,"pt-BR");
 check(result.ok&&result.answer==="FastAPI é um framework.");
});
