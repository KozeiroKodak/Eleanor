# PIM v1 — Protocolo de Integridade Multiagente

Antes de editar: sincronizar main e MTP, anunciar agente, escopo e SHA em PR draft; consultar PRs abertas. Uma PR mais antiga tem prioridade sobre arquivos em conflito. Não editar arquivos reservados por outra PR. Abrir draft com escopo antes de trabalhar; o gate detecta sobreposição de diffs, não impede edição local.

Escrita: usar Git normal ou Blob + Tree + Commit; nunca gravar substituições shell literais. Ler de volta cada blob e comparar bytes/SHA antes de mover ref; usar expected_sha e nunca force push. Revisar diff completo. Registrar agente, base, head, arquivos, testes e resultado no MTP e PROJECT_STATUS. Preservar último release válido; rollback por revert, nunca reset destrutivo.

Gate PIM: JSON válido, detecção de truncamento suspeito, exclusão de arquivos críticos e sobreposição com PR anterior. Reduções legítimas acima de 40% em arquivos grandes exigem divisão/revisão explícita da política. Não substitui compilação, assinatura, validação de módulos ou revisão humana. Sem bloqueio distribuído antes da edição: a reserva via PR é cooperativa. Não há mudança de runtime nem APK.

A proteção obrigatória depende de ruleset/branch protection e da integração do gate no pipeline. Não declarar proteção total antes de validar configuração e CI.
