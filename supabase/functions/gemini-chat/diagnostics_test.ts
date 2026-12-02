import {resolveDiagnostic} from "./diagnostics.ts";
Deno.test("registered diagnostics are bounded and independent",()=>{
  const g=resolveDiagnostic({mode:"diagnostic",id:"generation"});
  if(g?.kind!=="generation"||g.body.mode!=="test_generation"||Object.keys(g.body).length!==1)throw Error("not generation");
  const s=resolveDiagnostic({mode:"diagnostic",id:"search"});
  if(s?.kind!=="search"||s.body.mode!=="research"||typeof s.body.query!=="string")throw Error("not search");
  if(resolveDiagnostic({mode:"diagnostic",id:"catalog"})?.kind!=="catalog")throw Error("not catalog");
});
Deno.test("reject arbitrary diagnostic instructions, destinations and unknown ids",()=>{
  for(const v of [{mode:"diagnostic",id:"__proto__"},{mode:"diagnostic",id:"execute"},{mode:"diagnostic",id:"search",query:"private"},{mode:"diagnostic",id:"generation",url:"https://example.org"},{mode:"test_generation",id:"generation"},null]){
    if(resolveDiagnostic(v)!==null)throw Error("accepted unregistered diagnostic");
  }
});
