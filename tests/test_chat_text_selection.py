import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


class ChatTextSelectionTests(unittest.TestCase):
    """Guarda estrutural: todo texto de conversa deve ser selecionável (copiável).

    Superfícies cobertas (docs/chat-copy-selection.md):
    - bolha da pergunta do usuário (ChatHome.begin)
    - corpo da resposta (ChatHome.render — já existia desde core 48)
    - aviso de resposta (ChatHome.display)
    - linhas do assistente dos fluxos /conect /models (ChatHome.systemLine)
    - resposta do modo robô (MainActivity.robotAnswer)
    """

    def setUp(self):
        self.chat = (ROOT / "android/app/src/main/java/io/github/kozeirokodak/eleanor/ChatHome.java").read_text()
        self.main = (ROOT / "android/app/src/main/java/io/github/kozeirokodak/eleanor/MainActivity.java").read_text()

    def test_chat_feed_surfaces_are_selectable(self):
        # Cada superfície de conversa tem âncora própria (regressão por remoção).
        self.assertIn("bubble.setTextIsSelectable(true)", self.chat)       # pergunta do usuário
        self.assertIn("body.setTextIsSelectable(true)", self.chat)         # linhas do fluxo (systemLine)
        self.assertIn("warningLabel.setTextIsSelectable(true)", self.chat) # aviso de resposta
        self.assertIn("t.setTextIsSelectable(true)", self.chat)            # corpo da resposta (render)
        self.assertGreaterEqual(self.chat.count("setTextIsSelectable(true)"), 4)

    def test_robot_answer_is_selectable(self):
        self.assertIn("robotAnswer.setTextIsSelectable(true)", self.main)

    def test_lab_result_and_settings_stay_selectable(self):
        # Superfícies pré-existentes não podem regredir.
        self.assertIn("result=new TextView(this);result.setTextIsSelectable(true)", self.main)


if __name__ == "__main__":
    unittest.main()