"""Create separate candidates for self-referential constants using original edit evidence."""
import difflib
import json
import re
from collections import defaultdict

import run_refactoring_edits as study

TOKEN = re.compile(r'"(?:\\.|[^"\\])*"|\b\d+(?:\.\d+)?[LlFfDd]?\b|\b[A-Za-z_$][\w$]*\b|[^\s]')
SELF = re.compile(r"(private static final\s+(\w+)\s+([A-Z_][A-Z_0-9]*)\s*=\s*)\3(\s*;)")
NUMBER = re.compile(r"\d+(?:\.\d+)?[LlFfDd]?")


def inferred_values(edits):
    values = defaultdict(set)
    for edit in edits:
        a, b = TOKEN.findall(edit["old_text"]), TOKEN.findall(edit["new_text"])
        for op, i, j, k, l in difflib.SequenceMatcher(None, a, b, autojunk=False).get_opcodes():
            if op != "replace" or l - k != 1 or not re.fullmatch(r"[A-Z_][A-Z_0-9]*", b[k]):
                continue
            old = "".join(a[i:j])
            if NUMBER.fullmatch(old) or re.fullmatch(r"Duration\.of(?:Minutes|Seconds|Hours)\(\d+\)", old):
                values[b[k]].add(old)
    return values


def run():
    plan = study.base.STUDY / study.RUN
    cases = {c["case_id"]: c for c in study.base.read_csv(plan / "case-manifest.csv")}
    dest = plan / "supplemental-corrections"
    created, unresolved = 0, 0
    for strategy in study.base.STRATEGIES:
        for sid in study.base.REPOS:
            root = study.base.ROOT / f"results/{strategy}/{sid}/refactoring/runs/{study.RUN}"
            for response in (root / "batches").glob("*/response.json"):
                for item in json.loads(response.read_text(encoding="utf-8-sig"))["cases"]:
                    case = cases[item["case_id"]]
                    path = study.base.refactored_path(root, case)
                    raw = path.read_text(encoding="utf-8-sig")
                    matches = list(SELF.finditer(raw))
                    if not matches:
                        continue
                    values = inferred_values(item["edits"])
                    changes = []
                    def replace(match):
                        nonlocal unresolved
                        typ, name = match.group(2), match.group(3)
                        candidates = values.get(name, set())
                        if len(candidates) != 1:
                            unresolved += 1
                            return match.group(0)
                        value = next(iter(candidates))
                        if typ == "Duration" and not value.startswith("Duration."):
                            unresolved += 1
                            return match.group(0)
                        if typ != "Duration" and not NUMBER.fullmatch(value):
                            unresolved += 1
                            return match.group(0)
                        changes.append(f"{name}: {value}")
                        return match.group(1) + value + match.group(4)
                    fixed = SELF.sub(replace, raw)
                    if not changes:
                        continue
                    folder = dest / strategy / case["case_id"]
                    folder.mkdir(parents=True, exist_ok=True)
                    (folder / path.name).write_text(fixed, encoding="utf-8", newline="\n")
                    (folder / "change-from-llm.diff").write_text("".join(difflib.unified_diff(
                        raw.splitlines(True), fixed.splitlines(True), fromfile="llm", tofile="supplemental")), encoding="utf-8")
                    (folder / "reason.txt").write_text("Self-referential initializers corrected using literals in the original edit pairs. "
                        "Candidate requires verification.\n" + "\n".join(changes) + "\n", encoding="utf-8")
                    created += 1
    print(f"Supplemental candidates: {created}; unresolved initializers: {unresolved}")


if __name__ == "__main__":
    run()
