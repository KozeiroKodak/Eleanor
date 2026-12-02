"""Compare actual model outputs; keyword indicators are diagnostic, not factual certification."""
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
]
def norm(s):
    return "".join(c for c in unicodedata.normalize("NFD",s.lower()) if unicodedata.category(c)!="Mn")
def main():
    binary,model,kind=sys.argv[1:4]
    previous="Responda em português brasileiro. Seja breve e precisa. Não invente fatos; se não souber, diga. Só se apresente se perguntarem."
    current=json.loads((ROOT/"modules/content.json").read_text())["modules"]["brain"]["prompt"]
    with tempfile.TemporaryDirectory() as tmp:
        p=pathlib.Path(tmp)
        (p/"policy").write_text(previous+"\n"+current+"\n")
        (p/"questions").write_text("\n".join(q for q,_ in CASES)+"\n")
        run=subprocess.run([binary,model,kind,str(p/"policy"),str(p/"questions")],stdout=subprocess.PIPE,text=True,check=True)
    records=[]
    for line in run.stdout.splitlines():
        if not line.startswith("EVAL\t"):continue
        _,v,i,t,ms,answer=line.split("\t",5)
        v,i=int(v),int(i)
        n=norm(answer)
        keywords=CASES[i][1]
        abstain=bool(re.match(r"^\s*(?:eu\s+)?(?:nao sei|nao tenho|desculp[ea]|nao consigo|nao posso)",n))
        record={"policy":("old","new")[v],"question":CASES[i][0],"answer":answer,"tokens":int(t),"ms":int(ms),"keyword_hit":any(k in n for k in keywords) if keywords else None,"abstention_prefix":abstain}
        records.append(record);print(json.dumps(record,ensure_ascii=False))
    assert len(records)==2*len(CASES)
    for policy in ("old","new"):
        subset=[r for r in records if r["policy"]==policy and r["keyword_hit"] is not None]
        print(json.dumps({"model":kind,"policy":policy,"keyword_hits":sum(r["keyword_hit"] for r in subset),"known_questions":len(subset),"abstention_prefixes":sum(r["abstention_prefix"] for r in subset)},ensure_ascii=False))
    # A diagnostic comparison only. Human review of answers is needed for semantic quality and hallucination.
if __name__=="__main__":main()
