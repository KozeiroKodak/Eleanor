package io.github.kozeirokodak.eleanor;
import java.util.regex.*;
final class SearchPolicy {
    private static String clean(String q){return CognitiveTurn.clean(q).replaceFirst("(?iu)^(?:eleanor|eleonor|e leon[oa]r)[,!: ]+(?=(?:pesquise|pesquisa|procure|busque|consulte|pesquisar|buscar)\\b)","").trim();}
    private static String norm(String q){return AnswerRouter.normalize(clean(q));}
    static boolean explicit(String q){return norm(q).matches("^(?:(?:por favor|please)[, ]+)?(?:pesquise|pesquisa|procure|busque|consulte na internet|pesquisar|buscar|search|look up|research|investigate|busca|investiga)\\b.*");}
    static boolean sensitive(String q){return privacy(q)||executionCommand(q);}
    static boolean informative(String q){
        String s=norm(q);
        return s.matches("(?s).*\\b(?:como|how to|how do i|how can i|tutorial|passo a passo|passos|guia|o que e|what is|qual e|explique|explain|instructions|instrucoes|para que serve)\\b.*");
    }
    static boolean executionCommand(String q){
        String s=norm(q);
        if(s.matches("(?s).*\\b(?:neste aparelho|no meu celular|no meu dispositivo|on this device|on my phone|instale agora|execute agora|apague agora|run this|instale isso)\\b.*"))return true;
        boolean imperative=s.matches("^(?:(?:por favor|please)[, ]+)?(?:instale|instalar|install|execute|executar|apague|delete|publique|publish|envie|enviar|send|rode|run|borrar|ejecutar)\\b.*");
        if(informative(q)&&!imperative)return false;
        return imperative||s.matches("(?s).*\\b(?:install|instalar|instale|execute|executar|delete|apague|publish|publique|publicar|send|envie|enviar|ejecutar|borrar)\\b.*");
    }
    static boolean privacy(String q){
        String s=norm(q);
        return s.length()>320||s.matches("(?s).*\\b(?:my|our|password|passcode|secret|credential|credentials|private key|phone number|home address|reminder|schedule|mi|mis|nuestro|nuestra|contrasena|secreto|credenciales|clave privada|direccion personal|recordatorio|agenda|meu|minha|meus|minhas|nosso|nossa|nossos|nossas|senha|segredo|token|credencial|cpf|cnpj|rg|pix|cartao|chave privada|api key|apikey|access key|endereco residencial|email|e-mail|telefone|me lembrar|lembrete|agende)\\b.*")
            ||s.contains("@")||s.contains("://")||s.matches("(?s).*\\d{6,}.*")||s.matches("(?s).*(?:sk-|sb_secret_|ghp_|aiza|eyj)[A-Za-z0-9_-]{8,}.*");
    }
    static boolean weather(String q){
        String s=norm(q);
        boolean weatherWord=s.matches("(?s).*\\b(?:clima|chuva|chover|chovendo|temperatura|umidade|vento|previsao meteorologica|previsao do tempo|previsao em|previsao para|tempo hoje|tempo agora|tempo amanha|tempo em|como (?:esta|ta|vai ficar) o tempo)\\b.*");
        return weatherWord
            &&!s.matches("(?s).*\\b(?:cpu|processador|celular|bateria|aparelho|inferencia|execucao|viagem|gramatical|verbal|espera|se forma|funciona|o que e|por que|porque|historico|financeira|mercado|vendas)\\b.*")
            &&s.matches("(?s).*(?:\\b(?:hoje|amanha|agora|atual|previsao|vai|esta|ta|em|chover)\\b|^(?:qual|como|quanto)\\b).*");
    }
    private static final String[] CURRENT_PHRASES={"ainda existe","ainda existem","ainda funciona","ainda funcionam","ainda esta","ainda estao","continua funcionando","continua existindo","continua ativo","continua ativa","esta disponivel","estao disponiveis","esta ativo","esta ativa","esta aberto","esta aberta","esta em funcionamento","em vigor","foi desativado","foi excluido","foi encerrado","quanto custa","quanto vale","versao mais nova","mais recente","ultima versao","quem e o presidente","quem e o governador","quem e o prefeito"};
    private static boolean containsPhrase(String s,String phrase){
        return (" "+s.replaceAll("[^\\p{L}\\p{N}]+"," ").trim()+" ").contains(" "+phrase+" ");
    }
    static boolean live(String q,java.util.List<String> extra){
        if(live(q))return true;
        String s=norm(q);
        for(String phrase:extra)if(containsPhrase(s,phrase))return true;
        return false;
    }
    static boolean live(String q){String s=norm(q);
        for(String phrase:CURRENT_PHRASES)if(containsPhrase(s,phrase))return true;
        return weather(q)||s.matches("(?s).*\\b(?:today|yesterday|tomorrow|now|current|currently|latest|recent|news|live score|score|weather|forecast|price|still exists|still available|still open|still working|who is the president|who won|who is winning|how is the (?:game|match|traffic)|hoy|ayer|manana|ahora|actual|actualmente|noticias|ultimo|ultima|marcador|pronostico|clima|precio|sigue existiendo|sigue disponible|quien gano|como va el partido|hoje|ontem|agora|amanha|atual(?:mente)?|ultim[oa]s?|recentes?|cotacao|placar|previsao|neste momento)\\b.*");
    }
    static String query(String q){
        String x=clean(q).replaceFirst("(?iu)^(?:(?:por favor|please)[, ]+)?(?:pesquise|pesquisa|procure|busque|consulte na internet|pesquisar|buscar|search|look up|research|investigate|busca|investiga)(?:\\s+(?:na internet|online|sobre|por|for|about))?\\s*[: ,]*","");
        return x;
    }
    static boolean directGemini(String q){return CognitiveTurn.clean(q).matches("(?isu)^gemini\\s*[:,!]\\s*.+");}
    static String geminiQuestion(String q){return CognitiveTurn.clean(q).replaceFirst("(?iu)^gemini\\s*[:,!]\\s*","").trim();}
    static boolean generalRemote(String q){
        String s=norm(q);
        return !sensitive(q)&&s.length()>=3&&!explicit(q)&&!live(q)&&!CognitiveTurn.followup(q)
            &&(informative(q)||!s.matches("(?s).*\\b(?:ontem|esta semana|preco|quanto custa|quanto vale|presidente|governador|prefeito|clima|temperatura|chuva|chover|chovendo|umidade|vento|sol|frio|calor|executar|envie|enviar|publique|publicar|compre|comprar|altere|alterar|ligue|desligue|acesse|acessar|abra|abrir|cancele|delete|deletar|remova|remover|access key)\\b.*"));
    }
    static String topic(String q){
        String x=query(q).replaceFirst("(?iu)^(?:o que (?:é|e|são|sao)|quem (?:é|e|foi)|defina|explique|qual (?:é|e) (?:a|o))\\s+","").replaceAll("[?!.]+$","").trim();
        return x.isEmpty()?query(q):x;
    }
    static String city(String q,String configured){
        Matcher m=Pattern.compile("(?iuU)\\b(?:em|para)\\s+([\\p{L}][\\p{L} .,-]{1,100})[?!.]*$").matcher(q.trim());
        if(m.find()){String c=m.group(1).replaceAll("(?iuU)\\b(?:hoje|amanh[ãa]|agora|nesta semana)\\b","").replaceAll("[ .,-]+$","").trim();if(!c.isEmpty())return c;}
        if(norm(q).matches("(?s).*\\b(?:em|para)\\b.*"))return "";
        return configured.trim();
    }
}
