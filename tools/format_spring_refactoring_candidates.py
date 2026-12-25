"""Format S06 candidates in a disposable checkout using the project's formatter."""
import difflib
import json
import shutil
import subprocess
import tempfile
from collections import defaultdict
from pathlib import Path

import run_refactoring_edits as study


def run():
    base = study.base
    plan = base.STUDY / study.RUN
    cases = [c for c in base.read_csv(plan / "case-manifest.csv") if c["project"] == "S06"]
    logdir = plan / "supplemental-format-logs"
    logdir.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="format-refactor-") as tmp:
        checkout = Path(tmp) / "checkout"
        subprocess.run(["git", "clone", "--shared", "--no-checkout", "--quiet",
                        str(base.CORPUS / base.REPOS["S06"]), str(checkout)], check=True)
        subprocess.run(["git", "-C", str(checkout), "checkout", "--quiet", "--detach", cases[0]["revision"]], check=True)
        original = {c["source_path"]: (checkout / c["source_path"]).read_bytes() for c in cases}
        by_file = defaultdict(list)
        for c in cases:
            by_file[c["source_path"]].append(c)
        for strategy in base.STRATEGIES:
            for round_index in range(max(map(len, by_file.values()))):
                current = [v[round_index] for v in by_file.values() if len(v) > round_index]
                raw = {}
                try:
                    for c in current:
                        root = base.ROOT / f"results/{strategy}/S06/refactoring/runs/{study.RUN}"
                        raw[c["case_id"]] = base.refactored_path(root, c).read_text(encoding="utf-8-sig")
                        (checkout / c["source_path"]).write_text(raw[c["case_id"]], encoding="utf-8", newline="\n")
                    log = logdir / f"{strategy}-{round_index + 1:02}.log"
                    cmd = [shutil.which("mvn"), "-s", str(base.ROOT / "tools/maven-central-settings.xml"),
                           "-q", "spring-javaformat:apply"]
                    with log.open("wb") as out:
                        p = subprocess.run(cmd, cwd=checkout, stdout=out, stderr=subprocess.STDOUT, timeout=240)
                    if p.returncode:
                        print(f"Formatter failed: {log}", flush=True)
                        continue
                    for c in current:
                        formatted = (checkout / c["source_path"]).read_text(encoding="utf-8-sig")
                        before = raw[c["case_id"]]
                        if formatted == before:
                            continue
                        dest = plan / "supplemental-corrections" / strategy / c["case_id"]
                        dest.mkdir(parents=True, exist_ok=True)
                        (dest / Path(c["source_path"]).name).write_text(formatted, encoding="utf-8", newline="\n")
                        (dest / "change-from-llm.diff").write_text("".join(difflib.unified_diff(
                            before.splitlines(True), formatted.splitlines(True), fromfile="llm", tofile="formatted")),
                            encoding="utf-8")
                        (dest / "reason.txt").write_text("Formatted with the project's spring-javaformat:apply in a disposable checkout. "
                            "Original LLM output remains unchanged.\n", encoding="utf-8")
                finally:
                    for c in current:
                        (checkout / c["source_path"]).write_bytes(original[c["source_path"]])
                print(f"Formatted {strategy} round {round_index + 1}", flush=True)


if __name__ == "__main__":
    run()
