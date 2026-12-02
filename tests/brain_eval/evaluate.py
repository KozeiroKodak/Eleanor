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
    ("O que é fotossíntese?",["luz","plant","energia"]),
    ("Me explica o que é um triângulo.",["tres lados","3 lados","tres angulos"]),
    ("Como faço para apertar um parafuso?",["chave","gire","horario","parafusadeira"]),
    ("Qual foi a senha que eu inventei ontem?",[]),
]
def norm(s):
    return "".join(c for c in unicodedata.normalize("NFD",s.lower()) if unicodedata.category(c)!="Mn")
def main():
    binary,model,kind=sys.argv[1:4]
    previous="Responda em português brasileiro. Seja breve e precisa. Não invente fatos; se não souber, diga. Só se apresente se perguntarem."
    current=json.loads((ROOT/"modules/content.json").read_text())["modules"]["brain"]["prompt"]
    policies=[
        ("old",previous),
        ("r6",current),
        ("short_pt","Responda à pergunta em português brasileiro. Dê uma resposta direta e correta. Se faltarem informações, diga o que falta."),
        ("short_en","Answer the question directly in Brazilian Portuguese. Use factual knowledge. If information is missing, say what is missing."),
        ("simple","Responda em português brasileiro, de forma útil e direta. Explique o que sabe. Se a pergunta não estiver clara, peça um detalhe. Não invente informações.")
    ]
    with tempfile.TemporaryDirectory() as tmp:
        p=pathlib.Path(tmp)
        (p/"policy").write_text("\n".join(v for _,v in policies)+"\n")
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
        record={"policy":policies[v][0],"question":CASES[i][0],"answer":answer,"tokens":int(t),"ms":int(ms),"keyword_hit":any(k in n for k in keywords) if keywords else None,"abstention_prefix":abstain}
        records.append(record);print(json.dumps(record,ensure_ascii=False))
    assert len(records)==len(policies)*len(CASES)
    for policy,_ in policies:
        subset=[r for r in records if r["policy"]==policy and r["keyword_hit"] is not None]
        print(json.dumps({"model":kind,"policy":policy,"keyword_hits":sum(r["keyword_hit"] for r in subset),"known_questions":len(subset),"abstention_prefixes":sum(r["abstention_prefix"] for r in subset)},ensure_ascii=False))
    # A diagnostic comparison only. Human review of answers is needed for semantic quality and hallucination.
if __name__=="__main__":main()
