import {languageRule} from "./language.ts";
import {type Generate} from "./auxiliary.ts";
export type Decision={action:"answer",answer:string,model:string}|{action:"web_search"}|{action:"unavailable"};
export function parseDecision(raw:string,model:string):Decision{
 try{
  const x=JSON.parse(raw);
  if(!x||typeof x!=="object"||Array.isArray(x))return {action:"unavailable"};
  if(x.action==="web_search"&&Object.keys(x).length===1)return {action:"web_search"};
  if(x.action==="answer"&&Object.keys(x).length===2&&typeof x.answer==="string"&&x.answer.trim().length>0&&x.answer.length<=2000){
    // A model that admits missing current evidence must not end the turn as a final answer.
    const s=x.answer.normalize("NFD").replace(/\p{M}/gu,"").toLowerCase();
    if(/\b(?:nao tenho acesso|nao posso consultar|nao consigo verificar|precisaria de|necessito de|sem acesso)\b.{0,150}\b(?:internet|tempo real|atualizad[oa]s?|pesquisa|fonte|dados atuais)\b/s.test(s))return {action:"web_search"};
    if(/\b(?:no access|cannot access|can't access|cannot verify|don't have access|would need|need access|no tengo acceso|no puedo verificar|necesito)\b.{0,150}\b(?:internet|real.time|current|updated|search|source|datos actuales|tiempo real|fuente|actualizad[oa]s?)\b/s.test(s))return {action:"web_search"};
    return {action:"answer",answer:x.answer.trim(),model};
  }
 }catch{}
 return {action:"unavailable"};
}
export async function decide(q:string,generate:Generate,budget:number,language="pt-BR"):Promise<Decision>{
 const prompt=languageRule(language)+' Você integra a Eleonor, um assistente com pesquisador externo. Classifique a intenção da pergunta. Se requer estado atual, existência, disponibilidade, fatos recentes, documentação externa, dados de uma entidade específica que não consegue confirmar, ou se falta evidência pública, solicite a ferramenta. Mesmo sem palavras "hoje" ou "agora", perguntas sobre andamento de partida, trânsito, produtos ou situação de empresas são atuais. Não invente resultados. Para conhecimento estável que sabe responder, responda no idioma solicitado como Eleonor. Não alegue executar ações, não solicite dados privados, não forneça URLs de ferramenta. Retorne SOMENTE JSON {"action":"web_search"} ou {"action":"answer","answer":"texto até 120 palavras"}. Pergunta pública: '+q;
 try{const v=await generate(prompt,budget);return v?parseDecision(v.text,v.model):{action:"unavailable"};}catch{return {action:"unavailable"};}
}
