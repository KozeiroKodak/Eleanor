"""Check actual configured read-only endpoints; never print keys or response bodies."""
import json, os, re, urllib.request, urllib.error
from pathlib import Path
source=(Path(__file__).resolve().parents[1]/"android/app/src/main/java/io/github/kozeirokodak/eleanor/ConnectorCatalog.java").read_text()
key=re.search(r'SUPABASE_KEY="(sb_publishable_[A-Za-z0-9_-]+)"',source).group(1)
class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self,*args,**kwargs):
        return None
opener=urllib.request.build_opener(NoRedirect)
def get(url,headers):
    req=urllib.request.Request(url,headers={"Accept":"application/json","User-Agent":"Eleanor-connector-check",**headers})
    with opener.open(req,timeout=10) as response:
        assert response.status==200
        body=response.read(65537)
        assert len(body)<=65536
        return json.loads(body)
s=get("https://ilbhnyrcgjcljxzaxuvd.supabase.co/auth/v1/health",{"apikey":key})
assert s.get("name")=="GoTrue" and s.get("version"),"Unexpected Supabase health response"
print("Supabase public Auth health: verified")
headers={"X-GitHub-Api-Version":"2022-11-28"}
# Ephemeral read-only Actions token, scoped to this exact GitHub endpoint only.
token=os.environ.get("GITHUB_TOKEN","")
if token: headers["Authorization"]="Bearer "+token
g=get("https://api.github.com/repos/KozeiroKodak/Eleanor",headers)
assert g.get("full_name")=="KozeiroKodak/Eleanor" and g.get("private") is False,"Unexpected GitHub repository"
print("GitHub public repository: verified")
