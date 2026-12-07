package io.github.kozeirokodak.eleanor;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Roteamento deterministico de perguntas sobre o proprio sistema (MTP-056), antes do LLM.
 * Conservador: so responde quando ha palavra de sistema E referencia ao proprio app/aparelho.
 * Em duvida retorna null e a pergunta segue para o fluxo atual.
 * Palavras-chave sao candidatas a configuracao modular futura, mas ainda estao aqui.
 */
final class SystemIntent {
    private SystemIntent() {}

    static String match(String question) {
        if (question == null) return null;
        String q = normalize(question);
        if (q.trim().isEmpty()) return null;
        boolean me = any(q, " voce ", " seu ", " seus ", " meu ", " meus ", " minha ", " eleanor ", " eleonor ", " aparelho ", " celular ", " you ", " your ", " yours ", " phone ", " device ");
        if ((has(q, "versao") || has(q, "version")) && any(q, " aplicativo ", " app ", " eleanor ", " eleonor ", " core ", "versao instalada", "versao esta instalada", "installed version", "current version"))
            return SystemToolRegistry.IDENTITY;
        if (me && any(q, "diagnostico", "saude", "integridade", "diagnostic", "health", "integrity", "checkup", "check up")) return SystemToolRegistry.HEALTH;
        if (me && any(q, "atualizac", " ota ", " canal ", " update ", " channel ")) return SystemToolRegistry.OTA;
        if (me && any(q, "conector", "integrac", "connector", "integration")) return SystemToolRegistry.INTEGRATIONS;
        if (me && any(q, "modelo", "motor", "model", "engine") && any(q, "import", "carregad", "ativ", "dispon", "instal", "loaded", "active", "available", "installed", "resident")) return SystemToolRegistry.ENGINES;
        if (me && any(q, "modul") && any(q, "revis", "versao", "ativ", "atual", "instal", "revision", "version", "active", "current", "installed")) return SystemToolRegistry.MODULES;
        if (me && any(q, " ram ", "memoria", "memory") && any(q, "livre", "dispon", "uso", "usando", "consumo", "quanto", "free", "available", "usage", "using", "used", "how much")) return SystemToolRegistry.MEMORY;
        if (any(q, "bateria", "battery") && (me || any(q, "quanto", "nivel", "level", "percent", "charge"))) return SystemToolRegistry.BATTERY;
        if (me && any(q, "internet", "conexao", " rede ", "wifi", "wi fi", "online", "network", "connection")
                && any(q, "conectad", "conect", " esta ", " tem ", "funcion", "status", "connected", "working", "have")) return SystemToolRegistry.NETWORK;
        return null;
    }

    /** Minusculas, sem acentos, pontuacao trocada por espaco e com espaco nas bordas para casar palavras inteiras. */
    static String normalize(String s) {
        String n = Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return " " + n.replaceAll("[^a-z0-9]+", " ").trim() + " ";
    }

    private static boolean has(String q, String needle) {
        return q.contains(needle);
    }

    private static boolean any(String q, String... needles) {
        for (String n : needles) if (q.contains(n)) return true;
        return false;
    }
}
