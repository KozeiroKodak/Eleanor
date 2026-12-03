import {boundedLimit,RequestBudget} from "./limits.ts";
function assertEquals(a:unknown,b:unknown){if(a!==b)throw Error(`expected ${b}, got ${a}`);}

Deno.test("request budget blocks bursts and resets the minute",()=>{
  const b=new RequestBudget(2,3);
  assertEquals(b.take("owner",0).ok,true);
  assertEquals(b.take("owner",1).ok,true);
  const blocked=b.take("owner",2);assertEquals(blocked.ok,false);assertEquals(blocked.retryAfterSeconds,60);
  assertEquals(b.take("owner",60_000).ok,true);
  assertEquals(b.take("owner",60_001).ok,false); // daily budget is still exhausted
  assertEquals(b.take("owner",86_400_001).ok,true);
});

Deno.test("limits reject unsafe environment values",()=>{
  assertEquals(boundedLimit(undefined,30,1000),30);
  assertEquals(boundedLimit("0",30,1000),30);
  assertEquals(boundedLimit("1001",30,1000),30);
  assertEquals(boundedLimit("40",30,1000),40);
});
