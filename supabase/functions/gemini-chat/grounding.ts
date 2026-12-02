export type Grounded={answer:string;sources:string[];suggestions:string};
function https(s:unknown):s is string{
  if(typeof s!=="string"||s.length>2048||/\s/.test(s))return false;
  try{const u=new URL(s);return u.protocol==="https:"&&!u.username&&!u.password&&!!u.hostname;}catch{return false;}
}
export function parseGrounded(raw:any):Grounded|null{
  const interaction=raw?.interaction??raw;
  if(!Array.isArray(interaction?.steps))return null;
  const answers:string[]=[],sources=new Set<string>(),suggestions:string[]=[];
  for(const step of interaction.steps){
    if(step?.type==="google_search_result"&&Array.isArray(step.result)){
      for(const part of step.result)if(typeof part?.search_suggestions==="string"&&part.search_suggestions.trim()&&part.search_suggestions.length<=90000)suggestions.push(part.search_suggestions);
    }
    if(step?.type!=="model_output"||!Array.isArray(step.content))continue;
    for(const block of step.content){
      if(block?.type!=="text"||typeof block.text!=="string"||!block.text.trim())continue;
      answers.push(block.text.trim());
      if(Array.isArray(block.annotations))for(const a of block.annotations){
        if(a?.type==="url_citation"&&https(a.url))sources.add(a.url);
      }
    }
  }
  const answer=answers.join("\n");
  if(!answer||answer.length>7000||!sources.size||sources.size>20||!suggestions.length||suggestions.join("\n").length>100000)return null;
  return {answer,sources:[...sources],suggestions:suggestions.join("\n")};
}

export function parseSynthesis(raw:any):{answer:string}|null{
  const c=raw?.candidates?.[0];if(!c||c.finishReason!=="STOP"||!Array.isArray(c.content?.parts))return null;
  const answer=c.content.parts.filter((p:any)=>p?.thought!==true&&typeof p?.text==="string").map((p:any)=>p.text).join("\n").trim();
  return answer&&answer.length<=4000?{answer}:null;
}
export function parseGenerateGrounded(raw:any):Grounded|null{
  const synthesis=parseSynthesis(raw),meta=raw?.candidates?.[0]?.groundingMetadata;
  if(!synthesis||!meta||!Array.isArray(meta.groundingChunks)||!Array.isArray(meta.groundingSupports))return null;
  const urls=new Set<string>();
  for(const support of meta.groundingSupports){
    if(!Array.isArray(support?.groundingChunkIndices))continue;
    for(const i of support.groundingChunkIndices){
      if(!Number.isInteger(i)||i<0||i>=meta.groundingChunks.length)continue;
      const uri=meta.groundingChunks[i]?.web?.uri;if(https(uri))urls.add(uri);
    }
  }
  const suggestions=meta.searchEntryPoint?.renderedContent;
  if(!urls.size||urls.size>20||typeof suggestions!=="string"||!suggestions.trim()||suggestions.length>100000)return null;
  return {answer:synthesis.answer,sources:[...urls],suggestions};
}
