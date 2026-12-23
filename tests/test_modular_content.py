import copy, json, runpy, unittest
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
m=runpy.run_path(str(ROOT/"scripts/validate-modules.py"))
class ContentTests(unittest.TestCase):
    def setUp(self): self.data=json.loads((ROOT/"modules/content.json").read_text())
    @staticmethod
    def legacy_vision(d):
        v=d["modules"]["vision"];v.pop("performance",None);v["version"]=1
        if "runtime" in d["modules"]: d["modules"]["runtime"].pop("session",None);d["modules"]["runtime"]["version"]=1
    def test_valid(self): m["validate"](self.data)
    def test_range(self):
        d=copy.deepcopy(self.data);d["modules"]["vision"]["interval_ms"]=1
        with self.assertRaises(ValueError):m["validate"](d)
    def test_unknown_code(self):
        d=copy.deepcopy(self.data);d["modules"]["brain"]["dex"]="payload"
        with self.assertRaises(ValueError):m["validate"](d)
    def test_revision(self):
        d=copy.deepcopy(self.data);d["revision"]+=1;d["modules"]["eyes"]["color"]="#ffffff"
        with self.assertRaises(ValueError):m["upgrade"](self.data,d)
        d["modules"]["eyes"]["version"]+=1;m["upgrade"](self.data,d)
    def contracted(self):
        d=copy.deepcopy(self.data);d["schema"]=2;d["revision"]+=1;d["min_core"]=max(36,d["min_core"]);d["modules"]["brain"]["version"]+=1;d["modules"]["brain"]["prompt"]+=" Seja segura."
        entries={name:{"sha256":m["module_hash"](value),"depends":{}} for name,value in d["modules"].items()}
        d["contract"]={"issued_at_epoch":1700000000000,"expires_at_epoch":1700000060000,"base_revision":self.data["revision"],"modules":entries};return d
    def test_declarative_contract_hash_dependency_and_base(self):
        self.assertEqual(m["module_hash"]({"value":1}),m["module_hash"]({"value":1.0}))
        d=self.contracted();m["upgrade"](self.data,d)
        bad=copy.deepcopy(d);bad["contract"]["modules"]["brain"]["sha256"]="a"*64
        with self.assertRaises(ValueError):m["validate"](bad)
        bad=copy.deepcopy(d);bad["contract"]["modules"]["brain"]["depends"]={"runtime":bad["modules"]["runtime"]["version"]};bad["contract"]["modules"]["runtime"]["depends"]={"brain":bad["modules"]["brain"]["version"]}
        with self.assertRaises(ValueError):m["validate"](bad)
        bad=copy.deepcopy(d);bad["contract"]["base_revision"]-=1
        with self.assertRaises(ValueError):m["upgrade"](self.data,bad)
    def test_duplicate(self):
        d=copy.deepcopy(self.data);d["modules"]["knowledge"]["entries"]=[{"question":"Olá","answer":"Oi"},{"question":"ola","answer":"Oi"}]
        with self.assertRaises(ValueError):m["validate"](d)

    def test_whisper_settings(self):
        d=copy.deepcopy(self.data);d["modules"]["voice"]["whisper_vad_dbfs"]=-70
        with self.assertRaises(ValueError):m["validate"](d)
        d=copy.deepcopy(self.data);d["min_core"]=7
        with self.assertRaises(ValueError):m["validate"](d)
    def test_legacy_voice_compatibility(self):
        d=copy.deepcopy(self.data);d["min_core"]=7;d["revision"]=3;d["modules"]["brain"]={"version":1,"prompt":"Responda somente à pergunta abaixo, em português brasileiro. Seja breve. Não invente fatos. Se não souber, diga que não sabe. Não se apresente sem ser perguntada."};d["modules"]["voice"]["version"]-=1;d["modules"].pop("ui");d["modules"].pop("runtime");d["modules"].pop("integrations");d["modules"].pop("catalog")
        for k in ("whisper_vad_dbfs","whisper_threads_max","vad_threshold","barge_threshold","audio_filters"):d["modules"]["voice"].pop(k)
        self.legacy_vision(d)
        m["validate"](d);m["upgrade"](d,self.data)

    def test_neural_parameters(self):
        for key,value in (("vad_threshold",1.1),("barge_threshold",0.2),("audio_filters",2)):
            d=copy.deepcopy(self.data);d["modules"]["voice"][key]=value
            with self.assertRaises(ValueError):m["validate"](d)
        d=copy.deepcopy(self.data);d["min_core"]=9
        with self.assertRaises(ValueError):m["validate"](d)
    def test_previous_r3_compatible(self):
        d=copy.deepcopy(self.data);d["min_core"]=8;d["revision"]=3;d["modules"].pop("ui");d["modules"].pop("runtime");d["modules"].pop("integrations");d["modules"].pop("catalog");d["modules"]["voice"]["version"]=3;d["modules"]["brain"]={"version":1,"prompt":"Responda somente à pergunta abaixo, em português brasileiro. Seja breve. Não invente fatos. Se não souber, diga que não sabe. Não se apresente sem ser perguntada."}
        for k in ("vad_threshold","barge_threshold","audio_filters"):d["modules"]["voice"].pop(k)
        self.legacy_vision(d)
        m["validate"](d);m["upgrade"](d,self.data)

    def test_ui_modular_reorder(self):
        d=copy.deepcopy(self.data);d["revision"]+=1;d["modules"]["ui"]["version"]+=1
        d["modules"]["ui"]["order"]["home"].reverse();m["upgrade"](self.data,d)
    def test_ui_rejects_unknown_missing_duplicate_and_hiding_power(self):
        for order in (["unknown"],["power"],["power","power"]):
            d=copy.deepcopy(self.data);d["modules"]["ui"]["order"]["home"]=order
            with self.assertRaises(ValueError):m["validate"](d)
        d=copy.deepcopy(self.data);d["modules"]["ui"]["hidden"]["robot"]=["power_off"]
        with self.assertRaises(ValueError):m["validate"](d)
    def test_ui_upgrade_from_r4(self):
        d=copy.deepcopy(self.data);d["modules"].pop("ui");d["modules"].pop("runtime");d["modules"].pop("integrations");d["modules"].pop("catalog");d["min_core"]=10;d["revision"]=4;d["modules"]["brain"]={"version":2,"prompt":"Responda em português brasileiro. Seja breve e precisa. Não invente fatos; se não souber, diga. Só se apresente se perguntarem."}
        self.legacy_vision(d)
        m["upgrade"](d,self.data)
    def test_ui_version_required(self):
        d=copy.deepcopy(self.data);d["revision"]+=1;d["modules"]["ui"]["padding_dp"]=20
        with self.assertRaises(ValueError):m["upgrade"](self.data,d)

    def test_speech_lab_ui_requires_core_31(self):
        # Legacy fixtures predate the providers module (introduced at revision 28); drop it so
        # this test keeps exercising UI/core gating independently of the providers min-core gate.
        d=copy.deepcopy(self.data);d["min_core"]=30;d["modules"].pop("providers",None)
        with self.assertRaises(ValueError):m["validate"](d)
        old=copy.deepcopy(self.data);old["modules"]["ui"]["version"]=4;old["modules"]["ui"]["order"]["settings"].remove("speech_lab");old["modules"]["ui"]["order"]["settings"].remove("learnings");old["modules"]["ui"]["labels"].pop("learnings",None);old["min_core"]=30;old["modules"]["ui"].pop("groups");old["modules"]["ui"].pop("theme");old["modules"].pop("providers",None)
        m["validate"](old)

    def test_providers_module_requires_core_37_after_intro(self):
        d=copy.deepcopy(self.data);d["min_core"]=36
        try:
            m["validate"](d);self.fail("expected ValueError for providers below core 37")
        except ValueError as e:
            self.assertIn("providers module needs core 37",str(e))

    def test_runtime_safety(self):
        for k,value in (("threads_max",7),("context_max",1536),("qwen_cache_ms",16000),("batch_max",100)):
            d=copy.deepcopy(self.data);d["modules"]["runtime"][k]=value
            with self.assertRaises(ValueError):m["validate"](d)
        d=copy.deepcopy(self.data);d["revision"]+=1;d["modules"]["runtime"]["version"]+=1;d["modules"]["runtime"]["qwen_cache_ms"]=0
        m["upgrade"](self.data,d)

    def test_brain_rollback_monotonic(self):
        d=copy.deepcopy(self.data);d["revision"]=6;d["min_core"]=13;d["modules"]["ui"]["version"]=1;d["modules"]["ui"]["order"]["settings"].remove("connectors");d["modules"]["ui"]["order"]["settings"].remove("plugins");d["modules"]["ui"]["order"]["settings"].remove("model_import");d["modules"]["ui"]["order"]["settings"].remove("speech_lab");d["modules"]["ui"]["order"]["settings"].remove("learnings");d["modules"]["ui"]["labels"].pop("learnings",None);d["modules"].pop("integrations");d["modules"].pop("catalog")
        d["modules"]["brain"]={"version":3,"prompt":"Responda em português brasileiro, com clareza e naturalidade. Entenda a intenção mesmo em fala informal. Use seu conhecimento para responder; explique ou dê um exemplo quando útil. Se faltar um detalhe, responda o que puder e peça apenas o necessário. Quando não houver base, diga o limite. Não invente fatos ou acesso à internet. Só se apresente se perguntarem."}
        d["modules"]["ui"].pop("groups");d["modules"]["ui"].pop("theme")
        self.legacy_vision(d)
        m["upgrade"](d,self.data)
        self.assertGreaterEqual(self.data["min_core"],d["min_core"])
        self.assertGreaterEqual(self.data["modules"]["brain"]["version"],4)
        invalid=copy.deepcopy(self.data);invalid["modules"]["brain"]["version"]=3
        with self.assertRaises(ValueError):m["upgrade"](d,invalid)

    def test_cognitive_bounds(self):
        for key in ("plain_gemma","retry","memory_turns"):
            d=copy.deepcopy(self.data);d["modules"]["brain"][key]=2
            with self.assertRaises(ValueError):m["validate"](d)
        d=copy.deepcopy(self.data);d["min_core"]=13
        with self.assertRaises(ValueError):m["validate"](d)

    def test_connectors_ui_compatibility(self):
        old=copy.deepcopy(self.data);old["revision"]=8;old["min_core"]=14;old["modules"]["ui"]["version"]=1;old["modules"]["ui"]["order"]["settings"].remove("connectors");old["modules"]["ui"]["order"]["settings"].remove("plugins");old["modules"]["ui"]["order"]["settings"].remove("model_import");old["modules"]["ui"]["order"]["settings"].remove("speech_lab");old["modules"]["ui"]["order"]["settings"].remove("learnings");old["modules"]["ui"]["labels"].pop("learnings",None);old["modules"].pop("integrations");old["modules"].pop("catalog")
        old["modules"]["ui"].pop("groups");old["modules"]["ui"].pop("theme")
        self.legacy_vision(old)
        m["upgrade"](old,self.data)
        d=copy.deepcopy(self.data);d["min_core"]=14
        with self.assertRaises(ValueError):m["validate"](d)
        d=copy.deepcopy(self.data);d["modules"]["ui"]["order"]["settings"].remove("connectors")
        with self.assertRaises(ValueError):m["validate"](d)

    def test_integrations_content_only(self):
        d=copy.deepcopy(self.data);d["revision"]+=1;i=d["modules"]["integrations"];i["version"]+=1
        i["plugin_order"].reverse();i["diagnostics"].append({"id":"latency","label":"Medir latência"})
        i["labels"]["gemini_name"]="Gemini remoto";i["ota_poll_ms"]=180000
        m["upgrade"](self.data,d)
    def test_integrations_fail_closed(self):
        for k,v in (("research_order",["unknown"]),("connect_ms",1),("ota_poll_ms",1000),("diagnostics",[{"id":"https://bad","label":"x"}]),("labels",{"arbitrary_url":"https://bad"})):
            d=copy.deepcopy(self.data);d["modules"]["integrations"][k]=v
            with self.assertRaises(ValueError):m["validate"](d)
        d=copy.deepcopy(self.data);d["revision"]+=1;d["modules"]["integrations"]["labels"]["gemini_name"]="new"
        with self.assertRaises(ValueError):m["upgrade"](self.data,d)

    def test_catalog_add_compatible_model_without_core_bump(self):
        d=copy.deepcopy(self.data);d["revision"]+=1;c=d["modules"]["catalog"];c["version"]+=1
        c["gguf"].append({"id":"TEST_GGUF","label":"Test GGUF","sha256":"a"*64,"family":"gemma3","max_bytes":200000000})
        c["whisper"].append({"id":"TEST_VOICE","label":"Test Whisper","sha256":"b"*64,"max_mib":40,"min_ram_mib":950})
        m["upgrade"](self.data,d)
        for bad in ({"id":"Q4_K_M"},{"sha256":"bad"},{"family":"unsupported"},{"max_bytes":1200000000},{"id":"../BAD"}):
            x=copy.deepcopy(d);x["modules"]["catalog"]["gguf"][0].update(bad)
            with self.assertRaises(ValueError):m["validate"](x)

    def test_general_policy_signed_and_core_gated(self):
        d=copy.deepcopy(self.data);d["revision"]+=1;d["modules"]["integrations"]["version"]+=1;d["modules"]["integrations"]["general_policy"]="disabled"
        m["upgrade"](self.data,d)
        d["min_core"]=19
        with self.assertRaises(ValueError):m["validate"](d)
        d["min_core"]=20;d["modules"]["integrations"]["general_policy"]="force_upload"
        with self.assertRaises(ValueError):m["validate"](d)

    def test_weather_tool_is_versioned_and_never_grants_consent(self):
        d=copy.deepcopy(self.data);d["revision"]+=1;d["modules"]["integrations"]["version"]+=1
        d["modules"]["integrations"]["weather_tool"]="disabled"
        m["upgrade"](self.data,d)
        d["min_core"]=20
        with self.assertRaises(ValueError):m["validate"](d)
        d["min_core"]=21;d["modules"]["integrations"]["weather_tool"]="force"
        with self.assertRaises(ValueError):m["validate"](d)

    def test_auxiliary_policy_modular_and_core_gated(self):
        d=copy.deepcopy(self.data);d["revision"]+=1;d["modules"]["integrations"]["version"]+=1
        d["modules"]["integrations"]["auxiliary_policy"]="disabled"
        m["upgrade"](self.data,d)
        d["min_core"]=21
        with self.assertRaises(ValueError):m["validate"](d)
        d["min_core"]=22;d["modules"]["integrations"]["auxiliary_policy"]="force"
        with self.assertRaises(ValueError):m["validate"](d)

    def test_live_phrases_modular(self):
        d=copy.deepcopy(self.data);d["revision"]+=1;d["modules"]["integrations"]["version"]+=1
        d["modules"]["integrations"]["live_phrases"].append("recebeu suporte")
        m["upgrade"](self.data,d)
        d["min_core"]=23
        with self.assertRaises(ValueError):m["validate"](d)
        d["min_core"]=24;d["modules"]["integrations"]["live_phrases"]=[".*"]
        with self.assertRaises(ValueError):m["validate"](d)

    def test_vision_performance_modular_and_bounded(self):
        d=copy.deepcopy(self.data);d["revision"]+=1;d["modules"]["vision"]["version"]+=1
        d["modules"]["vision"]["performance"]["eyes_fps"]=45
        m["upgrade"](self.data,d)
        d["min_core"]=24
        with self.assertRaises(ValueError):m["validate"](d)
        d["min_core"]=25;d["modules"]["vision"]["performance"]["eyes_fps"]=120
        with self.assertRaises(ValueError):m["validate"](d)

    def test_global_session_signed(self):
        d=copy.deepcopy(self.data);d["revision"]+=1;d["modules"]["runtime"]["version"]+=1
        d["modules"]["runtime"]["session"]["mode"]="economy";m["upgrade"](self.data,d)
        d["min_core"]=26
        with self.assertRaises(ValueError):m["validate"](d)
        d["min_core"]=27;d["modules"]["runtime"]["session"]["reserve_mib"]=0
        with self.assertRaises(ValueError):m["validate"](d)

    def test_grouped_ui_requires_core_and_complete_unique_controls(self):
        d=copy.deepcopy(self.data);d["min_core"]=41
        with self.assertRaises(ValueError):m["validate"](d)
        for mode in ("missing","duplicate","unknown"):
            d=copy.deepcopy(self.data);ids=d["modules"]["ui"]["groups"][0]["ids"]
            if mode=="missing":ids.pop()
            elif mode=="duplicate":ids.append(ids[0])
            else:ids[0]="execute"
            with self.assertRaises(ValueError):m["validate"](d)
        d=copy.deepcopy(self.data);d["revision"]+=1;d["modules"]["ui"]["version"]+=1
        d["modules"]["ui"]["groups"].reverse();m["upgrade"](self.data,d)
