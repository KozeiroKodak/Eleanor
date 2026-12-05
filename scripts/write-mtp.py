"""Append-only MTP orchestration. Storage adapters must implement atomic create-if-absent."""
import importlib.util
from pathlib import Path

def load(name):
    spec = importlib.util.spec_from_file_location(name, Path(__file__).with_name(name + ".py"))
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module

prepare = load("prepare-mtp")
reconcile = load("reconcile-mtp")

def persist(event, github, supabase, *, privacy_approved=False):
    if privacy_approved is not True:
        raise ValueError("Explicit public-content privacy review required")
    p = prepare.prepare(event)
    path = p["github"]["path"]
    key = p["event_id"]
    def readback():
        return reconcile.reconcile(p, github.read(path), supabase.read(key))
    initial = readback()
    if "divergent" in (initial["github"], initial["supabase"]):
        return initial
    errors = []
    for name, adapter, locator, payload in (
        ("github", github, path, p["github"]["content"]),
        ("supabase", supabase, key, p["supabase"]),
    ):
        if initial[name] == "missing":
            try:
                adapter.create_if_absent(locator, payload)
            except Exception as exc:
                errors.append({"store": name, "error_type": type(exc).__name__})
            current = readback()
            if "divergent" in (current["github"], current["supabase"]):
                current["errors"] = errors
                return current
    result = readback()
    result["errors"] = errors
    return result
