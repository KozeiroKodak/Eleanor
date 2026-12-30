import json, sys, re, math, unicodedata, hashlib
from pathlib import Path
IDS=("brain","eyes","vision","voice","knowledge")
def require(ok,msg):
    if not ok: raise ValueError(msg)
def keys(x,*k): require(type(x) is dict and set(x)==set(k),"invalid keys: "+str(k))
def integer(x,k,lo,hi): require(type(x[k]) is int and lo<=x[k]<=hi,"invalid "+k)
def number(x,k,lo,hi): require(type(x[k]) in (float,int) and math.isfinite(x[k]) and lo<=x[k]<=hi,"invalid "+k)
def flag(x,k):
    v=x[k]
    require(type(v) is bool or (type(v) is int and v in (0,1)),"invalid flag "+k)
def string(x,k,lo,hi): require(type(x[k]) is str and lo<=len(x[k].encode())<=hi and "\0" not in x[k],"invalid "+k)
def normalize(s): return " ".join("".join(c for c in unicodedata.normalize("NFD",s) if not unicodedata.category(c).startswith("M")).lower().split())
def canonical_value(value):
    if type(value) is float and value.is_integer():return int(value)
    if type(value) is list:return [canonical_value(x) for x in value]
    if type(value) is dict:return {k:canonical_value(v) for k,v in value.items()}
    return value
def module_hash(value): return hashlib.sha256(json.dumps(canonical_value(value),ensure_ascii=False,sort_keys=True,separators=(",",":")).encode()).hexdigest()
def validate_contract(d):
    c=d["contract"];keys(c,"issued_at_epoch","expires_at_epoch","base_revision","modules")
    for k in ("issued_at_epoch","expires_at_epoch","base_revision"): require(type(c[k]) is int,"invalid contract "+k)
    require(c["issued_at_epoch"]>0 and c["expires_at_epoch"]>c["issued_at_epoch"] and c["expires_at_epoch"]-c["issued_at_epoch"]<=7*86400000,"invalid contract window")
    require(0<=c["base_revision"]<d["revision"],"invalid contract base")
    m=d["modules"];require(type(c["modules"]) is dict and set(c["modules"])==set(m),"invalid contract module set")
    graph={}
    for name,entry in c["modules"].items():
        keys(entry,"sha256","depends");require(type(entry["sha256"]) is str and re.fullmatch("[0-9a-f]{64}",entry["sha256"]) and entry["sha256"]==module_hash(m[name]),"invalid module hash "+name)
        require(type(entry["depends"]) is dict,"invalid dependencies "+name);graph[name]=set(entry["depends"])
        for dep,version in entry["depends"].items(): require(dep in m and dep!=name and type(version) is int and 0<=version<=m[dep]["version"],"invalid dependency "+name)
    def visit(name,active,done):
        require(name not in active,"dependency cycle")
        if name in done:return
        active.add(name)
        for dep in graph[name]:visit(dep,active,done)
        active.remove(name);done.add(name)
    done=set()
    for name in graph:visit(name,set(),done)
UI_IDS={"home":["title","power","settings","summary","ota_status","prompt","run","cancel","response_title","response"],"settings":["brain_title","brain_select","session_profile","voice_title","speech_select","speech_lab","voice_help","review","filters","barge","barge_help","vision_title","camera_select","face_select","points","engines_hub","connectors","plugins","learnings","ota_title","ota_check","revert","restore","system_title","system_info"],"robot":["robot_status","camera_status","face_status","face_metrics","robot_answer","transcript","camera","face","points","speech","hear","automatic","filters","barge","barge_help","ota_status","power_off"]}
# Registro legado de settings (UI version<10, pré-reorganização da seção 6): mantido apenas
# para validar conteúdo antigo durante upgrade; conteúdo novo usa sempre UI_IDS["settings"].
UI_IDS_LEGACY_SETTINGS=["brain_title","brain_select","gemma4","gemma8","qwen","model_import","voice_title","speech_select","vosk","whisper","speech_lab","voice_help","review","filters","barge","barge_help","vision_title","camera_select","face_select","points","connectors","plugins","learnings","ota_title","ota_check","revert","restore","system_title","system_info"]
UI_OPTIONAL={"home":["summary"],"settings":["speech_lab","voice_help","barge_help"],"robot":["face_metrics","robot_answer","transcript"]}
UI_LABELS=set(["title","power","settings","run","cancel","response_title","brain_title","gemma4","gemma8","qwen","model_import","voice_title","speech_lab","review","filters","barge","vision_title","points","connectors","plugins","learnings","ota_title","revert","restore","system_title","power_off","automatic","session_profile","engines_hub"])
UI_LABELS_V10={"session_profile","engines_hub"}
def validate_ui(u,min_core,strict=True):
    keys(u,"version","order","hidden","labels","padding_dp","section_sp","robot_controls_pct",*(k for k in ("theme","groups") if k in u))
    if "theme" in u:
        t=u["theme"]
        keys(t,"background","surface","text","muted","accent","button_text","radius_dp","button_height_dp","gap_dp")
        for k in ("background","surface","text","muted","accent","button_text"): require(type(t[k]) is str and re.fullmatch(r"#[0-9a-fA-F]{6}([0-9a-fA-F]{2})?",t[k]),"invalid theme color")
        for k,lo,hi in (("radius_dp",0,40),("button_height_dp",36,80),("gap_dp",0,32)): integer(t,k,lo,hi)
    if "groups" in u:
        require(u["version"]>=7 and min_core>=42,"grouped UI needs core 42")
        groups=u["groups"];require(type(groups) is list and 1<=len(groups)<=12,"invalid groups")
        used=[]
        for g in groups:
            keys(g,"title","description","ids",*(k for k in ("section","icon") if k in g));string(g,"title",1,80);string(g,"description",1,160)
            for k,limit in (("section",40),("icon",8)):
                if k in g:
                    require(u["version"]>=8 and min_core>=43,"visual metadata needs core 43")
                    v=g[k];require(type(v) is str and len(v.encode("utf-16-le"))//2<=limit and not any(ord(c)<32 or 127<=ord(c)<=159 for c in v),"invalid group "+k)
            require(type(g["ids"]) is list and len(g["ids"])>0 and all(type(x) is str for x in g["ids"]),"invalid group controls")
            used.extend(g["ids"])
        require(sorted(used)==sorted(UI_IDS["settings"] if u["version"]>=10 else UI_IDS_LEGACY_SETTINGS),"invalid grouped control coverage")
    integer(u,"version",1,2100000000);integer(u,"padding_dp",8,24);integer(u,"section_sp",16,24);integer(u,"robot_controls_pct",45,80)
    keys(u["order"],*UI_IDS);keys(u["hidden"],*UI_IDS)
    for k,ids in UI_IDS.items():
        a,b=u["order"][k],u["hidden"][k]
        if k=="settings" and u["version"]<10: ids=list(UI_IDS_LEGACY_SETTINGS)
        if k=="settings" and u["version"]<2: ids=[i for i in ids if i!="connectors"]
        if k=="settings" and u["version"]<3: ids=[i for i in ids if i not in ("plugins","model_import")]
        if k=="settings" and u["version"]<5: ids=[i for i in ids if i!="speech_lab"]
        if k=="settings" and u["version"]<6: ids=[i for i in ids if i!="learnings"]
        if k=="robot" and u["version"]<7: ids=[i for i in ids if i!="barge_help"]
        if u["version"]>=2: require(min_core>=15,"UI v2 needs core 15")
        if u["version"]>=3: require(min_core>=19,"UI v3 needs core 19")
        if u["version"]>=5: require(min_core>=31,"UI v5 needs core 31")
        if u["version"]>=6: require(min_core>=34,"UI v6 needs core 34")
        if k=="robot" and not strict:
            # Legacy robot layouts (pre-barge_help contract) remain upgradeable; new content is always validated strictly.
            require(type(a) is list and all(type(x) is str for x in a) and len(a)==len(set(a)) and set(a)<=set(UI_IDS["robot"]),"invalid UI order "+k)
        elif k=="robot" and u["version"]<7:
            require(type(a) is list and all(type(x) is str for x in a) and set(ids)<=set(a)<=set(UI_IDS["robot"]),"invalid UI order "+k)
        else:
            require(type(a) is list and all(type(x) is str for x in a) and sorted(a)==sorted(ids),"invalid UI order "+k)
        require(type(b) is list and all(type(x) is str for x in b) and len(b)==len(set(b)) and set(b)<=set(UI_OPTIONAL[k]),"invalid UI hidden "+k)
    allowed_labels=UI_LABELS-set()
    if u["version"]<10: allowed_labels-=UI_LABELS_V10
    if u["version"]<5: allowed_labels-={"speech_lab"}
    if u["version"]<6: allowed_labels-={"learnings"}
    if u["version"]<3: allowed_labels-=({"plugins","model_import"} if u["version"]>=2 else {"plugins","connectors","model_import"})
    require(type(u["labels"]) is dict and set(u["labels"])<=allowed_labels,"invalid UI labels")
    for k,s in u["labels"].items():
        string(u["labels"],k,1,120);require(s.strip() and not any(ord(ch)<32 or 127<=ord(ch)<=159 for ch in s),"invalid UI label")
def validate_runtime(s):
    fields=("version","threads_max","batch_threads_max","context_max","batch_max","output_max","qwen_cache_ms","gemma_cache_ms")
    if "session" in s:
        keys(s,*fields,"session");integer(s,"version",2,2100000000)
        a=s["session"];keys(a,"mode","reserve_mib","compact_tokens");require(a["mode"] in ("economy","adaptive","continuous"),"invalid session mode")
        integer(a,"reserve_mib",700,2400);integer(a,"compact_tokens",16,64)
    else: keys(s,*fields)
    for k,lo,hi in (("version",1,2100000000),("threads_max",1,6),("batch_threads_max",1,6),("context_max",512,2048),("batch_max",32,256),("output_max",16,128),("qwen_cache_ms",0,15000),("gemma_cache_ms",0,45000)):integer(s,k,lo,hi)
    require(s["context_max"] in (512,1024,2048) and s["batch_max"] in (32,64,128,256),"invalid runtime profile")
INTEGRATION_LABELS=set(["plugins_title","plugins_back","plugins_intro","wikipedia_name","wikipedia_help","duckduckgo_name","duckduckgo_help","openmeteo_name","openmeteo_help","gemini_name","gemini_help","city","diagnostic_help","connectors_title","connectors_back","connectors_intro","active","available","empty","all_added","future_title","future_help","supabase_name","supabase_help","github_name","github_help","add","remove","test"])
def validate_integrations(i):
    fields=("version","plugin_order","research_order","connector_order","diagnostics","labels","connect_ms","read_ms","ota_poll_ms")
    if "auxiliary_policy" in i or "auxiliary_prompt" in i:
        if "live_phrases" in i:
            keys(i,*fields,"general_policy","weather_tool","auxiliary_policy","auxiliary_prompt","live_phrases")
            integer(i,"version",7,2100000000)
            a=i["live_phrases"];require(type(a) is list and len(a)<=48 and all(type(s) is str and 3<=len(s)<=64 and re.fullmatch("[a-z0-9]+(?: [a-z0-9]+)*",s) for s in a) and len(set(a))==len(a),"invalid live phrases")
        else: keys(i,*fields,"general_policy","weather_tool","auxiliary_policy","auxiliary_prompt")
        integer(i,"version",5,2100000000)
        for k in ("general_policy","weather_tool","auxiliary_policy"): require(i[k] in ("enabled","disabled"),"invalid "+k)
        string(i,"auxiliary_prompt",1,480)
        require(not any(ord(c)<32 or ord(c)==127 for c in i["auxiliary_prompt"]),"invalid auxiliary prompt")
    elif "general_policy" in i:
        if "weather_tool" in i:
            keys(i,*fields,"general_policy","weather_tool");integer(i,"version",3,2100000000);require(i["weather_tool"] in ("enabled","disabled"),"invalid weather tool")
        else: keys(i,*fields,"general_policy")
        integer(i,"version",2,2100000000);require(i["general_policy"] in ("enabled","disabled"),"invalid Gemini general policy")
    else: keys(i,*fields)
    integer(i,"version",1,2100000000);integer(i,"connect_ms",2000,10000);integer(i,"read_ms",3000,15000);integer(i,"ota_poll_ms",120000,900000)
    for k,expected in (("plugin_order",["wikipedia","duckduckgo","openmeteo","gemini"]),("research_order",["wikipedia","duckduckgo","gemini"]),("connector_order",["supabase","github"])):
        a=i[k];require(type(a) is list and all(type(x) is str for x in a) and sorted(a)==sorted(expected),"invalid adapter order")
    a=i["diagnostics"];require(type(a) is list and 1<=len(a)<=12,"invalid diagnostics")
    ids=set()
    for x in a:
        keys(x,"id","label");string(x,"id",1,40);require(re.fullmatch("[a-z][a-z0-9_]{0,39}",x["id"]) and x["id"] not in ids,"invalid diagnostic id");ids.add(x["id"])
        string(x,"label",1,160);require(x["label"].strip() and not any(ord(ch)<32 or 127<=ord(ch)<=159 for ch in x["label"]),"invalid diagnostic label")
    require(type(i["labels"]) is dict and set(i["labels"])<=INTEGRATION_LABELS,"invalid integration labels")
    for k,v in i["labels"].items():
        string(i["labels"],k,1,480);require(v.strip() and not any(ord(ch)<32 or 127<=ord(ch)<=159 for ch in v),"invalid integration label")
def validate_catalog(c):
    keys(c,"version","gguf","whisper");integer(c,"version",1,2100000000)
    for k,reserved in (("gguf",{"Q4_K_M","Q8_0","QWEN_CODER_Q4_K_M"}),("whisper",{"VOSK","TINY","BASE","SMALL","ANDROID_ON_DEVICE","ANDROID_NETWORK"})):
        a=c[k];require(type(a) is list and len(a)<=16,"invalid catalog size");ids=set(reserved)
        for x in a:
            keys(x,"id","label","sha256",*(("family","max_bytes") if k=="gguf" else ("max_mib","min_ram_mib")))
            string(x,"id",2,40);require(re.fullmatch("[A-Z][A-Z0-9_]{1,39}",x["id"]) and x["id"] not in ids,"invalid catalog id");ids.add(x["id"])
            string(x,"label",1,120);require(x["label"].strip() and not any(ord(ch)<32 or 127<=ord(ch)<=159 for ch in x["label"]),"invalid model label")
            string(x,"sha256",64,64);require(re.fullmatch("[0-9a-f]{64}",x["sha256"]),"invalid model sha")
            if k=="gguf":
                require(x["family"] in ("gemma3","qwen2"),"unsupported family");integer(x,"max_bytes",1000000,1200000000 if x["family"]=="qwen2" else 350000000)
            else:
                integer(x,"max_mib",1,210);integer(x,"min_ram_mib",950,2048)
def validate_providers(p,min_core, strict=True, revision=None):
    if strict:
        providers_intro_revision = 28
        if revision is not None and revision > providers_intro_revision:
            require(min_core>=37,"providers module needs core 37")
    required_module_keys = ["schema","version","providers","discovery","routing"]
    for k in required_module_keys:
        if k not in p:
            raise ValueError("missing module key: "+k)
    integer(p,"schema",1,1);integer(p,"version",1,2100000000)
    require(type(p["providers"]) is list,"providers must be list")
    for prov in p["providers"]:
        req = ["id","name","type","endpoint","authType","authHeader","enabled","priority"]
        for k in req:
            if k not in prov:
                raise ValueError("provider missing key: "+k)
        opt = ["modelsEndpoint","defaultModel","metadata"]
        known = set(["id","name","type","endpoint","authType","authHeader","enabled","priority","modelsEndpoint","defaultModel","metadata"])
        for k in prov:
            if k not in known:
                raise ValueError("provider unexpected key: "+k)
        string(prov,"id",1,40);require(re.fullmatch("[a-z][a-z0-9-]{0,39}",prov["id"]),"invalid provider id")
        string(prov,"name",1,80);require(prov["name"].strip(),"empty provider name")
        require(prov["type"] in ("openai-compatible","anthropic-compatible","gemini","custom"),"invalid provider type")
        string(prov,"endpoint",1,512);require(prov["endpoint"].startswith("https://"),"endpoint must be HTTPS")
        require(prov["authType"] in ("bearer","api-key","oauth","none"),"invalid authType")
        string(prov,"authHeader",1,80)
        flag(prov,"enabled");integer(prov,"priority",1,1000)
        if "modelsEndpoint" in prov:
            string(prov,"modelsEndpoint",1,512);require(prov["modelsEndpoint"].startswith("https://"),"modelsEndpoint must be HTTPS")
        if "defaultModel" in prov:
            string(prov,"defaultModel",1,120)
        if "metadata" in prov:
            require(type(prov["metadata"]) is dict,"metadata must be object")
        integer(prov,"priority",1,1000)
    d=p["discovery"];required_discovery=["enabled","intervalHours","timeoutSeconds","cacheTtlHours"]
    for k in required_discovery:
        if k not in d: raise ValueError("discovery missing key: "+k)
    flag(d,"enabled");integer(d,"intervalHours",1,168);integer(d,"timeoutSeconds",5,60);integer(d,"cacheTtlHours",1,720)
    r=p["routing"];required_routing=["fallbackOrder","autoSelect","preferFree","maxRetries","timeoutSeconds"]
    for k in required_routing:
        if k not in r: raise ValueError("routing missing key: "+k)
    require(type(r["fallbackOrder"]) is list,"fallbackOrder must be list")
    for pid in r["fallbackOrder"]:
        require(type(pid) is str and 1 <= len(pid.encode()) <= 40 and "\0" not in pid and re.fullmatch("[a-z][a-z0-9-]{0,39}", pid), "invalid fallback provider id")
    flag(r,"autoSelect");flag(r,"preferFree");integer(r,"maxRetries",0,10);integer(r,"timeoutSeconds",5,300)

def validate(d, strict=True):
    require(type(d) is dict and d.get("schema") in (1,2),"invalid schema")
    keys(d,"schema","revision","min_core","modules",*(("contract",) if d["schema"]==2 else ()))
    integer(d,"schema",1,2);integer(d,"revision",1,2100000000);integer(d,"min_core",6,2100000000)
    if d["schema"]==2:require(d["min_core"]>=36,"contract needs core 36")
    m=d["modules"]
    # Extra modules that require min_core >= 13 (excluding providers which has its own check)
    extra_modules = [k for k in ("ui","runtime","integrations","catalog") if k in m]
    # All module keys including providers
    all_extra = [k for k in ("ui","runtime","integrations","catalog","providers") if k in m]
    keys(m,*IDS,*all_extra)
    if strict:
        if extra_modules: require(d["min_core"]>=13,"extra modules need core 13")
        # Providers module: require min_core >= 37 for new manifests (revision > 28, after providers introduction)
        # Allow revision 28 (introduction revision) as transition period for legitimate legacy compatibility
        if "providers" in m:
            providers_intro_revision = 28
            if d.get("revision", 0) > providers_intro_revision:
                require(d["min_core"]>=37,"providers module needs core 37")
            validate_providers(m["providers"],d["min_core"], strict=True, revision=d.get("revision"))
    else:
        # Upgrade path: validate providers structure but allow min_core < 37
        if "providers" in m:
            validate_providers(m["providers"],d["min_core"], strict=False)
    if "ui" in m: validate_ui(m["ui"],d["min_core"],strict)
    if "runtime" in m:
        validate_runtime(m["runtime"])
        if "session" in m["runtime"]: require(d["min_core"]>=27,"session needs core 27")
    if "integrations" in m:
        require(d["min_core"]>=19,"integrations need core 19");validate_integrations(m["integrations"])
        if "general_policy" in m["integrations"]: require(d["min_core"]>=20,"Gemini general needs core 20")
        if "weather_tool" in m["integrations"]: require(d["min_core"]>=21,"Gemini weather tool needs core 21")
        if "auxiliary_policy" in m["integrations"]: require(d["min_core"]>=22,"auxiliary research needs core 22")
        if "live_phrases" in m["integrations"]: require(d["min_core"]>=24,"live phrases need core 24")
    if "catalog" in m:
        require(d["min_core"]>=19,"catalog needs core 19");validate_catalog(m["catalog"])
    for k in IDS: integer(m[k],"version",1,2100000000)
    if "providers" in m: integer(m["providers"],"version",1,2100000000)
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
    v=m["vision"]
    if "performance" in v:
        require(d["min_core"]>=25,"performance needs core 25");integer(v,"version",2,2100000000)
        keys(v,"version","interval_ms","face_hold_ms","alternate_ms","performance")
        p=v["performance"];keys(p,"eyes_fps","reduced_fps","idle_ms","voice_ms","busy_ms","capture_fps","camera_width","metrics_ms")
        for k,lo,hi in (("eyes_fps",30,60),("reduced_fps",15,30),("idle_ms",300,2000),("voice_ms",200,2000),("busy_ms",500,2000),("capture_fps",5,30),("camera_width",480,640),("metrics_ms",1000,5000)): integer(p,k,lo,hi)
    else: keys(v,"version","interval_ms","face_hold_ms","alternate_ms")
    integer(v,"interval_ms",200,2000);integer(v,"face_hold_ms",500,5000);integer(v,"alternate_ms",4000,30000)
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
    if d["schema"]==2:validate_contract(d)
    require(len(json.dumps(d,ensure_ascii=False,separators=(",",":")).encode())<=80000,"payload too large")
    return d
def upgrade(old,new):
    validate(old, strict=False);validate(new);require(new["revision"]>old["revision"],"revision must increase")
    require(new["min_core"]>=old["min_core"],"core floor cannot decrease")
    if new["schema"]==2:require(new["contract"]["base_revision"]==old["revision"],"contract base mismatch")
    for k in ("ui","runtime","integrations","catalog","providers"):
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
