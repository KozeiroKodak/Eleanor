"""Regressões de wiring do fallback do motor local (missão OC-01, seção 4)."""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ELEANOR = ROOT / "android/app/src/main/java/io/github/kozeirokodak/eleanor"
SOURCE = (ELEANOR / "MainActivity.java").read_text(encoding="utf8")
FALLBACK = (ELEANOR / "LocalEngineFallback.java").read_text(encoding="utf8")


class LocalFallbackWiringTest(unittest.TestCase):
    def test_missing_model_uses_fallback(self):
        self.assertIn("LocalEngineFallback.missingModel(selected.label)", SOURCE)
        self.assertNotIn('"Importe "+selected.label', SOURCE)

    def test_inference_failure_uses_fallback(self):
        self.assertIn("LocalEngineFallback.inferenceFailure(", SOURCE)
        self.assertNotIn('out="Falha de inferência: "+e.getClass().getSimpleName()', SOURCE)

    def test_routing_prefix_preserved(self):
        self.assertIn('FAILURE_PREFIX = "Falha de inferência:"', FALLBACK)
        self.assertIn('startsWith("Falha de inferência:")', SOURCE)


if __name__ == "__main__":
    unittest.main()