import importlib.util
import json
import unittest
from pathlib import Path

def load(name):
    spec = importlib.util.spec_from_file_location(name, Path(__file__).resolve().parents[1] / "scripts" / (name + ".py"))
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod

prepare = load("prepare-mtp")
reconcile = load("reconcile-mtp")

class PersistenceTests(unittest.TestCase):
    def setUp(self):
        event = json.loads(prepare.mtp.TEMPLATE.read_text())
        for key in ("agent","authorization","objective","diagnosis","decision","rollback","checkpoint"):
            event[key] = "fixture"
        event.update(event_id="MTP-ELEANOR-TEST-002", timestamp_utc="2026-12-04T23:00:00Z")
        self.event = event
        self.payload = prepare.prepare(event)

    def test_deterministic(self):
        self.assertEqual(self.payload, prepare.prepare(dict(reversed(list(self.event.items())))))

    def test_confirmed(self):
        p = self.payload
        self.assertEqual(reconcile.reconcile(p, p["github"]["content"], p["supabase"])["status"], "confirmed")

    def test_missing(self):
        p = self.payload
        self.assertEqual(reconcile.reconcile(p)["github"], "missing")
        self.assertEqual(reconcile.reconcile(p)["supabase"], "missing")

    def test_divergent(self):
        p = self.payload
        self.assertEqual(reconcile.reconcile(p, "{}")["github"], "divergent")
        self.assertEqual(reconcile.reconcile(p, "{")["github"], "divergent")
        self.assertEqual(reconcile.reconcile(p, p["github"]["content"], dict(p["supabase"], sources="wrong"))["supabase"], "divergent")
