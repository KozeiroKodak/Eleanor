"""Validate MTP event structure; human privacy review remains mandatory."""
import argparse
import datetime
import json
import re
from pathlib import Path

TEMPLATE = Path(__file__).resolve().parents[1] / "docs/continuity/EVENT_TEMPLATE.json"

def validate(event):
    template = json.loads(TEMPLATE.read_text(encoding="utf-8"))
    def require(ok, message):
        if not ok:
            raise ValueError(message)
    require(type(event) is dict and set(event) == set(template), "invalid event fields")
    require(type(event["schema_version"]) is int and event["schema_version"] == 1, "schema")
    for key in ("event_id", "timestamp_utc", "project", "agent", "authorization", "objective", "diagnosis", "decision", "rollback", "checkpoint"):
        require(isinstance(event[key], str) and bool(event[key].strip()), key)
    require(re.fullmatch(r"MTP-[A-Z0-9-]+", event["event_id"]), "event ID")
    stamp = datetime.datetime.fromisoformat(event["timestamp_utc"].replace("Z", "+00:00"))
    require(stamp.utcoffset() == datetime.timedelta(0), "UTC timestamp required")
    require(event["level"] in ("INFO","SUCCESS","WARN","ERROR","CRITICAL","CHECKPOINT","ROLLBACK"), "level")
    for key in ("evidence","alternatives","changes","dependencies","tests","pending"):
        require(type(event[key]) is list, key)
    for key in ("before_sha","after_sha"):
        require(event[key] is None or isinstance(event[key],str) and re.fullmatch(r"[0-9a-f]{40}",event[key]), key)
    require(event["visibility"] == "public_sanitized", "visibility")
    ota = event["ota"]
    require(type(ota) is dict and set(ota)==set(template["ota"]), "OTA fields")
    require(ota["status"] in ("not_applicable","pending","failed","published"), "OTA status")
    require(type(ota["evidence"]) is list, "OTA evidence")
    if ota["status"] == "published":
        require(isinstance(ota["version"],str) and bool(ota["version"].strip()) and bool(ota["evidence"]), "publication proof required")
    v = event["validation"]
    require(type(v) is dict and set(v)==set(template["validation"]), "validation fields")
    require(all(x in ("not_run","passed","failed","pending") for x in v.values()), "validation status")
    if event["level"] == "SUCCESS" or "passed" in v.values():
        require(bool(event["evidence"]), "evidence required")
    return True

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("event", type=Path)
    args = parser.parse_args()
    validate(json.loads(args.event.read_text(encoding="utf-8")))
    print("MTP structure OK; privacy and evidence authenticity require review")
