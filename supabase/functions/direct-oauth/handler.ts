type Provider = "github" | "supabase";
type Env = (name:string)=>string|undefined;
type Dependencies = { env:Env; fetchFn:typeof fetch; now?:()=>number };
const BASE = "https://ilbhnyrcgjcljxzaxuvd.supabase.co/functions/v1/direct-oauth";
const REDIRECT = "eleanor://connectors/oauth/";
const endpoints = {
 github: { authorize:"https://github.com/login/oauth/authorize", token:"https://github.com/login/oauth/access_token" },
 supabase: { authorize:"https://api.supabase.com/v1/oauth/authorize", token:"https://api.supabase.com/v1/oauth/token" }
};
const headers={"Cache-Control":"no-store","Referrer-Policy":"no-referrer","X-Content-Type-Options":"nosniff"};
const json=(status:number,body:Record<string,unknown>)=>Response.json(body,{status,headers});
const provider=(x:unknown):x is Provider=>x==="github"||x==="supabase";
const safe=(x:unknown,min:number,max:number)=>typeof x==="string"&&x.length>=min&&x.length<=max&&!/[\x00-\x20\x7f]/.test(x);
const pkce=(x:unknown):x is string=>typeof x==="string"&&/^[A-Za-z0-9_-]{43}$/.test(x);
const enc=new TextEncoder();
const b64=(x:Uint8Array)=>btoa(String.fromCharCode(...x)).replace(/\+/g,"-").replace(/\//g,"_").replace(/=+$/,"");
const digest=async(s:string)=>b64(new Uint8Array(await crypto.subtle.digest("SHA-256",enc.encode(s))));
async function mac(secret:string,body:string) {
 const key=await crypto.subtle.importKey("raw",enc.encode(secret),{name:"HMAC",hash:"SHA-256"},false,["sign"]);
 return b64(new Uint8Array(await crypto.subtle.sign("HMAC",key,enc.encode(body))));
}
function equal(a:string,b:string) { let d=a.length^b.length; for(let i=0;i<Math.max(a.length,b.length);i++)d|=(a.charCodeAt(i)||0)^(b.charCodeAt(i)||0); return d===0; }
async function read(message:Request|Response, limit:number) {
 const reader=message.body?.getReader(); if(!reader)throw Error("empty");
 let total=0;const parts:Uint8Array[]=[];
 try { while(true){const {value,done}=await reader.read();if(done)break;total+=value.length;if(total>limit){await reader.cancel();throw Error("oversize")}parts.push(value);} } finally {reader.releaseLock();}
 const b=new Uint8Array(total);let offset=0;for(const p of parts){b.set(p,offset);offset+=p.length;}
 const obj=JSON.parse(new TextDecoder().decode(b));if(!obj||typeof obj!=="object"||Array.isArray(obj))throw Error("invalid");return obj as Record<string,unknown>;
}
function config(p:Provider,env:Env) {
 const prefix=p==="github"?"DIRECT_GITHUB":"DIRECT_SUPABASE";
 const id=env(prefix+"_CLIENT_ID")?.trim(), secret=env(prefix+"_CLIENT_SECRET")?.trim();
 if(!id||!secret||!safe(id,4,160)||!safe(secret,8,1024))return null;
 return {id,secret};
}
function callback(p:Provider) {return BASE+"/"+p+"/callback";}
export async function handleDirectOAuth(req:Request,d:Dependencies):Promise<Response>{
 try {
  const url=new URL(req.url);
  // Only the two registered fixed callbacks are allowed. Never accept a caller-specified redirect.
  if(req.method==="GET"){
   const match=/\/direct-oauth\/(github|supabase)\/callback$/.exec(url.pathname);
   if(!match||!provider(match[1]))return json(404,{error:"UNKNOWN_CALLBACK"});
   const p=match[1],state=url.searchParams.get("state"),code=url.searchParams.get("code"),err=url.searchParams.get("error");
   if(!pkce(state)||url.searchParams.getAll("state").length!==1||url.searchParams.getAll("code").length>1||url.searchParams.getAll("error").length>1||((code!==null)===(err!==null))) return json(400,{error:"INVALID_CALLBACK"});
   const target=new URL(REDIRECT+p);target.searchParams.set("state",state);
   if(err)target.searchParams.set("error","access_denied");
   else if(safe(code,1,2048))target.searchParams.set("code",code!);
   else return json(400,{error:"INVALID_CALLBACK"});
   return new Response(null,{status:302,headers:{...headers,Location:target.toString()}});
  }
  if(req.method!=="POST")return json(405,{error:"POST_REQUIRED"});
  let b:Record<string,unknown>;try{b=await read(req,20000)}catch{return json(400,{error:"INVALID_REQUEST"})}
  if(!provider(b.provider))return json(400,{error:"UNKNOWN_PROVIDER"});
  const p=b.provider,cfg=config(p,d.env);if(!cfg)return json(503,{error:"OAUTH_APP_NOT_CONFIGURED"});
  const now=Math.floor((d.now??Date.now)()/1000);
  const form=new URLSearchParams();
  if(b.action==="begin"){
   if(!pkce(b.state)||!pkce(b.challenge))return json(400,{error:"INVALID_PKCE"});
   const expiry=now+600, data=[p,b.state,b.challenge,expiry].join(".");
   const ticket=expiry+"."+await mac(cfg.secret,data);
   const auth=new URL(endpoints[p].authorize);
   auth.search=new URLSearchParams({client_id:cfg.id,redirect_uri:callback(p),response_type:"code",state:b.state,code_challenge:b.challenge,code_challenge_method:"S256"}).toString();
   const slug=p==="github"?d.env("DIRECT_GITHUB_APP_SLUG")?.trim():undefined;
   if(p==="github"&&(!slug||! /^[a-z0-9][a-z0-9-]{0,99}$/.test(slug)))return json(503,{error:"OAUTH_APP_NOT_CONFIGURED"});
   return json(200,{ok:true,authorization_url:auth.toString(),ticket,...(slug?{installation_url:"https://github.com/apps/"+slug+"/installations/new"}:{})});
  }
  if(b.action==="exchange"){
   if(!pkce(b.state)||!pkce(b.verifier)||!safe(b.code,1,2048)||typeof b.ticket!=="string"||!/^\d{10}\.[A-Za-z0-9_-]{43}$/.test(b.ticket))return json(400,{error:"INVALID_EXCHANGE"});
   const [expiry,signature]=b.ticket.split(".");
   if(Number(expiry)<now||Number(expiry)>now+600||!equal(signature,await mac(cfg.secret,[p,b.state,await digest(b.verifier),expiry].join("."))))return json(400,{error:"INVALID_TRANSACTION"});
   form.set("grant_type","authorization_code");form.set("code",b.code as string);form.set("code_verifier",b.verifier);form.set("redirect_uri",callback(p));
  }else if(b.action==="refresh"){
   if(!safe(b.refresh_token,8,8192))return json(400,{error:"INVALID_REFRESH"});
   form.set("grant_type","refresh_token");form.set("refresh_token",b.refresh_token as string);
  }else if(b.action==="revoke"){
   if(p==="github"){
    if(!safe(b.access_token,8,8192))return json(400,{error:"INVALID_TOKEN"});
    const res=await d.fetchFn("https://api.github.com/applications/"+encodeURIComponent(cfg.id)+"/grant",{method:"DELETE",headers:{Authorization:"Basic "+btoa(cfg.id+":"+cfg.secret),Accept:"application/vnd.github+json","Content-Type":"application/json","User-Agent":"Eleanor-Direct-OAuth"},body:JSON.stringify({access_token:b.access_token}),redirect:"error",signal:AbortSignal.timeout(10000)});
    await res.body?.cancel();return res.status===204?json(200,{ok:true}):json(502,{error:"REVOCATION_REJECTED"});
   }
   if(!safe(b.refresh_token,8,8192))return json(400,{error:"INVALID_REFRESH"});
   const res=await d.fetchFn("https://api.supabase.com/v1/oauth/revoke",{method:"POST",headers:{"Content-Type":"application/json",Accept:"application/json"},body:JSON.stringify({client_id:cfg.id,client_secret:cfg.secret,refresh_token:b.refresh_token}),redirect:"error",signal:AbortSignal.timeout(10000)});
   await res.body?.cancel();return res.ok?json(200,{ok:true}):json(502,{error:"REVOCATION_REJECTED"});
  }else return json(400,{error:"UNKNOWN_ACTION"});
  const h:Record<string,string>={"Content-Type":"application/x-www-form-urlencoded",Accept:"application/json"};
  if(p==="github"){form.set("client_id",cfg.id);form.set("client_secret",cfg.secret);}
  else h.Authorization="Basic "+btoa(cfg.id+":"+cfg.secret);
  const res=await d.fetchFn(endpoints[p].token,{method:"POST",headers:h,body:form.toString(),redirect:"error",signal:AbortSignal.timeout(10000)});
  if(!res.ok){await res.body?.cancel();return json(401,{error:"OAUTH_TOKEN_REJECTED"});}
  const t=await read(res,32768);
  if(t.error||!safe(t.access_token,8,8192)||!safe(t.refresh_token,8,8192)||typeof t.expires_in!=="number"||!Number.isFinite(t.expires_in)||t.expires_in<=0)return json(502,{error:"INVALID_PROVIDER_TOKEN"});
  return json(200,{ok:true,access_token:t.access_token,refresh_token:t.refresh_token,expires_in:Math.min(Math.floor(t.expires_in),86400)});
 }catch{return json(502,{error:"OAUTH_REQUEST_FAILED"})}
}
