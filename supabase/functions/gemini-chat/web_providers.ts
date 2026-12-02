import {parseEvidence,tavilySearch,type Evidence} from "./auxiliary.ts";
export type SearchResult={provider:string,evidence:Evidence[]};
export type JsonReader=(r:Response,max:number)=>Promise<any>;
type Env=(name:string)=>string|undefined;
const endpoint="https://api.you.com/mcp/free";
const protocol="2025-06-18";
const text=(v:unknown)=>typeof v==="string"?v:"";
export async function readBounded(r:Response,max=262144):Promise<string>{
 const reader=r.body?.getReader();if(!reader)throw Error("WEB_SEARCH_EMPTY");
 const decoder=new TextDecoder();let out="",size=0;
 try{while(true){const x=await reader.read();if(x.done)break;size+=x.value.length;if(size>max){await reader.cancel();throw Error("WEB_SEARCH_TOO_LARGE");}out+=decoder.decode(x.value,{stream:true});}return out+decoder.decode();}finally{reader.releaseLock();}
}
export function rpcResult(body:string,id:number):any{
 let frames:any[]=[];
 try{frames=[JSON.parse(body)];}catch{
   for(const event of body.split(/\r?\n\r?\n/)){
     const data=event.split(/\r?\n/).filter(l=>l.startsWith("data:")).map(l=>l.slice(5).trimStart()).join("\n");
     if(data)try{frames.push(JSON.parse(data));}catch{}
   }
 }
 const response=frames.find(x=>x?.jsonrpc==="2.0"&&x.id===id);
 if(!response||response.error||!response.result||response.result.isError)throw Error("WEB_SEARCH_MCP_ERROR");
 return response.result;
}
export function parseYou(raw:any):Evidence[]{
 // MCP structured content or JSON text blocks, never parse arbitrary prose as evidence.
 let objects:any[]=[raw?.structuredContent,raw];
 for(const c of Array.isArray(raw?.content)?raw.content.slice(0,12):[]){
   if(c?.type==="text"&&typeof c.text==="string")try{objects.push(JSON.parse(c.text));}catch{}
 }
 const hits:any[]=[];
 for(const x of objects){
   const root=x?.results??x;
   const entries=Array.isArray(root)?root:[...(Array.isArray(root?.web)?root.web:[]),...(Array.isArray(root?.news)?root.news:[])];
   for(const h of entries.slice(0,12)){
     const snippet=[...(Array.isArray(h?.snippets)?h.snippets:[]),...(Array.isArray(h?.contents?.highlights)?h.contents.highlights:[])].filter(s=>typeof s==="string").join(" ");
     hits.push({url:h?.url,title:h?.title,content:snippet||text(h?.description)});
   }
 }
 return parseEvidence({results:hits});
}
export async function youSearch(query:string,timeoutMs:number,request=fetch):Promise<Evidence[]>{
 const signal=AbortSignal.timeout(timeoutMs);let session="",negotiated=protocol;
 async function send(body:Record<string,unknown>,id?:number){
   const headers:Record<string,string>={"Content-Type":"application/json","Accept":"application/json, text/event-stream","MCP-Protocol-Version":negotiated};
   if(session)headers["Mcp-Session-Id"]=session;
   const r=await request(endpoint,{method:"POST",headers,body:JSON.stringify({jsonrpc:"2.0",...body}),signal,redirect:"error"});
   if(!r.ok){await r.body?.cancel();throw Error(r.status===429?"WEB_SEARCH_LIMIT":"WEB_SEARCH_HTTP_"+r.status);}
   const sid=r.headers.get("Mcp-Session-Id");if(sid){if(sid.length>256||/[\r\n]/.test(sid))throw Error("WEB_SEARCH_MCP_ERROR");session=sid;}
   if(id===undefined){await r.body?.cancel();return null;}
   return rpcResult(await readBounded(r),id);
 }
 try{
   const init=await send({id:1,method:"initialize",params:{protocolVersion:protocol,capabilities:{},clientInfo:{name:"eleanor",version:"1"}}},1);
   if(!["2025-03-26","2025-06-18","2025-11-25"].includes(init?.protocolVersion))throw Error("WEB_SEARCH_MCP_VERSION");
   negotiated=init.protocolVersion;
   await send({method:"notifications/initialized"});
   const result=await send({id:2,method:"tools/call",params:{name:"you-search",arguments:{query,count:4}}},2);
   return parseYou(result);
 }finally{
   if(session&&!signal.aborted)try{const r=await request(endpoint,{method:"DELETE",headers:{"Mcp-Session-Id":session,"MCP-Protocol-Version":negotiated},signal:AbortSignal.timeout(500),redirect:"error"});await r.body?.cancel();}catch{}
 }
}
async function getJson(url:string,timeout:number,read:JsonReader,request:typeof fetch,headers:Record<string,string>={}){
 const r=await request(url,{headers,signal:AbortSignal.timeout(timeout),redirect:"error"});
 if(!r.ok){await r.body?.cancel();throw Error(r.status===429?"WEB_SEARCH_LIMIT":"WEB_SEARCH_HTTP_"+r.status);}
 return read(r,262144);
}
export function parseCrossref(raw:any):Evidence[]{
 return parseEvidence({results:(Array.isArray(raw?.message?.items)?raw.message.items:[]).slice(0,8).map((x:any)=>{
   const doi=text(x?.DOI),title=text(x?.title?.[0]),year=x?.published?.["date-parts"]?.[0]?.[0];
   return {url:/^10\.\d{4,9}\/[^\s]+$/.test(doi)?"https://doi.org/"+doi:"",title,content:[title,Number.isInteger(year)?"Ano de publicação: "+year:"",text(x?.["container-title"]?.[0]),text(x?.abstract).replace(/<[^>]*>/g," ")].filter(Boolean).join(". ")};
 })});
}
export function parseWiki(raw:any):Evidence[]{
 return parseEvidence({results:(Array.isArray(raw?.query?.pages)?raw.query.pages:[]).map((x:any)=>({url:x.fullurl,title:x.title,content:x.extract}))});
}
export function parseStack(raw:any):Evidence[]{
 return parseEvidence({results:(Array.isArray(raw?.items)?raw.items:[]).map((x:any)=>({url:x.link,title:x.title,content:text(x.body).replace(/<[^>]*>/g," ").replace(/&(?:lt|gt|amp|quot|#39);/g," ")}))});
}
export function configuredSearchIds(env:Env):string[]{
 return ["tavily","exa","brave","firecrawl"].filter(id=>env(id.toUpperCase()+"_API_KEY")?.trim()&&env("ELEANOR_ENABLE_"+id.toUpperCase())==="true");
}
export async function configuredSearch(id:string,q:string,timeout:number,read:JsonReader,env:Env,request=fetch):Promise<Evidence[]>{
 if(!configuredSearchIds(env).includes(id))throw Error("WEB_SEARCH_SETUP_REQUIRED");
 const key=env(id.toUpperCase()+"_API_KEY")!.trim();let url="",body:any,headers:Record<string,string>={"Content-Type":"application/json"};
 switch(id){
 case "tavily":url="https://api.tavily.com/search";headers.Authorization="Bearer "+key;body={query:q,search_depth:"basic",max_results:4,include_answer:false,include_raw_content:false};break;
 case "exa":url="https://api.exa.ai/search";headers["x-api-key"]=key;body={query:q,numResults:4,contents:{text:{maxCharacters:1000}}};break;
 case "brave":return parseEvidence({results:(await getJson("https://api.search.brave.com/res/v1/web/search?count=4&q="+encodeURIComponent(q),timeout,read,request,{"X-Subscription-Token":key,"Accept":"application/json"}))?.web?.results?.map((x:any)=>({...x,content:x.description}))});
 case "firecrawl":url="https://api.firecrawl.dev/v2/search";headers.Authorization="Bearer "+key;body={query:q,limit:4};break;
 default:throw Error("WEB_SEARCH_SETUP_REQUIRED");
 }
 const res=await request(url,{method:"POST",headers,body:JSON.stringify(body),signal:AbortSignal.timeout(timeout),redirect:"error"});
 if(!res.ok){await res.body?.cancel();throw Error("WEB_SEARCH_HTTP_"+res.status);}
 const raw=await read(res,262144);
 if(id==="exa")return parseEvidence({results:raw?.results?.map((x:any)=>({...x,content:x.text}))});
 if(id==="firecrawl")return parseEvidence({results:raw?.data?.web?.map((x:any)=>({...x,content:x.description}))});
 return parseEvidence(raw);
}
const cooled=new Map<string,number>();
export async function webSearch(q:string,timeout:number,read:JsonReader,env:Env,request=fetch,now=Date.now):Promise<SearchResult>{
 const start=now(),remaining=()=>timeout-(now()-start);
 const routes:{id:string,run:(t:number)=>Promise<Evidence[]>}[]=[
  {id:"you",run:t=>youSearch(q,t,request)},
  {id:"tavily_keyless",run:t=>tavilySearch(q,t,read,request)}
 ];
 for(const id of configuredSearchIds(env))routes.push({id,run:t=>configuredSearch(id,q,t,read,env,request)});
 // Specialized sources are not a substitute for general live web search.
 if(/\b(?:doi|artigo cient[ií]fico|paper|publica[cç][aã]o cient[ií]fica)\b/i.test(q))routes.push({id:"crossref",run:async t=>parseCrossref(await getJson("https://api.crossref.org/works?rows=4&query.bibliographic="+encodeURIComponent(q),t,read,request))});
 if(/\b(?:stackoverflow|stack overflow|erro de c[oó]digo|programa[cç][aã]o|fastapi|javascript|python|kotlin)\b/i.test(q))routes.push({id:"stackexchange",run:async t=>parseStack(await getJson("https://api.stackexchange.com/2.3/search/advanced?site=stackoverflow&pagesize=4&filter=withbody&q="+encodeURIComponent(q),t,read,request))});
 // Wikipedia is deliberately excluded from current events and prices.
 if(/^(?:explique|defina|o que [ée]|quem foi)\b/i.test(q)&&!/\b(?:hoje|agora|atual|not[ií]cia|pre[cç]o|202[6-9])\b/i.test(q))routes.push({id:"wikipedia",run:async t=>parseWiki(await getJson("https://pt.wikipedia.org/w/api.php?action=query&generator=search&gsrnamespace=0&gsrlimit=4&gsrsearch="+encodeURIComponent(q)+"&prop=extracts%7Cinfo&exintro=1&explaintext=1&exchars=1000&inprop=url&format=json&formatversion=2",t,read,request,{"User-Agent":"EleanorResearch/1.0 (public read-only research)"}))});
 let last="WEB_SEARCH_UNAVAILABLE";
 for(const route of routes){
   if(remaining()<750)break;if((cooled.get(route.id)??0)>now())continue;
   try{const evidence=await route.run(Math.min(route.id==="you"?4500:2500,remaining()));
     console.log(JSON.stringify({event:"eleanor_search_provider",provider:route.id,status:200,results:evidence.length}));
     if(evidence.length)return {provider:route.id,evidence};last="WEB_SEARCH_NO_EVIDENCE";
   }catch(e){last=e instanceof Error&&/^WEB_SEARCH_[A-Z0-9_]+$/.test(e.message)?e.message:"WEB_SEARCH_UNAVAILABLE";
     if(last!=="WEB_SEARCH_NO_EVIDENCE")cooled.set(route.id,now()+(last==="WEB_SEARCH_LIMIT"?60000:15000));
     console.log(JSON.stringify({event:"eleanor_search_provider",provider:route.id,error:last}));}
 }
 throw Error(last);
}
