"""Read public Hugging Face LFS metadata; never download weights or accept a hash automatically."""
import concurrent.futures
import json
import urllib.parse
import urllib.request

BASE = "https://huggingface.co/api/models"
TARGET = "37283a92c221a725a91db0178a04968420ca216f3e6527a7ed1bcb5265068ef8"
SIZE = 253115168
SEEDS = ["bartowski/google_gemma-3-270m-it-GGUF", "unsloth/gemma-3-270m-it-GGUF",
         "lmstudio-community/gemma-3-270m-it-GGUF", "second-state/gemma-3-270m-it-GGUF",
         "lm-kit/gemma-3-270m-instruct-gguf", "gguf-org/gemma-3-270m-it-gguf",
         "mmnga/gemma-3-270m-it-gguf", "Open4bits/gemma-3-270m-it-gguf",
         "cPilotGod/google-gemma-3-270m-gguf"]

def get(url):
    req = urllib.request.Request(url, headers={"User-Agent": "Eleanor-catalog-verifier/1.0"})
    with urllib.request.urlopen(req, timeout=8) as response:
        data = response.read(4*1024*1024+1)
        if len(data)>4*1024*1024:
            raise ValueError("metadata too large")
        return json.loads(data)

def scan(repo):
    try:
        data = get(BASE+"/"+urllib.parse.quote(repo,safe="/")+"?blobs=true")
        rows = []
        for item in data.get("siblings", []):
            name = item.get("rfilename","")
            lfs = item.get("lfs") or {}
            digest = lfs.get("sha256") or lfs.get("oid")
            if name.lower().endswith(".gguf") and (lfs.get("size")==SIZE or "q4_k_m" in name.lower() or digest==TARGET):
                rows.append((repo,data.get("sha"),name,lfs.get("size"),digest))
        return rows, None
    except Exception as e:
        return [], (repo, type(e).__name__, str(e)[:120])

if __name__ == "__main__":
    repos = list(SEEDS)
    try:
        data = get(BASE+"?"+urllib.parse.urlencode({"search":"gemma-3-270m","filter":"gguf","limit":160,"sort":"downloads","direction":-1}))
        repos += [x["id"] for x in data if "id" in x and not x.get("private",False)]
    except Exception as e:
        print("Discovery failed:", type(e).__name__, str(e)[:120], flush=True)
    repos = list(dict.fromkeys(repos))[:100]
    count=errors=matches=0
    with concurrent.futures.ThreadPoolExecutor(max_workers=10) as pool:
        for rows, error in pool.map(scan,repos):
            if error:
                errors+=1
                print("metadata error:", json.dumps(error),flush=True)
            for row in rows:
                count+=1
                if row[-1]==TARGET:
                    matches+=1
                    print("EXACT MATCH:",json.dumps(row),flush=True)
                else:
                    print("candidate:",json.dumps(row),flush=True)
    print("SUMMARY",json.dumps({"repos":len(repos),"errors":errors,"candidates":count,"matches":matches}),flush=True)
