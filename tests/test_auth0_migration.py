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
    def test_no_password_grant_or_embedded_admin_secrets(self):
        session = (JAVA_DIR / "SupabaseSession.java").read_text(encoding="utf8")
        plugins = (JAVA_DIR / "PluginsActivity.java").read_text(encoding="utf8")
        self.assertNotIn("grant_type=password", session)
        self.assertNotIn("service_role", session)
        self.assertNotIn("SUPABASE_SECRET", session)
        self.assertNotIn("ghp_", session)
        self.assertIn("WebAuthProvider.login", session)
        self.assertIn("Auth0.getInstance", session)
        self.assertIn("Entrar com Auth0", plugins)
        self.assertNotIn("TYPE_TEXT_VARIATION_PASSWORD", plugins)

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
