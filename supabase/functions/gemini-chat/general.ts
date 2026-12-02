/** Conservative separation of general generation from current facts and actions. */
export function generalQuery(q:string):boolean{
 const s=q.normalize("NFD").replace(/\p{M}/gu,"").toLowerCase().trim();
 return q.trim().length>=3&&q.length<=320
 &&!/^(?:por favor[, ]+)?(?:pesquise|pesquisa|procure|busque|consulte na internet|pesquisar|buscar)\b/.test(s)
 &&!/\b(?:hoje|ontem|agora|amanha|atual(?:mente)?|ultim[oa]s?|recentes?|noticias|cotacao|placar|previsao|neste momento|esta semana|preco|quanto custa|quanto vale|presidente|governador|prefeito|clima|temperatura|chuva|chover|chovendo|umidade|vento|sol|frio|calor)\b/.test(s)
 &&!/\b(?:execute|executar|apague|instale|agende|lembrete|envie|enviar|publique|publicar|compre|comprar|altere|alterar|ligue|desligue|acesse|acessar|abra|abrir|cancele|delete|deletar|remova|remover|senha|segredo|token|credencial|cpf|cnpj|rg|pix|cartao|chave privada|api key|apikey|access key|email|e-mail|telefone|supabase|github|eleonor|eleanor|meu|minha|meus|minhas|nosso|nossa|nossos|nossas)\b/.test(s)
 &&!/@|:\/\/|\d{6,}|(?:sk-|sb_secret_|ghp_|aiza|eyj)[a-z0-9_-]{8,}/i.test(s);
}
export function generalPrompt(q:string):string{
 return "Você é o motor de linguagem auxiliar da Eleonor. Responda à pergunta em português brasileiro, de forma clara e útil, até 180 palavras. Você não tem pesquisa, relógio, câmera, dados do usuário, ferramentas ou capacidade de executar ações nesta chamada. Não alegue ter pesquisado, observado, realizado ações ou verificado fatos atuais. Se faltar informação ou a pergunta depender de dados atuais, diga que precisa de uma fonte atualizada. Não invente fatos, fontes ou dados pessoais. Pergunta pública isolada: "+q.trim();
}
