# Privacy

Eleanor is offline-first. Local model prompts, imported model files, camera frames and microphone audio are not uploaded by the local brain. Camera frames and raw speech audio are processed transiently and are not intentionally stored.

The speech laboratory stores at most 5000 reference texts, transcripts, timing values and WER/CER diagnostics in a private SQLite database (legacy history migrated transactionally). It stores no audio and uploads nothing automatically. The user can erase that history in the laboratory. Android backup is disabled for the application.

Online features are optional and require a configured owner session. Public research sends the bounded public query to the selected provider through the owner-only Supabase gateway. Android network speech may send audio to the device's recognition provider only after session consent. Provider privacy terms still apply. Do not submit passwords, tokens, personal identifiers, private URLs or personal memory to public research.

The application does not intentionally provide analytics or advertising telemetry. Operational Supabase and GitHub logs may retain request metadata according to those services' policies. Credentials and signing material must never be committed to either repository.
