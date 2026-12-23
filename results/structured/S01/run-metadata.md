# Structured refactor run (fixture subset)

- Source revision: `a4cd0ee9b6217bad0e4ef29ca04a41f4c481af41`.
- Source set: AR/CTL/DA/MN Positive01Test and Positive02Test (8 cases).
- Mode: REFACTOR; target smell supplied per case.
- Strategy: `structured.txt` at `test-smells/ar-fixture/llm-prompt-comparison/structured.txt`.
- Runtime: current Codex GPT-6 model family. Results were produced in the current Codex session, not as isolated stateless API requests. Exact provider snapshot/API model ID and sampling settings are unavailable, so this is not a controlled API run.
- Prompt/response records: `prompts/refactor/` and `responses/refactor/`; all eight responses are valid JSON.
- Verification: `mvn test` compiled the fixture and passed all 16 tests (0 failures, errors, skipped). See `verification.csv`.
- Detector: TestSmellDetector was not run; no invocation or installed detector was found in the repository instructions.
- Source SHA-256 values: `source-hashes.csv`.
- Scope: fixture-only refactor subset. The original fixture sources contain the refactors; `refactored/` is a saved copy of those outputs.
