"""Prepare matching GitHub and Supabase payloads without credentials or network writes."""
import argparse
import hashlib
import importlib.util
import json
from pathlib import Path

spec = importlib.util.spec_from_file_location("mtp", Path(__file__).with_name("validate-mtp.py"))
mtp = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mtp)

def prepare(event):
    mtp.validate(event)
    canonical = json.dumps(event, ensure_ascii=False, sort_keys=True, separators=(",", ":"))
    digest = hashlib.sha256(canonical.encode("utf-8")).hexdigest()
    key = event["event_id"]
    return {
        "event_id": key,
        "sha256": digest,
        "github": {"path": "docs/continuity/events/" + key + ".json", "content": canonical + "\n"},
        "supabase": {"entry_key": key, "period": event["timestamp_utc"][:10],
                     "title": "MTP " + key, "category": "validacao",
                     "content": canonical, "sources": "sha256:" + digest},
        "status": "prepared_not_persisted"
    }

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("event", type=Path)
    args = parser.parse_args()
    print(json.dumps(prepare(json.loads(args.event.read_text(encoding="utf-8"))), ensure_ascii=False, indent=2))
