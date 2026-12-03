# Eleanor — quality gate / baseline (2026-12-03)
## Release rule
Freeze the exact main SHA before asking for an OTA. Never mutate main during a pending signed publication; stage follow-ups separately. Keep the strict source gate. A failed or stale request is not a new release. No disabling lint, hash verification, signatures or tests. Backend changes must retain owner authentication and legacy-client behavior. Every new feature needs a reproducible regression test and a declared validation level (host, Android build, physical device). Missing evidence is NOT a pass.
## Observed baseline
The last audited publication is 0.1.30-alpha / core 31 from source `fd2abf995827b2f1b0de81200515437862b60821`, 136808239 bytes. Its second build attempt passed Python, Deno, Java unit tests, Android lint/build, native Gemma/Qwen smoke, signing, 16 KiB alignment and publication identity checks. The first attempt exposed a Java syntax error after merge; core pull requests now compile before merge and OTA publication requires both Update and Brain evaluation for the exact main SHA. These automated results are not physical-device certification.
## Mandatory release gates
- 100% Python, host harness, Deno, Java unit tests, Android lint (0 errors), native smoke and signed APK identity checks; no skipped mandatory checks.
- All gateway regression tests before publication; all test files discovered automatically.
- Brain format diagnostics record empty raw candidates instead of aborting the run; at most 10% raw candidates may be empty (the measured Q8 baseline is 4/56, or 7.1%) and bounded recovery must return a nonempty answer for every scripted case.
- The actual runtime answer (deterministic safety route, signed local knowledge, then model fallback) must satisfy every labeled basic-fact case and must never invent the scripted personal names. Raw model scores remain visible separately and are not misrepresented as factual certification.
- Signed content monotonic revision, compatibility and rollback; only rebuild APK for core changes. No changes to signature/hash checks.
- Interrupted downloads preserve valid prefix; test resumed bytes, wrong range/length, wrong SHA, cancellation, and artifact identity. Zero silent restart on ordinary interruption.
- Exact source SHA, successful CI, artifact SHA/certificate, manifest consistency. Stale publication is blocked and reported, not overridden.
## Physical-device targets (provisional, not measured)
Measure baseline on target Android first; compare same hardware/model/profile/audio/network with >=30 turns per scenario and p50/p95. Track:
- ASR WER/CER with human reference, per engine/language/noise; no regression versus baseline, target >=10% relative WER reduction before promotion of adaptive profile.
- Language routing: >=95% correct response language on PT/EN/ES scripted turns; 100% explicit language requests in supported test set. No unsupported offline fallback to network.
- Voice: p95 end-of-speech to first response <=5 s for simple local conversation, <=10 s for simple online research when network allows; no more than 10% regression versus measured baseline; report stages separately.
- Reliability: 100 consecutive conversational turns with zero crashes/ANRs or stuck listening state; 0 unintended re-recordings after cancellation.
- Model imports: all catalog fixtures verify byte length, SHA and load; zero acceptance of invalid SHA. Repair is separate, opt-in, verified.
- RAM/temperature: no OOM; maintain configured reserve; eye rendering target 60 FPS (p95 frame time <=20 ms under supported conditions); report camera inference separately.
- Online research: every claimed current factual result has evidence or explicit failure; zero unsupported claims of search; provider errors and quota measured independently. No new external data sharing without permission.
- OTA: 100% verified deliveries in interruption tests, 0 unnecessary full APK builds for declarative-only changes. Track bytes downloaded and wasted bytes, first-attempt publication success (goal >=95% over rolling 20 signed runs).
## Operating protocol
Before adding a complement: record defect ID, reproduction, severity, affected modules, baseline, measurable acceptance test, risk and rollback. Fix high-severity regressions before expanding scope. Publish one consolidated OTA after passing all automated gates. Mark physical-device scenarios pending until actually tested; do not imply laboratory metrics are proven. No user audio recording/export or model retraining is authorized by this document.
