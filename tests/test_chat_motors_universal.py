"""Regressões do painel de motores do chat (missão OC-01, seção 6 — subset seguro).

O painel "Escolher motor" é o hub visível no chat para as três taxonomias de
motor (gateway online, GGUF local, universais com chave pessoal). A entrada
universal é aditiva: lança a Activity existente (ProvidersManagerActivity) sem
mover efeitos nem storage, sem tocar o registry UiSpec.IDS (o diálogo não é
tela controlada) e preservando as seções existentes.
"""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CHAT = (ROOT / "android/app/src/main/java/io/github/kozeirokodak/eleanor/ChatHome.java").read_text(encoding="utf8")


class ChatMotorsUniversalEntryTest(unittest.TestCase):
    def test_universal_providers_entry_present(self):
        self.assertIn('section(list,"PROVEDORES UNIVERSAIS")', CHAT)
        self.assertIn("ProvidersManagerActivity.class", CHAT)

    def test_existing_sections_preserved(self):
        self.assertIn('section(list,"NA NUVEM")', CHAT)
        self.assertIn('section(list,"NO APARELHO")', CHAT)
        self.assertIn("OnlineMode.PROVIDERS", CHAT)
        self.assertIn("host.localOptions()", CHAT)

    def test_entry_dismisses_before_launch_with_guard(self):
        self.assertIn(
            "if(!busy){d.dismiss();a.startActivity(new Intent(a,ProvidersManagerActivity.class));}",
            CHAT,
        )


if __name__ == "__main__":
    unittest.main()