"""Release regression gate against the actual published r24 modular baseline."""
import json
import hashlib
import runpy
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

class OtaIndependenceTests(unittest.TestCase):
    def test_apk_source_keeps_published_modules(self):
        raw = (ROOT / "tests/fixtures/ota-r24-published.json").read_bytes().rstrip(b"\n")
        self.assertEqual(hashlib.sha256(raw).hexdigest(),
                         "b6d6c6ce838e067cafda4be4d360185d925d84f2eef9a96679361c5a71940b59")
        published = json.loads(raw)
        candidate = json.loads((ROOT / "modules/content.json").read_text())
        validator = runpy.run_path(str(ROOT / "scripts/validate-modules.py"))
        validator["validate"](candidate)
        if candidate["revision"] == published["revision"]:
            self.assertEqual(candidate, published)
        else:
            validator["upgrade"](published, candidate)
        for entry in published["modules"]["knowledge"]["entries"]:
            self.assertIn(entry, candidate["modules"]["knowledge"]["entries"])

if __name__ == "__main__":
    unittest.main()
