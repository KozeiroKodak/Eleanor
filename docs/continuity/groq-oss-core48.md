# Experimental — GPT-OSS via Groq (branch `experimental/opencode-groq-oss`)

Status: **em andamento**. Base `main` = `1554ee68e3241c481266df1d1e8eee19c8cd2647` (core47).

## Escopo anunciado (PIM)

- Agente: OpenCode / DeepSeek V4.1 Flash Free.
- Autorização: MISSÃO 03 — primeiro teste de autonomia controlada.
- Objetivo: rotear GPT-OSS 20B e 120B pelo Groq, sem APK novo, sem deploy e sem OTA nesta etapa.
- Arquivos previstos:
  - `supabase/functions/gemini-chat/online.ts`
  - `supabase/functions/gemini-chat/index.ts`
  - `supabase/functions/gemini-chat/online_test.ts`
  - `docs/online-mode.md`
  - `docs/continuity/groq-oss-core48.md`
  - `docs/continuity/events/MTP-ELEANOR-20261213-027.json`
- Fora de escopo: `main`, `docs/PROJECT_STATUS.txt` (reservado pela PR #55), APK/OTA, deploy Supabase, banco, secrets, workflows, permissões, endpoints pagos e outros projetos.

## Contrato pretendido

| Seleção | Modelo Groq | Fallback |
| --- | --- | --- |
| `oss-20b` | `openai/gpt-oss-20b` | nenhum; erro explícito se indisponível |
| `oss-120b` | `openai/gpt-oss-120b` | nenhum; erro explícito se indisponível |
| `oss-auto` | `openai/gpt-oss-120b`, depois `openai/gpt-oss-20b` | no máximo uma segunda tentativa |
| `groq` | `GROQ_MODEL` (inalterado) | nenhum |
| `openrouter` | `openrouter/free` ou `:free` (inalterado) | nenhum pago |

O caminho OSS não usa OpenRouter, não envia `max_price` e não faz fallback pago. A resposta devolve `provider: "groq"` e o `model` real retornado pelo Groq. Modelos explícitos nunca são substituídos em silêncio.

## Erros previstos

| Situação | HTTP | Código |
| --- | ---: | --- |
| Sessão/JWT ausente ou inválida | 401 | `AUTH_REQUIRED` / `SESSION_INVALID` (inalterado) |
| Chave Groq inválida | 502 | `PROVIDER_AUTH` |
| Cota Groq | 429 | `PROVIDER_QUOTA` |
| Modelo ausente no Groq | 503 | `MODEL_UNAVAILABLE` |
| Timeout | 504 | `PROVIDER_TIMEOUT` |
| Indisponibilidade do provedor | 503 | `PROVIDER_UNAVAILABLE` |
| Resposta inválida | 422 | `INVALID_PROVIDER_RESPONSE` |

Core47 continua compatível: `provider: "groq"` já está na lista local e qualquer 429/502/503/504 mantém o fallback local; 422 mantém a classificação de resposta inválida.

## Pendências desta branch

- Implementação e testes Deno.
- CI da PR.
- Revisão independente (ChatGPT/Codex).
- Deploy do gateway, teste físico e atualização de `PROJECT_STATUS.txt` somente após autorização e liberação da reserva da PR #55.
