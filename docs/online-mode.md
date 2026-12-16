# Eleonor online — MTP-066

The native home switch and Plugins switch share `eleonor.online`, default **OFF**, including upgrades. ON permits generation of an isolated public question through the existing owner-authenticated Supabase gateway. The provider selector is local and cannot supply URLs, keys or arbitrary tools. Model output is visibly attributed and never promoted to ACBE knowledge or trusted dialogue memory.

OFF prevents generation/research requests, session refresh caused by inference, network speech (including Speech Lab), and automatic OTA polling. Existing manual connector and OTA actions remain explicit operations independent of conversation mode. ON does not authorize sending conversation history, learned memories, camera frames or microphone audio to a language model. Network ASR still requires its separate session consent. Local system tools, deterministic calculations, memory boundaries, current-fact/evidence gates and vision remain in place. Context-dependent followups stay local rather than exporting history.

For eligible general turns, automatic selection is OpenRouter → Gemini → Groq. Selecting a provider explicitly tries only that provider, then falls back locally. The separate `oss-*` GPT-OSS path is described below. Missing login, missing server key, disabled server adapter, no permitted Wi-Fi/network, timeout, quota/auth/upstream failure or invalid output returns to the existing local inference path, once. Local memory/RAM/thermal/model-import guards and factual abstention continue to apply; a missing local model cannot be fabricated. Technical/current queries retain the established research and ACBE gates and require their existing research consent in addition to ON.

## Evidence from the supplied APK extraction

Inspected all 2,507 CSV rows (2,453 URL, 50 possible routes, 4 possible hosts). SHA-256 of `api-finder.csv`: `5ab687c57adb5c8004b330a46f9a70631a31c08d6fef0c8787f3510a14b554e3`. The original conversation attachment was recovered locally because `/mnt/data/api-finder.csv` does not exist on this Windows host. The CSV itself is not committed.

The Perplexity app/site/attestation/suggestion domains and `/api/auth/callback/email` are not public LLM credentials or a documented generation contract. `r2cdn.perplexity.ai/mobile-app/icon/brand_gemini.svg`, `brand_openai.svg`, `brand_claude.svg` and similar rows are artwork. No OpenRouter, Groq or `generativelanguage.googleapis.com` generation endpoint was found in this CSV. The `www.googleapis.com` rows include OAuth scopes and certificate/sample URLs, not Gemini generation APIs. Existing Wikipedia integration remains available when online research is authorized. No extracted session, key, private/internal endpoint, APK binary or attestation bypass is used.

To support the Perplexity vendor actually identified by the CSV, the selector also offers its **documented public Agent API**, explicit opt-in only. This is a public counterpart integration, not a claim that the private APK endpoints have become reusable. The official documentation now recommends Agent API for new integrations; Sonar support ended September 27, 2026. This adapter accepts completed assistant text only, sends `tools: []`, and never treats returned text as verified research.

## Server configuration

Use the existing Supabase owner login/Keystore session and gateway deployment workflow. Provider secrets belong only in Supabase function secrets. No new Android API-key field or provider login is needed.

| Provider | Public endpoint | Required server configuration |
| --- | --- | --- |
| OpenRouter | `https://openrouter.ai/api/v1/chat/completions` | `OPENROUTER_API_KEY`, `ELEANOR_ENABLE_OPENROUTER=true`; optional `OPENROUTER_MODEL`, restricted to `openrouter/free` or `:free` |
| Gemini | `https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent` | Existing `GEMINI_API_KEY`, optional `GEMINI_MODEL`; existing model router |
| Groq | `https://api.groq.com/openai/v1/chat/completions` | `GROQ_API_KEY`, `ELEANOR_ENABLE_GROQ=true`; optional `GROQ_MODEL` |
| GPT-OSS (`oss-*`) | `https://api.groq.com/openai/v1/chat/completions` | `GROQ_API_KEY`, `ELEANOR_ENABLE_GROQ=true`; fixed `openai/gpt-oss-20b` or `openai/gpt-oss-120b`; `oss-auto` tries 120B then 20B; `GROQ_MODEL` does not override OSS |
| Perplexity | `https://api.perplexity.ai/v1/agent` | `PERPLEXITY_API_KEY`, explicit `PERPLEXITY_MODEL`, `ELEANOR_ENABLE_PERPLEXITY_PAID=true`; never selected automatically |

The `oss-*` selectors are a separate GPT-OSS path, not part of `auto`. They use Groq only; the retired OpenRouter GPT-OSS `:free` IDs are not sent. Explicit `oss-20b`/`oss-120b` selections never switch model or vendor, and `oss-auto` makes at most two attempts (120B then 20B). No paid fallback, `max_price` or OpenRouter call is used. Responses identify provider `groq` and the `model` actually returned by Groq. Failures are distinct: `PROVIDER_AUTH` (502), `PROVIDER_QUOTA` (429), `MODEL_UNAVAILABLE` (503), `PROVIDER_TIMEOUT` (504), `PROVIDER_UNAVAILABLE` (503) and `INVALID_PROVIDER_RESPONSE` (422). Core47 accepts provider `groq`; its chat fallback still groups 429/502/503/504 as upstream and 422 as invalid, while diagnostics can show the specific code.

Credentials are not assumed available. Provider selection does not create accounts, enable billing or configure missing secrets. “Configured” is not proof of operational quota. Existing owner-only authentication, request budgets, redirects forbidden, bounded body reads, model allowlist syntax and timeouts apply. Automatic generation has an 18-second provider budget and at most three provider attempts. No retry loop, executable tools or paid OpenRouter fallback is added.

References checked for the public API contracts:

- [OpenRouter API](https://openrouter.ai/docs/api_reference/overview)
- [Groq OpenAI compatibility](https://console.groq.com/docs/openai)
- [Perplexity public Agent API](https://docs.perplexity.ai/docs/agent-api/openai-compatibility)
- [Perplexity Sonar migration](https://docs.perplexity.ai/docs/agent-api/migrate-from-sonar/overview)

## Delivery and validation

Native UI, routing and consent guards require **0.1.37-alpha/core39**. Declarative modules cannot add Java adapters, and remote executable code is prohibited. `modules/content.json` and the published r24 fixture remain byte-for-byte unchanged. Use the signed APK OTA pipeline after PR and source CI gates, preserving core37/r24 rollback. Documentation-only commits remain excluded by PR #44 and Eleanor-ota PR #10.

Tests cover OFF with a remote supplier that fails if touched, missing readiness/session, online selection, failure to local, cancellation/disable during a request, invalid response/evidence rejection, missing server keys, public fixed endpoints, provider preference, 401/429/5xx, network exception, malformed output and Perplexity opt-in. Real provider calls and physical Moto E20 tests are separate acceptance steps. Never declare OTA published from a request or build alone: verify the release, signed APK, SHA/certificate, manifest and publication state.
