# Privacy

Eleanor is offline-first. Local model prompts, imported model files, camera frames and microphone audio are not uploaded by the local brain. Camera frames and raw speech audio are processed transiently and are not intentionally stored.

The speech laboratory stores at most 5000 reference texts, transcripts, timing values and WER/CER diagnostics in a private SQLite database (legacy history migrated transactionally). It stores no audio and uploads nothing automatically. The user can erase that history in the laboratory. Android backup is disabled for the application.

ACBE stores only evidence-backed reusable claims, minimal source excerpts, provenance and diagnostic events in a separate private SQLite database. Unverified model answers are not promoted. User corrections remain blocked until revalidated. The Learnings screen can pause new entries and erase individual entries, the displayed batch, or all learned content; deletions create content-free local tombstones for a future optional sync. No ACBE synchronization is active in this release.

Online features are optional and require a configured owner session. Public research sends the bounded public query to the selected provider through the owner-only Supabase gateway. Android network speech may send audio to the device's recognition provider only after session consent. Provider privacy terms still apply. Do not submit passwords, tokens, personal identifiers, private URLs or personal memory to public research.

The application does not intentionally provide analytics or advertising telemetry. Operational Supabase and GitHub logs may retain request metadata according to those services' policies. Credentials and signing material must never be committed to either repository.

ACBE stores only bounded, directly checked documentation quotations and their source/validity metadata, not generated answers. Independent public documentation requests are subject to the existing research consent and network policy. No automatic cloud sync.
