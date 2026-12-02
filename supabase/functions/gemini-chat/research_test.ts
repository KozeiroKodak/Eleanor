import {researchRequest} from "./research.ts";
import {candidates} from "./routing.ts";
import {parseGrounded} from "./grounding.ts";
Deno.test("modern search uses Kodakia Interactions transport and no persistence",()=>{
 const r=researchRequest("gemini-3.8-flash","Public query","dummy",1000);
 const b=JSON.parse(String(r.init.body));
 if(!r.interactions||!r.url.endsWith("/v1beta/interactions")||b.store!==false||b.tools[0].type!=="google_search"||b.model!=="gemini-3.8-flash")throw Error("wrong transport");
 if((r.init.headers as Record<string,string>)["Api-Revision"]!=="2026-05-20")throw Error("wrong API revision");
});
Deno.test("free path never attempts paid modern grounding",()=>{
 const a=candidates("research",false,"gemini-3.8-flash");
 if(a.join()!=="gemini-2.5-flash-lite"||researchRequest(a[0],"Public query","dummy",1000).interactions)throw Error("paid route exposed");
});
Deno.test("Interactions output needs actual sources and search suggestions",()=>{
 const raw={steps:[{type:"google_search_result",result:[{search_suggestions:"<div>Real fixture</div>"}]},{type:"model_output",content:[{type:"text",text:"Resposta",annotations:[{type:"url_citation",url:"https://example.org"}]}]}]};
 if(!parseGrounded(raw))throw Error("valid result rejected");
 raw.steps.shift();if(parseGrounded(raw))throw Error("missing Google widget accepted");
});
