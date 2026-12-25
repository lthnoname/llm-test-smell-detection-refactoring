# Zero-shot S01

- `identification/` contains the English batch prompt for the 25 Movie Ticket test classes. Send `prompt.txt` to the LLM. The template, source manifest and preparation metadata support reproducibility.
- `refactoring-fixture/` contains the earlier eight-case fixture refactoring pilot, including prompts, responses, verification and source copies. It is separate from the Movie Ticket identification batch.

The identification batch is prepared and has not been run. Regenerate it with `python tools/prepare_s01_zero_shot_batch.py` from the repository root.
