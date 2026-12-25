"""Create a source-only review packet without predictions or existing labels."""
import csv
import io
import zipfile

from run_refactoring_study import ROOT, SMELLS, read_csv


def main():
    root = ROOT / "results/source-only-review"
    ids = sorted(r["blind_id"] for r in read_csv(root / "identity-map.csv"))
    sheet = io.StringIO(newline="")
    writer = csv.writer(sheet)
    writer.writerow(["blind_id", "smell", "label_0_or_1_or_uncertain", "evidence_lines", "reviewer_id", "notes"])
    for blind in ids:
        for smell in SMELLS:
            writer.writerow([blind, smell, "", "", "", ""])
    rubric = """# Independent source review

Review only the Java files and the four smells. Record 0, 1, or uncertain for
each row. Cite source line numbers and explain borderline decisions. Do not
consult predictions, earlier labels, or other reviewers until your sheet is
complete. Use a separate copy for each reviewer.

- Assertion Roulette: two or more checks without individual diagnostic messages
  in one test. Count distinct AssertJ terminal checks and response checks.
- Conditional Test Logic: if, switch, loop or ternary in a test method.
  Keep helper methods separate. Note control flow in callbacks if uncertain.
- Duplicate Assert: redundant checks of the same condition in the same state.
  Re-querying after a change or using a different simulated time can change state.
- Magic Number Test: literal business or test-fixture values, including IDs,
  durations, sizes and boundary values. Exclude 0, 1, indices, HTTP status codes
  used as statuses, and technical mock counts or timeouts. Document ambiguity.

After two reviews, compare disagreements and record an adjudication and its
reason. Retain both original reviewer sheets. A source-only automated draft is
available separately to the study owner and should not be shown during review.
"""
    with zipfile.ZipFile(root / "blind-review-packet.zip", "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("README.md", rubric)
        z.writestr("review-sheet.csv", sheet.getvalue())
        for blind in ids:
            z.write(root / "sources" / f"{blind}.java", f"sources/{blind}.java")
    print(f"Prepared {len(ids) * len(SMELLS)} blinded review rows")


if __name__ == "__main__":
    main()
