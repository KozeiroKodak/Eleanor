import unittest
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
JAVA=ROOT/"android/app/src/main/java/io/github/kozeirokodak/eleanor"
SOURCE=(JAVA/"MainActivity.java").read_text()
LOCAL=(JAVA/"LocalEnginesActivity.java").read_text()
ENGINES=(JAVA/"EnginesActivity.java").read_text()
MANIFEST=(ROOT/"android/app/src/main/AndroidManifest.xml").read_text()
class LocalEnginesHubTests(unittest.TestCase):
    def test_local_engines_registered(self):
        self.assertIn('<activity android:name=".LocalEnginesActivity" android:exported="false"/>',MANIFEST)
    def test_import_controls_concentrated_no_duplication(self):
        for label in ("Importar Gemma Q4_K_M","Importar Gemma Q8_0","Importar Qwen2.5-Coder 1.5B Q4_K_M","Importar modelo do catálogo"):
            self.assertIn(label,LOCAL)
            self.assertNotIn(label,SOURCE)
    def test_import_validation_preserved(self):
        self.assertIn("Models.installMatching",LOCAL)
        self.assertIn("NativeEngine.release()",LOCAL)
        self.assertIn(".sha.equals(",LOCAL)
        self.assertIn("Catálogo mudou",LOCAL)
    def test_selection_prefs_shared_with_main(self):
        self.assertIn('putString("quant"',LOCAL)
        self.assertIn('putBoolean("autoBrain"',LOCAL)
        self.assertIn('getString("quant","Q4_K_M")',SOURCE)
        self.assertIn('getBoolean("autoBrain",true)',SOURCE)
    def test_main_reloads_selection_on_resume(self):
        self.assertIn("protected void onResume",SOURCE)
        i=SOURCE.index("protected void onResume")
        self.assertIn("bindModelCatalog()",SOURCE[i:i+400])
        self.assertIn("refresh()",SOURCE[i:i+400])
    def test_main_delegates_to_local_engines(self):
        self.assertIn("new Intent(this,LocalEnginesActivity.class)",SOURCE)
        self.assertIn("new Intent(MainActivity.this,LocalEnginesActivity.class)",SOURCE)
        self.assertNotIn("pickCatalogModel",SOURCE)
        self.assertNotIn("pendingModelId",SOURCE)
        for code in ("PICK4","PICK8","PICK_QWEN","PICK_MODEL"):
            self.assertNotIn(code,SOURCE)
    def test_global_profile_button_preserved(self):
        self.assertIn('button(options,"Perfil global de recursos"',SOURCE)
        self.assertIn("selectSessionProfile()",SOURCE)
    def test_hub_links_local_engines(self):
        self.assertIn("new Intent(this,LocalEnginesActivity.class)",ENGINES)
        self.assertIn("localSummary()",ENGINES)
    def test_generation_flow_untouched(self):
        for s in ("CognitiveOrchestrator.generate","SessionPolicy.choose","NativeEngine.isResident"):
            self.assertIn(s,SOURCE)
if __name__=="__main__":
    unittest.main()