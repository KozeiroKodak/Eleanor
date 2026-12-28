import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


class FlowDiagnosticsTests(unittest.TestCase):
    """Guarda estrutural do hotfix de diagnóstico NoSuchAlgorithmException
    (relato do usuário na v0.1.53-alpha ao salvar credencial no /conect).

    Regras: erros do fluxo nunca podem ser engolidos sem mensagem/clausa, e
    falhas de segurança (GeneralSecurityException) devem acionar o autoteste
    do Keystore. Ver docs/provider-connect-flow.md (seção de diagnóstico).
    """

    def setUp(self):
        self.main = (ROOT / "android/app/src/main/java/io/github/kozeirokodak/eleanor/MainActivity.java").read_text()
        self.mgr = (ROOT / "android/app/src/main/java/io/github/kozeirokodak/eleanor/UniversalProviderManager.java").read_text()

    def test_credential_catches_use_detailed_flow_error(self):
        # O padrão antigo (apenas getSimpleName, sem mensagem) não pode voltar.
        self.assertNotIn('detail="erro interno ("+e.getClass().getSimpleName()+")"', self.main)
        self.assertNotIn('detail="erro ("+e.getClass().getSimpleName()+")"', self.main)
        # Todos os 12 sítios de catch do fluxo usam flowError (3 credenciais + 9 demais).
        self.assertGreaterEqual(self.main.count("flowError(e)"), 12)
        self.assertIn("private String flowError(Throwable e)", self.main)

    def test_security_errors_trigger_keystore_self_test(self):
        self.assertIn("GeneralSecurityException", self.main)
        self.assertIn("UniversalProviderManager.keystoreSelfTest(this)", self.main)
        self.assertIn("public static String keystoreSelfTest(", self.mgr)
        # O autoteste reproduz a cadeia real: KeyStore → KeyGenerator → Cipher.
        self.assertIn('KeyGenerator.getInstance("AES/GCM/NoPadding", KEYSTORE_PROVIDER)', self.mgr)
        self.assertIn('Cipher.getInstance("AES/GCM/NoPadding", KEYSTORE_PROVIDER)', self.mgr)

    def test_rsa_wrap_fallback_present(self):
        """Causa raiz confirmada em produção (MTP-040): Motorola Edge 20 / Android 14
        sem 'AES/GCM/NoPadding' no AndroidKeyStore. O fallback RSA-wrap (modo B) deve
        existir como caminho de armazenamento seguro não destrutivo."""
        mgr = (ROOT / "android/app/src/main/java/io/github/kozeirokodak/eleanor/UniversalProviderManager.java").read_text(encoding="utf8")
        self.assertIn("KEYSTORE_RSA_ALIAS", mgr)
        self.assertIn("KEY_WRAPPED_AES", mgr)
        self.assertIn("ENCRYPTION_PADDING_RSA_PKCS1", mgr)
        self.assertIn("RSA/ECB/PKCS1Padding", mgr)
        self.assertIn("provisionEncryptionKey", mgr)
        self.assertIn("probeFallbacks", mgr)
        self.assertIn("cipherProvider", mgr)
        # Fail-closed: sem caminho seguro, lança exceção (nenhum armazenamento em claro)
        self.assertNotIn("MODE_INSECURE", mgr)

    def test_mode_c_device_bound_fallback_present(self):
        """Causa raiz confirmada (MTP-041): AndroidKeyStore do Moto Edge 20 /
        Android 14 (ambiente não canônico) sem key generators — AES/GCM E RSA.
        Modo C deriva a chave AES-256 de ANDROID_ID (único por signing key +
        usuário + aparelho), sem material de chave em repouso."""
        self.assertIn("ANDROID_ID", self.mgr)
        self.assertIn("eleanor-universal-providers-credentials-v1:", self.mgr)
        self.assertIn("keyProtectionMode", self.mgr)
        self.assertIn("keyMode", self.mgr)
        # Transparência no fluxo: nota de modo C no sucesso do salvamento
        self.assertIn("protectionNote", self.main)
        # Fail-closed preservado: sem ANDROID_ID, lança exceção
        self.assertIn("sem caminho de armazenamento seguro", self.mgr)

    def test_self_test_does_not_leak_secrets(self):
        # O autoteste só criptografa a string fixa "probe"; nunca lê credenciais.
        body = self.mgr.split("public static String keystoreSelfTest(")[1].split("private static String describeError")[0]
        self.assertIn('"probe"', body)
        self.assertNotIn("getCredentials", body)
        self.assertNotIn("KEY_CREDENTIALS", body)


if __name__ == "__main__":
    unittest.main()