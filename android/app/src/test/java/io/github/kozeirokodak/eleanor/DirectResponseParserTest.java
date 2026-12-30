package io.github.kozeirokodak.eleanor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

/** Testes comportamentais do parser de geração direta (kaizen OC-01/A1b) — sem rede, sem Android. */
public class DirectResponseParserTest {

    @Test
    public void openAiStringContent() throws Exception {
        JSONObject j = new JSONObject("{\"choices\":[{\"message\":{\"content\":\"Resposta\"}}]}");
        assertEquals("Resposta", DirectResponseParser.extractText(j, "openai-compatible"));
    }

    @Test
    public void openAiArrayContentConcatenation() throws Exception {
        JSONObject j = new JSONObject("{\"choices\":[{\"message\":{\"content\":["
            + "{\"type\":\"text\",\"text\":\"par1\"},{\"type\":\"text\",\"text\":\"par2\"},"
            + "{\"type\":\"image\"}]}}]}");
        assertEquals("par1par2", DirectResponseParser.extractText(j, "openai-compatible"));
    }

    @Test
    public void openAiMissingContentIsNull() throws Exception {
        JSONObject j = new JSONObject("{\"choices\":[{\"message\":{}}]}");
        assertNull(DirectResponseParser.extractText(j, "openai-compatible"));
    }

    @Test
    public void openAiEmptyChoicesIsNull() throws Exception {
        assertNull(DirectResponseParser.extractText(new JSONObject("{\"choices\":[]}"), "openai-compatible"));
    }

    @Test
    public void geminiPartsConcatenation() throws Exception {
        JSONObject j = new JSONObject("{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"a\"},{\"text\":\"b\"}]}}]}");
        assertEquals("ab", DirectResponseParser.extractText(j, "gemini"));
    }

    @Test
    public void geminiMissingCandidatesIsNull() throws Exception {
        assertNull(DirectResponseParser.extractText(new JSONObject("{}"), "gemini"));
    }

    @Test
    public void validTextBoundaries() {
        assertFalse(DirectResponseParser.validText(null));
        assertFalse(DirectResponseParser.validText(""));
        assertFalse(DirectResponseParser.validText(repeat('x', 4001)));
        assertTrue(DirectResponseParser.validText(repeat('x', 4000)));
        assertTrue(DirectResponseParser.validText("ok"));
    }

    @Test
    public void resolveModelPrefersValidResponseModel() throws Exception {
        assertEquals("resp-model",
            DirectResponseParser.resolveModel(new JSONObject("{\"model\":\"resp-model\"}"), "req-model"));
        assertEquals("req-model",
            DirectResponseParser.resolveModel(new JSONObject("{\"model\":\"inv@lid\"}"), "req-model"));
        assertEquals("req-model",
            DirectResponseParser.resolveModel(new JSONObject("{}"), "req-model"));
    }

    private static String repeat(char c, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(c);
        return sb.toString();
    }
}