import json
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

class FoundationTests(unittest.TestCase):
    def test_offline_contract(self):
        c = json.loads((ROOT / "config/project.json").read_text())
        self.assertTrue(c["offline_first"])
        self.assertEqual(c["target_device"], "Moto E20")
        self.assertEqual(c["development_device"], "Moto Edge 20 5G")
        self.assertEqual(c["phase"], "integrated-alpha")
        self.assertEqual(c["core_version"], 57)
        self.assertEqual(c["version_name"], "0.1.55-alpha")
        gradle = (ROOT / "android/app/build.gradle").read_text()
        self.assertIn("versionCode 57", gradle)
        self.assertIn("versionName '0.1.55-alpha'", gradle)

    def test_modules(self):
        for path in ("android", "brain", "perception", "hardware/leonardo",
                     "hardware/uno-r3", "hardware/protocol", "storage", "diagnostics"):
            self.assertTrue((ROOT / path / "README.md").is_file(), path)

    def test_ota_contract(self):
        c = json.loads((ROOT / "config/project.json").read_text())
        self.assertEqual(c["ota_manifest"], "https://raw.githubusercontent.com/KozeiroKodak/Eleanor-ota/main/manifest.json")
        self.assertEqual(c["application_id"], "io.github.kozeirokodak.eleanor")

    def test_private_data_excluded(self):
        rules = (ROOT / ".gitignore").read_text().splitlines()
        for rule in (".env", "*.keystore", "*.db", "*.gguf", "private/", "captures/"):
            self.assertIn(rule, rules)

    def test_brain_host_harness_compiles_all_direct_dependencies(self):
        workflow = (ROOT / ".github/workflows/brain-eval.yml").read_text()
        for source in ('"$p/AnswerRouter.java"', '"$p/CognitiveTurn.java"', '"$p/SearchPolicy.java"'):
            self.assertIn(source, workflow)
        evaluation = (ROOT / "tests/brain_eval/evaluate.py").read_text()
        self.assertIn('(p/"policy").write_text(current+"\\n"+current+"\\n")', evaluation)
        self.assertIn('bounded recovery returned an empty answer', evaluation)
        self.assertIn('too many empty diagnostic candidates', evaluation)
        native = (ROOT / "tests/brain_eval/eval.cpp").read_text()
        self.assertIn('std::string(e.what())=="Model produced no text"', native)

    def test_sbom_contains_pinned_runtime_and_models(self):
        with tempfile.TemporaryDirectory() as tmp:
            out=Path(tmp)/"sbom.json"
            subprocess.run(["python3",str(ROOT/"scripts/generate-sbom.py"),str(out)],check=True)
            bom=json.loads(out.read_text())
        self.assertEqual(bom["bomFormat"],"CycloneDX")
        names={x["name"] for x in bom["components"]}
        self.assertIn("llama.cpp",names)
        self.assertIn("whisper.cpp",names)
        self.assertTrue(any(x["type"]=="machine-learning-model" for x in bom["components"]))
