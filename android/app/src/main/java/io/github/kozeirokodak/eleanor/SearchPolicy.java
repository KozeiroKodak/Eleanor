package io.github.kozeirokodak.eleanor;
import java.util.regex.*;
final class SearchPolicy {
    private static String clean(String q){return CognitiveTurn.clean(q).replaceFirst("(?iu)^(?:eleanor|eleonor|e leon[oa]r)[,!: ]+(?=(?:pesquise|pesquisa|procure|busque|consulte|pesquisar|buscar)\\b)","").trim();}
    private static String norm(String q){return AnswerRouter.normalize(clean(q));}
    static boolean explicit(String q){return norm(q).matches("^(?:por favor[, ]+)?(?:pesquise|pesquisa|procure|busque|consulte na internet|pesquisar|buscar)\\b.*");}
    static boolean sensitive(String q){
        String s=norm(q);
        return s.length()>320||s.matches("(?s).*\\b(?:meu|minha|meus|minhas|nosso|nossa|nossos|nossas|senha|segredo|token|credencial|cpf|cnpj|rg|pix|cartao|chave privada|api key|apikey|access key|endereco residencial|email|e-mail|telefone|supabase|github|eleonor|eleanor|me lembrar|lembrete|agende|execute|apague|instale)\\b.*")
            ||s.contains("@")||s.contains("://")||s.matches("(?s).*\\d{6,}.*")||s.matches("(?s).*(?:sk-|sb_secret_|ghp_|aiza|eyj)[A-Za-z0-9_-]{8,}.*");
    }
    static boolean weather(String q){
        String s=norm(q);
        boolean weatherWord=s.matches("(?s).*\\b(?:clima|chuva|chover|chovendo|temperatura|umidade|vento|previsao meteorologica|previsao do tempo|previsao em|previsao para|tempo hoje|tempo agora|tempo amanha|tempo em|como (?:esta|ta|vai ficar) o tempo)\\b.*");
        return weatherWord
            &&!s.matches("(?s).*\\b(?:cpu|processador|celular|bateria|aparelho|inferencia|execucao|viagem|gramatical|verbal|espera|se forma|funciona|o que e|por que|porque|historico|financeira|mercado|vendas)\\b.*")
            &&s.matches("(?s).*(?:\\b(?:hoje|amanha|agora|atual|previsao|vai|esta|ta|em|chover)\\b|^(?:qual|como|quanto)\\b).*");
    }
    static boolean live(String q){String s=norm(q);return weather(q)||s.matches("(?s).*\\b(?:hoje|agora|amanha|atual(?:mente)?|ultim[oa]s?|recentes?|noticias|cotacao|placar|previsao|neste momento)\\b.*");}
    static String query(String q){
        String x=clean(q).replaceFirst("(?iu)^(?:por favor[, ]+)?(?:pesquise|pesquisa|procure|busque|consulte na internet|pesquisar|buscar)(?:\\s+(?:na internet|online|sobre|por))?\\s*[: ,]*","");
        return x;
    }
    static boolean directGemini(String q){return CognitiveTurn.clean(q).matches("(?isu)^gemini\\s*[:,!]\\s*.+");}
    static String geminiQuestion(String q){return CognitiveTurn.clean(q).replaceFirst("(?iu)^gemini\\s*[:,!]\\s*","").trim();}
    static boolean generalRemote(String q){
        String s=norm(q);
        return !sensitive(q)&&s.length()>=3&&!explicit(q)&&!live(q)&&!CognitiveTurn.followup(q)
            &&!s.matches("(?s).*\\b(?:ontem|esta semana|preco|quanto custa|quanto vale|presidente|governador|prefeito|clima|temperatura|chuva|chover|chovendo|umidade|vento|sol|frio|calor|executar|envie|enviar|publique|publicar|compre|comprar|altere|alterar|ligue|desligue|acesse|acessar|abra|abrir|cancele|delete|deletar|remova|remover|access key)\\b.*");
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
