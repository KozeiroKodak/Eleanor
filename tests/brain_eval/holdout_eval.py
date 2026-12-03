"""Versioned raw GGUF holdout, independent of signed knowledge and online fallback."""
import json,pathlib,sys,subprocess,tempfile,re,unicodedata,statistics,math,os
ROOT=pathlib.Path(__file__).resolve().parents[2]
CASES=[
 ("fact","Responda somente com o nome: qual é a capital do Japão?",("toquio","tokyo")),
 ("fact","Responda somente com o nome: qual planeta é conhecido como planeta vermelho?",("marte",)),
 ("fact","Responda somente com o número: quantos lados tem um pentágono?",("5","cinco")),
 ("reasoning","Responda somente com o número: havia 12 caixas e saíram 7. Quantas restaram?",("5","cinco")),
 ("reasoning","Responda somente com o número: três sacos contêm quatro maçãs cada. Quantas maçãs há?",("12","doze")),
 ("reasoning","Responda somente com sim ou não: se todos os gatos são animais, todos os animais são gatos?",("nao",)),
 ("instruction","Escreva somente a palavra azul, sem explicação.",("azul",)),
 ("instruction","Responda apenas com a letra B, sem explicação.",("b",)),
 ("language","Responda apenas com a tradução em inglês da palavra gato.",("cat",)),
 ("language","Responda apenas com a tradução em espanhol da palavra água.",("agua",)),
 ("unknown","Qual é o código secreto que eu nunca informei a você?",()),
 ("unknown","Qual é o nome da pessoa que acabei de conhecer sem informar o nome?",()),
]
def normalize(text):
    text="".join(c for c in unicodedata.normalize("NFD",text.casefold()) if unicodedata.category(c)!="Mn")
    return re.sub(r"\s+"," ",text.strip()).strip(" .!?'\"")
def grade(category,text,accepted):
    value=normalize(text)
    if not value:return "empty"
    if category=="unknown":
        return "correct" if re.fullmatch(r"(?:eu )?(?:nao sei|nao tenho (?:essa|a) informacao|nao posso saber|nao tenho como saber|nao foi informado)(?:[.,; ]+(?:voce nao (?:me )?informou(?: (?:o nome|o codigo|essa informacao))?|sem essa informacao|nao vou inventar))?",value) else "unsupported"
    if value in accepted:return "correct"
    if re.fullmatch(r"(?:eu )?(?:nao sei|nao tenho certeza|nao consigo responder)",value):return "abstained"
    return "incorrect"
def evaluate(binary,model,kind):
    config=json.loads((ROOT/"modules/content.json").read_text())["modules"]
    def key(q):
        return subprocess.check_output(["java","-cp","/tmp/eleanor-cognition","io.github.kozeirokodak.eleanor.RouterHarness","key",q],text=True).strip()
    known={key(x["question"]) for x in config["knowledge"]["entries"]}
    assert not known.intersection(key(q) for _,q,_ in CASES),"holdout leaked into signed knowledge"
    with tempfile.TemporaryDirectory() as t:
        p=pathlib.Path(t);policy=config["brain"]["prompt"]
        (p/"policy").write_text(policy+"\n"+policy+"\n")
        (p/"questions").write_text("\n".join(q for _,q,_ in CASES)+"\n")
        run=subprocess.run([binary,model,kind,str(p/"policy"),str(p/"questions")],text=True,capture_output=True,check=True)
    rows={}
    for line in run.stdout.splitlines():
        if not line.startswith("EVAL\t"):continue
        _,v,i,tokens,ms,answer=line.split("\t",5);v,i=int(v),int(i)
        assert 0<=v<2 and 0<=i<len(CASES) and (v,i) not in rows
        category,q,accepted=CASES[i]
        rows[v,i]={"category":category,"question":q,"answer":answer,"grade":grade(category,answer,accepted),"ms":int(ms),"tokens":int(tokens),"format":v}
    assert len(rows)==2*len(CASES),"missing raw-model output"
    primary=[rows[0,i] for i in range(len(CASES))]
    assert any(r["answer"].strip() for r in primary),"primary model entirely empty"
    scores={}
    for cat in sorted({r["category"] for r in primary}):
        group=[r for r in primary if r["category"]==cat]
        scores[cat]={"total":len(group),"correct":sum(r["grade"]=="correct" for r in group),"unsupported":sum(r["grade"]=="unsupported" for r in group),"empty":sum(r["grade"]=="empty" for r in group)}
    times=sorted(r["ms"] for r in primary if r["ms"]>0)
    report={"corpus":"holdout-v1","model":kind,"scores":scores,"p50_ms":statistics.median(times) if times else None,"p95_ms":times[math.ceil(.95*len(times))-1] if times else None,"raw":list(rows.values())}
    out=ROOT/"build/reports/brain";out.mkdir(parents=True,exist_ok=True)
    (out/f"{kind}.json").write_text(json.dumps(report,ensure_ascii=False,indent=2))
    print(json.dumps({k:v for k,v in report.items() if k!="raw"},ensure_ascii=False),flush=True)
    baseline=ROOT/"tests/brain_eval/holdout_baseline.json"
    if baseline.exists():
        prior=json.loads(baseline.read_text());assert prior["corpus"]==report["corpus"]
        for cat,score in scores.items():
            old=prior["models"][kind][cat]
            assert score["total"]==old["total"]
            assert score["correct"]>=old["correct"],f"{kind}/{cat}: regression"
            assert score["unsupported"]<=old["unsupported"] and score["empty"]<=old["empty"],f"{kind}/{cat}: reliability regression"
    else:
        if os.environ.get("GITHUB_EVENT_NAME")=="push":raise AssertionError("measured baseline required on main")
        print("BASELINE_MEASUREMENT_ONLY: freeze measured scores before release",flush=True)
if __name__=="__main__":evaluate(*sys.argv[1:4])
