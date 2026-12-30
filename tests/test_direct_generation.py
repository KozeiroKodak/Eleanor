"""Regressões estruturais da geração direta com chave pessoal (correção #261, escopo global, sem rede)."""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ELEANOR = ROOT / "android/app/src/main/java/io/github/kozeirokodak/eleanor"
SOURCE = (ELEANOR / "OnlineEngine.java").read_text(encoding="utf8")
SOURCE_PARSER = (ELEANOR / "DirectResponseParser.java").read_text(encoding="utf8")


def method(sig, src=None):
    """Extrai o corpo balanceado de um método a partir da assinatura exata."""
    src = SOURCE if src is None else src
    start = src.index(sig)
    begin = src.index("{", start)
    depth = 0
    i = begin
    while i < len(src):
        if src[i] == "{":
            depth += 1
        elif src[i] == "}":
            depth -= 1
            if depth == 0:
                return src[begin:i + 1]
        i += 1
    raise AssertionError("método não fechado: " + sig)


class DirectGenerationTest(unittest.TestCase):
    def test_direct_branch_precedes_gateway_gate(self):
        gen = SOURCE.index("static OnlineResearch.Result generate(")
        direct = SOURCE.index("directProviderGenerate(c,q,stop)")
        gate = SOURCE.index("if(!SupabaseSession.present(p))")
        self.assertLess(gen, direct)
        self.assertLess(direct, gate)

    def test_falls_through_without_personal_key(self):
        body = method("private static OnlineResearch.Result directProviderGenerate(")
        self.assertIn('if("auto".equals(selected)||!enabled(p))return null;', body)
        self.assertIn("if(pc==null||!pc.enabled)return null;", body)
        self.assertIn("if(key.isEmpty())return null;", body)
        self.assertIn("mgr.findProvider(selected)", body)
        self.assertIn("mgr.getCredentials(selected)", body)
        self.assertIn("applyModuleConfig", body)

    def test_only_supported_protocols_go_direct(self):
        body = method("private static OnlineResearch.Result directProviderGenerate(")
        self.assertIn('if(!"openai-compatible".equals(type)&&!"gemini".equals(type))return null;', body)

    def test_direct_path_never_touches_supabase_session(self):
        for sig in ("private static OnlineResearch.Result directProviderGenerate(",
                    "private static JSONObject callDirect(",
                    "private static OnlineResearch.Result parseDirect("):
            self.assertNotIn("SupabaseSession", method(sig))
        call = method("private static JSONObject callDirect(")
        self.assertIn('"bearer".equals(pc.authType)?"Bearer "+key:key', call)
        self.assertNotIn("apikey", call)
        self.assertNotIn("Supabase", call)

    def test_endpoint_pinned_to_official_template_host(self):
        body = method("private static boolean trustedEndpoint(")
        self.assertIn('"https".equals(u.getProtocol())', body)
        self.assertIn("getProviderTemplates()", body)
        self.assertIn("host.equals(officialHost)", body)

    def test_protocol_urls_and_bodies(self):
        call = method("private static JSONObject callDirect(")
        self.assertIn('base+"/"+model+":generateContent"', call)
        self.assertIn('"contents"', call)
        self.assertIn('"messages"', call)
        self.assertIn('"stream",false', call)

    def test_model_resolution_and_validation(self):
        body = method("private static OnlineResearch.Result directProviderGenerate(")
        self.assertIn('p.getString("eleonor.model."+selected,"")', body)
        self.assertIn("pc.defaultModel", body)
        self.assertIn("DirectResponseParser.MODEL_PATTERN.matcher(model).matches()", body)
        self.assertIn("/models", body)

    def test_result_parity_with_gateway_parse(self):
        self.assertIn('new OnlineResearch.Result(providerId+" ("+model+") — online, não verificado",text,"","",true)', SOURCE)
        self.assertIn('") — online, não verificado"', method("static OnlineResearch.Result parse("))

    def test_parsing_extracted_to_pure_class(self):
        self.assertNotIn("openAiText", SOURCE)
        self.assertNotIn("geminiText", SOURCE)
        self.assertIn("static String extractText(", SOURCE_PARSER)
        self.assertIn("MODEL_PATTERN", SOURCE_PARSER)

    def test_gemini_response_parts_concatenation(self):
        body = method("private static String geminiText(", SOURCE_PARSER)
        self.assertIn('"candidates"', body)
        self.assertIn('"parts"', body)

    def test_openai_content_array_variant(self):
        body = method("private static String openAiText(", SOURCE_PARSER)
        self.assertIn("content instanceof JSONArray", body)
        self.assertIn('part.optString("text", "")', body)
        self.assertIn("content == null ? null", body)

    def test_response_bounds_and_cancellation(self):
        call = method("private static JSONObject callDirect(")
        self.assertIn("total>262144", call)
        self.assertIn("if(stop.getAsBoolean())return null;", call)
        self.assertIn("setReadTimeout(30000)", call)
        self.assertIn("MAX_TEXT = 4000", SOURCE_PARSER)
        parsed = method("private static OnlineResearch.Result parseDirect(")
        self.assertIn("DirectResponseParser.validText(text)", parsed)

    def test_gateway_path_preserved(self):
        self.assertIn("if(!SupabaseSession.present(p)){OnlineMode.note(OnlineMode.AUTH);", SOURCE)
        self.assertIn("parse(SupabaseSession.call(p,body,cancelled))", SOURCE)
        body = method("private static JSONObject buildRequestBody(")
        self.assertIn('"mode", "online"', body)


if __name__ == "__main__":
    unittest.main()