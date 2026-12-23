# Few-shot refactor run (fixture subset)

- Source revision: a4cd0ee9b6217bad0e4ef29ca04a41f4c481af41
- Source set: AR/CTL/DA/MN Positive01Test and Positive02Test (8 cases).
- Mode: REFACTOR; target smell supplied per case.
- Strategy: few-shot.txt template at test-smells/ar-fixture/llm-prompt-comparison/few-shot.txt.
- Runtime: current Codex GPT-6 model family. This run was completed in the current assistant session; it was not eight independent stateless provider/API requests. Exact provider snapshot/API model ID, temperature, token limit, and seed are unavailable, so this is not a controlled API run.
- Prompt/response records: prompts/refactor/ and responses/refactor/; all eight response files parsed as JSON.
- Verification: Maven JUnit run on the separate refactored/ copy; the eight target classes passed. See verification.csv.
- Detector: TestSmellDetector was not run; no invocation or installed detector was found in the repository.
- Source SHA-256 values: recorded in source-hashes.csv.
- Scope: fixture-only refactor subset. No application code or original fixture files changed.
