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
def validate(d):
    keys(d,"schema","revision","min_core","modules")
    integer(d,"schema",1,1);integer(d,"revision",1,2100000000);integer(d,"min_core",6,2100000000)
    m=d["modules"];keys(m,*IDS)
    for k in IDS: integer(m[k],"version",1,2100000000)
    b=m["brain"];keys(b,"version","prompt");string(b,"prompt",1,1024)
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
    for k in IDS:
        a,b=old["modules"][k],new["modules"][k]
        require(b["version"]>=a["version"],"module downgrade "+k)
        require(a==b or b["version"]>a["version"],"module version unchanged "+k)
if __name__=="__main__":
    validate(json.loads(Path(sys.argv[1]).read_text()));print("Modules OK")
