import unittest
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
JAVA=ROOT/"android/app/src/main/java/io/github/kozeirokodak/eleanor"
SOURCE=(JAVA/"MainActivity.java").read_text()
VOICE=(JAVA/"VoiceEnginesActivity.java").read_text()
MANIFEST=(ROOT/"android/app/src/main/AndroidManifest.xml").read_text()
class VoiceEnginesHubTests(unittest.TestCase):
    def test_voice_engines_registered(self):
        self.assertIn('<activity android:name=".VoiceEnginesActivity" android:exported="false"/>',MANIFEST)
    def test_import_controls_concentrated_no_duplication(self):
        for label in ("Importar Whisper","Importar voz offline (Vosk PT ZIP)","Selecionar motor de audição"):
            self.assertIn(label,VOICE)
        self.assertNotIn("pickCatalogSpeech",SOURCE)
        self.assertNotIn("selectSpeech()",SOURCE)
        self.assertNotIn("voiceImport",SOURCE)
        self.assertNotIn("whisperImport",SOURCE)
    def test_install_validation_preserved(self):
        self.assertIn("SpeechModels.install",VOICE)
        self.assertIn("VoiceModel.install",VOICE)
        self.assertIn(".sha.equals(",VOICE)
        self.assertIn("Catálogo mudou",VOICE)
    def test_selection_pref_shared_with_main_and_robot(self):
        self.assertIn('putString("speechChoice",pick.name())',VOICE)
        self.assertIn('getString("speechChoice","VOSK")',SOURCE)
        self.assertIn('putString("speechChoice",speechChoice.name())',SOURCE)
    def test_main_delegates_to_voice_engines(self):
        self.assertIn("new Intent(this,VoiceEnginesActivity.class)",SOURCE)
        self.assertIn('button(options,"Gerenciar motores de audição"',SOURCE)
        for code in ("PICK_VOICE","PICK_SPEECH","PICK_TINY","PICK_BASE","PICK_SMALL","pendingSpeechId","pendingSpeechSha"):
            self.assertNotIn(code,SOURCE)
    def test_robot_runtime_untouched(self):
        self.assertIn("speechMode.setSelection(ModelCatalog.index(choices,speechChoice));return;",SOURCE)
        self.assertIn("speechLabel(choices[i],false)",SOURCE)
        self.assertIn("SpeechModels.ready(getFilesDir(),choice)",SOURCE)
    def test_system_choices_not_marked_imported(self):
        self.assertIn("serviço do sistema (não requer importação)",VOICE)
    def test_runtime_generation_and_listening_untouched(self):
        for s in ("CognitiveOrchestrator.generate","requestListen()","voice.listen("):
            self.assertIn(s,SOURCE)
if __name__=="__main__":
    unittest.main()