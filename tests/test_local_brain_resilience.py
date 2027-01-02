import unittest
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
JAVA=ROOT/"android/app/src/main/java/io/github/kozeirokodak/eleanor"
SOURCE=(JAVA/"MainActivity.java").read_text()
ENGINE=(JAVA/"OnlineEngine.java").read_text()
STORE=(JAVA/"KnowledgeStore.java").read_text()
KACT=(JAVA/"KnowledgeActivity.java").read_text()
GUARD=(JAVA/"PersistenceGuard.java").read_text()
class LocalBrainResilienceTests(unittest.TestCase):
    """Escopo A da missão OC-01 (02/01/2027): falhas de Auth0/Supabase/rede NÃO podem
    bloquear o cérebro local; memória persiste e detecta integridade; ACBE fail-safe."""
    def test_online_gates_return_fail_not_throw(self):
        # OnlineEngine: sessão/rede/roteamento ausentes retornam Result.fail — o fallback
        # local permanece possível; nenhuma falha de auth/rede vira exceção bloqueante.
        self.assertGreaterEqual(ENGINE.count('return OnlineResearch.Result.fail("Online"'),3)
        self.assertIn("OnlineMode.describe(OnlineMode.AUTH)",ENGINE)
        self.assertIn("OnlineMode.describe(OnlineMode.CONNECTIVITY)",ENGINE)
        self.assertIn("OnlineMode.describe(OnlineMode.ROUTING)",ENGINE)
    def test_byok_path_precedes_auth_gate(self):
        # BYOK (chave pessoal do usuário, correção #261): geração direta com o provedor
        # selecionado SEM gateway/Auth0 — verificada antes do gate de sessão.
        self.assertIn("directProviderGenerate",ENGINE)
        self.assertLess(ENGINE.index("directProviderGenerate(c,q,stop)"),ENGINE.index("SupabaseSession.present(p)){OnlineMode.note(OnlineMode.AUTH)"))
    def test_local_generation_not_auth_gated(self):
        # Região de geração local (entre o início da geração e a chamada do cérebro):
        # nenhum portão de sessão/rede — o cérebro local roda sem Auth0/Supabase/rede.
        start=SOURCE.index('Carregando modelo e gerando resposta')
        region=SOURCE[start:SOURCE.index("CognitiveOrchestrator.generate(",start)]
        self.assertNotIn("SupabaseSession",region)
        self.assertNotIn("OnlineEngine",region)
        self.assertIn("CognitiveOrchestrator.generate(",SOURCE)
    def test_research_is_optional_and_cancellable(self):
        # Pesquisa online (que usa SupabaseSession) é acréscimo opcional e cancelável:
        # os gates de sessão aparecem em suppliers BooleanSupplier (stopped/evidenceStopped),
        # nunca bloqueando a geração base.
        self.assertIn("CognitiveOrchestrator.generate(",SOURCE)
        for line in SOURCE.splitlines():
            if "SupabaseSession.present" in line and "BooleanSupplier" in line:
                continue
            if "online_session_configured" in line:  # diagnóstico read-only
                continue
            self.assertFalse("SupabaseSession.present" in line,"gate de sessão fora de supplier cancelável/diagnóstico: "+line[:80])
    def test_memory_integrity_detection(self):
        # Memória persiste e detecta problemas de integridade (critério de aceitação):
        # KnowledgeStore.integrity (PRAGMA integrity_check, alerta em falha) exibido na
        # área Memória; PersistenceGuard valida integridade na migração e no snapshot.
        self.assertIn("PRAGMA integrity_check",STORE)
        self.assertIn("ATENÇÃO:",STORE)
        self.assertIn("Integridade: \"+store.integrity()",KACT)
        self.assertGreaterEqual(GUARD.count("PRAGMA integrity_check"),2)
    def test_acbe_revalidation_failsafe(self):
        # ACBE: revalidação exige rede+consentimento+sessão; sem eles NADA é promovido
        # (fail-safe — falhas de pesquisa não corrompem nem bloqueiam a memória).
        self.assertIn("network_or_consent_unavailable",KACT)
        self.assertIn("Nada foi promovido",KACT)
        self.assertIn("markNeedsRevalidation",KACT)
    def test_memory_area_naming(self):
        # Spec OC-01 (02/01/2027) seção C: área "Memória: ACBE, aprendizados e integridade".
        self.assertIn('button(options,"Memória e aprendizado"',SOURCE)
        self.assertIn('label(page,"Memória e aprendizado",24)',KACT)
        self.assertNotIn('button(options,"Aprendizados"',SOURCE)
if __name__=="__main__":
    unittest.main()