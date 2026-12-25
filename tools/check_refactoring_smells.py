"""Run the existing TestSmellDetector on original and generated case sources."""
import argparse
import csv
import shutil
import subprocess
from pathlib import Path

from run_refactoring_study import ROOT, STUDY, REPOS, STRATEGIES, SMELLS, read_csv, refactored_path


def detect_once(sources, folder, timeout):
    folder.mkdir(parents=True, exist_ok=True)
    input_file = folder / "input.csv"
    with input_file.open("w", encoding="utf-8", newline="") as stream:
        csv.writer(stream).writerows((case_id, str(path)) for case_id, path in sources)
    if not sources:
        return {}
    jar = ROOT / "tools/TestSmellDetector-official.jar"
    try:
        with (folder / "detector.log").open("wb") as log:
            proc = subprocess.run(["java", "-jar", str(jar), str(input_file)], cwd=folder,
                                  stdout=log, stderr=subprocess.STDOUT, timeout=timeout)
    except subprocess.TimeoutExpired:
        (folder / "status.txt").write_text("TIMEOUT\n", encoding="utf-8")
        return {}
    outputs = sorted(folder.glob("Output_TestSmellDetection_*.csv"))
    (folder / "status.txt").write_text(f"exit_code={proc.returncode}\n", encoding="utf-8")
    if not outputs:
        return {}
    result = {}
    for row in read_csv(outputs[-1]):
        case_id = row.get("App", "")
        try:
            result[case_id] = {smell: int(row[smell] or 0) for smell in SMELLS}
        except (KeyError, ValueError):
            continue
    return result


def detect(sources, folder, timeout):
    """The official CLI stops at the first parser error. Retry missing cases in chunks."""
    folder.mkdir(parents=True, exist_ok=True)
    result = {}
    counter = 0

    def visit(items):
        nonlocal counter
        if not items:
            return
        counter += 1
        got = detect_once(items, folder / "chunks" / f"{counter:04d}", timeout)
        result.update(got)
        missing = [(cid, path) for cid, path in items if cid not in got]
        if len(items) == 1 or not missing:
            return
        mid = len(missing) // 2
        if mid == 0:
            visit(missing)
        else:
            visit(missing[:mid])
            visit(missing[mid:])

    visit(sources)
    (folder / "coverage.txt").write_text(
        f"requested={len(sources)}\nparsed={len(result)}\nmissing={len(sources)-len(result)}\n",
        encoding="utf-8")
    return result


def check(run_id, limit, timeout):
    plan = STUDY / run_id
    cases = read_csv(plan / "case-manifest.csv")
    if limit:
        cases = cases[:limit]
    dest = plan / ("detector-pilot" if limit else "detector")
    dest.mkdir(exist_ok=True)
    # Unique case paths preserve identity when several smells share a class.
    original = []
    for c in cases:
        source = plan / "sources" / c["project"] / c["source_path"]
        target = dest / "original-sources" / c["case_id"] / source.name
        target.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(source, target)
        original.append((c["case_id"], target))
    before = detect(original, dest / "baseline", timeout)
    rows = []
    for strategy in STRATEGIES:
        sources = []
        for c in cases:
            run_root = ROOT / f"results/{strategy}/{c['project']}/refactoring/runs/{run_id}"
            path = refactored_path(run_root, c)
            if path.is_file():
                sources.append((c["case_id"], path))
        after = detect(sources, dest / strategy, timeout)
        for c in cases:
            cid, target = c["case_id"], c["target_smell"]
            b, a = before.get(cid), after.get(cid)
            rows.append(dict(strategy=strategy, project=c["project"], case_id=cid, target_smell=target,
                baseline_count=b.get(target, "") if b else "", after_count=a.get(target, "") if a else "",
                detector_target_absent=(a[target] == 0) if a and b and b[target] > 0 else "UNDETERMINED",
                note="Detector signal only; manual review required"))
    with (dest / "target-smell-comparison.csv").open("w", encoding="utf-8", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=list(rows[0]))
        writer.writeheader()
        writer.writerows(rows)
    print(f"Recorded {len(rows)} detector comparisons in {dest}", flush=True)


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--run-id", default="refactor-20261225-02")
    p.add_argument("--limit", type=int, default=0)
    p.add_argument("--timeout", type=int, default=600)
    a = p.parse_args()
    check(a.run_id, a.limit, a.timeout)
