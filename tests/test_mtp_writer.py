import importlib.util
import json
import unittest
from pathlib import Path

spec = importlib.util.spec_from_file_location("writer", Path(__file__).resolve().parents[1] / "scripts/write-mtp.py")
writer = importlib.util.module_from_spec(spec)
spec.loader.exec_module(writer)

class Store:
    def __init__(self):
        self.data = {}
        self.fail = False
        self.writes = 0
    def read(self, key):
        return self.data.get(key)
    def create_if_absent(self, key, value):
        if self.fail:
            raise OSError("fixture")
        if key not in self.data:
            self.data[key] = value
            self.writes += 1

class WriterTests(unittest.TestCase):
    def setUp(self):
        self.event = json.loads(writer.prepare.mtp.TEMPLATE.read_text())
        for key in ("agent","authorization","objective","diagnosis","decision","rollback","checkpoint"):
            self.event[key] = "fixture"
        self.event.update(event_id="MTP-ELEANOR-TEST-003", timestamp_utc="2026-12-04T23:00:00Z")
        self.g, self.s = Store(), Store()
    def persist(self):
        return writer.persist(self.event, self.g, self.s, privacy_approved=True)
    def test_idempotent(self):
        self.assertEqual(self.persist()["status"], "confirmed")
        self.assertEqual(self.persist()["status"], "confirmed")
        self.assertEqual((self.g.writes,self.s.writes),(1,1))
    def test_partial_recovery(self):
        self.s.fail = True
        self.assertEqual(self.persist()["status"], "reconciliation_required")
        self.s.fail = False
        self.assertEqual(self.persist()["status"], "confirmed")
        self.assertEqual(self.g.writes,1)
    def test_divergence_blocks_writes(self):
        path = writer.prepare.prepare(self.event)["github"]["path"]
        self.g.data[path] = "{}"
        self.assertEqual(self.persist()["github"],"divergent")
        self.assertEqual(self.s.writes,0)
    def test_privacy_required(self):
        with self.assertRaises(ValueError):
            writer.persist(self.event,self.g,self.s)
        self.assertEqual(self.g.writes+self.s.writes,0)
