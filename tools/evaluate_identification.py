"""Evaluate the five methods against the frozen, provisional reviewed labels."""

import argparse
import csv
import hashlib
import json
import shutil
from collections import Counter, defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
RESULTS = ROOT / "results"
OUTPUT = RESULTS / "evaluation/identification"
SMELLS = ["Assertion Roulette", "Conditional Test Logic", "Duplicate Assert", "Magic Number Test"]
METHODS = ["TestSmellDetector", "JNose", "zero-shot", "few-shot", "structured"]
RUNS = {
    "zero-shot": "zero-shot-20261225-codex-01",
    "few-shot": "fewshot_20261225_01",
    "structured": "structured-20261225T075404Z-c8afeb8d",
}


def read_csv(path, delimiter=","):
    with path.open(encoding="utf-8-sig", newline="") as stream:
        return list(csv.DictReader(stream, delimiter=delimiter))


def unique_map(rows, key, value):
    result = {}
    for row in rows:
        k, v = key(row), value(row)
        if k in result:
            raise ValueError(f"Duplicate key {k}")
        result[k] = v
    return result


def binary(value):
    if str(value) not in ("0", "1"):
        raise ValueError(f"Invalid binary label {value!r}")
    return int(value)


def count(value):
    n = int(value or 0)
    if n < 0:
        raise ValueError("Negative detector count")
    return int(n > 0)


def baseline(sid, method):
    if method == "TestSmellDetector" and sid == "S01":
        path = RESULTS / "tsdetect/S01/S01-TestSmellDetector-Output-1797600821698.csv"
        rows = read_csv(path)
        return {(Path(r["TestClass"]).stem, s): count(r.get(s)) for r in rows for s in SMELLS}, path
    if method == "JNose" and sid in ("S02", "S03"):
        names = {"S02": "S02-JNose-result-by-class-clean.csv",
                 "S03": "S03-JNose-result-by-class-with-IT-verified.csv"}
        path = RESULTS / "jnose" / sid / names[sid]
        rows = read_csv(path, ";")
        return {(r["TestFileName"].removesuffix(".java"), s): count(r.get(s))
                for r in rows for s in SMELLS}, path
    tool = "tsdetect" if method == "TestSmellDetector" else "jnose"
    path = RESULTS / sid / f"{tool}-review.csv"
    return unique_map(read_csv(path), lambda r: (r["test_class"], r["smell"]),
                      lambda r: count(r["reported_count"])), path


def llm_predictions(sid, strategy, expected_paths, revision):
    directory = RESULTS / strategy / sid / "identification"
    run = directory / "runs" / RUNS[strategy]
    metadata = json.loads((run / "run-metadata.json").read_text(encoding="utf-8-sig"))
    if metadata["status"] != "complete" or metadata["source_commit"] != revision:
        raise ValueError(f"{sid} {strategy}: incomplete run or revision mismatch")
    prompt_hash = hashlib.sha256((directory / "prompt.txt").read_bytes()).hexdigest()
    if prompt_hash != metadata["input_prompt_sha256"]:
        raise ValueError(f"{sid} {strategy}: prompt hash mismatch")
    manifest = unique_map(read_csv(directory / "batch-manifest.csv"), lambda r: r["test_class"],
                          lambda r: r["source_path"].replace("\\", "/"))
    if manifest != expected_paths:
        raise ValueError(f"{sid} {strategy}: manifest differs from label set")
    response = json.loads((run / "response.json").read_text(encoding="utf-8-sig"))["results"]
    values = {}
    seen = set()
    for result in response:
        cls = result["test_class"]
        if cls in seen or result["project_id"] != sid or result["source_path"].replace("\\", "/") != expected_paths.get(cls):
            raise ValueError(f"{sid} {strategy}: invalid class identity {cls}")
        seen.add(cls)
        if set(result["predictions"]) != set(SMELLS):
            raise ValueError(f"{sid} {strategy}: invalid smell keys")
        for smell, prediction in result["predictions"].items():
            values[cls, smell] = binary(prediction["label"])
    csv_values = unique_map(read_csv(run / "predictions.csv"),
                            lambda r: (r["test_class"], r["smell"]), lambda r: binary(r["label"]))
    if seen != set(expected_paths) or values != csv_values or len(values) != metadata["actual_predictions"]:
        raise ValueError(f"{sid} {strategy}: JSON/CSV/count mismatch")
    return values, run / "predictions.csv"


def scores(counts):
    tp, fp, fn, tn = (counts[k] for k in ("TP", "FP", "FN", "TN"))
    divide = lambda a, b: round(a / b, 6) if b else ""
    return dict(TP=tp, FP=fp, FN=fn, TN=tn, Precision=divide(tp, tp + fp),
                Recall=divide(tp, tp + fn), F1=divide(2 * tp, 2 * tp + fp + fn))


def write_csv(path, rows):
    with path.open("w", encoding="utf-8", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=list(rows[0]))
        writer.writeheader()
        writer.writerows(rows)


def evaluate():
    label_rows = read_csv(RESULTS / "evaluation/labels.csv")
    labels = unique_map(label_rows, lambda r: (r["project"], r["test_class"], r["smell"]),
                        lambda r: binary(r["reviewed_label"]))
    projects = [f"S{i:02}" for i in range(1, 10)]
    if {k[0] for k in labels} != set(projects):
        raise ValueError("Unexpected project set in reviewed labels")
    decisions = []
    grouped = defaultdict(Counter)
    for sid in projects:
        rows = [r for r in label_rows if r["project"] == sid]
        paths = {}
        revisions = set()
        for r in rows:
            cls, path = r["test_class"], r["source_path"].replace("\\", "/")
            if cls in paths and paths[cls] != path:
                raise ValueError(f"{sid}: conflicting source paths for {cls}")
            paths[cls] = path
            revisions.add(r["revision"])
        if len(revisions) != 1:
            raise ValueError(f"{sid}: multiple label revisions")
        expected = {(c, s) for c in paths for s in SMELLS}
        if {(c, s) for p, c, s in labels if p == sid} != expected:
            raise ValueError(f"{sid}: missing label keys")
        for method in METHODS:
            if method in RUNS:
                predicted, path = llm_predictions(sid, method, paths, next(iter(revisions)))
            else:
                predicted, path = baseline(sid, method)
            if set(predicted) != expected:
                raise ValueError(f"{sid} {method}: prediction keys differ: {set(predicted) ^ expected}")
            for cls in sorted(paths):
                for smell in SMELLS:
                    truth, pred = labels[sid, cls, smell], predicted[cls, smell]
                    category = ("TP" if truth else "FP") if pred else ("FN" if truth else "TN")
                    decisions.append(dict(project=sid, method=method, test_class=cls, smell=smell,
                                          ground_truth=truth, prediction=pred, classification=category,
                                          source_path=paths[cls]))
                    for project in (sid, "ALL"):
                        for category_name in (smell, "ALL"):
                            grouped[project, method, category_name][category] += 1
    metrics = [dict(project=p, method=m, smell=s, **scores(grouped[p, m, s]))
               for p in [*projects, "ALL"] for m in METHODS for s in [*SMELLS, "ALL"]]
    comparison = [r for r in metrics if r["project"] == r["smell"] == "ALL"]
    return decisions, metrics, comparison


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--replace", action="store_true", help="Replace only the generated identification evaluation directory")
    args = parser.parse_args()
    decisions, metrics, comparison = evaluate()
    if OUTPUT.exists() and not args.replace:
        raise SystemExit(f"{OUTPUT} already exists. Use --replace to regenerate.")
    OUTPUT.mkdir(parents=True, exist_ok=True)
    for name, rows in (("decisions.csv", decisions), ("metrics.csv", metrics), ("comparison.csv", comparison)):
        write_csv(OUTPUT / name, rows)
    print(f"Evaluated {len(decisions)} decisions across {len(METHODS)} methods. Output: {OUTPUT}")
