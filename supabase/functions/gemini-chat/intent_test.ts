import {decide,parseDecision} from "./intent.ts";
import {requiresCurrent,generalQuery} from "./general.ts";
Deno.test("sports wording and diverse live queries cannot bypass research",()=>{
 for(const q of ["Como está o jogo do Grêmio?","Como anda a situação da empresa?","Onde assistir à partida?","Como está o trânsito?"])if(!requiresCurrent(q)||generalQuery(q))throw Error(q);
 if(requiresCurrent("Como funciona um motor a diesel?"))throw Error("timeless");
});
Deno.test("typed request, no invented tool endpoint or query",async()=>{
 const d=await decide("Qual a situação da empresa X?",async()=>({model:"gemini-3.5-flash-lite",text:'{"action":"web_search"}'}),6000);
 if(d.action!=="web_search")throw Error("search missing");
 if(parseDecision('{"action":"web_search","url":"https://bad.example"}',"x").action!=="unavailable")throw Error("arbitrary action");
 if(parseDecision('{"action":"answer","answer":"Não tenho acesso a dados em tempo real."}',"x").action!=="web_search")throw Error("admitted limitation not escalated");
 if(parseDecision('{"action":"answer","answer":"A fotossíntese utiliza luz."}',"x").action!=="answer")throw Error("stable answer");
});
