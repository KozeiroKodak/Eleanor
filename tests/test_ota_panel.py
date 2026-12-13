import unittest
from pathlib import Path

JAVA = Path(__file__).resolve().parents[1] / "android/app/src/main/java/io/github/kozeirokodak/eleanor"

class OtaPanelTest(unittest.TestCase):
    def test_controls_are_inside_dynamic_update_group(self):
        ui = (JAVA / "UiRenderer.java").read_text()
        self.assertIn('if(group.ids.contains("ota_check"))', ui)
        for name in ("identity", "channel", "otaStatus"):
            self.assertIn("panel.addView(" + name, ui)
            self.assertNotIn("parent.addView(" + name, ui)

    def test_download_updates_card_even_when_collapsed(self):
        main = (JAVA / "MainActivity.java").read_text()
        ui = (JAVA / "UiRenderer.java").read_text()
        self.assertIn("settingsUi.updateOta(msg,otaDownloading,otaChannelLabel())", main)
        self.assertIn("otaSubtitle.setText(downloading?message:otaDescription)", ui)
        self.assertIn("settingsUi.apply(config().ui);renderOta()", main)
