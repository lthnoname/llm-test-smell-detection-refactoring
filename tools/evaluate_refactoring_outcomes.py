"""Evaluate target-smell signals and behavioral evidence for saved LLM candidates."""
import csv
import re
from collections import Counter
from pathlib import Path

from tree_sitter import Language, Parser
import tree_sitter_java

from run_refactoring_study import ROOT, STUDY, STRATEGIES, REPOS, SMELLS, read_csv
from source_only_smell_review import inspect

PLAN = STUDY / "refactor-20261225-02"
OUT = PLAN / "final-evaluation"


def write(name, rows):
    with (OUT / name).open("w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=list(rows[0]))
        w.writeheader()
        w.writerows(rows)


def totals(result):
    methods = result["test_methods"]
    return (len(methods), sum(a["checks"] for m in methods for a in m["assertions"]))


def main():
    OUT.mkdir(exist_ok=True)
    parser = Parser(Language(tree_sitter_java.language()))
    manifest = {r["case_id"]: r for r in read_csv(PLAN / "case-manifest.csv")}
    proposed = {(r["project"], r["test_class"], r["smell"]): r["label"] for r in
                read_csv(ROOT / "results/source-only-review/proposed-labels.csv")}
    detector = {(r["strategy"], r["case_id"]): r for r in
                read_csv(PLAN / "detector/target-smell-comparison.csv")}
    cache, rows = {}, []
    for r in read_csv(PLAN / "audit-results.csv"):
        case = manifest[r["case_id"]]
        key = case["project"], case["source_path"]
        if key not in cache:
            source = (PLAN / "sources" / key[0] / key[1]).read_bytes()
            cache[key] = source, inspect(source, parser)
        old_bytes, before = cache[key]
        new_bytes = (ROOT / r["source"]).read_bytes()
        after = inspect(new_bytes, parser)
        smell = r["target_smell"]
        reference = proposed[case["project"], case["test_class"], smell]
        b, a = before["labels"][smell], after["labels"][smell]
        if reference != "1" or b != "1":
            removal = "UNDETERMINED_BASELINE"
        elif a == "REVIEW":
            removal = "UNDETERMINED_AFTER"
        elif a == "0":
            removal = "CANDIDATE_REMOVED"
        else:
            removal = "STILL_DETECTED"
        old_tests, old_checks = totals(before)
        new_tests, new_checks = totals(after)
        flags = []
        if new_tests < old_tests:
            flags.append("fewer_test_methods")
        if new_checks < old_checks:
            flags.append("fewer_assertion_checks")
        disabled = rb"@(?:Disabled|Ignore)\b|\bassume\w*\s*\("
        if len(re.findall(disabled, new_bytes)) > len(re.findall(disabled, old_bytes)):
            flags.append("more_disabled_or_assumptions")
        introduced = [s for s in SMELLS if s != smell and before["labels"][s] == "0"
                      and after["labels"][s] == "1"]
        if introduced:
            flags.append("possible_new_smell")
        if r["baseline_tests"].isdigit() and r["refactored_tests"].isdigit() and \
                int(r["refactored_tests"]) < int(r["baseline_tests"]):
            flags.append("fewer_executed_tests")
        paired = r["baseline_test"] == r["refactored_test"] == "PASS"
        behavior = ("PAIRED_PASS" if paired else
                    "REGRESSION_CANDIDATE" if r["baseline_test"] == "PASS" and
                    r["refactored_test"] in {"FAIL", "COMPILE_FAIL"} else "UNVERIFIED")
        d = detector.get((r["strategy"], r["case_id"]), {})
        rows.append(dict(strategy=r["strategy"], project=r["project"], case_id=r["case_id"],
                         smell=smell, generation=r["generation"], proposed_reference=reference,
                         source_before=b, source_after=a, removal_signal=removal,
                         detector_before=d.get("baseline_count", ""), detector_after=d.get("after_count", ""),
                         detector_absent=d.get("detector_target_absent", "UNDETERMINED"),
                         baseline_test=r["baseline_test"], refactored_test=r["refactored_test"],
                         behavior=behavior, baseline_tests=r["baseline_tests"],
                         refactored_tests=r["refactored_tests"], methods_before=old_tests,
                         methods_after=new_tests, checks_before=old_checks, checks_after=new_checks,
                         possible_new_smells="|".join(introduced), review_flags="|".join(flags),
                         source=r["source"]))
    write("case-outcomes.csv", rows)
    statuses = Counter((r["strategy"], r["project"], r["baseline_test"], r["refactored_test"]) for r in rows)
    write("verification-status.csv", [dict(strategy=s, project=p, baseline=b, refactored=a, cases=n)
                                      for (s, p, b, a), n in sorted(statuses.items())])
    queue = [r for r in rows if r["behavior"] != "PAIRED_PASS" or
             r["review_flags"] or r["removal_signal"].startswith("UNDETERMINED")]
    write("review-queue.csv", queue)
    summary = []
    for strategy in STRATEGIES:
        for project in [*REPOS, "ALL"]:
            for smell in [*SMELLS, "ALL"]:
                group = [r for r in rows if r["strategy"] == strategy and
                         (project == "ALL" or r["project"] == project) and
                         (smell == "ALL" or r["smell"] == smell)]
                if not group:
                    continue
                removal = Counter(r["removal_signal"] for r in group)
                behavior = Counter(r["behavior"] for r in group)
                evaluable = removal["CANDIDATE_REMOVED"] + removal["STILL_DETECTED"]
                summary.append(dict(strategy=strategy, project=project, smell=smell, cases=len(group),
                    changed=sum(r["generation"] == "refactored" for r in group),
                    removal_evaluable=evaluable, candidate_removed=removal["CANDIDATE_REMOVED"],
                    still_detected=removal["STILL_DETECTED"], undetermined=len(group)-evaluable,
                    paired_pass=behavior["PAIRED_PASS"], regression_candidate=behavior["REGRESSION_CANDIDATE"],
                    behavior_unverified=behavior["UNVERIFIED"],
                    paired_pass_and_candidate_removed=sum(r["behavior"] == "PAIRED_PASS" and
                        r["removal_signal"] == "CANDIDATE_REMOVED" for r in group),
                    flagged=sum(bool(r["review_flags"]) for r in group)))
    write("summary.csv", summary)
    print(f"Evaluated {len(rows)} cases in {OUT}")


if __name__ == "__main__":
    main()
