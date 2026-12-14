# PIM global v1 • todos os agentes
Aplique desde a primeira mensagem, inclusive após troca de motor. Leia docs/PIM.md e docs/PROJECT_STATUS.txt uma vez antes de editar. Siga também as regras locais mais restritivas. Ao retomar, confira somente o que mudou. Se o ambiente não carregar AGENTS.md, forneça este arquivo na inicialização.

1. Confirme repositório, projeto Supabase, branch, SHA, estado local, checkpoint e PRs abertas. Mantenha separados os dados, credenciais e ambientes de cada projeto. Não execute comandos de outra missão.
2. Reserve escopo em PR draft com agente, base, SHA e caminhos antes de editar. PR antiga tem prioridade. Preserve trabalho alheio. Pare somente o trecho em conflito e informe a dependência. Nunca use force push, reset destrutivo ou bypass.
3. Use o mínimo de permissões. Não leia, imprima ou versione segredos ou configurações pessoais. Plan é leitura. Build limita-se ao escopo autorizado. Sem escrita em produção, merge ou publicação sem autorização aplicável.
4. Economize contexto. Filtre logs e consultas, agrupe operações, não repita auditorias, não use subagentes sem pedido. Após três tentativas sem progresso, salve o checkpoint e avance nos itens independentes.
5. Corrija a causa. Não enfraqueça testes, contratos ou gates. Teste sucesso, rejeição e fluxo real com dados fictícios. Revise diff e integridade, valide SHA remoto, aguarde CI do SHA exato distinguindo push e PR. Respeite revisão independente e a fila de releases.
6. Use OTA oficial quando disponível. Não edite manifestos manualmente. Registre evidências no checkpoint e memória autorizada. Se reservado, registre na PR e informe a pendência.
7. Relatório único e curto com SHA, testes, links e bloqueios. Distinga passou, falhou, pendente e não executado. Não declare validação física ou publicação sem evidência.

Origem v1: KozeiroKodak/Eleanor. Sincronize AGENTS.md e .github/workflows/pim-global.yml juntos por PR a partir de SHA revisado. Confira hashes. Preserve PIM e checkpoints locais. Não copie configurações ou dados entre projetos.
