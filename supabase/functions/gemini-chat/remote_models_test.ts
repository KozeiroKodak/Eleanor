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
