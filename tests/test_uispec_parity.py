import re
import runpy
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
UISPEC = ROOT / "android/app/src/main/java/io/github/kozeirokodak/eleanor/UiSpec.java"


def uispec_ids():
    src = UISPEC.read_text()
    m = re.search(r"static final String\[\]\[\] IDS=\{(.*?)\};", src, re.S)
    if not m:
        raise AssertionError("IDS array not found in UiSpec.java")
    arrays = re.findall(r"\{([^{}]*)\}", m.group(1))
    return [re.findall(r'"([^"]*)"', a) for a in arrays]


def validator_ids():
    v = runpy.run_path(str(ROOT / "scripts/validate-modules.py"))
    ui = v["UI_IDS"]
    return [ui[k] for k in ("home", "settings", "robot")]


class UiSpecParityTests(unittest.TestCase):
    def test_ui_spec_ids_match_modules_validator(self):
        java, py = uispec_ids(), validator_ids()
        self.assertEqual(len(java), 3, "expected 3 screen arrays in UiSpec.IDS")
        for screen, jj, pp in zip(("home", "settings", "robot"), java, py):
            self.assertEqual(
                set(jj), set(pp),
                "UiSpec.IDS diverges from validate-modules.py UI_IDS for screen " + screen,
            )


if __name__ == "__main__":
    unittest.main()
