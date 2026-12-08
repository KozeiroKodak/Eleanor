import {languageRule,multilingualPrivate,multilingualCurrent,informativeQuestion,executionCommand} from "./language.ts";
/** Conservative separation of general generation from current facts and actions. */
export function generalQuery(q:string):boolean{
 const s=q.normalize("NFD").replace(/\p{M}/gu,"").toLowerCase().trim();
 const action=/\b(?:execute|executar|apague|instale|agende|lembrete|envie|enviar|publique|publicar|compre|comprar|altere|alterar|ligue|desligue|acesse|acessar|abra|abrir|cancele|delete|deletar|remova|remover|senha|segredo|token|credencial|cpf|cnpj|rg|pix|cartao|chave privada|api key|apikey|access key|email|e-mail|telefone|supabase|github|eleonor|eleanor|meu|minha|meus|minhas|nosso|nossa|nossos|nossas)\b/.test(s);
 const blockedAction=action&&!(informativeQuestion(q)&&!executionCommand(q));
 return q.trim().length>=3&&q.length<=320&&!requiresCurrent(q)&&!multilingualPrivate(q)
 &&!/^(?:por favor[, ]+)?(?:pesquise|pesquisa|procure|busque|consulte na internet|pesquisar|buscar|search|look up|research|investigate|busca|busque|investiga)\b/.test(s)
 &&!/\b(?:hoje|ontem|agora|amanha|atual(?:mente)?|ultim[oa]s?|recentes?|noticias|cotacao|placar|previsao|neste momento|esta semana|preco|quanto custa|quanto vale|presidente|governador|prefeito|clima|temperatura|chuva|chover|chovendo|umidade|vento|sol|frio|calor)\b/.test(s)
 &&!blockedAction
 &&!/@|:\/\/|\d{6,}|(?:sk-|sb_secret_|ghp_|aiza|eyj)[a-z0-9_-]{8,}/i.test(s);
}
export function generalPrompt(q:string,language="pt-BR"):string{
 return languageRule(language)+" Você é o motor de linguagem auxiliar da Eleonor. Responda à pergunta de forma clara e útil, até 180 palavras. Você não tem pesquisa, relógio, câmera, dados do usuário, ferramentas ou capacidade de executar ações nesta chamada. Não alegue ter pesquisado, observado, realizado ações ou verificado fatos atuais. Se faltar informação ou a pergunta depender de dados atuais, diga que precisa de uma fonte atualizada. Não invente fatos, fontes ou dados pessoais. Pergunta pública isolada: "+q.trim();
}

export function requiresCurrent(q:string):boolean{
 const s=q.normalize("NFD").replace(/\p{M}/gu,"").toLowerCase().replace(/[^\p{L}\p{N}]+/gu," ").trim();
 return multilingualCurrent(q)||["como esta o jogo","como ta o jogo","como esta a partida","como ta a partida","como esta o campeonato","como esta a classificacao","como esta o transito","como esta a bolsa","como esta o dolar","como esta a situacao","como anda","quem esta ganhando","quem ganhou o jogo","qual o resultado do jogo","resultado da partida","qual o proximo jogo","onde assistir","quando joga","que horas joga","esta passando","esta no ar","saiu a atualizacao","ainda existe","ainda existem","ainda funciona","ainda funcionam","ainda esta","ainda estao","continua funcionando","continua existindo","continua ativo","continua ativa","esta disponivel","estao disponiveis","esta ativo","esta ativa","esta aberto","esta aberta","esta em funcionamento","em vigor","foi desativado","foi excluido","foi encerrado","quanto custa","quanto vale","versao mais nova","mais recente","ultima versao","quem e o presidente","quem e o governador","quem e o prefeito","segue ativo","segue ativa","segue funcionando","tem em estoque","ainda vende","recebe atualizacoes","qual a versao atual","esta valendo","ainda tem suporte","foi removido","foi removida","ainda esta no ar"].some(p=>(" "+s+" ").includes(" "+p+" "));
}
