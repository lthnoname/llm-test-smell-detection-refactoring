# S01 Results (Movie Ticket Management System)

Artifacts are grouped by analysis method/tool, with this project's files inside each `S01/` folder:

- [`few-shot/S01/`](../few-shot/S01/): few-shot prompts, responses, verification records, and refactored source copies.
- [`jnose/S01/`](../jnose/S01/): JNose CSV outputs.
- [`tsdetect/S01/`](../tsdetect/S01/): TestSmellDetector CSV inputs and outputs.
- [`structured/S01/`](../structured/S01/): structured prompts, responses, verification records, and refactored source copies.
- [`zero-shot/S01/`](../zero-shot/S01/): zero-shot prompts, responses, verification records, and refactored source copies.

Imported from `springboot-corpus/Movie-Ticket-Management-System-/artifacts/test-smells/`. Build output (`target/`, compiled `.class` files, and Surefire dumpstream files) was excluded.

## Scope note

The imported artifacts do not all analyze the Movie Ticket application. The TestSmellDetector output `S01-TestSmellDetector-Output-1797600821698.csv` contains Movie Ticket test paths. The JNose CSVs and the LLM zero-shot/few-shot/structured runs identify their subject as the `ar-fixture` / `Calculator` fixture. The LLM runs here are refactoring runs; no separate LLM smell-identification result is present in these three method folders. Keep fixture results separate from Movie Ticket project results in any analysis or reporting.
