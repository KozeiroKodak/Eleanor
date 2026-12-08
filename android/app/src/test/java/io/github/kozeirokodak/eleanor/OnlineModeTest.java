package io.github.kozeirokodak.eleanor;
import org.junit.Test;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONObject;
import static org.junit.Assert.*;

public class OnlineModeTest {
    @Test public void offNeverTouchesReadinessOrNetwork(){
        assertNull(OnlineMode.attempt(()->false,()->{throw new AssertionError("network probe while OFF");},()->false,()->{throw new AssertionError("network while OFF");}));
    }
    @Test public void onlineAndUnavailableFallback(){
        assertEquals("remote",OnlineMode.attempt(()->true,()->true,()->false,()->"remote"));
        assertNull(OnlineMode.attempt(()->true,()->false,()->false,()->{throw new AssertionError("no network/session");}));
        assertNull(OnlineMode.attempt(()->true,()->true,()->false,()->{throw new IOException("timeout/429/503");}));
        assertEquals(OnlineMode.CONNECTIVITY,OnlineMode.lastError());
        assertNull(OnlineMode.attempt(()->true,()->true,()->false,()->{throw new IOException("HTTP 401 SESSION_INVALID");}));
        assertEquals(OnlineMode.AUTH,OnlineMode.lastError());
        assertNull(OnlineMode.attempt(()->true,()->true,()->false,()->{throw new IOException("HTTP 503 ONLINE_UNAVAILABLE");}));
        assertEquals(OnlineMode.UPSTREAM,OnlineMode.lastError());
        assertNull(OnlineMode.attempt(()->true,()->false,()->false,()->"should-not-run"));
        assertEquals(OnlineMode.CONNECTIVITY,OnlineMode.lastError());
        assertNull(OnlineMode.attempt(()->true,()->true,()->true,()->{throw new AssertionError("cancelled");}));
    }
    @Test public void disablingDiscardsInFlightOutput(){
        AtomicBoolean on=new AtomicBoolean(true);
        assertNull(OnlineMode.attempt(on::get,()->true,()->false,()->{on.set(false);return "stale";}));
    }
    @Test public void responseIsNeverEvidence()throws Exception{
        JSONObject j=new JSONObject().put("answer_kind","online").put("answer","Resposta").put("provider","openrouter").put("model","vendor/model");
        assertNotNull(OnlineEngine.parse(j));assertTrue(OnlineEngine.parse(j).evidence.isEmpty());
        assertNull(OnlineEngine.parse(j.put("sources","untrusted")));
        assertNull(OnlineEngine.parse(new JSONObject().put("answer_kind","online").put("answer","x").put("provider","unknown").put("model","x")));
    }
    @Test public void privateContextAndFactualChecksRemainLocal(){
        assertFalse(OnlineEngine.eligible("minha senha secreta",true,false));
        assertFalse(OnlineEngine.eligible("Explique uma metáfora",false,false));
        assertFalse(OnlineEngine.eligible("Notícias hoje",true,true));
        assertTrue(OnlineEngine.eligible("Escreva um poema sobre estrelas",true,false));
        assertEquals("auto",OnlineMode.provider("https://private.example"));
    }
    @Test public void fallbackNoticeNamesTheFailure(){
        assertTrue(OnlineMode.fallbackNotice(OnlineMode.describe(OnlineMode.AUTH)).contains("autenticação"));
        assertTrue(OnlineMode.fallbackNotice(OnlineMode.describe(OnlineMode.CONNECTIVITY)).contains("Wi-Fi ou dados móveis"));
        assertTrue(OnlineMode.fallbackNotice(OnlineMode.describe(OnlineMode.ROUTING)).contains("roteamento"));
        assertTrue(OnlineMode.fallbackNotice(OnlineMode.describe(OnlineMode.UPSTREAM)).contains("provedor"));
        assertTrue(OnlineMode.fallbackNotice(OnlineMode.describe(OnlineMode.INVALID)).contains("inválida"));
        assertTrue(OnlineMode.fallbackNotice("").startsWith("Fallback explícito"));
    }
}
