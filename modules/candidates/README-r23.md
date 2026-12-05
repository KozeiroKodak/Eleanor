# Candidato de conteúdo r23 (MTP-047)

Escopo: somente conteúdo assinado (OTA modular). Nenhum código Java, nenhum APK, nenhuma alteração em MainActivity, PR #41 ou nos componentes do ChatGPT.

Mudanças em relação à r22 (modules/content.json, revisão 22):

1. brain v6 para v7: o prompt deixa de mandar "se não souber, diga" em toda resposta, o que estimulava recusas desnecessárias. Passa a pedir resposta direta quando há segurança, pergunta curta para ambiguidade e informação do que falta. Mantém: sem invenção de fatos ou identidades, PESQUISA_NECESSARIA para dados atuais, identidade só quando perguntada.
2. integrations v8 para v9: auxiliar limitado aos trechos recebidos, sem completar com conhecimento próprio quando os trechos não respondem (protege contra fala convincente sem evidência).
3. integrations.live_phrases: 9 expressões de atualidade acrescentadas (total 44, limite 48), para identificar melhor perguntas que exigem pesquisa externa (ex.: "ainda existe", "ainda funciona").

Não alterados por segurança: knowledge (respostas verificadas), retry, memory_turns, runtime, ui, voice, vision, catálogo.

Risco e ponto em aberto: memory_turns no schema assinado aceita apenas 0 ou 1, enquanto o contrato MTP-035 previa perfis de 0 a 4. Não resolvido nesta r23; exige alteração de schema com APK.

Validação obrigatória antes de promover (sem publicar nesta etapa):
- Bateria tests/cognitive_eval/battery_v1.json (branch claude/validacao-cognitiva-v1), casos R01 a R27, com revisão semântica.
- Regressões que não podem piorar: R01, R02, R04, R06, R07, R08, R10, R16, R17, R18, R20, R26, R27.
- Medir tempo de inferência, tokens de saída e RAM no Mondongo para r22 e r23 com o mesmo prompt de teste.
- Critério de aprovação: nenhuma falha crítica nova; respostas que antes eram "não sei" sem motivo passam a ser respostas corretas ou pergunta de esclarecimento; empate não é aprovação.

Rollback: manter r22 como revisão ativa até a r23 passar pelos testes; a r23 só substitui a r22 com revisão maior e versões incrementadas (validateUpgrade).

Status: candidato. Não integrado a modules/content.json. Não publicado.
