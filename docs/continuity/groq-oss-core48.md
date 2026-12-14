# Experimental — GPT-OSS via Groq (branch `experimental/opencode-groq-oss`)

Status: **implementado na branch; não integrado, não publicado, sem deploy e sem OTA.** PR #58 (draft). Base `main` = `1554ee68e3241c481266df1d1e8eee19c8cd2647` (core47).

## Resultado

O caminho `oss-*` deixou de usar os IDs mortos `openai/gpt-oss-20b:free` e `openai/gpt-oss-120b:free` no OpenRouter. Agora ele usa exclusivamente o Groq:

| Seleção | Modelo enviado ao Groq | Tentativas |
| --- | --- | --- |
| `oss-20b` | `openai/gpt-oss-20b` | 1; sem substituição |
| `oss-120b` | `openai/gpt-oss-120b` | 1; sem substituição |
| `oss-auto` | `openai/gpt-oss-120b`, depois `openai/gpt-oss-20b` | no máximo 2 |
| `groq` | `GROQ_MODEL` (inalterado; default `openai/gpt-oss-20b`) | inalterado |
| `openrouter` | `openrouter/free` ou `:free` (inalterado) | inalterado |

A resposta bem-sucedida devolve `provider: "groq"` e o `model` real retornado pelo Groq. Modelos explícitos nunca são trocados em silêncio. O caminho OSS não chama OpenRouter, não envia `max_price` e não faz fallback pago. `GROQ_MODEL` continua controlando apenas o provider genérico `groq`; ele não sobrescreve `oss-20b`/`oss-120b`, que têm modelos fixos por contrato.

## Erros diferenciados

| Situação | HTTP | Código |
| --- | ---: | --- |
| Sessão/JWT ausente ou inválida | 401 | `AUTH_REQUIRED` / `SESSION_INVALID` (inalterado) |
| Chave Groq inválida/sem permissão | 502 | `PROVIDER_AUTH` |
| Cota ou pagamento exigido pelo Groq | 429 | `PROVIDER_QUOTA` |
| Modelo ausente no Groq | 503 | `MODEL_UNAVAILABLE` |
| Timeout/abort do Groq | 504 | `PROVIDER_TIMEOUT` |
| Indisponibilidade do provedor | 503 | `PROVIDER_UNAVAILABLE` |
| Resposta inválida ou modelo divergente | 422 | `INVALID_PROVIDER_RESPONSE` |

`oss-auto` só tenta o 20B depois de falha retentável do 120B (404, 408, 5xx, timeout ou resposta inválida). Falhas de autenticação, cota/pagamento e requisição inválida encerram sem segunda chamada. O número máximo de chamadas ao Groq por pergunta OSS é 2.

## Compatibilidade com core47

Core47 já aceita `provider: "groq"` em `OnlineMode.PROVIDERS` e valida o campo `model` com a sintaxe atual. O app continua exibindo `groq (modelo real) - online, não verificado` e mantém o fallback local em qualquer erro. A classificação de chat do core47 continua agrupando 429/502/503/504 em `UPSTREAM` e 422 em `INVALID`; os códigos específicos ficam disponíveis no corpo do erro e no diagnóstico (`SupabaseSession.describe`). Uma eventual atualização de APK pode exibir cota/timeout separadamente, mas isso não é necessário para o funcionamento desta correção.

## Segurança e custo

- JWT, `verify_jwt=true`, owner-only, orçamento de requisições e validação de consulta pública permanecem inalterados.
- URL fixa do Groq; nenhuma URL, chave ou ferramenta fornecida pelo cliente.
- Nenhum segredo, prompt completo ou header é registrado. O log de erro limita o detalhe do upstream a 200 caracteres e remove caracteres de controle.
- Nenhum endpoint pago, `max_price`, conta ou cobrança é criado/alterado. Falha de cota/pagamento não é contornada.
- Nenhum deploy, OTA, APK, banco, secret, workflow ou permissão foi alterado.

## Testes executados

```text
npx -y deno check supabase/functions/gemini-chat/index.ts
Check supabase/functions/gemini-chat/index.ts

npx -y deno test supabase/functions/gemini-chat/online_test.ts
ok | 18 passed | 0 failed

npx -y deno test supabase/functions/gemini-chat/*_test.ts
ok | 56 passed | 0 failed
```

Cobertura adicionada/atualizada:

- `oss-auto` envia 120B e depois 20B, e devolve o modelo real.
- `oss-auto` para após sucesso do 120B.
- `oss-20b` e `oss-120b` fazem uma única chamada e nunca substituem o modelo.
- Ausência de `GROQ_API_KEY`/`ELEANOR_ENABLE_GROQ` não chama o provedor.
- 401/403, 402/429, 404, 408/504, 5xx e 400/422 geram códigos/HTTP distintos.
- Timeout de transporte e resposta inválida/modelo divergente são distintos.
- `oss-auto` só repete em falha retentável; não há repetição ilimitada.
- Nenhuma chamada ao OpenRouter e nenhum `max_price` no caminho OSS.
- Testes existentes de OpenRouter/Gemini/Groq/Perplexity e saída estruturada continuam passando.

## Arquivos alterados

- `supabase/functions/gemini-chat/online.ts`
- `supabase/functions/gemini-chat/index.ts`
- `supabase/functions/gemini-chat/online_test.ts`
- `docs/online-mode.md`
- `docs/continuity/groq-oss-core48.md`
- `docs/continuity/events/MTP-ELEANOR-20261214-027.json`

## PIM e integridade

- Agente: OpenCode / DeepSeek V4.1 Flash Free.
- PRs abertas consultadas: #55 (reserva `docs/PROJECT_STATUS.txt` e auditoria) e #40 (JNI Whisper). Não há sobreposição de arquivos.
- `docs/PROJECT_STATUS.txt` **não** foi editado porque está reservado pela PR #55, mais antiga. O registro desta branch fica no evento MTP e neste documento; a atualização do PROJECT_STATUS deve ocorrer após a liberação da reserva.
- Base confirmada: `1554ee68e3241c481266df1d1e8eee19c8cd2647`.
- A branch foi criada a partir da main e o PR #58 foi aberto em draft antes da implementação.
- Cada arquivo deve ser lido de volta e comparado por SHA-256 com o blob remoto antes da revisão.

## Pendências e riscos

- **120B no Groq:** o estado recebido confirma 20B físico HTTP 200; o 120B não foi validado fisicamente nesta sessão. Se o Groq não servir `openai/gpt-oss-120b` para esta conta, `oss-120b` retorna `MODEL_UNAVAILABLE` e `oss-auto` cai para 20B, sem substituição silenciosa.
- **Core47:** o chat não mostra a diferença entre cota, timeout e indisponibilidade; mostra o fallback local. Os códigos específicos existem no gateway e no diagnóstico. Uma mudança de UI exige APK novo e não faz parte desta branch.
- **CI:** o resultado local é 18/18 no arquivo OSS e 56/56 na suíte Deno; o CI da PR ainda precisa concluir. Não declarar merge/deploy antes da revisão independente e do CI verde.
- **Deploy/teste físico:** bloqueados por instrução; exigem autorização específica.
- **PROJECT_STATUS:** atualização pendente por reserva da PR #55.

## Rollback

Reverter os commits desta branch. Nenhum runtime, deploy, OTA, banco ou secret foi alterado; portanto não há rollback operacional nesta etapa.
