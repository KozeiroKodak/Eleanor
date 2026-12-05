# Candidato r24 (MTP-048): base publicada r23, nao a main

Status: CANDIDATO NAO ASSINADO. Este arquivo nao e um pacote assinado. Nao foi publicado. A assinatura e feita pela infraestrutura existente de OTA modular do Eleanor-ota, a partir de modulos integrados ao Eleanor main, e so vale o que estiver em modules/signed.json do Eleanor-ota.

## Base verificada

O conteudo efetivamente distribuido e o publicado no Eleanor-ota (modules/signed.json, revisao 23, payload base64 decodificado; modules/content.json do Eleanor-ota, sha 7ced65c). A main do Eleanor esta em revisao 22 e DIVERGE do publicado. A r23 candidata da MTP-047 (base main r22) colidiria com a r23 publicada e seria rejeitada por revisao nao monotonica (validateUpgrade exige revisao maior).

## Diferencas entre a base publicada (r23) e o candidato r24

Unica diferenca de conteudo entre a main r22 e a publicada r23: knowledge v3, com a entrada 'Qual versao do aplicativo esta instalada'. O candidato preserva essa entrada.

Mudancas da r24 sobre a publicada r23:
1. brain v6 para v7: prompt sem 'se nao souber, diga' generico; resposta direta quando segura; pergunta curta para ambiguidade; sem invencao; PESQUISA_NECESSARIA para dados atuais.
2. integrations v8 para v9: auxiliary_prompt limitado aos trechos recebidos; live_phrases de 35 para 44 (limite 48).
3. Revisao 23 para 24. min_core 34 e schema 1 mantidos.

Nao alterados: knowledge (v3, 12 entradas), runtime, ui, voice, vision, eyes, catalog, retry, memory_turns, plain_gemma.

## Compatibilidade verificada (leitura de ModuleConfig)

- schema 1; revision 24 > 23 (monotonica).
- Versoes incrementadas somente onde o conteudo mudou (brain 6 para 7, integrations 8 para 9). Demais modulos com a mesma versao e conteudo identico, como exige validateUpgrade.
- brain.prompt entre 1 e 1024 bytes UTF-8.
- integrations.live_phrases: 44 entradas (limite 48), cada uma com [a-z0-9] e espacos simples, sem acentos, entre 3 e 64 caracteres.
- integrations.auxiliary_prompt: menos de 480 bytes.
- Chaves exatas: ModuleConfig exige conjuntos de chaves fixos por modulo; o candidato mantem os mesmos conjuntos da publicada.

Nao verificado por mim: a assinatura do payload publicado (chave fora do alcance deste agente) e o comportamento real no aparelho.

## Ponto critico antes de integrar

A main do Eleanor (modules/content.json, r22) nao contem a entrada de knowledge v3 nem a revisao 23. Integrar a r24 sobre a main r22 apagaria essa entrada e a revisao 23 publicada. Antes de qualquer integracao, a main deve ser alinhada ao conteudo publicado (r23) e so depois receber a r24.

## Validacao antes de publicar (sem compilar APK)

- Rodar a bateria tests/cognitive_eval/battery_v1.json (MTP-044) sobre r23 publicada e r24 candidata, com revisao semantica.
- Casos de regressao que nao podem piorar: R01, R02, R04, R06, R07, R08, R10, R16, R17, R18, R20, R26, R27.
- Medir tokens de saida, RAM e tempo de inferencia no Mondongo com o mesmo prompt de teste.
- Criterio: nenhuma falha critica nova; respostas que eram 'nao sei' sem motivo passam a ser respostas corretas ou pergunta de esclarecimento; empate nao e aprovacao.

## Rollback

A r23 publicada permanece ativa ate a r24 passar nos testes. A r24 so substitui a r23 por revisao maior e versoes incrementadas.
