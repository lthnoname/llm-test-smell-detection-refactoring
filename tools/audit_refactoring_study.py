"""Combine generation, test and detector evidence and flag changes for human review."""
import argparse
import csv
import re
from collections import Counter
from pathlib import Path

from run_refactoring_study import ROOT, STUDY, REPOS, STRATEGIES, SMELLS, read_csv


def lexical_counts(source):
    # Heuristics only. Comments and strings can influence these counts.
    return dict(tests=len(re.findall(r"@(?:Test|ParameterizedTest|RepeatedTest|TestFactory)\b", source)),
                assertions=len(re.findall(r"\bassert\w*\s*\(|\.andExpect\s*\(|\.body\s*\(", source)),
                disabled=len(re.findall(r"@(?:Disabled|Ignore)\b|\bassume\w*\s*\(", source)))


def run(run_id):
    plan = STUDY / run_id
    generation = read_csv(plan / "generation-results.csv")
    detector_file = plan / "detector/target-smell-comparison.csv"
    detector = {(r["strategy"], r["case_id"]): r for r in read_csv(detector_file)} if detector_file.exists() else {}
    verification = {}
    # Later environment-specific reruns take precedence over the initial run.
    for file in sorted((plan / "verification").glob("all-*/verification.csv")):
        for row in read_csv(file):
            verification[(row["strategy"], row["case_id"])] = dict(row, verification_source=file.parent.name)
    inherited = plan / "verification/inherited-S07/verification.csv"
    if inherited.is_file():
        for row in read_csv(inherited):
            verification[(row["strategy"], row["case_id"])] = dict(row, verification_source=inherited.parent.name)
    manifest = {r["case_id"]: r for r in read_csv(plan / "case-manifest.csv")}
    rows = []
    for g in generation:
        key = (g["strategy"], g["case_id"])
        c = manifest[g["case_id"]]
        old = (plan / "sources" / c["project"] / c["source_path"]).read_text(encoding="utf-8-sig")
        new = (ROOT / g["source"]).read_text(encoding="utf-8-sig") if g["source"] else ""
        a, b = lexical_counts(old), lexical_counts(new)
        flags = []
        if new:
            if b["tests"] < a["tests"]:
                flags.append("fewer_test_annotations")
            if b["assertions"] < a["assertions"]:
                flags.append("fewer_assertion_tokens")
            if b["disabled"] > a["disabled"]:
                flags.append("more_disabled_or_assumptions")
            if g["generation"] == "refactored" and new == old:
                flags.append("no_source_change")
        v, d = verification.get(key, {}), detector.get(key, {})
        if v.get("baseline_tests", "").isdigit() and v.get("refactored_tests", "").isdigit():
            if int(v["refactored_tests"]) < int(v["baseline_tests"]):
                flags.append("fewer_reported_tests")
        if v.get("baseline") == "PASS" and v.get("refactored") not in ("PASS", "SKIPPED", ""):
            flags.append("baseline_pass_refactored_not_pass")
        rows.append(dict(strategy=g["strategy"], project=g["project"], case_id=g["case_id"],
            target_smell=g["target_smell"], generation=g["generation"],
            baseline_test=v.get("baseline", "NOT_VERIFIED"), refactored_test=v.get("refactored", "NOT_VERIFIED"),
            baseline_tests=v.get("baseline_tests", ""), refactored_tests=v.get("refactored_tests", ""),
            detector_before=d.get("baseline_count", ""), detector_after=d.get("after_count", ""),
            detector_target_absent=d.get("detector_target_absent", "UNDETERMINED"),
            original_test_annotations=a["tests"], generated_test_annotations=b["tests"] if new else "",
            original_assertion_tokens=a["assertions"], generated_assertion_tokens=b["assertions"] if new else "",
            review_flags="|".join(flags), source=g["source"], verification_source=v.get("verification_source", ""),
            manual_review="PENDING"))
    with (plan / "audit-results.csv").open("w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=list(rows[0]))
        w.writeheader()
        w.writerows(rows)
    summary = []
    for strategy in STRATEGIES:
        for project in [*REPOS, "ALL"]:
            group = [r for r in rows if r["strategy"] == strategy and
                     (project == "ALL" or r["project"] == project)]
            statuses = Counter(r["refactored_test"] for r in group)
            evaluable = [r for r in group if str(r["detector_before"]).isdigit()
                         and int(r["detector_before"]) > 0 and r["detector_after"] != ""]
            summary.append(dict(strategy=strategy, project=project, targets=len(group),
                changed=sum(r["generation"] == "refactored" for r in group),
                unchanged=sum(r["generation"] == "unchanged" for r in group),
                test_pass=statuses["PASS"], test_fail=statuses["FAIL"],
                baseline_and_refactored_pass=sum(r["baseline_test"] == "PASS" and
                    r["refactored_test"] == "PASS" for r in group),
                compile_fail=statuses["COMPILE_FAIL"],
                compiled_tests_not_run=statuses["COMPILED_TESTS_NOT_RUN"],
                other_test_statuses=sum(statuses.values()) - sum(statuses[k] for k in
                    ("PASS", "FAIL", "COMPILE_FAIL", "COMPILED_TESTS_NOT_RUN")),
                detector_evaluable=len(evaluable),
                detector_target_absent=sum(r["detector_target_absent"] == "True" for r in evaluable),
                review_flagged=sum(bool(r["review_flags"]) for r in group)))
    with (plan / "results-summary.csv").open("w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=list(summary[0]))
        w.writeheader()
        w.writerows(summary)
    by_smell = []
    for strategy in STRATEGIES:
        for smell in SMELLS:
            group = [r for r in rows if r["strategy"] == strategy and r["target_smell"] == smell]
            status = Counter(r["refactored_test"] for r in group)
            by_smell.append(dict(strategy=strategy, smell=smell, targets=len(group),
                changed=sum(r["generation"] == "refactored" for r in group),
                unchanged=sum(r["generation"] == "unchanged" for r in group),
                test_pass=status["PASS"], test_fail=status["FAIL"], compile_fail=status["COMPILE_FAIL"],
                other_test_statuses=sum(status.values()) - status["PASS"] - status["FAIL"] - status["COMPILE_FAIL"]))
    with (plan / "results-summary-by-smell.csv").open("w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=list(by_smell[0]))
        w.writeheader()
        w.writerows(by_smell)
    counts = Counter((r["strategy"], r["generation"], r["refactored_test"]) for r in rows)
    print(f"{len(rows)} rows; {counts}")


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--run-id", default="refactor-20261225-02")
    run(p.parse_args().run_id)
