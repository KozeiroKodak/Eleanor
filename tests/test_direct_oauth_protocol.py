"""Direct provider OAuth PKCE and redirect regressions (no network)."""
import subprocess
import tempfile
import unittest
from pathlib import Path
ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "android/app/src/main/java/io/github/kozeirokodak/eleanor/DirectOAuthProtocol.java"
HARNESS = r"""
public class DirectOAuthHarness {
    static void check(boolean value) { if (!value) throw new AssertionError(); }
    static void reject(Runnable op) {
        try { op.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Unexpected acceptance");
    }
    public static void main(String[] args) {
        String state=DirectOAuthProtocol.random(), challenge=DirectOAuthProtocol.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk");
        check(challenge.equals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"));
        check(state.matches("[A-Za-z0-9_-]{43}") && !state.equals(DirectOAuthProtocol.random()));
        for (String p : new String[]{"github", "supabase"}) {
            String cb="eleanor://connectors/oauth/"+p+"?state="+state;
            check("code".equals(DirectOAuthProtocol.callback(p,URI.create(cb+"&code=code"),state)));
            check(DirectOAuthProtocol.callback(p,URI.create(cb+"&error=access_denied"),state)==null);
            reject(() -> DirectOAuthProtocol.callback(p,URI.create(cb+"&code=code&state="+state),state));
            reject(() -> DirectOAuthProtocol.callback(p,URI.create(cb+"&code=code#fragment"),state));
            reject(() -> DirectOAuthProtocol.callback(p,URI.create(cb+"&code=code&error=denied"),state));
            reject(() -> DirectOAuthProtocol.callback(p,URI.create(cb+"&code=code"),"wrong"));
            reject(() -> DirectOAuthProtocol.callback(p,URI.create(cb.replace("/"+p,"/other")+"&code=code"),state));
            String origin=p.equals("github")?"https://github.com/login/oauth/authorize":"https://api.supabase.com/v1/oauth/authorize";
            String uri=origin+"?client_id=id&response_type=code&state="+state+"&code_challenge="+challenge+"&code_challenge_method=S256&redirect_uri=https%3A%2F%2Filbhnyrcgjcljxzaxuvd.supabase.co%2Ffunctions%2Fv1%2Fdirect-oauth%2F"+p+"%2Fcallback";
            check(DirectOAuthProtocol.authorization(p,uri,state,challenge).toString().equals(uri));
            reject(() -> DirectOAuthProtocol.authorization(p,uri.replace("https://","http://"),state,challenge));
            reject(() -> DirectOAuthProtocol.authorization(p,uri.replace(origin,"https://evil.invalid/authorize"),state,challenge));
            reject(() -> DirectOAuthProtocol.authorization(p,uri.replace("S256","plain"),state,challenge));
            reject(() -> DirectOAuthProtocol.authorization(p,uri+"&state="+state,state,challenge));
        }
    }
}
"""
class DirectOAuthProtocolTest(unittest.TestCase):
    def test_pkce_and_callback(self):
        with tempfile.TemporaryDirectory() as temp:
            path=Path(temp)/"DirectOAuthHarness.java"
            source=SOURCE.read_text(encoding="utf-8").split("\n",1)[1].lstrip()
            imports, implementation=source.split("/** Strict",1)
            path.write_text(imports+HARNESS+"\n/** Strict"+implementation,encoding="utf-8")
            subprocess.run(["java",str(path)],check=True,capture_output=True,text=True)

if __name__=="__main__":
    unittest.main()
