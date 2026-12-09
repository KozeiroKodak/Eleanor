"""PIM v1: reject malformed JSON, suspicious truncation and overlapping PRs."""
import json, os, subprocess, sys, urllib.request
from pathlib import Path

def git(*args):
    return subprocess.check_output(["git", *args])

def inspect(path, old, new):
    if new is None:
        if path in ("modules/content.json", "modules/signed.json", "manifest.json") or path.endswith("/MainActivity.java"):
            raise ValueError("protected file deleted")
        return
    if path.endswith(".json"):
        json.loads(new.decode("utf-8"))
    if path.endswith((".java", ".cpp", ".kt", ".py", ".json", ".yml", ".yaml")):
        if new.lstrip().startswith((b"$(cat ", b"$(<", b"${cat ")):
            raise ValueError("literal shell substitution")
        if old and len(old) >= 4096 and len(new) < len(old)*0.6:
            raise ValueError("suspected truncation (>40% reduction); split or explicitly review redesign")
    if path.endswith("/MainActivity.java") and (b"class MainActivity" not in new or not new.rstrip().endswith(b"}")):
        raise ValueError("incomplete MainActivity")

def changed(base, head):
    return set(os.fsdecode(p) for p in git("diff","--name-only","-z",base,head).split(b"\0") if p)

def blob(ref,path):
    try:
        return git("show",ref+":"+path)
    except subprocess.CalledProcessError:
        return None

def api(url):
    req=urllib.request.Request(url,headers={"Authorization":"Bearer "+os.environ["GH_TOKEN"],"Accept":"application/vnd.github+json"})
    with urllib.request.urlopen(req,timeout=30) as r:
        return json.load(r)

def pages(url):
    for page in range(1,101):
        rows=api(url+("&" if "?" in url else "?")+f"per_page=100&page={page}")
        yield from rows
        if len(rows)<100: return
    raise RuntimeError("pagination limit exceeded")

def main():
    base,head=sys.argv[1:3]
    paths=changed(base,head)
    for path in sorted(paths):
        try: inspect(path,blob(base,path),blob(head,path))
        except Exception as e: raise SystemExit(f"PIM {path}: {e}")
    if os.environ.get("PIM_PR"):
        root=os.environ["GITHUB_API_URL"]+"/repos/"+os.environ["GITHUB_REPOSITORY"]
        own=int(os.environ["PIM_PR"])
        for pr in pages(root+"/pulls?state=open"):
            if pr["number"]>=own or pr["base"]["ref"]!="main": continue
            overlap=paths & {f["filename"] for f in pages(root+f"/pulls/{pr['number']}/files")}
            if overlap: raise SystemExit(f"PIM overlap with older PR #{pr['number']}: {sorted(overlap)}")
    print(f"PIM OK: {len(paths)} paths")
if __name__=="__main__": main()
