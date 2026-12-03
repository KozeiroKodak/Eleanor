package io.github.kozeirokodak.eleanor;

final class ResearchSpeech {
    private ResearchSpeech(){}
    static String started(String language,boolean complex){String l=LanguagePolicy.base(language);if("en".equals(l))return complex?"I need more knowledge about this. I am checking reliable sources now.":"I am not sure yet. I will verify it now.";if("es".equals(l))return complex?"Necesito más conocimiento sobre esto. Voy a consultar fuentes fiables ahora.":"Aún no estoy segura. Voy a verificarlo ahora.";return complex?"Preciso de mais conhecimento sobre o assunto. Vou consultar fontes confiáveis agora.":"Ainda não sei com segurança. Vou verificar agora.";}
    static String failed(String language){String l=LanguagePolicy.base(language);return "en".equals(l)?"I could not verify it with sufficient evidence.":"es".equals(l)?"No pude verificarlo con evidencia suficiente.":"Não consegui verificar com evidências suficientes.";}
}
