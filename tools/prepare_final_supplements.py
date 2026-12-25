"""Prepare two additional, explicitly scoped fixes for compiler errors."""
import difflib
from pathlib import Path

from run_refactoring_study import ROOT, STUDY, read_csv

PLAN = STUDY / "refactor-20261225-02"


def main():
    rows = {(r["strategy"], r["case_id"]): r for r in read_csv(PLAN / "generation-results.csv")}
    amounts = dict(SALARY_AMOUNT="20_000", GROCERY_AMOUNT="1_000", VACATION_AMOUNT="2_000",
                   SAVING_STATISTIC="400_000", EXPENSES_STATISTIC="3_000")
    for key in (("zero-shot", "S02-064"), ("few-shot", "S03-087")):
        source = ROOT / rows[key]["source"]
        original = source.read_text(encoding="utf-8-sig")
        fixed = original
        if key[1] == "S02-064":
            for name, value in amounts.items():
                old = f"BigDecimal {name} = {name};"
                if fixed.count(old) != 1:
                    raise ValueError(old)
                fixed = fixed.replace(old, f"BigDecimal {name} = new BigDecimal({value});")
            reason = "Restore BigDecimal literals from the original LLM edit diff."
        else:
            old = "WORK_DURATION_SECONDSL"
            if fixed.count(old) != 1:
                raise ValueError(old)
            fixed = fixed.replace(old, "((long) WORK_DURATION_SECONDS)")
            reason = "Correct an invalid L suffix on the int constant while preserving the long value."
        dest = PLAN / "supplemental-corrections" / key[0] / key[1]
        dest.mkdir(parents=True, exist_ok=True)
        (dest / source.name).write_text(fixed, encoding="utf-8", newline="\n")
        (dest / "change-from-llm.diff").write_text("".join(difflib.unified_diff(
            original.splitlines(True), fixed.splitlines(True), fromfile="llm", tofile="supplemental")),
            encoding="utf-8")
        (dest / "reason.txt").write_text(reason + "\n", encoding="utf-8")
        print(f"Prepared {key}")


if __name__ == "__main__":
    main()
