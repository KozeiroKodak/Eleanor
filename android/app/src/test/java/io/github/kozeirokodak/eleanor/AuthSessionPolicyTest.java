package io.github.kozeirokodak.eleanor;
import org.junit.Test;
import static org.junit.Assert.*;
public class AuthSessionPolicyTest {
    @Test public void refreshOnlyOnce(){
        assertTrue(AuthSessionPolicy.refreshDue(160,100));
        assertFalse(AuthSessionPolicy.refreshDue(161,100));
        assertTrue(AuthSessionPolicy.retry(401,false));
        assertFalse(AuthSessionPolicy.retry(401,true));
        for(int code:new int[]{403,422,429,500,503})assertFalse(AuthSessionPolicy.retry(code,false));
    }
    @Test public void preserveUnlessRevoked(){
        assertTrue(AuthSessionPolicy.revoked(400,"refresh_token_not_found"));
        assertFalse(AuthSessionPolicy.revoked(400,""));
        assertFalse(AuthSessionPolicy.revoked(503,"session_expired"));
    }
}
