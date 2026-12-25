"""Summarize saved generation artifacts without treating them as verified fixes."""
import argparse
import csv
import json
from collections import Counter
from pathlib import Path

from run_refactoring_study import ROOT, STUDY, REPOS, STRATEGIES, read_csv, refactored_path


def summarize(run_id):
    plan = STUDY / run_id
    cases = read_csv(plan / "case-manifest.csv")
    rows = []
    for strategy in STRATEGIES:
        for sid in REPOS:
            root = ROOT / f"results/{strategy}/{sid}/refactoring/runs/{run_id}"
            responses = {}
            for status in sorted((root / "batches").glob("*/status.json")):
                meta = json.loads(status.read_text(encoding="utf-8"))
                if meta["status"] != "complete":
                    continue
                data = json.loads((status.parent / "response.json").read_text(encoding="utf-8-sig"))
                for item in data["cases"]:
                    if item["case_id"] in responses:
                        raise ValueError(f"Duplicate response {item['case_id']}")
                    responses[item["case_id"]] = item
            for c in (c for c in cases if c["project"] == sid):
                item = responses.get(c["case_id"])
                file = refactored_path(root, c)
                status = item["status"] if item and file.is_file() else "NOT_GENERATED"
                rows.append(dict(strategy=strategy, project=sid, case_id=c["case_id"],
                                 target_smell=c["target_smell"], generation=status,
                                 source=str(file.relative_to(ROOT)) if file.is_file() else "",
                                 summary=item.get("summary", "") if item else ""))
    with (plan / "generation-results.csv").open("w", encoding="utf-8", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=list(rows[0]))
        writer.writeheader()
        writer.writerows(rows)
    counts = Counter((r["strategy"], r["project"], r["generation"]) for r in rows)
    summary = []
    for strategy in STRATEGIES:
        for sid in REPOS:
            summary.append(dict(strategy=strategy, project=sid,
                targets=sum(counts[strategy, sid, s] for s in ("refactored", "unchanged", "NOT_GENERATED")),
                refactored=counts[strategy, sid, "refactored"],
                unchanged=counts[strategy, sid, "unchanged"],
                not_generated=counts[strategy, sid, "NOT_GENERATED"]))
    with (plan / "generation-summary.csv").open("w", encoding="utf-8", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=list(summary[0]))
        writer.writeheader()
        writer.writerows(summary)
    print(Counter(r["generation"] for r in rows))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--run-id", default="refactor-20261225-01")
    summarize(parser.parse_args().run_id)
