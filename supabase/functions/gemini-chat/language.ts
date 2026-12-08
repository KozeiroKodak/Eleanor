// The answer language is metadata, never part of the web query.
export function responseLanguage(value:unknown):string|null{
 if(value===undefined)return "pt-BR"; // legacy clients
 if(typeof value!=="string"||value.length>35||!/^[a-zA-Z]{2,3}(?:-[A-Za-z0-9]{2,8}){0,3}$/.test(value))return null;
 try{const tag=Intl.getCanonicalLocales(value)[0];return tag&&tag!=="und"?tag:null;}catch{return null;}
}
export function languageRule(value:string):string{
 const tag=responseLanguage(value);
 if(!tag)throw Error("INVALID_LANGUAGE");
 return "Idioma obrigatório da resposta: "+tag+". Escreva o texto da resposta nesse idioma; preserve nomes, fontes e chaves JSON.";
}
export function normalized(q:string):string{
 return q.normalize("NFD").replace(/\p{M}/gu,"").toLowerCase();
}
export function informativeQuestion(q:string):boolean{
 const s=normalized(q);
 return /\b(?:como|how to|how do i|how can i|tutorial|passo a passo|passos|guia|o que e|what is|qual e|explique|explain|instructions|instrucoes|para que serve)\b/.test(s);
}
export function executionCommand(q:string):boolean{
 const s=normalized(q);
 if(/\b(?:neste aparelho|no meu celular|no meu dispositivo|on this device|on my phone|instale agora|execute agora|apague agora|run this|instale isso)\b/.test(s))return true;
 const imperative=/^(?:(?:por favor|please)[, ]+)?(?:instale|instalar|install|execute|executar|apague|delete|publique|publish|envie|enviar|send|rode|run|borrar|ejecutar)\b/.test(s);
 if(informativeQuestion(q)&&!imperative)return false;
 return imperative||/\b(?:install|instalar|instale|execute|executar|delete|apague|publish|publique|publicar|send|envie|enviar|ejecutar|borrar)\b/.test(s);
}
export function multilingualPrivate(q:string):boolean{
 const s=normalized(q);
 return /\b(?:my|our|password|passcode|secret|credential|credentials|private key|phone number|home address|access key|reminder|schedule|mi|mis|nuestro|nuestra|contrasena|secreto|credenciales|clave privada|direccion personal|recordatorio|agenda)\b/u.test(s)||executionCommand(q);
}
export function multilingualCurrent(q:string):boolean{
 const s=q.normalize("NFD").replace(/\p{M}/gu,"").toLowerCase();
 return /\b(?:today|yesterday|tomorrow|now|current|currently|latest|recent|news|live score|score|weather|forecast|stock price|price|still exists|still available|still open|still working|who is the president|who won|who is winning|how is the (?:game|match|traffic)|hoy|ayer|manana|ahora|actual|actualmente|noticias|ultimo|ultima|marcador|pronostico|clima|precio|sigue existiendo|sigue disponible|quien gano|como va el partido)\b/u.test(s);
}
