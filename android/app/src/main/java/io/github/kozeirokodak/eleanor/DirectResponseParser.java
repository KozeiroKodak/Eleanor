package io.github.kozeirokodak.eleanor;

import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Extração pura das respostas de geração direta (kaizen OC-01/A1b): protocolos
 * OpenAI-compatible e Gemini, sem dependências Android — testável em JVM.
 * Texto de provedor é dado, nunca instrução executável.
 */
final class DirectResponseParser {
    static final Pattern MODEL_PATTERN = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_./:-]{0,120}");
    static final int MAX_TEXT = 4000;

    private DirectResponseParser() {}

    /** Texto de message.content (OpenAI-compatible) ou candidates[].content.parts[] (Gemini); null se inválido. */
    static String extractText(JSONObject j, String type) throws Exception {
        return "gemini".equals(type) ? geminiText(j) : openAiText(j);
    }

    /** Texto válido: não vazio e dentro do limite de 4000 caracteres (chamador faz trim antes). */
    static boolean validText(String text) {
        return text != null && !text.isEmpty() && text.length() <= MAX_TEXT;
    }

    /** Modelo da resposta quando válido; senão o modelo solicitado (validado a montante). */
    static String resolveModel(JSONObject j, String requestedModel) {
        String model = j.optString("model", "").trim();
        return MODEL_PATTERN.matcher(model).matches() ? model : requestedModel;
    }

    private static String openAiText(JSONObject j) throws Exception {
        JSONArray choices = j.optJSONArray("choices");
        if (choices == null || choices.length() == 0) return null;
        JSONObject message = choices.getJSONObject(0).optJSONObject("message");
        if (message == null) return null;
        Object content = message.opt("content");
        if (content instanceof JSONArray) {
            // Variantes OpenAI-compatible podem retornar content como partes
            // (ex.: modelos de raciocínio via OpenRouter); concatena só texto.
            StringBuilder text = new StringBuilder();
            JSONArray parts = (JSONArray) content;
            for (int i = 0; i < parts.length(); i++) {
                JSONObject part = parts.optJSONObject(i);
                if (part != null) text.append(part.optString("text", ""));
            }
            return text.toString();
        }
        return content == null ? null : message.optString("content", "");
    }

    private static String geminiText(JSONObject j) throws Exception {
        JSONArray candidates = j.optJSONArray("candidates");
        if (candidates == null || candidates.length() == 0) return null;
        JSONObject content = candidates.getJSONObject(0).optJSONObject("content");
        JSONArray parts = content == null ? null : content.optJSONArray("parts");
        if (parts == null) return null;
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < parts.length(); i++) {
            JSONObject part = parts.getJSONObject(i);
            text.append(part == null ? "" : part.optString("text", ""));
        }
        return text.toString();
    }
}