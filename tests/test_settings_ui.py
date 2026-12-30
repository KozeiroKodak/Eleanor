import unittest
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
SOURCE=(ROOT/"android/app/src/main/java/io/github/kozeirokodak/eleanor/MainActivity.java").read_text()
LOCAL=(ROOT/"android/app/src/main/java/io/github/kozeirokodak/eleanor/LocalEnginesActivity.java").read_text()
class SettingsLayoutTests(unittest.TestCase):
    def test_home_and_settings_separation(self):
        home,options=SOURCE.split("LinearLayout options=page();",1)
        home=home.split("LinearLayout main=page();",1)[1]
        for label in ("Ligar Eleonor","Configurações","Enviar mensagem","Cancelar inferência"):
            self.assertIn('button(main,"'+label+'"',home)
        for label in ("Gerenciar motores de audição","Laboratório de fala","Verificar atualização OTA","Reverter conteúdo OTA","Restaurar conteúdo OTA"):
            self.assertIn('button(options,"'+label+'"',options)
            self.assertNotIn(label,home)
        for label in ("Importar Gemma Q4_K_M","Importar Gemma Q8_0","Importar Qwen2.5-Coder 1.5B Q4_K_M","Importar modelo do catálogo"):
            self.assertIn(label,LOCAL)
            self.assertNotIn(label,home)
            self.assertNotIn(label,SOURCE)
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
        self.assertIn("stop.setVisibility(inference||otaDownloading?View.VISIBLE:View.GONE)",SOURCE)

    def test_live_robot_test_controls_preserved(self):
        robot=SOURCE.split("private void enableRobot(){",1)[1].split("private void startVision(){",1)[0]
        for s in ("cameraMode=new Spinner(this)","faceMode=new Spinner(this)","speechMode=new Spinner(this)",'diagnostic.setText("Mostrar pontos faciais")','filters.setText("Filtros de áudio (AEC/NS)")','barge.setText("Interrupção por voz (experimental)")','automatic.setText("Conversação automática")','button(controls,"Ouvir minha voz"','button(controls,"Desligar Eleonor"'):
            self.assertIn(s,robot)
        self.assertIn("cameraMode.setOnItemSelectedListener(visionSelection)",robot)
        self.assertIn("faceMode.setOnItemSelectedListener(visionSelection)",robot)
        self.assertIn("speechMode.setOnItemSelectedListener",robot)
        self.assertIn('putString("speechChoice",speechChoice.name())',robot)
        self.assertIn("testControls.addView(controls)",robot)
        self.assertNotIn('button(controls,"Configurações"',robot)
    def test_speech_selection_locked_during_turn(self):
        self.assertIn("!busy&&!listenPending&&!confirmingSpeech",SOURCE)
        self.assertIn("speechMode.setSelection(ModelCatalog.index(choices,speechChoice));return;",SOURCE)

    def test_ui_renderer_wired_to_all_screens(self):
        for screen,container in (("home","main"),("settings","options"),("robot","controls")):
            self.assertIn('new UiRenderer('+container+',"'+screen+'")',SOURCE)
        self.assertIn("applyUi();refresh();",SOURCE)
        self.assertIn("config().ui.robotPct/100f",SOURCE)
    def test_ota_checks_while_robot_active_and_defers_apply(self):
        self.assertIn("if(OnlineEngine.enabled(OnlineResearch.prefs(MainActivity.this))&&!autoOtaInFlight&&!otaDownloading&&!busy&&!researchActive)checkOtaQuietly()",SOURCE)
        self.assertIn("if(envelope!=null)pendingContent=envelope",SOURCE)
        self.assertIn("if(release!=null&&(pendingApk==null||release.code>=pendingApk.code))pendingApk=release",SOURCE)
        self.assertIn("if(manual){manualOta=true;lastOtaNotice=0;}",SOURCE)
        self.assertIn("Math.min(900000L,Math.max(120000L,otaBackoffMs*2))",SOURCE)
        self.assertIn("if(!manual&&(busy||researchActive))return;",SOURCE)
        self.assertIn("handler.postDelayed(autoOta,Math.max(config().integrations.otaPollMs,otaBackoffMs))",SOURCE)
        self.assertIn("PERM_OTA",SOURCE)

    def test_global_review_preference_is_explicit(self):
        self.assertIn('if(!t.requiresReview(getPreferences(0).getBoolean("reviewSpeech",true)))',SOURCE)
        self.assertIn('reviewSpeechSetting.setChecked(getPreferences(0).getBoolean("reviewSpeech",true))',SOURCE)
        self.assertIn('reviewNow.setOnCheckedChangeListener',SOURCE)

    def test_recording_compatibility_wired(self):
        self.assertIn('voice.setRecordingCompatibility(getPreferences(0).getBoolean("recordingCompatibility",false))',SOURCE)
        self.assertIn("CapturePolicy.recoverable(detail)",SOURCE)
        self.assertIn("VoiceContinuity.resume(autoListen,confirmingSpeech,busy,listenPending,kind,detail,resumeAttempts)",SOURCE)
        self.assertIn("microphoneRetries=0;resumeAttempts=0;echoRetries=0;reviewTranscript(t,diagnostics)",SOURCE)
        self.assertIn("updateVoiceConflict();",SOURCE)
        self.assertNotIn("CapturePolicy.retry(autoListen",SOURCE)

    def test_voice_trace_survives_next_listen(self):
        self.assertIn('lastVoiceTrace="Enviado: "+text',SOURCE)
        self.assertIn('renderVoiceTrace("Ouvindo: "+text)',SOURCE)
        self.assertNotIn('voiceTranscript.setText("")',SOURCE)
        self.assertIn('if(spoken&&robotOn&&!direct&&',SOURCE)
        self.assertIn('&&TranscriptContext.hearingCheck(original))',SOURCE)

    def test_language_policy_wired_to_voice_and_brain(self):
        self.assertIn('LanguagePolicy.input(t.text,t.language,inputLanguage(),lastSpokenLanguage)',SOURCE)
        self.assertIn('LanguagePolicy.output(text,lastSpokenLanguage)',SOURCE)
        self.assertIn('languagePrompt.getBytes(StandardCharsets.UTF_8)',SOURCE)
        self.assertIn('setVoiceLanguage();voice.listen(choice)',SOURCE)
