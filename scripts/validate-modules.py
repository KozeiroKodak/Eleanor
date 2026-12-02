import json, sys, re, math, unicodedata
from pathlib import Path
IDS=("brain","eyes","vision","voice","knowledge")
def require(ok,msg):
    if not ok: raise ValueError(msg)
def keys(x,*k): require(type(x) is dict and set(x)==set(k),"invalid keys: "+str(k))
def integer(x,k,lo,hi): require(type(x[k]) is int and lo<=x[k]<=hi,"invalid "+k)
def number(x,k,lo,hi): require(type(x[k]) in (float,int) and math.isfinite(x[k]) and lo<=x[k]<=hi,"invalid "+k)
def string(x,k,lo,hi): require(type(x[k]) is str and lo<=len(x[k].encode())<=hi and "\0" not in x[k],"invalid "+k)
def normalize(s): return " ".join("".join(c for c in unicodedata.normalize("NFD",s) if not unicodedata.category(c).startswith("M")).lower().split())
UI_IDS={"home":["title","power","settings","summary","ota_status","prompt","run","cancel","response_title","response"],"settings":["brain_title","brain_select","gemma4","gemma8","qwen","voice_title","speech_select","vosk","whisper","voice_help","review","filters","barge","barge_help","vision_title","camera_select","face_select","points","connectors","ota_title","ota_check","revert","restore","system_title","system_info"],"robot":["robot_status","camera_status","face_status","face_metrics","robot_answer","transcript","camera","face","points","speech","hear","automatic","filters","barge","ota_status","power_off"]}
UI_OPTIONAL={"home":["summary"],"settings":["voice_help","barge_help"],"robot":["face_metrics","robot_answer","transcript"]}
UI_LABELS=set(["title","power","settings","run","cancel","response_title","brain_title","gemma4","gemma8","qwen","voice_title","review","filters","barge","vision_title","points","connectors","ota_title","revert","restore","system_title","power_off","automatic"])
def validate_ui(u,min_core):
    keys(u,"version","order","hidden","labels","padding_dp","section_sp","robot_controls_pct")
    integer(u,"version",1,2100000000);integer(u,"padding_dp",8,24);integer(u,"section_sp",16,24);integer(u,"robot_controls_pct",45,80)
    keys(u["order"],*UI_IDS);keys(u["hidden"],*UI_IDS)
    for k,ids in UI_IDS.items():
        a,b=u["order"][k],u["hidden"][k]
        if k=="settings" and u["version"]<2: ids=[i for i in ids if i!="connectors"]
        if u["version"]>=2: require(min_core>=15,"UI v2 needs core 15")
        require(type(a) is list and all(type(x) is str for x in a) and sorted(a)==sorted(ids),"invalid UI order "+k)
        require(type(b) is list and all(type(x) is str for x in b) and len(b)==len(set(b)) and set(b)<=set(UI_OPTIONAL[k]),"invalid UI hidden "+k)
    require(type(u["labels"]) is dict and set(u["labels"])<=(UI_LABELS if u["version"]>=2 else UI_LABELS-{"connectors"}),"invalid UI labels")
    for k,s in u["labels"].items():
        string(u["labels"],k,1,120);require(s.strip() and not any(ord(ch)<32 or 127<=ord(ch)<=159 for ch in s),"invalid UI label")
def validate_runtime(s):
    keys(s,"version","threads_max","batch_threads_max","context_max","batch_max","output_max","qwen_cache_ms","gemma_cache_ms")
    for k,lo,hi in (("version",1,2100000000),("threads_max",1,6),("batch_threads_max",1,6),("context_max",512,2048),("batch_max",32,256),("output_max",16,128),("qwen_cache_ms",0,15000),("gemma_cache_ms",0,45000)):integer(s,k,lo,hi)
    require(s["context_max"] in (512,1024,2048) and s["batch_max"] in (32,64,128,256),"invalid runtime profile")
def validate(d):
    keys(d,"schema","revision","min_core","modules")
    integer(d,"schema",1,1);integer(d,"revision",1,2100000000);integer(d,"min_core",6,2100000000)
    m=d["modules"]
    extra=[k for k in ("ui","runtime") if k in m]
    keys(m,*IDS,*extra)
    if extra: require(d["min_core"]>=13,"extra modules need core 13")
    if "ui" in m: validate_ui(m["ui"],d["min_core"])
    if "runtime" in m: validate_runtime(m["runtime"])
    for k in IDS: integer(m[k],"version",1,2100000000)
    b=m["brain"]
    cognitive=any(k in b for k in ("plain_gemma","retry","memory_turns"))
    if cognitive:
        require(d["min_core"]>=14,"cognition needs core 14")
        keys(b,"version","prompt","plain_gemma","retry","memory_turns")
        for k in ("plain_gemma","retry","memory_turns"):integer(b,k,0,1)
    else: keys(b,"version","prompt")
    string(b,"prompt",1,1024)
    e=m["eyes"];keys(e,"version","smoothing","blink_ms","hold_ms","travel_x","travel_y","color")
    number(e,"smoothing",.08,.5);integer(e,"blink_ms",2000,15000);integer(e,"hold_ms",500,5000)
    number(e,"travel_x",.1,.65);number(e,"travel_y",.1,.55);string(e,"color",7,7);require(re.fullmatch("#[0-9a-fA-F]{6}",e["color"]),"invalid color")
    v=m["vision"];keys(v,"version","interval_ms","face_hold_ms","alternate_ms");integer(v,"interval_ms",200,2000);integer(v,"face_hold_ms",500,5000);integer(v,"alternate_ms",4000,30000)
    s=m["voice"]
    extended=any(k in s for k in ("start_silence_ms","end_silence_ms","confidence_min"))
    whisper=any(k in s for k in ("whisper_vad_dbfs","whisper_threads_max"))
    neural=any(k in s for k in ("vad_threshold","barge_threshold","audio_filters"))
    if neural:
        require(d["min_core"]>=10,"neural voice needs core 10")
        keys(s,"version","listen_ms","rate","pitch","start_silence_ms","end_silence_ms","confidence_min","whisper_vad_dbfs","whisper_threads_max","vad_threshold","barge_threshold","audio_filters")
        number(s,"vad_threshold",.3,.9);number(s,"barge_threshold",.65,.95);integer(s,"audio_filters",0,1)
        number(s,"whisper_vad_dbfs",-55,-25);integer(s,"whisper_threads_max",1,6)
    elif whisper:
        require(d["min_core"]>=8,"whisper needs core 8")
        keys(s,"version","listen_ms","rate","pitch","start_silence_ms","end_silence_ms","confidence_min","whisper_vad_dbfs","whisper_threads_max")
        number(s,"whisper_vad_dbfs",-55,-25);integer(s,"whisper_threads_max",1,6)
    elif extended:
        require(d["min_core"]>=7,"voice settings need core 7")
        keys(s,"version","listen_ms","rate","pitch","start_silence_ms","end_silence_ms","confidence_min")
    if extended:
        integer(s,"start_silence_ms",2000,10000);integer(s,"end_silence_ms",800,3000);number(s,"confidence_min",.5,.95)
    else: keys(s,"version","listen_ms","rate","pitch")
    integer(s,"listen_ms",3000,20000);number(s,"rate",.7,1.3);number(s,"pitch",.7,1.3)
    k=m["knowledge"];keys(k,"version","entries");require(type(k["entries"]) is list and len(k["entries"])<=100,"invalid entries")
    seen=set()
    for a in k["entries"]:
        keys(a,"question","answer");string(a,"question",1,200);string(a,"answer",1,500)
        q=normalize(a["question"]);require(q and q not in seen,"duplicate question");seen.add(q)
    require(len(json.dumps(d,ensure_ascii=False,separators=(",",":")).encode())<=80000,"payload too large")
    return d
def upgrade(old,new):
    validate(old);validate(new);require(new["revision"]>old["revision"],"revision must increase")
    require(new["min_core"]>=old["min_core"],"core floor cannot decrease")
    for k in ("ui","runtime"):
        if k in old["modules"]:
            require(k in new["modules"],"module downgrade "+k)
            a,b=old["modules"][k],new["modules"][k]
            require(b["version"]>=a["version"] and (a==b or b["version"]>a["version"]),"version unchanged or downgrade "+k)
    for k in IDS:
        a,b=old["modules"][k],new["modules"][k]
        require(b["version"]>=a["version"],"module downgrade "+k)
        require(a==b or b["version"]>a["version"],"module version unchanged "+k)
if __name__=="__main__":
    validate(json.loads(Path(sys.argv[1]).read_text()));print("Modules OK")
