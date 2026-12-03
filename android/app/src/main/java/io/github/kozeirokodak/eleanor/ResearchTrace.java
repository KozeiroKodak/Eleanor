package io.github.kozeirokodak.eleanor;
/** Session-only operation metadata, not a model claim. No conversation or credentials stored. */
final class ResearchTrace {
    enum Status { NONE, LOCAL, REMOTE_TEXT, SOURCES, NO_CONFIRMED_SOURCES }
    private Status status=Status.NONE;
    void clear(){status=Status.NONE;}
    void record(Status s){status=s;}
    static boolean asks(String q){
        String s=AnswerRouter.normalize(CognitiveTurn.clean(q)).replaceAll("[\\p{Punct}\\p{P}]+"," ").trim();
        return s.matches("^(?:(?:voce|tu) )?(?:(?:chegou a )?(?:procurar|pesquisar|consultar)|(?:procurou|pesquisou|consultou|buscou|verificou))(?: (?:online|na internet|na web|a internet|fontes|isso|antes|mesmo|de responder))*$")
            ||s.matches("^(?:qual|quais) (?:foi a fonte|foram as fontes|fontes voce usou|fonte voce usou)$");
    }
    String answer(){
        switch(status){
            case SOURCES:return "Sim. A última resposta consultou uma fonte online e recebeu referências. Isso não garante que todas as informações estejam corretas.";
            case REMOTE_TEXT:return "Não. Consultei a inteligência auxiliar para gerar texto, mas não usei uma ferramenta de pesquisa nessa resposta.";
            case LOCAL:return "Não. A última resposta foi processada localmente, sem pesquisa online.";
            case NO_CONFIRMED_SOURCES:return "Não tenho fontes online confirmadas da última consulta. Não vou afirmar que a pesquisa foi concluída.";
            default:return "Não tenho registro de uma resposta anterior nesta sessão.";
        }
    }
}
