"""Regressões estruturais da reorganização de áreas da interface (missão OC-01 Rev 7, seção 6).

Cada controle deve existir em sua área correta, com navegação funcional e sem
duplicação indevida: Motores de IA (hub de motores remotos/universais/diagnóstico),
Plugins e pesquisa (exclusivos de busca), Integrações (Auth0 do gateway + conectores
diretos), Sistema (settings). Trava a separação para impedir regressão.
"""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
E = ROOT / "android/app/src/main/java/io/github/kozeirokodak/eleanor"
PLUGINS = (E / "PluginsActivity.java").read_text(encoding="utf8")
ENGINES = (E / "EnginesActivity.java").read_text(encoding="utf8")
CONNECTORS = (E / "ConnectorsActivity.java").read_text(encoding="utf8")
MAIN = (E / "MainActivity.java").read_text(encoding="utf8")
MANIFEST = (ROOT / "android/app/src/main/AndroidManifest.xml").read_text(encoding="utf8")


class UiAreaSeparationTest(unittest.TestCase):
    def test_plugins_is_research_only(self):
        # Controles de motores (OnlineMode), gerenciador de provedores, CSV,
        # diagnóstico de motores online e login/logout Auth0 saíram do Plugins.
        for gone in ["OnlineMode", "GERENCIADOR UNIVERSAL", "IMPORTAR APIS",
                     "DIAGNÓSTICO DOS MOTORES ONLINE", "Entrar com Auth0", "Sair do Auth0",
                     "SupabaseSession.login", "SupabaseSession.logout"]:
            self.assertNotIn(gone, PLUGINS, "Plugins ainda contém controle movido: " + gone)
        # Pesquisa e políticas de busca permanecem exclusivas.
        for kept in ["Permitir pesquisa na internet", "Pesquisar automaticamente", "Somente Wi-Fi",
                     "spec.plugins", "weather.city", "prefer.gemini"]:
            self.assertIn(kept, PLUGINS)

    def test_engines_hub_concentrates_engine_controls(self):
        for has in ["Motores de IA", "Eleonor online", "Motor online",
                    "GERENCIADOR UNIVERSAL DE PROVEDORES", "IMPORTAR APIS .CSV",
                    "DIAGNÓSTICO DOS MOTORES ONLINE"]:
            self.assertIn(has, ENGINES)

    def test_connectors_isolated_and_engines_has_auth0(self):
        # Integrações (conectores diretos) permanecem isoladas da sessão do motor.
        self.assertNotIn("SupabaseSession", CONNECTORS)
        # A sessão Auth0 do gateway (auth de motor) vive em Motores de IA.
        for has in ["Sessão do gateway (Auth0)", "Entrar com Auth0", "Sair do Auth0",
                    "gatewayLogin", "gatewayLogout"]:
            self.assertIn(has, ENGINES)

    def test_navigation_and_manifest(self):
        self.assertIn("EnginesActivity", MANIFEST)
        self.assertIn('button(options,"Motores de IA"', MAIN)
        self.assertIn("EnginesActivity.class", MAIN)
        self.assertIn("Configure os motores em Motores de IA", MAIN)


if __name__ == "__main__":
    unittest.main()