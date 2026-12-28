"""Host-level checks for Auth0 migration (core 57); no secrets or live tenant calls."""
import shutil
import subprocess
import tempfile
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
JAVA_DIR = ROOT / "android/app/src/main/java/io/github/kozeirokodak/eleanor"


class Auth0MigrationTests(unittest.TestCase):
    def test_dual_auth_no_embedded_admin_secrets(self):
        session = (JAVA_DIR / "SupabaseSession.java").read_text(encoding="utf8")
        plugins = (JAVA_DIR / "PluginsActivity.java").read_text(encoding="utf8")
        gateway = (ROOT / "supabase/functions/gemini-chat/index.ts").read_text(encoding="utf8")
        # Nenhum segredo administrativo embutido no cliente
        for secret in ("service_role", "SUPABASE_SECRET", "ghp_", "AUTH0_CLIENT_SECRET"):
            self.assertNotIn(secret, session)
        # Caminho Auth0 presente (Universal Login + PKCE)
        self.assertIn("WebAuthProvider.login", session)
        self.assertIn("Auth0.getInstance", session)
        self.assertIn("Entrar com Auth0", plugins)
        # O APK não oferece mais login manual nem usa tokens legados.
        self.assertNotIn("grant_type=password", session)
        self.assertNotIn("AuthSessionPolicy", session)
        self.assertNotIn("PluginSecrets.load", session)
        self.assertNotIn("TYPE_TEXT_VARIATION_PASSWORD", plugins)
        connectors = (JAVA_DIR / "ConnectorsActivity.java").read_text(encoding="utf8")
        self.assertNotIn("testPublic(", connectors)
        self.assertNotIn("ConnectorCatalog.invokeAuthenticated", connectors)
        self.assertNotIn("SupabaseSession", connectors)
        self.assertNotIn("KozeiroKodak/", connectors)
        self.assertNotIn("eleonor_memory", connectors)
        self.assertIn("functions/v1/user-connectors", connectors)
        self.assertIn(".withAudience(AUDIENCE)", connectors)
        self.assertIn("use:connectors", connectors)
        self.assertIn("github_installations", connectors)
        self.assertIn("supabase_projects", connectors)
        self.assertIn("github_create_issue", connectors)
        self.assertIn('"confirm", true', connectors)
        self.assertIn("GithubLinkActivity.newRequest", connectors)
        link = (JAVA_DIR / "GithubLinkActivity.java").read_text(encoding="utf8")
        self.assertIn("expectedOwner.equals(credentials.getUser().getId())", link)
        self.assertIn("supabase-management", link)
        self.assertIn("delete:me:connected_accounts", link)
        self.assertIn('request("DELETE", "accounts/" + id', link)
        self.assertNotIn("SupabaseSession", link)
        self.assertNotIn("OnlineResearch.prefs", link)
        self.assertIn('connectionName().equals(account.getString("connection"))', link)
        self.assertIn("if (!auth0Session(p)) throw new HttpError(401,", session)
        login = session[session.index("static void login("):session.index("static void logout(")]
        self.assertLess(login.index("request(GEMINI_PATH"), login.index("mgr.saveCredentials"))
        self.assertLess(login.index("mgr.saveCredentials"), login.index(".putBoolean(Auth0Config.PREF_ACTIVE, true)"))
        # Gateway valida as DUAS famílias de token (modo dual)
        self.assertIn("verifyAuth0Owner", gateway)
        self.assertIn("/auth/v1/user", gateway)
        self.assertIn("bearerIssuer", gateway)

    def test_strings_xml_uses_safe_placeholders(self):
        xml_path = ROOT / "android/app/src/main/res/values/strings.xml"
        root = ET.parse(xml_path).getroot()
        values = {el.attrib["name"]: (el.text or "").strip() for el in root.findall("string")}
        for key in ("com_auth0_client_id", "com_auth0_domain", "com_auth0_scheme", "com_auth0_audience"):
            self.assertIn(key, values)
        self.assertEqual(values["com_auth0_scheme"], "eleanor")
        self.assertTrue(values["com_auth0_audience"].startswith("https://"))

    def test_connector_action_policy_on_host_jvm(self):
        self.assertIsNotNone(shutil.which("javac"), "JDK required")
        src = JAVA_DIR / "ConnectorActionPolicy.java"
        harness = """package io.github.kozeirokodak.eleanor;
public class PolicyHarness {
  public static void main(String[] args) {
    if (!ConnectorActionPolicy.isAllowedRepo("KozeiroKodak/Eleanor")) throw new AssertionError();
    if (ConnectorActionPolicy.isAllowedRepo("other/Eleanor")) throw new AssertionError();
    if (ConnectorActionPolicy.isAllowedRepo("KozeiroKodak/../bad")) throw new AssertionError();
    if (ConnectorActionPolicy.validate(ConnectorActionPolicy.Action.GITHUB_CREATE_ISSUE, "KozeiroKodak/Eleanor", "T", "B", false).isEmpty()) throw new AssertionError();
    if (ConnectorActionPolicy.validate(ConnectorActionPolicy.Action.SUPABASE_APPEND_NOTE, "", "", "Note", false).isEmpty()) throw new AssertionError();
    if (!ConnectorActionPolicy.validate(ConnectorActionPolicy.Action.GITHUB_CREATE_ISSUE, "KozeiroKodak/Eleanor", "T", "B", true).isEmpty()) throw new AssertionError();
    if (!ConnectorActionPolicy.validate(ConnectorActionPolicy.Action.SUPABASE_APPEND_NOTE, "", "", "Note", true).isEmpty()) throw new AssertionError();
  }
}"""
        with tempfile.TemporaryDirectory() as tmp:
            h = Path(tmp) / "PolicyHarness.java"
            h.write_text(harness, encoding="utf8")
            subprocess.run(["javac", "-encoding", "UTF-8", "-d", tmp, str(src), str(h)], check=True, capture_output=True)
            subprocess.run(["java", "-cp", tmp, "io.github.kozeirokodak.eleanor.PolicyHarness"], check=True, capture_output=True)


if __name__ == "__main__":
    unittest.main()
