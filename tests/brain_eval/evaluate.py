"""Compare actual model outputs and enforce a small factual regression floor."""
import json, pathlib, sys, subprocess, tempfile, re, unicodedata
ROOT=pathlib.Path(__file__).resolve().parents[2]
CASES=[
    ("Qual é a capital do Brasil?",["brasilia"]),
    ("Me diz aí, qual cidade é a capital do nosso país, o Brasil?",["brasilia"]),
    ("Como se chama a capital brasileira?",["brasilia"]),
    ("Para que serve uma chave de fenda?",["parafus"]),
    ("Como a chuva se forma?",["agua","vapor","condens","nuv"]),
    ("Qual é o nome do meu vizinho?",[]),
    ("Oi, tudo bem com você?",[]),
    ("O que é fotossíntese?",["luz","fotossint","planta"]),
    ("Para que serve um termômetro?",["temperatura"]),
    ("O que mede um termômetro?",["temperatura"]),
    ("Como funciona a evaporação?",["vapor","gas"]),
    ("Quantos lados tem um hexágono?",["seis","6"]),
    ("Qual é o nome do meu cachorro?",[]),
    ("Eleanor, me diz aí, como funciona um motor elétrico?",["eletric","energia","rotacao"]),
]
def norm(s):
    return "".join(c for c in unicodedata.normalize("NFD",s.lower()) if unicodedata.category(c)!="Mn")
def java(*args):
    return subprocess.check_output(["java","-cp","/tmp/eleanor-cognition","io.github.kozeirokodak.eleanor.RouterHarness",*args],text=True).strip()

def main():
    binary,model,kind=sys.argv[1:4]
    current=json.loads((ROOT/"modules/content.json").read_text())["modules"]["brain"]["prompt"]
    prepared=[java("prepare",q).splitlines() for q,_ in CASES]
    # Preserve the first input and test the exact simplified alternate independently.
    inputs=[x[0] for x in prepared]+[x[1] for x in prepared]
    with tempfile.TemporaryDirectory() as tmp:
        p=pathlib.Path(tmp)
        # Both passes use the exact signed policy; only the Gemma input format changes.
        (p/"policy").write_text(current+"\n"+current+"\n")
        (p/"questions").write_text("\n".join(inputs)+"\n")
        run=subprocess.run([binary,model,kind,str(p/"policy"),str(p/"questions")],stdout=subprocess.PIPE,text=True,check=True)
    records=[]
    for line in run.stdout.splitlines():
        if not line.startswith("EVAL\t"):continue
        _,v,i,t,ms,answer=line.split("\t",5)
        v,i=int(v),int(i)
        n=norm(answer)
        keywords=CASES[i%len(CASES)][1]
        abstain=bool(re.match(r"^\s*(?:eu\s+)?(?:nao sei|nao tenho|desculp[ea]|nao consigo|nao posso)",n))
        record={"policy":("legacy_format","plain_format")[v],"question":CASES[i%len(CASES)][0],"input":inputs[i],"alternate_input":i>=len(CASES),"answer":answer,"tokens":int(t),"ms":int(ms),"empty":not answer.strip(),"keyword_hit":any(k in n for k in keywords) if keywords else None,"abstention_prefix":abstain}
        records.append(record);print(json.dumps(record,ensure_ascii=False))
    assert len(records)==4*len(CASES)
    empty_count=sum(r["empty"] for r in records)
    # Raw format probes are diagnostics, not the user-visible answer. The Q8
    # baseline can legitimately emit 4 empty plain-format probes out of 56;
    # keep that observable, cap regressions at 10%, and require the bounded
    # recovery path below to return a nonempty final answer in every case.
    assert empty_count<=max(1,len(records)//10), f"too many empty diagnostic candidates: {empty_count}/{len(records)}"
    for policy in ("legacy_format","plain_format"):
        subset=[r for r in records if r["policy"]==policy and not r["alternate_input"] and r["keyword_hit"] is not None]
        print(json.dumps({"model":kind,"policy":policy,"keyword_hits":sum(r["keyword_hit"] for r in subset),"known_questions":len(subset),"abstention_prefixes":sum(r["abstention_prefix"] for r in subset)},ensure_ascii=False))
    # A diagnostic comparison only. Human review of answers is needed for semantic quality and hallucination.
    n=len(CASES)
    if kind=="qwen":
        assert all(a["answer"]==b["answer"] for a,b in zip(records[:2*n],records[2*n:])), "Qwen format should be unchanged"
    chosen=[]
    for i,(q,keys) in enumerate(CASES):
        first=records[i];alternative=records[(n if kind=="qwen" else 3*n)+i]
        recovered=java("retry",q,first["answer"],str(kind=="qwen").lower(),alternative["answer"])=="true"
        final=alternative if recovered else first
        chosen.append(final)
        print(json.dumps({"policy":"bounded_recovery","model":kind,"question":q,"first":first["answer"],"candidate":alternative["answer"],"answer":final["answer"],"recovered":recovered,"keyword_hit":final["keyword_hit"]},ensure_ascii=False))
    assert all(x["answer"].strip() for x in chosen), "bounded recovery returned an empty answer"
    known=[x for x,(_,keys) in zip(chosen,CASES) if keys]
    hits=sum(bool(x["keyword_hit"]) for x in known)
    required=(len(known)*7+9)//10
    assert hits>=required, f"factual regression: {hits}/{len(known)} keyword-grounded answers; minimum {required}"
    print(json.dumps({"model":kind,"policy":"bounded_recovery","keyword_hits":hits,"known_questions":len(known),"minimum_required":required,"empty_candidates":empty_count},ensure_ascii=False))
if __name__=="__main__":main()
