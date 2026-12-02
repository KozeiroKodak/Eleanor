import unittest
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
SOURCE=(ROOT/"android/app/src/main/java/io/github/kozeirokodak/eleanor/MainActivity.java").read_text()
class SettingsLayoutTests(unittest.TestCase):
    def test_home_and_settings_separation(self):
        home,options=SOURCE.split("LinearLayout options=page();",1)
        home=home.split("LinearLayout main=page();",1)[1]
        for label in ("Ligar Eleonor","Configurações","Executar inferência offline","Cancelar inferência"):
            self.assertIn('button(main,"'+label+'"',home)
        for label in ("Importar Gemma Q4_K_M","Importar Gemma Q8_0","Importar Qwen2.5-Coder 1.5B Q4_K_M","Selecionar motor de audição","Verificar atualização OTA","Reverter conteúdo OTA","Restaurar conteúdo OTA"):
            self.assertIn('button(options,"'+label+'"',options)
            self.assertNotIn(label,home)
    def test_separate_feedback(self):
        maintenance=SOURCE.split("private void maintenance(String message){",1)[1].split("private static final String[] CAMERA_LABELS",1)[0]
        self.assertIn("settingsFeedback.setText(message)",maintenance)
        self.assertNotIn("result.setText",maintenance)
    def test_robot_navigation_and_prefs(self):
        self.assertIn("if(robotOn)disableRobot();\n        settingsOpen=true",SOURCE)
        self.assertIn("else if(settingsOpen)showHome()",SOURCE)
        self.assertIn("vision.start(mode,faceChoice(),displayDegrees())",SOURCE)
        self.assertIn('voice.setBargeIn(getPreferences(0).getBoolean("bargeIn",false))',SOURCE)
        self.assertIn('voice.setFilters(getPreferences(0).getBoolean("audioFilters",true))',SOURCE)
        self.assertIn("stop.setVisibility(inference?View.VISIBLE:View.GONE)",SOURCE)
