# Zero-shot refactor run (fixture subset)

- Source revision: `a4cd0ee9b6217bad0e4ef29ca04a41f4c481af41`
- Source set: AR/CTL/DA/MN `Positive01Test` and `Positive02Test` (8 cases).
- Mode: REFACTOR; targets supplied in the prompt for each source.
- Strategy: zero-shot template at `test-smells/ar-fixture/llm-prompt-comparison/zero-shot.txt`.
- Runtime: Codex GPT-6 model family. Exact provider snapshot/API model ID, temperature, token limit, and seed are unavailable in this interface; this is not a controlled API run.
- Scope: fixture-only pilot, not the full three-strategy 60-call comparison described in the fixture README. No Positive03 development cases or identification cases included.
- Source SHA-256 values: recorded in `source-hashes.csv`.
- Verification: see `verification.csv`; result fields are updated after Maven execution.
