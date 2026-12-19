import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "android/app/src/main/java/io/github/kozeirokodak/eleanor"


class ChatTests(unittest.TestCase):
    def test_result_boundaries(self):
        harness = r'''package io.github.kozeirokodak.eleanor;
public class ChatHarness {
    public static void main(String[] args) {
        String body="Uma resposta.\n\n**Segundo parágrafo**\n\nFontes:\nhttps://example.org";
        ChatText remote=new ChatText("Resposta: ONLINE\nMotor/API final: Groq\nFonte: Groq\n\n"+body);
        assert remote.body.equals(body) && remote.detail.contains("Groq");
        ChatText local=new ChatText("Online indisponível: falha\n\nResposta: LOCAL\nMotor final: Gemma\nFonte: local\n"+body+"\n\nPerfil\nPSS máximo amostrado: 80");
        assert local.body.equals(body) && local.detail.contains("Perfil") && !local.warning.isEmpty();
        assert new ChatText("Sem rede").body.equals("Sem rede");
        assert ChatText.divider("|:---|---:|") && !ChatText.divider("a | b");
        assert !ChatText.tableRow("|".repeat(500)) && !ChatText.divider("---|oops");
        assert ChatText.cells("| A | B |").length==2;
        assert ChatText.tableStart("| A | B |", "| --- | --- |");
        assert !ChatText.tableStart("| A | B | C |", "| --- | --- |");
        assert ChatText.tableData("| a | b |", 2);
        assert !ChatText.tableData("| a | b | c |", 2);
        assert !ChatText.tableData("| --- | --- |", 2);
        assert ChatText.INLINE.matcher("**texto**").find();
    }
}'''
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "ChatHarness.java"
            path.write_text(harness, encoding="utf-8")
            subprocess.run(["javac", "-encoding", "UTF-8", "-d", tmp,
                            str(JAVA / "ChatText.java"), str(path)], check=True)
            subprocess.run(["java", "-ea", "-cp", tmp,
                            "io.github.kozeirokodak.eleanor.ChatHarness"], check=True)

    def test_controls_and_privacy(self):
        src = (JAVA / "ChatHome.java").read_text()
        for token in ["OnlineMode.PROVIDERS", "host.selectLocal", "host.online",
                      "host.cancel()", "host.voice", "host.settings", "host::ota",
                      "host.context()", "host.submit(q)", "if(turns.size()>=20)"]:
            self.assertIn(token, src)
        self.assertNotIn("putString(\"history", src)
        self.assertNotIn("loadUrl(", src)
