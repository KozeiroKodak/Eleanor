import unittest
from pathlib import Path
ROOT = Path(__file__).resolve().parents[1]
MAIN = ROOT / "android/app/src/main/java/io/github/kozeirokodak/eleanor/MainActivity.java"
BRIDGE = ROOT / "brain/whisper/bridge.cpp"
class ShippedFixes(unittest.TestCase):
    def test_settings_show_one_ota_status(self):
        text = MAIN.read_text()
        needle = 'settingsOta.setText(otaChannelLabel()+"' + chr(92) + 'n"+msg)'
        self.assertIn(needle, text)
        self.assertNotIn("Canal OTA:", text)
        status = [line for line in text.splitlines() if "status.setText(" in line]
        self.assertEqual(len(status), 1)
        self.assertNotIn("modules.label()", status[0])
        self.assertNotIn("otaChannelLabel", status[0])
    def test_whisper_cancellation_releases_local_refs(self):
        text = BRIDGE.read_text()
        self.assertIn("env->DeleteLocalRef(clazz)", text)
        self.assertIn("env->DeleteLocalRef(ise)", text)
        self.assertNotIn('ThrowNew(env->FindClass("java/lang/IllegalStateException"),e.what())', text)
if __name__ == "__main__":
    unittest.main()
