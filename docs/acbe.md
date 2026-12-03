# ACBE — aprendizagem contínua baseada em evidências

O núcleo 34 implementa aprendizagem por recuperação, sem alterar pesos GGUF. `SessionContext` mantém continuidade efêmera e independente do modelo entre texto e voz; respostas locais não verificadas não entram como fatos. `CognitiveOrchestrator` fornece esse contexto antes da escolha do cérebro e compacta pelo orçamento do modelo.

`VerificationPolicy` decide deterministicamente quando uma resposta técnica, atual, arriscada ou incerta precisa de verificação. Com consentimento e rede autorizados, o gateway Gemini faz pesquisa seletiva. `EvidenceSupervisor` só permite promoção quando recebe evidências estruturadas HTTPS, compatíveis com o assunto, os termos e os números da afirmação. Concordância de modelos, autoconfiança e texto sem fontes nunca bastam.

`KnowledgeStore` usa SQLite privado com WAL, chaves estrangeiras, transações e as tabelas `knowledge_items`, `evidence`, `knowledge_dependencies`, `learning_events` e `sync_tombstones`. Somente itens `supported` e não expirados podem ser recuperados. Correções ficam `needs_revalidation`; exclusões apagam conteúdo, evidências e derivados, deixando apenas tombstones sem conteúdo.

Configurações > Aprendizados permite pesquisar e filtrar por status, origem e data; inspecionar evidências; corrigir, revalidar, pausar novos aprendizados e excluir um item, o lote exibido ou tudo. Nenhum áudio, credencial ou histórico bruto é armazenado.

A estrutura de tombstones e revisões prepara sincronização futura com o Supabase exclusivo da Eleonor. Não existe cliente, tarefa, upload ou schema remoto ativo nesta versão.
