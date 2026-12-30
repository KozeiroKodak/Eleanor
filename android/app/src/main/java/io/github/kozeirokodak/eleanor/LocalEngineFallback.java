package io.github.kozeirokodak.eleanor;

/**
 * Respostas honestas e acionáveis quando o motor local não consegue gerar
 * (missão OC-01, seção 4: "Corrigir respostas genéricas ou inadequadas").
 * Classe pura — testável em JVM. Nunca inventa fatos nem identidades; preserva
 * o prefixo "Falha de inferência:" (marcador de roteamento do MainActivity).
 */
final class LocalEngineFallback {
    static final String FAILURE_PREFIX = "Falha de inferência:";

    private LocalEngineFallback() {}

    /** Modelo não importado: reconhecimento honesto + caminho de importação/online. */
    static String missingModel(String label) {
        String name = label == null || label.trim().isEmpty() ? "local" : label.trim();
        return "Ainda não tenho o modelo " + name + " instalado, então não consigo gerar a resposta no aparelho. "
             + "Importe-o em Configurações > Inteligência ou habilite um provedor online. "
             + "Prefiro ser honesta a inventar uma resposta.";
    }

    /** Falha de inferência: reconhecimento honesto + detalhe técnico + caminhos de verificação. */
    static String inferenceFailure(String detail) {
        String info = detail == null || detail.trim().isEmpty() ? "motivo não informado" : detail.trim();
        return FAILURE_PREFIX + " não consegui gerar a resposta no motor local (detalhe: " + info
             + "). Verifique o modelo importado ou selecione outro motor. "
             + "Prefiro ser honesta a inventar uma resposta.";
    }
}