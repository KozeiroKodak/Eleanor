#!/usr/bin/env python3
"""Generate a deterministic CycloneDX inventory from pinned project metadata."""
import json,re,sys
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
OUT=Path(sys.argv[1]) if len(sys.argv)>1 else ROOT/"build/reports/eleanor-sbom.cdx.json"
gradle=(ROOT/"android/app/build.gradle").read_text()
components=[]
seen=set()
for scope,coordinate in re.findall(r"(?m)^\s*(implementation|testImplementation)\s+(?:platform\()?['\"]([^'\"]+)['\"]",gradle):
    parts=coordinate.split(":")
    if len(parts)!=3:continue
    group,name,version=parts;key=(group,name,version)
    if key in seen:continue
    seen.add(key);components.append({"type":"library","group":group,"name":name,"version":version,"scope":"required" if scope=="implementation" else "optional","purl":f"pkg:maven/{group}/{name}@{version}"})
models=json.loads((ROOT/"brain/models.json").read_text())
engine=models["engine"]
components.append({"type":"library","name":engine["name"],"version":engine["commit"],"purl":f"pkg:github/ggml-org/llama.cpp@{engine['commit']}"})
whisper=re.search(r"inputs\.property\('whisperCommit',\s*'([a-f0-9]{40})'\)",gradle)
if whisper:components.append({"type":"library","name":"whisper.cpp","version":whisper.group(1),"purl":f"pkg:github/ggml-org/whisper.cpp@{whisper.group(1)}"})
for model in models["models"]:
    components.append({"type":"machine-learning-model","name":model.get("family",models["family"])+" "+model["quant"],"version":model["sha256"][:12],"hashes":[{"alg":"SHA-256","content":model["sha256"]}],"properties":[{"name":"eleanor:file","value":model["file"]}]})
bom={"bomFormat":"CycloneDX","specVersion":"1.6","version":1,"metadata":{"component":{"type":"application","name":"Eleanor","version":re.search(r"versionName\s+['\"]([^'\"]+)",gradle).group(1)}},"components":sorted(components,key=lambda x:(x["type"],x["name"],x.get("version","")))}
OUT.parent.mkdir(parents=True,exist_ok=True);OUT.write_text(json.dumps(bom,indent=2,ensure_ascii=False)+"\n")
