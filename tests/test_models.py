import json, unittest, re
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
class ModelsTest(unittest.TestCase):
    def test_registry(self):
        m=json.loads((ROOT/"brain/models.json").read_text())
        self.assertEqual(m["default"],"Q4_K_M")
        self.assertEqual(m["profiles"]["context_tokens"],2048)
        self.assertEqual([v.get("id",v["quant"]) for v in m["models"]],["Q4_K_M","Q8_0","QWEN_CODER_Q4_K_M"])
        java=(ROOT/"android/app/src/main/java/io/github/kozeirokodak/eleanor/Models.java").read_text()
        for v in m["models"]:
            self.assertRegex(v["sha256"],r"^[0-9a-f]{64}$")
            self.assertIn(v["sha256"],java)
        self.assertIn(m["engine"]["commit"],(ROOT/"scripts/fetch-llama.sh").read_text())
    def test_offline_manifest(self):
        self.assertNotIn("http://",(ROOT/"brain/native/engine.cpp").read_text())
        self.assertIn("android:usesCleartextTraffic=\"false\"",(ROOT/"android/app/src/main/AndroidManifest.xml").read_text())
