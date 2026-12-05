import copy
import importlib.util
import json
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location("mtp", ROOT / "scripts/validate-mtp.py")
mtp = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mtp)

class MtpTests(unittest.TestCase):
    def setUp(self):
        self.event = json.loads(mtp.TEMPLATE.read_text())
        for k in ("agent","authorization","objective","diagnosis","decision","rollback","checkpoint"):
            self.event[k] = "test fixture"
        self.event.update(event_id="MTP-ELEANOR-TEST-001", timestamp_utc="2026-12-04T23:00:00Z")
    def test_valid(self):
        self.assertTrue(mtp.validate(self.event))
    def test_invalid_fields(self):
        for k,v in (("schema_version",True),("event_id","bad"),("timestamp_utc","2026-12-04T23:00:00"),("before_sha","abc"),("visibility","private"),("evidence",{})):
            with self.subTest(key=k), self.assertRaises(ValueError):
                mtp.validate(dict(self.event, **{k:v}))
    def test_missing_field(self):
        del self.event["checkpoint"]
        with self.assertRaises(ValueError):
            mtp.validate(self.event)
    def test_success_requires_evidence(self):
        self.event["level"]="SUCCESS"
        with self.assertRaises(ValueError):
            mtp.validate(self.event)
        self.event["evidence"]=["fixture"]
        self.assertTrue(mtp.validate(self.event))
    def test_publication_requires_proof(self):
        self.event["ota"]["status"]="published"
        with self.assertRaises(ValueError):
            mtp.validate(self.event)
        self.event["ota"].update(version="test",evidence=["fixture"])
        self.assertTrue(mtp.validate(self.event))
    def test_physical_pass_requires_evidence(self):
        self.event["validation"]["physical"]="passed"
        with self.assertRaises(ValueError):
            mtp.validate(self.event)

if __name__ == "__main__":
    unittest.main()
