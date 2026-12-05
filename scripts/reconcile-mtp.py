"""Compare read-back copies of a prepared MTP event. Never mutate either store."""
import argparse
import hashlib
import json
from pathlib import Path

def digest(content):
    value = json.loads(content)
    canonical = json.dumps(value, ensure_ascii=False, sort_keys=True, separators=(",", ":"))
    return hashlib.sha256(canonical.encode("utf-8")).hexdigest()

def reconcile(prepared, github_content=None, supabase_row=None):
    expected = prepared["sha256"]
    def check(content):
        if content is None:
            return "missing"
        try:
            return "matched" if digest(content) == expected else "divergent"
        except (ValueError, TypeError):
            return "divergent"
    github = check(github_content)
    supabase = "missing"
    if supabase_row is not None:
        supabase = check(supabase_row.get("content"))
        if supabase_row.get("entry_key") != prepared["event_id"] or supabase_row.get("sources") != "sha256:" + expected:
            supabase = "divergent"
    return {"event_id": prepared["event_id"], "github": github, "supabase": supabase,
            "status": "confirmed" if github == supabase == "matched" else "reconciliation_required"}

if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("prepared", type=Path)
    p.add_argument("--github", type=Path)
    p.add_argument("--supabase", type=Path)
    a = p.parse_args()
    result = reconcile(json.loads(a.prepared.read_text()), a.github.read_text() if a.github else None,
                       json.loads(a.supabase.read_text()) if a.supabase else None)
    print(json.dumps(result, indent=2))
    raise SystemExit(0 if result["status"] == "confirmed" else 1)
