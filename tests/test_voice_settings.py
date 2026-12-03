import unittest
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
VOICE=(ROOT/"android/app/src/main/java/io/github/kozeirokodak/eleanor/VoiceSettingsActivity.java").read_text()
LOCAL=(ROOT/"android/app/src/main/java/io/github/kozeirokodak/eleanor/LocalVoice.java").read_text()
MANIFEST=(ROOT/"android/app/src/main/AndroidManifest.xml").read_text()

class VoiceSettingsTests(unittest.TestCase):
    def test_private_voice_picker_uses_offline_installed_voices(self):
        self.assertIn('<activity android:name=".VoiceSettingsActivity" android:exported="false"/>',MANIFEST)
        self.assertIn('!v.isNetworkConnectionRequired()',VOICE)
        self.assertIn('KEY_FEATURE_NOT_INSTALLED',VOICE)

    def test_selected_voice_is_preferred_for_matching_language(self):
        self.assertIn('VoiceSettingsActivity.KEY',LOCAL)
        self.assertIn('target.getLanguage().equals(v.getLocale().getLanguage())',LOCAL)
        self.assertIn('v.getName().equals(preferred)',LOCAL)

if __name__=='__main__':unittest.main()
