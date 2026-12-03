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
export function multilingualPrivate(q:string):boolean{
 const s=q.normalize("NFD").replace(/\p{M}/gu,"").toLowerCase();
 return /\b(?:my|our|password|passcode|secret|credential|credentials|private key|phone number|home address|access key|reminder|schedule|send|install|execute|delete|publish|mi|mis|nuestro|nuestra|contrasena|secreto|credenciales|clave privada|direccion personal|recordatorio|agenda|enviar|instalar|ejecutar|borrar|publicar)\b/u.test(s);
}
export function multilingualCurrent(q:string):boolean{
 const s=q.normalize("NFD").replace(/\p{M}/gu,"").toLowerCase();
 return /\b(?:today|yesterday|tomorrow|now|current|currently|latest|recent|news|live score|score|weather|forecast|stock price|price|still exists|still available|still open|still working|who is the president|who won|who is winning|how is the (?:game|match|traffic)|hoy|ayer|manana|ahora|actual|actualmente|noticias|ultimo|ultima|marcador|pronostico|clima|precio|sigue existiendo|sigue disponible|quien gano|como va el partido)\b/u.test(s);
}
