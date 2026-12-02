import {parseGrounded} from "./grounding.ts";
Deno.test("rejects no evidence",()=>{if(parseGrounded({steps:[{type:"model_output",content:[{type:"text",text:"unverified"}]}]}))throw Error("accepted");});
Deno.test("requires actual citations and suggestions",()=>{
 const response={steps:[{type:"google_search_result",result:[{search_suggestions:"<div>Search</div>"}]},{type:"model_output",content:[{type:"text",text:"Grounded text",annotations:[{type:"url_citation",url:"https://example.org/source"},{type:"url_citation",url:"http://example.org"}]}]}]};
 const r=parseGrounded(response);if(!r||r.sources.length!==1||r.answer!=="Grounded text")throw Error("bad parse");
});
