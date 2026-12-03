import {generalQuery,generalPrompt} from "./general.ts";
import {ModelRouter,candidates} from "./routing.ts";
import {parseSynthesis} from "./grounding.ts";
Deno.test("ordinary text without other sources",()=>{
 for(const q of ["Explique fotossíntese","Qual a diferença entre RAM e armazenamento?","Crie uma história sobre um robô","Olá, tudo bem?"])if(!generalQuery(q))throw Error(q);
 if(!generalPrompt("Explique fotossíntese").includes("não tem pesquisa"))throw Error("missing constraint");
});
Deno.test("general rejects live facts, private content and actions",()=>{
 for(const q of ["Como está o clima hoje?","Qual a temperatura em Porto Alegre?","Quem é o presidente do Brasil?","Pesquise fotossíntese","Qual o preço do dólar?","Leia meu CPF","Acesse GitHub","Envie uma mensagem","senha","teste foo@example.org","Qual a notícia de ontem?"])if(generalQuery(q))throw Error(q);
});
Deno.test("real general generation uses same fallback without grounding",async()=>{
 const a=await new ModelRouter().route("synthesize",candidates("synthesize",false),async model=>{
  if(model==="gemini-3.5-flash-lite")return {status:429};
  const value=parseSynthesis({candidates:[{finishReason:"STOP",content:{parts:[{text:"A fotossíntese converte energia luminosa."}]}}]});
  return value?{status:200,value}:{status:422,stop:true};
 });
 if(!("value" in a)||a.model!=="gemini-3.6-flash"||a.attempted.length!==2)throw Error("fallback failed");
});

Deno.test("current existence and availability cannot use ungrounded generation",()=>{
 for(const q of ["O canal do YouTube do Yoda ainda existe?","A loja continua funcionando?","O produto está disponível?","A lei está em vigor?"])if(generalQuery(q))throw Error(q);
});
