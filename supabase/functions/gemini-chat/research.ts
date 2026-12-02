// Interactions API: same transport as the original Kodakia research gateway.
// Keep old GenerateContent for the legacy 2.5 model: its access is restricted.
export function researchRequest(model:string,input:string,key:string,timeout:number):{url:string;init:RequestInit;interactions:boolean}{
 const interactions=model!=="gemini-2.5-flash-lite";
 const headers:Record<string,string>={"Content-Type":"application/json","x-goog-api-key":key};
 if(interactions)headers["Api-Revision"]="2026-05-20";
 return {
   url:interactions?"https://generativelanguage.googleapis.com/v1beta/interactions":"https://generativelanguage.googleapis.com/v1beta/models/"+model+":generateContent",
   init:{method:"POST",headers,redirect:"error",signal:AbortSignal.timeout(timeout),
     body:JSON.stringify(interactions?{model,input,tools:[{type:"google_search"}],store:false}:{contents:[{parts:[{text:input}]}],tools:[{google_search:{}}],generationConfig:{maxOutputTokens:1024}})},
   interactions
 };
}
