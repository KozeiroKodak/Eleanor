# Brain quality

Known-answer contracts are separate from raw GGUF evaluation. Holdout-v1 measures independent facts, reasoning, instruction following, language and refusal; strict short-answer grading rejects contradictions and substrings. Raw category scores and latency are archived. Freeze observed per-model scores before release, never invent them. All main pushes run cached host-only model evaluation. No APK for evaluation alone.

## Measured baseline

Run 47211714522 / job 144630642700, SHA 416cc8eed66d013f8f824638e90b9d8b9d390367. Strict short-answer scores: Gemma Q4 0/12, Gemma Q8 1/12, Qwen 7/12. These are observed, not aspirational thresholds. Each category must not regress in correct, unsupported or empty counts; the host timings are diagnostic rather than physical phone measurements. Any corpus changes require a fresh paired baseline and human review. Main cannot pass without a measured baseline. No runtime model promotion follows from these results.
