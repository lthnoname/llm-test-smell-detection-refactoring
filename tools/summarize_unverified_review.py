"""Build a separate review of the 114 originally unverified refactoring cases."""
import csv
from collections import Counter
from pathlib import Path

from run_refactoring_study import STUDY

PLAN = STUDY / "refactor-20261225-02"
OUT = PLAN / "unverified-review"
VER = PLAN / "verification"
DIAGNOSTICS = {
    "S01": ("diagnostic-S01-identity", "isolated PostgreSQL"),
    "S02": ("diagnostic-S02-local-rates", "local HTTP fixture"),
    "S03": ("diagnostic-S03-postgres", "isolated PostgreSQL"),
    "S06": ("diagnostic-S06-skip-format", "format validation skipped"),
    "S09": ("diagnostic-S09-cache-fixture", "mock CacheManager fixture"),
}


def read(path):
    if not path.is_file():
        return []
    with path.open(encoding="utf-8-sig", newline="") as f:
        return list(csv.DictReader(f))


def write(path, rows):
    if not rows:
        return
    with path.open("w", encoding="utf-8", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=list(rows[0]))
        writer.writeheader()
        writer.writerows(rows)


def key(row):
    return row["strategy"], row["case_id"]


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    original = [r for r in read(PLAN / "final-evaluation/case-outcomes.csv")
                if r["behavior"] == "UNVERIFIED"]
    assert len(original) == 114 and len({key(r) for r in original}) == 114
    write(OUT / "original-114.csv", original)
    diagnostic = {}
    for tag, scope in DIAGNOSTICS.values():
        for path in (VER / tag).glob("*.csv"):
            for row in read(path):
                diagnostic[key(row)] = (row, tag, scope)
    for path in (VER / "diagnostic-S01-g11-v2").glob("*.csv"):
        for row in read(path):
            diagnostic[key(row)] = (row, "diagnostic-S01-g11-v2", "isolated PostgreSQL and synthetic archive")
    supplemental = {key(r): (r, "original supplemental-results.csv")
                    for r in read(PLAN / "supplemental-results.csv")}
    for tag in ("supplemental-S03-postgres", "supplemental-S09-cache-fixture",
                "supplemental-S03-blog", "supplemental-S03-blog-v2"):
        for path in (VER / tag).glob("*.csv"):
            for row in read(path):
                old = supplemental.get(key(row), ({}, ""))[0]
                if tag.startswith("supplemental-S03-blog"):
                    old = dict(old, candidate="supplemental-corrections/zero-shot/S03-072/BlogIT.java")
                supplemental[key(row)] = (dict(old, **row), tag)
    original_supplemental = {key(r): r for r in read(PLAN / "supplemental-results.csv")}
    supplemental_rows = []
    for k, (s, tag) in supplemental.items():
        old = original_supplemental.get(k, {})
        supplemental_rows.append(dict(strategy=k[0], project=s["project"], case_id=k[1],
            candidate=s.get("candidate", ""), original_baseline=old.get("baseline", ""),
            original_refactored=old.get("refactored", ""), review_baseline=s.get("baseline", ""),
            review_refactored=s.get("refactored", ""), verification=tag))
    write(OUT / "supplemental-review.csv", supplemental_rows)
    formatted = {key(r): r for r in read(VER / "supplemental-S06-formatted-all/verification.csv")}
    rows = []
    for r in original:
        k = key(r)
        d, tag, scope = diagnostic.get(k, ({}, "", ""))
        s, st = supplemental.get(k, ({}, ""))
        f = formatted.get(k, {})
        db, dt = d.get("baseline", ""), d.get("refactored", "")
        if db == dt == "PASS":
            conclusion = "DIAGNOSTIC_PAIRED_PASS"
        elif db or dt:
            conclusion = "DIAGNOSTIC_" + (dt or db)
        else:
            conclusion = "DIAGNOSTIC_PENDING"
        rows.append(dict(strategy=k[0], project=r["project"], case_id=k[1],
                         smell=r["smell"], original_baseline=r["baseline_test"],
                         original_refactored=r["refactored_test"],
                         diagnostic_tag=tag, diagnostic_scope=scope,
                         diagnostic_baseline=db, diagnostic_refactored=dt,
                         diagnostic_baseline_tests=d.get("baseline_tests", ""),
                         diagnostic_refactored_tests=d.get("refactored_tests", ""),
                         diagnostic_conclusion=conclusion,
                         formatted_S06_baseline=f.get("baseline", ""),
                         formatted_S06_refactored=f.get("refactored", ""),
                         supplemental_reference=st, supplemental_candidate=s.get("candidate", ""),
                         supplemental_baseline=s.get("baseline", ""),
                         supplemental_refactored=s.get("refactored", "")))
    write(OUT / "review-114.csv", rows)
    print("Reviewed", len(rows), "originally unverified cases")
    print("Diagnostic:", dict(Counter(r["diagnostic_conclusion"] for r in rows)))
    print("Supplemental paired pass:", sum(r["supplemental_baseline"] == r["supplemental_refactored"] == "PASS" for r in rows))


if __name__ == "__main__":
    main()
