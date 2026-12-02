package io.github.kozeirokodak.eleanor;
import org.junit.Test;
import static org.junit.Assert.*;
public class ConnectorCatalogTest{
    @Test public void verifiedReadOnly(){
        assertTrue(ConnectorCatalog.interpret("supabase",200,"{\"name\":\"GoTrue\",\"version\":\"v2.195.0\"}").ok);
        assertTrue(ConnectorCatalog.interpret("github",200,"{\"full_name\":\"KozeiroKodak/Eleanor\",\"private\":false}").ok);
    }
    @Test public void rejectUnexpectedResponses(){
        assertFalse(ConnectorCatalog.interpret("supabase",200,"{}").ok);
        assertFalse(ConnectorCatalog.interpret("github",200,"{\"full_name\":\"KozeiroKodak/Eleanor\",\"private\":true}").ok);
        assertFalse(ConnectorCatalog.interpret("github",200,"{\"full_name\":\"another/repo\",\"private\":false}").ok);
        for(int code:new int[]{301,401,403,404,429,500})assertFalse(ConnectorCatalog.interpret("supabase",code,"{\"name\":\"GoTrue\",\"version\":\"v2.195.0\"}").ok);
    }
    @Test public void explicitCatalog(){assertEquals(2,ConnectorCatalog.available().size());assertTrue(ConnectorCatalog.SUPABASE_KEY.startsWith("sb_publishable_"));}
}
