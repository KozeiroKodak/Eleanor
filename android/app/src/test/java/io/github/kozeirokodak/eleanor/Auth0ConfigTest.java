package io.github.kozeirokodak.eleanor;

import org.junit.Test;
import static org.junit.Assert.*;

public class Auth0ConfigTest {
    @Test public void rejectsPlaceholdersAndInvalidValues() {
        assertFalse(Auth0Config.isConfigured("YOUR_AUTH0_DOMAIN", "YOUR_AUTH0_CLIENT_ID", "eleanor"));
        assertTrue(Auth0Config.problem("YOUR_AUTH0_DOMAIN", "YOUR_AUTH0_CLIENT_ID", "eleanor").contains("strings.xml"));
        assertFalse(Auth0Config.isValidDomain("https://example.auth0.com"));
        assertFalse(Auth0Config.isValidDomain("example.auth0.com/path"));
        assertFalse(Auth0Config.isValidDomain("user@example.auth0.com"));
        assertFalse(Auth0Config.isValidDomain("bad domain.auth0.com"));
        assertFalse(Auth0Config.isValidScheme("Eleanor"));
        assertFalse(Auth0Config.isValidScheme(""));
        assertFalse(Auth0Config.isValidAudience("http://insecure.example.com"));
    }

    @Test public void acceptsValidConfig() {
        assertTrue(Auth0Config.isConfigured("eleanor-dev.us.auth0.com", "abc123ClientId", "eleanor"));
        assertEquals("", Auth0Config.problem("eleanor-dev.us.auth0.com", "abc123ClientId", "eleanor"));
        assertTrue(Auth0Config.isValidAudience("https://ilbhnyrcgjcljxzaxuvd.supabase.co/functions/v1"));
    }
}
