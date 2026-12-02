// Fixed owner-only registry. Content can select an ID, never supply a URL or executable code.
export type DiagnosticKind="catalog"|"generation"|"search"|"report";
export type Diagnostic={kind:DiagnosticKind;body:Record<string,unknown>};
export function resolveDiagnostic(body:unknown):Diagnostic|null{
  if(!body||typeof body!=="object"||Array.isArray(body))return null;
  const v=body as Record<string,unknown>;
  if(Object.keys(v).length!==2||v.mode!=="diagnostic"||typeof v.id!=="string")return null;
  switch(v.id){
    case "catalog":return {kind:"catalog",body:{mode:"probe"}};
    case "generation":return {kind:"generation",body:{mode:"test_generation"}};
    case "web_research":return {kind:"report",body:{mode:"research_aux",query:"Localize a documentação oficial do FastAPI sobre response_model e explique sua finalidade."}};
    case "multi_research":return {kind:"report",body:{mode:"research_multi",query:"Localize a documentação oficial do FastAPI sobre response_model e explique sua finalidade."}};
    case "provider_status":return {kind:"report",body:{mode:"provider_status"}};
    case "search":return {kind:"search",body:{mode:"research",query:"Localize a página oficial da NASA e explique o objetivo da agência."}};
    default:return null;
  }
}
