"""Explicit server-side MTP persistence; never run with unreviewed public content."""
import argparse
import importlib.util
import json
import os
from pathlib import Path
from mtp_github import GitHubStore
from mtp_postgres import PostgresStore

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("event", type=Path)
    parser.add_argument("--privacy-approved", action="store_true", required=True)
    args = parser.parse_args()
    spec = importlib.util.spec_from_file_location("writer", Path(__file__).with_name("write-mtp.py"))
    writer = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(writer)
    event = json.loads(args.event.read_text(encoding="utf-8"))
    writer.prepare.prepare(event)
    import psycopg
    with psycopg.connect(os.environ["MTP_DATABASE_DSN"], sslmode="verify-full", connect_timeout=15, autocommit=False) as conn:
        result = writer.persist(event, GitHubStore(os.environ["MTP_GITHUB_TOKEN"]), PostgresStore(conn), privacy_approved=args.privacy_approved)
    print(json.dumps(result))
    return 0 if result["status"] == "confirmed" else 1

if __name__ == "__main__":
    raise SystemExit(main())
