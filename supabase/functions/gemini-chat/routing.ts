// Only documented text models. Never route to audio, image, video or paid-only text models by default.
export const TEXT_MODELS=["gemini-3.5-flash-lite","gemini-3.6-flash","gemini-3.8-flash","gemini-4-hydrogen","gemini-3.1-flash-lite","gemini-2.5-flash-lite"] as const;
export const FREE_SEARCH=["gemini-2.5-flash-lite"] as const;
export const PAID_SEARCH=["gemini-3.8-flash","gemini-3.6-flash","gemini-3.5-flash-lite","gemini-4-hydrogen","gemini-3.1-flash-lite","gemini-2.5-flash-lite"] as const;
export function candidates(mode:"research"|"synthesize",paid:boolean,preferred?:string):string[]{
  const eligible:string[]=[...(mode==="synthesize"?TEXT_MODELS:paid?PAID_SEARCH:FREE_SEARCH)];
  return preferred&&eligible.includes(preferred)?[preferred,...eligible.filter(x=>x!==preferred)]:eligible;
}
export type Attempt<T>={status:number,value?:T,stop?:boolean,retryMs?:number};
export type Routed<T>={model:string,value:T,attempted:string[]}|{status:number,attempted:string[]};
export class ModelRouter {
  private blocked=new Map<string,{until:number,status:number}>();
  async route<T>(mode:string,models:string[],call:(model:string,timeout:number)=>Promise<Attempt<T>>,now=Date.now,budgetMs=21000):Promise<Routed<T>>{
    const started=now(),attempted:string[]=[];let last=503,skippedStatus:number|undefined;
    for(const model of models){
      const cooldown=this.blocked.get(mode+":"+model);
      if(cooldown&&cooldown.until>now()){skippedStatus??=cooldown.status;continue;}
      const remaining=budgetMs-(now()-started);
      if(remaining<1500)break;
      attempted.push(model);
      let a:Attempt<T>;
      try{a=await call(model,Math.min(8000,remaining));}catch{a={status:504};}
      if(a.value!==undefined&&a.status===200){this.blocked.delete(mode+":"+model);return {model,value:a.value,attempted};}
      last=a.status;
      if(a.stop||[400,401,403].includes(last))break;
      if(last===429||last===404||last===503||last>=500){
        this.blocked.set(mode+":"+model,{status:last,until:now()+Math.max(last===404?600000:last===429?60000:20000,Math.min(a.retryMs??0,3600000))});
        continue;
      }
      // A real response without grounding is not a quota error. Don't fan out billable generation.
      break;
    }
    return {status:attempted.length?last:skippedStatus??503,attempted};
  }
}
