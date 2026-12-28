"""Protocol checks for the browser return from Auth0 Connected Accounts."""
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PROTOCOL = ROOT / "android/app/src/main/java/io/github/kozeirokodak/eleanor/GithubLinkProtocol.java"

HARNESS = r"""
import java.net.URI;

public class GithubLinkHarness {
    private static final String DOMAIN = "tenant.example.com";
    private static final String BASE = "eleanor://" + DOMAIN + "/android/eleanor/github-connected";
    private static final URI CALLBACK = URI.create(BASE);

    static void check(boolean condition) {
        if (!condition) throw new AssertionError();
    }

    static void rejected(Runnable operation) {
        try {
            operation.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Unexpectedly accepted request");
    }

    public static void main(String[] args) {
        String verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk";
        check(GithubLinkProtocol.pkceChallenge(verifier)
            .equals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"));
        String state = GithubLinkProtocol.randomValue();
        check(state.matches("[A-Za-z0-9_-]{43}"));
        check(!state.equals(GithubLinkProtocol.randomValue()));
        check("ok=1".equals(GithubLinkProtocol.callbackCode(
            URI.create(BASE + "#state=" + state + "&connect_code=ok%3D1"), CALLBACK, state)));
        check("ok".equals(GithubLinkProtocol.callbackCode(
            URI.create(BASE + "?state=" + state + "&connect_code=ok"), CALLBACK, state)));
        check(GithubLinkProtocol.callbackCode(URI.create(BASE + "#state=" + state
            + "&error=access_denied"), CALLBACK, state) == null);
        rejected(() -> GithubLinkProtocol.callbackCode(
            URI.create(BASE + "#state=wrong&connect_code=ok"), CALLBACK, state));
        rejected(() -> GithubLinkProtocol.callbackCode(
            URI.create(BASE + "?state=" + state + "#state=" + state + "&connect_code=ok"),
            CALLBACK, state));
        rejected(() -> GithubLinkProtocol.callbackCode(
            URI.create(BASE + "/other#state=" + state + "&connect_code=ok"), CALLBACK, state));
        rejected(() -> GithubLinkProtocol.callbackCode(
            URI.create(BASE + "#state=" + state), CALLBACK, state));
        check(GithubLinkProtocol.browserUri(DOMAIN, "https://" + DOMAIN + "/connect", "safe-ticket")
            .toString().equals("https://" + DOMAIN + "/connect?ticket=safe-ticket"));
        rejected(() -> GithubLinkProtocol.browserUri(DOMAIN, "https://other.example.com/connect", "t"));
        rejected(() -> GithubLinkProtocol.browserUri(DOMAIN, "https://" + DOMAIN + "/connect", "t&x=1"));
        rejected(() -> GithubLinkProtocol.browserUri(DOMAIN, "https://" + DOMAIN + "/authorize", "t"));
    }
}
"""


class GithubLinkProtocolTest(unittest.TestCase):
    def test_callback_and_browser_url(self):
        with tempfile.TemporaryDirectory() as temp:
            source = Path(temp) / "GithubLinkHarness.java"
            protocol = PROTOCOL.read_text(encoding="utf-8").split("\n", 1)[1].lstrip()
            imports, implementation = protocol.split("/** Wire", 1)
            harness = HARNESS.replace("import java.net.URI;\n", imports, 1)
            source.write_text(harness + "\n/** Wire" + implementation, encoding="utf-8")
            subprocess.run(["java", str(source)], check=True, capture_output=True, text=True)
