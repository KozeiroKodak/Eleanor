package io.github.kozeirokodak.eleanor;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Pattern;

final class AnswerRouter {
    private static final Locale PT=new Locale("pt","BR");
    static final class Answer {
        final String text,source;
        Answer(String text,String source){this.text=text;this.source=source;}
    }
    static String normalize(String s){
        return Normalizer.normalize(s,Normalizer.Form.NFD).replaceAll("\\p{M}+","")
                .toLowerCase(Locale.ROOT).trim().replaceAll("\\s+"," ");
    }
    static String knowledgeKey(String s){return normalize(s).replaceFirst("^(?:eleanor|eleonor|e leon[oa]r)[,!: ]+","").replaceFirst("^(?:me diz ai|me fale|me explique)[,!: ]+","").replaceFirst("[?!.]+$","").trim();}
    private static boolean has(String s,String pattern){return Pattern.compile(pattern).matcher(s).find();}
    static Answer route(String question,ZonedDateTime now){
        String s=normalize(question).replaceFirst("^(?:eleanor|eleonor|e leon[oa]r)[,!: ]+", "").trim();
        if(s.isEmpty())return null;
        // Only current information is blocked. General questions (e.g. how rain forms)
        // still go to the language model.
        boolean weather=has(s,"\\b(clima|temperatura|chuva|chover|chovendo|sol|frio|calor|umidade|vento)\\b")||has(s,"\\b(?:previsao (?:do tempo|meteorologica)|tempo (?:de hoje|hoje|amanha|agora|em [a-z]+))\\b")||has(s,"^(?:como (?:esta|ta|vai ficar) o tempo|qual (?:e )?o tempo)\\b");
        boolean live=has(s,"\\b(hoje|agora|amanha|atual(?:mente)?|neste momento|esta semana|ontem|vai|sera|proxim[oa]s?)\\b");
        boolean weatherRequest=has(s,"^(?:qual|como|quanto|me diga|me informe|me fale|vai|esta|ta|tem)\\b.*\\b(?:clima|tempo|previsao|temperatura|chover|chuva|chovendo|frio|calor|umidade|vento)\\b")
            ||has(s,"^(?:previsao do tempo|clima em|temperatura em|tempo em)\\b");
        boolean explanatory=has(s,"^(?:por que|porque|como)\\b.*\\b(?:se forma|se formam|ocorre|ocorrem|funciona|funcionam|acontece|acontecem|surge|surgem|se produz|se desenvolve|se origina|e gerad[oa]|e causad[oa]|se mede|medir|se calcula|chove|evapora|condensa)\\b")||has(s,"^(?:o que (?:e|sao)|qual a diferenca|explique|me explique|defina)\\b");
        if(weather&&(live||(!explanatory&&weatherRequest))&&!has(s,"\\b(?:do celular|do aparelho|do processador|da cpu|da bateria|de inferencia|de execucao|verbal|gramatical|historico|clima organizacional|tempo de viagem|tempo de espera)\\b"))
            return new Answer("Não consigo confirmar o tempo atual ou a previsão sem uma fonte meteorológica. Estou funcionando offline.","Limite de informação");
        if(has(s,"\\b(cotacao|dolar|euro|bitcoin|acao|acoes|preco|noticia|noticias|placar|resultado do jogo|transito|trafego)\\b")&&(live||has(s,"\\b(quanto custa|quanto vale|ultim[oa]s?)\\b")))
            return new Answer("Não tenho uma fonte atualizada para confirmar essa informação. Não vou inventar um valor.","Limite de informação");
        if(has(s,"^(?:o que (?:voce )?(?:ve|esta vendo)|(?:voce )?(?:consegue )?me ve(?:r)?|quem esta na minha frente|descreva (?:o ambiente|a imagem|o que (?:voce )?ve))\\b"))
            return new Answer("Minhas câmeras detectam movimento e, quando disponível, rostos. Ainda não consigo interpretar o conteúdo das imagens.","Limite de visão");
        if(s.matches("(?:oi[ ,]+)?(?:que horas sao|qual (?:e )?(?:a )?hora(?: atual)?|hora atual|me diga (?:as )?horas|que horas (?:sao )?agora)\\s*[?!.]*"))
            return new Answer("Agora são "+now.format(DateTimeFormatter.ofPattern("HH:mm",PT))+".","Relógio do aparelho");
        if(s.matches("(?:qual (?:e )?(?:a )?data(?: de hoje)?|que dia (?:e )?hoje|que dia da semana (?:e )?hoje|data atual|dia de hoje)\\s*[?!.]*"))
            return new Answer("Hoje é "+now.format(DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM 'de' uuuu",PT))+".","Relógio do aparelho");
        if(s.matches("(?:quem (?:e|eh) voce|qual (?:e )?(?:o )?seu nome|como voce se chama|qual (?:e )?o nome (?:da ia|dessa ia))\\s*[?!.]*"))
            return new Answer("Eu sou Eleanor, sua assistente local.","Identidade local");
        if(s.matches("(?:qual (?:e )?)?o nome d[oa]s? (?:meu|minha|meus|minhas) .+?[?!.]*"))
            return new Answer("Ainda não tenho essa informação na minha memória local. Não vou inventar um nome.","Memória local");
        String expression=s.replaceFirst("^(?:(?:quanto (?:e|da|vale|resulta)|qual (?:e )?o resultado de|calcule|calcular|resolva|faca a conta(?: de)?)\\s*[: ]*)","");
        expression=expression.replaceFirst("\\s*[?!=]+$","").trim();
        expression=expression.replace("−","-").replace("×","*").replace("÷","/")
                .replaceAll("\\bdividid[oa] por\\b","/").replaceAll("\\b(?:vezes|multiplicad[oa] por)\\b","*")
                .replaceAll("\\bmais\\b","+").replaceAll("\\bmenos\\b","-").replaceAll("(?<=\\d)\\s*x\\s*(?=\\d)","*");
        // Full-expression match prevents calculating numbers embedded in unrelated prose.
        if(expression.length()<=128&&expression.matches("[0-9\\s.,+*/()\\-]+")&&has(expression,"\\d")
                &&has(expression,"[+*/\\-]")){
            try{
                Parser parser=new Parser(expression.replace(',','.'));
                BigDecimal value=parser.parse();
                return new Answer((parser.approximate?"O resultado é aproximadamente ":"O resultado é ")+value.stripTrailingZeros().toPlainString().replace('.',',')+".","Calculadora local");
            }catch(ArithmeticException ex){return new Answer("Não é possível dividir por zero ou calcular esse valor com os limites disponíveis.","Calculadora local");}
            catch(IllegalArgumentException ex){return new Answer("Não consegui interpretar a expressão. Use números, +, -, ×, ÷ e parênteses.","Calculadora local");}
        }
        if(!expression.equals(s.replaceFirst("\\s*[?!=]+$","").trim())&&has(s,"^(?:calcule|calcular|resolva|faca a conta|quanto (?:e|da|vale))\\b")&&has(expression,"\\d")&&has(expression,"[+*/\\-^%]"))
            return new Answer("Não consegui calcular essa expressão com segurança. Use as quatro operações básicas com números.","Calculadora local");
        return null;
    }
    private static final class Parser {
        private static final MathContext MC=new MathContext(24,RoundingMode.HALF_UP);
        final String s;int i,depth;boolean approximate;
        Parser(String s){this.s=s;}
        void ws(){while(i<s.length()&&Character.isWhitespace(s.charAt(i)))i++;}
        boolean eat(char c){ws();if(i<s.length()&&s.charAt(i)==c){i++;return true;}return false;}
        BigDecimal parse(){BigDecimal n=expr();ws();if(i!=s.length())throw new IllegalArgumentException();return n;}
        BigDecimal expr(){BigDecimal n=term();while(true){if(eat('+'))n=n.add(term());else if(eat('-'))n=n.subtract(term());else return n;}}
        BigDecimal term(){BigDecimal n=factor();while(true){if(eat('*'))n=n.multiply(factor());else if(eat('/'))n=divide(n,factor());else return n;}}
        BigDecimal divide(BigDecimal a,BigDecimal b){if(b.signum()==0)throw new ArithmeticException("zero");try{return a.divide(b);}catch(ArithmeticException nonTerminating){approximate=true;return a.divide(b,MC);}}
        BigDecimal factor(){
            if(++depth>32)throw new IllegalArgumentException();
            try{
                if(eat('+'))return factor();
                if(eat('-'))return factor().negate();
                if(eat('(')){BigDecimal n=expr();if(!eat(')'))throw new IllegalArgumentException();return n;}
                ws();int start=i;while(i<s.length()&&(Character.isDigit(s.charAt(i))||s.charAt(i)=='.'))i++;
                if(i==start||i-start>32)throw new IllegalArgumentException();
                try{return new BigDecimal(s.substring(start,i));}catch(NumberFormatException e){throw new IllegalArgumentException();}
            }finally{depth--;}
        }
    }
}
