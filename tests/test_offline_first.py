"""Contrato offline-first (missão OC-01, seção 3): o stack de inferência local
(GGUF/llama.cpp via JNI) e a memória ACBE não podem conter símbolos de rede — o
cérebro local não depende de rede nessas camadas. Os caminhos online são opt-in
e isolados (OnlineEngine/OnlineResearch/SupabaseSession); o fallback local em
falha online vive em MainActivity. Invariante verificado por grep (duas listas
de símbolos, exit=1) e codificado aqui como regressão de arquitetura no CI."""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ELEANOR = ROOT / "android/app/src/main/java/io/github/kozeirokodak/eleanor"

LOCAL_STACK = {
    "NativeEngine.java": ELEANOR / "NativeEngine.java",
    "Models.java": ELEANOR / "Models.java",
    "KnowledgeStore.java": ELEANOR / "KnowledgeStore.java",
    "PersistenceGuard.java": ELEANOR / "PersistenceGuard.java",
    "bridge.cpp": ROOT / "android/app/src/main/cpp/bridge.cpp",
    "engine.cpp": ROOT / "brain/native/engine.cpp",
    "smoke.cpp": ROOT / "brain/native/smoke.cpp",
}

NETWORK_SYMBOLS = [
    "Socket", "HttpURL", "URLConnection", "okhttp", "retrofit", "okio",
    "new URL", "WebView", '"http://', '"https://', "java.net.",
    "InetAddress", "ConnectivityManager", "NetworkInterface",
    "HttpsURLConnection", "NetworkOnMainThread", "openConnection",
]


class OfflineFirstContractTest(unittest.TestCase):
    def test_local_stack_files_exist(self):
        for name, path in LOCAL_STACK.items():
            self.assertTrue(path.is_file(), "arquivo do stack local ausente: " + name)

    def test_no_network_symbols_in_local_stack(self):
        for name, path in LOCAL_STACK.items():
            text = path.read_text(encoding="utf-8")
            for symbol in NETWORK_SYMBOLS:
                self.assertNotIn(
                    symbol, text,
                    "símbolo de rede '%s' no stack local (%s) — geração offline-first "
                    "e memória ACBE não podem depender de rede" % (symbol, name),
                )


if __name__ == "__main__":
    unittest.main()