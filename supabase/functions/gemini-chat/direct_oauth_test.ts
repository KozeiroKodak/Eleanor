import { assertEquals } from "jsr:@std/assert@1";
import { handleDirectOAuth } from "../direct-oauth/handler.ts";
const base="https://ilbhnyrcgjcljxzaxuvd.supabase.co/functions/v1/direct-oauth";
const state="s".repeat(43), verifier="dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk", challenge="E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM";
const values:Record<string,string>={DIRECT_GITHUB_APP_SLUG:"eleanor-test",DIRECT_GITHUB_CLIENT_ID:"github-id",DIRECT_GITHUB_CLIENT_SECRET:"github-test-secret",DIRECT_SUPABASE_CLIENT_ID:"supabase-id",DIRECT_SUPABASE_CLIENT_SECRET:"supabase-test-secret"};
function setup(){
 const calls:Array<{url:string,init?:RequestInit}>=[];
 const deps={env:(k:string)=>values[k],now:()=>1798510000000,fetchFn:(async(input:RequestInfo|URL,init?:RequestInit)=>{
  calls.push({url:String(input),init});
  if(init?.method==="DELETE"||String(input).endsWith("/revoke"))return new Response(null,{status:204});
  return Response.json({access_token:"fake-access-token",refresh_token:"fake-refresh-token",expires_in:3600,ignored:"private"});
 }) as typeof fetch};
 const post=(body:Record<string,unknown>)=>handleDirectOAuth(new Request(base,{method:"POST",body:JSON.stringify(body)}),deps);
 return {calls,deps,post};
}
Deno.test("direct OAuth uses official provider URLs with PKCE and no app secret",async()=>{
 const {post,calls}=setup();
 for(const provider of ["github","supabase"]){
  const response=await post({action:"begin",provider,state,challenge,redirect_uri:"https://evil.invalid"});
  assertEquals(response.status,200);
  const b=await response.json(),u=new URL(b.authorization_url);
  assertEquals(u.origin,provider==="github"?"https://github.com":"https://api.supabase.com");
  assertEquals(u.searchParams.get("redirect_uri"),base+"/"+provider+"/callback");
  assertEquals(u.searchParams.get("code_challenge"),challenge);
  assertEquals(u.searchParams.get("state"),state);
  assertEquals(JSON.stringify(b).includes("test-secret"),false);
  assertEquals(b.installation_url,provider==="github"?"https://github.com/apps/eleanor-test/installations/new":undefined);
 }
 assertEquals(calls.length,0);
});
Deno.test("callback is fixed, preserves state, rejects duplicates and wrong path",async()=>{
 const {deps}=setup();
 const res=await handleDirectOAuth(new Request(base+"/github/callback?state="+state+"&code=abc"),deps);
 assertEquals(res.status,302);
 assertEquals(res.headers.get("location"),"eleanor://connectors/oauth/github?state="+state+"&code=abc");
 assertEquals((await handleDirectOAuth(new Request(base+"/github/callback?state="+state+"&state="+state+"&code=a"),deps)).status,400);
 assertEquals((await handleDirectOAuth(new Request(base+"/unknown/callback?state="+state+"&code=a"),deps)).status,404);
 const cancel=await handleDirectOAuth(new Request(base+"/supabase/callback?state="+state+"&error=access_denied"),deps);
 assertEquals(cancel.status,302);
 assertEquals(new URL(cancel.headers.get("location")!).searchParams.get("error"),"access_denied");
});
Deno.test("exchange checks provider, verifier, ticket and fixed upstream",async()=>{
 const {post,calls}=setup();
 const begin=await (await post({action:"begin",provider:"github",state,challenge})).json();
 const args={action:"exchange",provider:"github",state,verifier,ticket:begin.ticket,code:"valid-code"};
 for(const bad of [{...args,verifier:"x".repeat(43)},{...args,provider:"supabase"},{...args,state:"x".repeat(43)},{...args,ticket:"0".repeat(10)+"."+"x".repeat(43)}]){
  assertEquals((await post(bad)).status,400);
 }
 assertEquals(calls.length,0);
 const res=await post(args);assertEquals(res.status,200);
 assertEquals(await res.json(),{ok:true,access_token:"fake-access-token",refresh_token:"fake-refresh-token",expires_in:3600});
 assertEquals(calls[0].url,"https://github.com/login/oauth/access_token");
 assertEquals(new URLSearchParams(String(calls[0].init?.body)).get("code_verifier"),verifier);
});
Deno.test("refresh/revoke are provider-scoped and unconfigured requests fail closed",async()=>{
 const {post,deps,calls}=setup();
 assertEquals((await post({action:"refresh",provider:"supabase",refresh_token:"fake-refresh-token"})).status,200);
 assertEquals(calls[0].url,"https://api.supabase.com/v1/oauth/token");
 assertEquals((await post({action:"revoke",provider:"github",access_token:"fake-access-token"})).status,200);
 assertEquals(calls[1].url,"https://api.github.com/applications/github-id/grant");
 assertEquals((await post({action:"revoke",provider:"supabase",refresh_token:"fake-refresh-token"})).status,200);
 assertEquals(calls[2].url,"https://api.supabase.com/v1/oauth/revoke");
 const missing=await handleDirectOAuth(new Request(base,{method:"POST",body:JSON.stringify({action:"begin",provider:"github",state,challenge})}),{...deps,env:()=>undefined});
 assertEquals(missing.status,503);
});
