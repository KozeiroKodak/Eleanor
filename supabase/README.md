# Eleanor — Gemini gateway

Exclusive project ilbhnyrcgjcljxzaxuvd. Owner-only JWT and ELEANOR_OWNER_ID, GEMINI_API_KEY required. Never include credentials in Android or Git.

Automatic selection: public source synthesis uses the documented text models (3.5 Flash-Lite, 3.6 Flash, 3.8 Flash, 4 Hydrogen, 3.1 Flash-Lite, 2.5 Flash-Lite); configured GEMINI_MODEL is honored only if eligible. Each failed model is skipped with an in-memory cooldown; one attempt per model, bounded overall deadline, no retries for bad credentials or ungrounded output. No periodic generation. Probe lists model metadata, not quota. 

Google Search grounding is **not free** on Gemini 3 and newer according to current pricing. Default research only attempts 2.5 Flash-Lite if the account supports it. GEMINI_SEARCH_ALLOW_PAID=true is an explicit server-side opt-in for the compatible modern Google Search chain; leave unset on free tier. No automatic billing changes. Source synthesis needs enabled Wikipedia/DuckDuckGo and the user option; source links remain original. No invented citations or fresh answers from stale sources. Weather uses enabled Open-Meteo independently. Deploy server gateway after tests; app updates via signed OTA.

Independent diagnostic: `test_generation` is an owner-triggered fixed text request, no tools or sources, using the same text-model failover and reporting HTTP statuses per attempted model. `probe` only lists model metadata; `research` tests Google Search separately. No automatic generation diagnostics.

Core 19+ also accepts `mode=diagnostic` with a registered `id` only. The server maps the ID to a fixed owner-authenticated action; no client-provided URLs, prompts or arbitrary requests. New diagnostics can be registered server-side and exposed through signed content. Old APKs retain compatibility with probe, test_generation and research.

Research transport: modern eligible models use Interactions API (`store:false`, `google_search`) as in the historical Kodakia gateway; legacy 2.5 Flash-Lite retains GenerateContent. Modern search remains opt-in paid only. Cooldown retains the actual HTTP failure rather than converting all skipped models to 429. Genuine Google citations and search widget are mandatory. No change to billing or secrets.
