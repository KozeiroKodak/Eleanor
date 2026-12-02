"""One explicit public integration probe; no credentials, no scheduled traffic."""
import json, urllib.request, urllib.error
url="https://api.tavily.com/search"
data=json.dumps({"query":"FastAPI official response_model documentation","search_depth":"basic","max_results":4,"include_answer":False,"include_raw_content":False,"auto_parameters":False,"safe_search":True}).encode()
req=urllib.request.Request(url,data=data,headers={"Content-Type":"application/json","X-Tavily-Access-Mode":"keyless","X-Client-Source":"eleanor-research"})
try:
    with urllib.request.urlopen(req,timeout=12) as r:
        body=r.read(262145)
        assert len(body)<=262144
        payload=json.loads(body)
        results=payload.get("results",[])
        sources=[v["url"] for v in results if isinstance(v.get("url"),str) and v["url"].startswith("https://") and isinstance(v.get("content"),str) and len(v["content"])>=40]
        assert sources, "No public source returned"
        assert any("fastapi.tiangolo.com/" in u for u in sources), "Official documentation not retrieved"
        print("Keyless live search: HTTP",r.status,"valid sources",len(sources))
        print("Official FastAPI source retrieved:",next(u for u in sources if "fastapi.tiangolo.com/" in u))
except urllib.error.HTTPError as e:
    print("Keyless live search: HTTP",e.code)
    raise
