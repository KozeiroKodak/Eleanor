export type BudgetResult={ok:boolean;remainingMinute:number;remainingDay:number;retryAfterSeconds:number};
type Counter={minuteStart:number;minuteUsed:number;dayStart:number;dayUsed:number;seen:number};

/**
 * Best-effort per-isolate protection for the single-owner gateway. It bounds
 * accidental loops and stolen-session bursts without adding another paid
 * service. Hosted isolates do not share memory, so provider-side quotas remain
 * the final global limit.
 */
export class RequestBudget{
  private readonly counters=new Map<string,Counter>();
  constructor(private readonly perMinute:number,private readonly perDay:number){}
  take(subject:string,now=Date.now()):BudgetResult{
    let c=this.counters.get(subject);
    if(!c)c={minuteStart:now,minuteUsed:0,dayStart:now,dayUsed:0,seen:now};
    if(now-c.minuteStart>=60_000){c.minuteStart=now;c.minuteUsed=0;}
    if(now-c.dayStart>=86_400_000){c.dayStart=now;c.dayUsed=0;}
    c.seen=now;
    const minuteBlocked=c.minuteUsed>=this.perMinute,dayBlocked=c.dayUsed>=this.perDay;
    if(!minuteBlocked&&!dayBlocked){c.minuteUsed++;c.dayUsed++;this.counters.set(subject,c);this.prune(now);}
    const retry=dayBlocked?Math.ceil((c.dayStart+86_400_000-now)/1000):minuteBlocked?Math.ceil((c.minuteStart+60_000-now)/1000):0;
    return {ok:!minuteBlocked&&!dayBlocked,remainingMinute:Math.max(0,this.perMinute-c.minuteUsed),remainingDay:Math.max(0,this.perDay-c.dayUsed),retryAfterSeconds:Math.max(0,retry)};
  }
  private prune(now:number){if(this.counters.size<=64)return;for(const [id,c] of this.counters)if(now-c.seen>86_400_000)this.counters.delete(id);}
}

export function boundedLimit(raw:string|undefined,fallback:number,max:number):number{
  const value=Number(raw);return Number.isInteger(value)&&value>0&&value<=max?value:fallback;
}
