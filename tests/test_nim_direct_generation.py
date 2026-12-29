"""Regressões estruturais da geração direta NVIDIA NIM com chave pessoal (correção #261, sem rede)."""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SOURCE = (ROOT / "android/app/src/main/java/io/github/kozeirokodak/eleanor/OnlineEngine.java").read_text(encoding="utf8")


def method(sig):
    """Extrai o corpo balanceado de um método a partir da assinatura exata."""
    start = SOURCE.index(sig)
    begin = SOURCE.index("{", start)
    depth = 0
    i = begin
    while i < len(SOURCE):
        if SOURCE[i] == "{":
            depth += 1
        elif SOURCE[i] == "}":
            depth -= 1
            if depth == 0:
                return SOURCE[begin:i + 1]
        i += 1
    raise AssertionError("método não fechado: " + sig)


class NimDirectGenerationTest(unittest.TestCase):
    def test_direct_branch_precedes_gateway_gate(self):
        gen = SOURCE.index("static OnlineResearch.Result generate(")
        direct = SOURCE.index("directNimGenerate(c,q,stop)")
        gate = SOURCE.index("if(!SupabaseSession.present(p))")
        self.assertLess(gen, direct)
        self.assertLess(direct, gate)

    def test_falls_through_without_personal_key(self):
        body = method("private static OnlineResearch.Result directNimGenerate(")
        self.assertIn('if(!"nim".equals(provider(p))||!enabled(p))return null;', body)
        self.assertIn("if(pc==null||!pc.enabled)return null;", body)
        self.assertIn("if(key.isEmpty())return null;", body)
        self.assertIn('mgr.findProvider("nim")', body)
        self.assertIn('mgr.getCredentials("nim")', body)
        self.assertIn("applyModuleConfig", body)

    def test_direct_path_never_touches_supabase_session(self):
        for sig in ("private static OnlineResearch.Result directNimGenerate(",
                    "private static JSONObject callNim(",
                    "private static OnlineResearch.Result parseDirectNim("):
            self.assertNotIn("SupabaseSession", method(sig))
        call = method("private static JSONObject callNim(")
        self.assertIn('"Authorization","Bearer "+key', call)
        self.assertNotIn("apikey", call)
        self.assertNotIn("Supabase", call)

    def test_endpoint_pinned_to_nvidia_com_over_https(self):
        body = method("private static boolean nvidiaEndpoint(")
        self.assertIn('"https".equals(u.getProtocol())', body)
        self.assertIn('host.equals("nvidia.com")||host.endsWith(".nvidia.com")', body)

    def test_model_resolution_and_validation(self):
        body = method("private static OnlineResearch.Result directNimGenerate(")
        self.assertIn('p.getString("eleonor.model.nim","")', body)
        self.assertIn("pc.defaultModel", body)
        self.assertIn('model.matches("[A-Za-z0-9][A-Za-z0-9_./:-]{0,120}")', body)
        self.assertIn("/models", body)

    def test_result_parity_with_gateway_parse(self):
        self.assertIn('new OnlineResearch.Result("nim ("+model+") — online, não verificado",text,"","",true)', SOURCE)
        self.assertIn('") — online, não verificado"', method("static OnlineResearch.Result parse("))

    def test_response_bounds_and_cancellation(self):
        call = method("private static JSONObject callNim(")
        self.assertIn("total>262144", call)
        self.assertIn("if(stop.getAsBoolean())return null;", call)
        self.assertIn("setReadTimeout(30000)", call)
        parsed = method("private static OnlineResearch.Result parseDirectNim(")
        self.assertIn("text.length()>4000", parsed)

    def test_gateway_path_preserved(self):
        self.assertIn("if(!SupabaseSession.present(p)){OnlineMode.note(OnlineMode.AUTH);", SOURCE)
        self.assertIn("parse(SupabaseSession.call(p,body,cancelled))", SOURCE)
        body = method("private static JSONObject buildRequestBody(")
        self.assertIn('"mode", "online"', body)


if __name__ == "__main__":
    unittest.main()