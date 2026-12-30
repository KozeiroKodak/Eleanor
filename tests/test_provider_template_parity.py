"""Regressão de paridade template×módulo (missão OC-01, seção 7).

Templates nativos do /conect e o módulo providers assinado são duas fontes de
verdade do mesmo catálogo; a divergência já se materializou (template `z.ai`
inválido no regex de schema do módulo, corrigido só no lado do módulo no commit
532191d — leaving o template nativo para trás). Este teste trava a paridade:
todo id de template nativo (i) deve satisfazer o regex de schema do módulo em
scripts/validate-modules.py e (ii) deve existir no catálogo do módulo — assim o
UI nativo nunca cria um id que o módulo não conhece. Provedores apenas-do-módulo
são tolerados (o merge do registry os aceita); templates órfãos não.
"""
import json
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ELEANOR = ROOT / "android/app/src/main/java/io/github/kozeirokodak/eleanor"
UPM = (ELEANOR / "UniversalProviderManager.java").read_text(encoding="utf8")
VALIDATOR = (ROOT / "scripts/validate-modules.py").read_text(encoding="utf8")
CONTENT = json.loads((ROOT / "modules/content.json").read_text(encoding="utf8"))


def provider_id_pattern():
    m = re.search(r're\.fullmatch\("([^"]+)",prov\["id"\]\)', VALIDATOR)
    if m is None:
        raise AssertionError("regex de schema de provider id não encontrado em validate-modules.py — atualize este teste")
    return re.compile(m.group(1))


def template_ids():
    return re.findall(r'new ProviderTemplate\("([^"]+)"', UPM)


def module_ids():
    return {p["id"] for p in CONTENT["modules"]["providers"]["providers"]}


class ProviderTemplateParityTest(unittest.TestCase):
    def test_native_template_ids_match_module_schema(self):
        pattern = provider_id_pattern()
        ids = template_ids()
        self.assertTrue(ids, "nenhum template encontrado em UniversalProviderManager")
        self.assertEqual(len(ids), len(set(ids)), "ids de template duplicados")
        for pid in ids:
            self.assertIsNotNone(
                pattern.fullmatch(pid),
                "template id '%s' inválido no schema do módulo (regex %s)" % (pid, pattern.pattern),
            )

    def test_module_provider_ids_match_schema(self):
        pattern = provider_id_pattern()
        ids = module_ids()
        self.assertTrue(ids, "módulo providers sem provedores")
        for pid in ids:
            self.assertIsNotNone(
                pattern.fullmatch(pid),
                "id do módulo '%s' inválido no próprio schema" % pid,
            )

    def test_native_templates_exist_in_module_catalog(self):
        missing = set(template_ids()) - module_ids()
        self.assertFalse(
            missing,
            "templates nativos ausentes do catálogo do módulo (divergência de ids): %s" % sorted(missing),
        )


if __name__ == "__main__":
    unittest.main()