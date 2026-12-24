package io.github.kozeirokodak.eleanor;

import org.junit.Test;
import static org.junit.Assert.*;

public class ConnectorActionPolicyTest {
    @Test public void allowlistsOnlyOwnerRepos() {
        assertTrue(ConnectorActionPolicy.isAllowedRepo("KozeiroKodak/Eleanor"));
        assertTrue(ConnectorActionPolicy.isAllowedRepo("KozeiroKodak/Eleanor-ota"));
        assertFalse(ConnectorActionPolicy.isAllowedRepo("other/Eleanor"));
        assertFalse(ConnectorActionPolicy.isAllowedRepo("KozeiroKodak/../other"));
        assertFalse(ConnectorActionPolicy.isAllowedRepo("KozeiroKodak/a/b"));
        assertFalse(ConnectorActionPolicy.isAllowedRepo(""));
    }

    @Test public void rejectsWritesWithoutExplicitConfirmation() {
        assertFalse(ConnectorActionPolicy.validate(
            ConnectorActionPolicy.Action.GITHUB_CREATE_ISSUE,
            "KozeiroKodak/Eleanor", "Titulo", "Corpo", false).isEmpty());
        assertFalse(ConnectorActionPolicy.validate(
            ConnectorActionPolicy.Action.SUPABASE_APPEND_NOTE,
            "", "", "Nota de teste", false).isEmpty());
    }

    @Test public void acceptsValidReadAndConfirmedWrite() {
        assertEquals("", ConnectorActionPolicy.validate(
            ConnectorActionPolicy.Action.GITHUB_REPO_INFO,
            "KozeiroKodak/Eleanor", "", "", false));
        assertEquals("", ConnectorActionPolicy.validate(
            ConnectorActionPolicy.Action.GITHUB_CREATE_ISSUE,
            "KozeiroKodak/Eleanor", "Bug de teste", "Detalhes", true));
        assertEquals("", ConnectorActionPolicy.validate(
            ConnectorActionPolicy.Action.SUPABASE_APPEND_NOTE,
            "", "", "Nota confirmada", true));
        String p = ConnectorActionPolicy.preview(
            ConnectorActionPolicy.Action.GITHUB_CREATE_ISSUE,
            "KozeiroKodak/Eleanor", "Bug de teste", "Detalhes");
        assertTrue(p.contains("KozeiroKodak/Eleanor") && p.contains("Bug de teste"));
    }

    @Test public void rejectsInvalidPayloads() {
        assertFalse(ConnectorActionPolicy.validate(
            ConnectorActionPolicy.Action.GITHUB_CREATE_ISSUE,
            "KozeiroKodak/Eleanor", "", "Corpo", true).isEmpty());
        assertFalse(ConnectorActionPolicy.validate(
            ConnectorActionPolicy.Action.SUPABASE_APPEND_NOTE,
            "", "", "   ", true).isEmpty());
        assertFalse(ConnectorActionPolicy.validate(
            ConnectorActionPolicy.Action.GITHUB_REPO_INFO,
            "evil/repo", "", "", false).isEmpty());
    }
}
