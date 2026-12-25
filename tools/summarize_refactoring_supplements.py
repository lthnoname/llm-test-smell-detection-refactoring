"""Summarize supplemental candidates separately from original LLM results."""
import csv
from pathlib import Path

from run_refactoring_study import STUDY, read_csv


def main():
    plan = STUDY / "refactor-20261225-02"
    manifest = {r["case_id"]: r for r in read_csv(plan / "case-manifest.csv")}
    evidence = {}
    # Later scoped runs take precedence for the same candidate.
    for tag in ("supplemental-S03", "supplemental-S03-085-v2", "supplemental-S09",
                "supplemental-S09-v2", "supplemental-S06", "supplemental-S06-formatted-all",
                "pilot-S06-122-formatted", "supplemental-S02-final", "supplemental-S03-final"):
        folder = plan / "verification" / tag
        for file in sorted(folder.glob("verification*.csv")):
            for row in read_csv(file):
                evidence[(row["strategy"], row["case_id"])] = (row, tag)
    rows = []
    root = plan / "supplemental-corrections"
    for file in sorted(root.glob("*/*/*.java")):
        strategy, case_id = file.parent.parent.name, file.parent.name
        if case_id not in manifest:
            continue
        record, tag = evidence.get((strategy, case_id), ({}, ""))
        rows.append(dict(strategy=strategy, project=manifest[case_id]["project"], case_id=case_id,
                         candidate=str(file.relative_to(plan)), baseline=record.get("baseline", "NOT_VERIFIED"),
                         refactored=record.get("refactored", "NOT_VERIFIED"),
                         baseline_tests=record.get("baseline_tests", ""),
                         refactored_tests=record.get("refactored_tests", ""), verification=tag))
    if rows:
        with (plan / "supplemental-results.csv").open("w", encoding="utf-8", newline="") as stream:
            writer = csv.DictWriter(stream, fieldnames=list(rows[0]))
            writer.writeheader()
            writer.writerows(rows)
    print(f"Summarized {len(rows)} supplemental candidates")


if __name__ == "__main__":
    main()
