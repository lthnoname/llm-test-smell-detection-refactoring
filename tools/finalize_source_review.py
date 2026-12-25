"""Freeze source-only adjudications and compare references without overwriting them."""
import csv
import hashlib
from collections import Counter, defaultdict

from run_refactoring_study import ROOT, read_csv
from evaluate_identification import scores, SMELLS, METHODS

OUT = ROOT / "results/source-only-review"


def write(path, rows):
    with path.open("w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=list(rows[0]))
        w.writeheader()
        w.writerows(rows)


def main():
    mapping = {r["blind_id"]: r for r in read_csv(OUT / "identity-map.csv")}
    adjudications = {(r["blind_id"], r["smell"]): r for r in
                     read_csv(ROOT / "tools/source_review_adjudications.csv")}
    proposed, used = [], set()
    for r in read_csv(OUT / "source-only-labels.csv"):
        blind, smell, label = r["blind_id"], r["smell"], r["source_only_label"]
        manual = adjudications.get((blind, smell))
        if manual:
            used.add((blind, smell))
            label = manual["label"]
        if label not in {"0", "1"}:
            raise ValueError(f"Unresolved source review {blind} {smell}")
        m = mapping[blind]
        proposed.append(dict(project=m["project"], test_class=m["test_class"], smell=smell,
                             source_path=m["source_path"], revision=m["revision"], label=label,
                             basis="source_adjudication" if manual else "syntax_rule",
                             reason=manual["reason"] if manual else "See evidence.jsonl and source-only rules.",
                             blind_id=blind))
    if used != set(adjudications):
        raise ValueError("Unused adjudication keys")
    write(OUT / "proposed-labels.csv", proposed)
    old = {(r["project"], r["test_class"], r["smell"]): r for r in
           read_csv(ROOT / "results/evaluation/labels.csv")}
    draft = {(r["project"], r["test_class"], r["smell"]): r["label"] for r in proposed}
    if set(old) != set(draft):
        raise ValueError("Reference key mismatch")
    comparison = []
    for key, r in old.items():
        comparison.append(dict(project=key[0], test_class=key[1], smell=key[2],
                               previous=r["reviewed_label"], proposed=draft[key],
                               disagreement=int(r["reviewed_label"] != draft[key]),
                               source_path=r["source_path"], review_status="HUMAN_REVIEW_PENDING"))
    write(OUT / "reference-comparison.csv", comparison)
    counts = defaultdict(Counter)
    for r in read_csv(ROOT / "results/evaluation/identification/decisions.csv"):
        truth = int(draft[r["project"], r["test_class"], r["smell"]])
        prediction = int(r["prediction"])
        outcome = ("TP" if truth else "FP") if prediction else ("FN" if truth else "TN")
        for project in (r["project"], "ALL"):
            for smell in (r["smell"], "ALL"):
                counts[project, r["method"], smell][outcome] += 1
    metrics = [dict(project=p, method=m, smell=s, **scores(counts[p, m, s]))
               for p in [*[f"S{i:02}" for i in range(1, 10)], "ALL"]
               for m in METHODS for s in [*SMELLS, "ALL"]]
    write(OUT / "identification-metrics-proposed.csv", metrics)
    files = ["evidence.jsonl", "source-only-labels.csv", "identity-map.csv", "proposed-labels.csv",
             "reference-comparison.csv", "identification-metrics-proposed.csv"]
    (OUT / "sha256.txt").write_text("".join(f"{hashlib.sha256((OUT / f).read_bytes()).hexdigest()}  {f}\n"
                                         for f in files), encoding="utf-8")
    print(f"{len(proposed)} proposed labels; {sum(r['disagreement'] for r in comparison)} disagreements")


if __name__ == "__main__":
    main()
