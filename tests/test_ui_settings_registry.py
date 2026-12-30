import copy, json, re, runpy, unittest
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
JAVA=ROOT/"android/app/src/main/java/io/github/kozeirokodak/eleanor"
NEW_SETTINGS=["brain_title","brain_select","session_profile","voice_title","speech_select","speech_lab","voice_help","review","filters","barge","barge_help","vision_title","camera_select","face_select","points","engines_hub","connectors","plugins","learnings","ota_title","ota_check","revert","restore","system_title","system_info"]
RETIRED=["gemma4","gemma8","qwen","model_import","vosk","whisper"]
class UiSettingsRegistryTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.v=runpy.run_path(str(ROOT/"scripts/validate-modules.py"))
        cls.spec=(JAVA/"UiSpec.java").read_text()
    def test_java_registry_matches_new_settings(self):
        m=re.search(r"static final String\[\]\[\] IDS=\{(.*?)\};",self.spec,re.S)
        arrays=re.findall(r"\{([^{}]*)\}",m.group(1))
        ids=re.findall(r'"([^"]*)"',arrays[1])
        self.assertEqual(ids,NEW_SETTINGS)
    def test_java_defaults_use_new_registry(self):
        m=re.search(r"\\\"settings\\\":\[(.*?)\]",self.spec)
        self.assertIsNotNone(m,"settings order ausente nos defaults")
        ids=re.findall(r'\\?"([a-z_]+)\\?"',m.group(1))
        self.assertEqual(sorted(ids),sorted(NEW_SETTINGS))
        defaults_block=self.spec.split("static UiSpec defaults()")[1].split("catch(JSONException")[0]
        for r in RETIRED:
            self.assertNotIn(r,defaults_block)
    def test_pipeline_registry_dual_generation(self):
        self.assertEqual(self.v["UI_IDS"]["settings"],NEW_SETTINGS)
        self.assertEqual(len(self.v["UI_IDS_LEGACY_SETTINGS"]),29)
        for r in RETIRED:
            self.assertIn(r,self.v["UI_IDS_LEGACY_SETTINGS"])
            self.assertNotIn(r,self.v["UI_IDS"]["settings"])
        self.assertIn("session_profile",self.v["UI_LABELS"])
        self.assertIn("engines_hub",self.v["UI_LABELS"])
        self.assertEqual(self.v["UI_LABELS_V10"],{"session_profile","engines_hub"})
    def test_content_json_is_v10_new_registry(self):
        d=json.loads((ROOT/"modules/content.json").read_text())
        ui=d["modules"]["ui"]
        self.assertEqual(ui["version"],10)
        self.assertEqual(ui["order"]["settings"],NEW_SETTINGS)
        used=[]
        for g in ui["groups"]: used.extend(g["ids"])
        self.assertEqual(sorted(used),sorted(NEW_SETTINGS))
        self.assertEqual(len(used),len(set(used)))
        self.v["validate"](d)
    def test_legacy_v9_content_still_validates(self):
        # Guard de regressão: conteúdo publicado da era v9 (registro legado + grupos cobrindo
        # os 29 ids) deve continuar validando durante a janela de upgrade.
        d=json.loads((ROOT/"modules/content.json").read_text())
        ui=d["modules"]["ui"]
        legacy=self.v["UI_IDS_LEGACY_SETTINGS"]
        ui["version"]=9
        ui["order"]["settings"]=list(legacy)
        ui["groups"]=[{"title":"Motores de IA","description":"Modelos locais e desempenho","icon":"◉","section":"INTELIGÊNCIA","ids":legacy[:6]},
                      {"title":"Plugins e pesquisa","description":"Provedores online e APIs","icon":"◎","section":"INTELIGÊNCIA","ids":["plugins"]},
                      {"title":"Memória e aprendizado","description":"Conhecimento e registros","icon":"▤","section":"INTELIGÊNCIA","ids":["learnings"]},
                      {"title":"Voz e audição","description":"Reconhecimento, síntese e filtros","icon":"≋","section":"INTERAÇÃO","ids":["voice_title","speech_select","vosk","whisper","speech_lab","voice_help","review","filters","barge","barge_help"]},
                      {"title":"Visão e expressões","description":"Câmeras, olhos e sensores","icon":"⌖","section":"INTERAÇÃO","ids":["vision_title","camera_select","face_select"]},
                      {"title":"Aparência","description":"Sensores","ids":["points"]},
                      {"title":"Integrações","description":"Conectores","ids":["connectors"]},
                      {"title":"Atualizações OTA","description":"Canal e recuperação","ids":["ota_title","ota_check","revert","restore"]},
                      {"title":"Informações do sistema","description":"Estado do dispositivo","ids":["system_title","system_info"]}]
        self.v["validate"](d)
    def test_settings_children_match_registry(self):
        # Guard de recorrência: o UiRenderer mapeia os filhos do painel de settings por
        # POSIÇÃO contra UiSpec.IDS e desativa a renderização declarativa em mismatch
        # (regressão dos incrementos 1-3: contagem divergiu e os grupos-cartões sumiram).
        # Adicionar/remover/reordenar controles de settings exige realinhar o registro
        # (IDS + validate-modules + content.json) na MESMA mudança.
        src=(JAVA/"MainActivity.java").read_text()
        region=src.split("LinearLayout options=page()",1)[1].split('settingsUi=new UiRenderer(options,"settings")',1)[0]
        seq=[]
        for m in re.finditer(r'\b(heading|button|preference)\(options,(?:"([^"]*)"|)|options\.addView\(',region):
            seq.append((m.group(1),m.group(2) or ""))
        ids=re.findall(r'"([^"]*)"',re.findall(r"\{([^{}]*)\}",re.search(r"static final String\[\]\[\] IDS=\{(.*?)\};",self.spec,re.S).group(1))[1])
        self.assertEqual(len(seq),len(ids),"filhos de settings != UiSpec.IDS[1] — realinhar o registro declarativo (UiSpec/validate-modules/content.json)")
        expected={"brain_title":"Inteligência","voice_title":"Voz e audição","vision_title":"Visão e olhos","ota_title":"Atualizações","system_title":"Informações do sistema"}
        for hid,lab in expected.items():
            pos=ids.index(hid)
            kind,l=seq[pos]
            self.assertEqual(kind,"heading","posição de "+hid+" não é um heading")
            self.assertEqual(l,lab,"heading em "+hid+" com texto inesperado")
    def test_v10_labels_rejected_below_v10(self):
        d=json.loads((ROOT/"modules/content.json").read_text())
        ui=d["modules"]["ui"]
        legacy=self.v["UI_IDS_LEGACY_SETTINGS"]
        ui["version"]=9
        ui["order"]["settings"]=list(legacy)
        ui["groups"]=[{"title":"G","description":"D","ids":legacy}]
        ui["labels"]["session_profile"]="Perfil"
        with self.assertRaises(ValueError): self.v["validate"](d)
        ui["labels"].pop("session_profile")
        self.v["validate"](d)
        ui["version"]=10
        ui["order"]["settings"]=list(NEW_SETTINGS)
        ui["groups"]=[{"title":"G","description":"D","ids":NEW_SETTINGS}]
        ui["labels"]["session_profile"]="Perfil"
        self.v["validate"](d)
if __name__=="__main__":
    unittest.main()