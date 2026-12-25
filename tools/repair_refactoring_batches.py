"""Recover valid cases from failed batches and retry remaining cases individually."""
import argparse
import difflib
import json
import shutil
import subprocess
import tempfile
import re
from copy import deepcopy
from concurrent.futures import ThreadPoolExecutor, as_completed
from pathlib import Path

import run_refactoring_study as base
import run_refactoring_edits as study


def valid(item, source, case):
    if item.get("case_id") != case["case_id"]:
        return False
    try:
        study.apply_edits(source, item, case)
        return True
    except (KeyError, ValueError):
        return False


def normalize_repeated_diagnostics(item, source):
    """Anchor ambiguous diagnostic-only edits to the first remaining occurrence."""
    item = deepcopy(item)
    changes = 0
    for edit in item.get("edits", []):
        old, new = edit["old_text"], edit["new_text"]
        if old and source.count(old) > 1 and not edit["replace_all"] and old.startswith("assert") and old.endswith(");"):
            suffix = new[len(old) - 2:] if new.startswith(old[:-2]) else ""
            if re.fullmatch(r', "(?:[^"\\]|\\.)*"\);', suffix):
                pos = source.index(old)
                for width in (80, 160, 320, 640, 1280, len(source)):
                    prefix = source[max(0, pos - width):pos]
                    if source.count(prefix + old) == 1:
                        edit["old_text"] = prefix + old
                        edit["new_text"] = prefix + new
                        old, new = edit["old_text"], edit["new_text"]
                        changes += 1
                        break
        count = source.count(old) if old else 0
        if count:
            source = source.replace(old, new, -1 if edit["replace_all"] else 1)
    return item, changes


def read_items(path):
    try:
        return json.loads(path.read_text(encoding="utf-8-sig"))["cases"]
    except (OSError, ValueError, KeyError):
        return []


def retry_case(plan, folder, case, source, timeout):
    codex = shutil.which("codex")
    prompt = study.prompt_for(folder["strategy"], [(case, source)])
    folder = folder["path"] / "recovery" / case["case_id"]
    folder.mkdir(parents=True, exist_ok=True)
    cmd = [codex, "exec", "--no-subagents", "--no-read-memories", "--ephemeral", "--sandbox", "read-only",
           "--skip-git-repo-check", "--model", study.MODEL, "--config",
           f'model_reasoning_effort="{study.EFFORT}"', "--output-schema", str(plan / "response-schema.json"), "--json"]
    error = ""
    for number in range(1, 5):
        dest = folder / f"{number:02d}"
        if dest.exists():
            items = read_items(dest / "response.json")
            if items:
                item, _ = normalize_repeated_diagnostics(items[0], source)
                if valid(item, source, case):
                    return item
            continue
        dest.mkdir()
        ptext = prompt + ("\nPrevious validation error: " + error if error else "")
        (dest / "prompt.txt").write_text(ptext, encoding="utf-8")
        response = dest / "response.json"
        try:
            with tempfile.TemporaryDirectory(prefix="refactor-recovery-") as cwd, \
                 (dest / "events.jsonl").open("wb") as out, (dest / "stderr.log").open("wb") as err:
                proc = subprocess.run(cmd + ["--output-last-message", str(response), "-"], input=ptext.encode("utf-8"),
                                      cwd=cwd, stdout=out, stderr=err, timeout=timeout)
            items = read_items(response)
            if proc.returncode == 0 and items:
                item, _ = normalize_repeated_diagnostics(items[0], source)
                if valid(item, source, case):
                    return item
            error = "An old_text did not exactly match a unique source substring. Use smaller exact anchors."
        except subprocess.TimeoutExpired:
            error = "Previous attempt timed out."
    return None


def recover_batch(plan, strategy, sid, index, batch, timeout):
    root = base.ROOT / f"results/{strategy}/{sid}/refactoring/runs/{study.RUN}"
    folder = root / "batches" / f"{index:03d}"
    status = folder / "status.json"
    if status.exists() and json.loads(status.read_text(encoding="utf-8"))["status"] == "complete":
        return True
    print(f"Recovering {strategy} {sid} batch {index}", flush=True)
    found, normalizations = {}, {}
    for response in sorted((folder / "attempts").glob("*/response.json")):
        items = {i.get("case_id"): i for i in read_items(response)}
        for c, source in batch:
            item, changes = normalize_repeated_diagnostics(items.get(c["case_id"], {}), source)
            if c["case_id"] not in found and valid(item, source, c):
                if changes:
                    normalizations[c["case_id"]] = changes
                found[c["case_id"]] = item
    for c, source in batch:
        if c["case_id"] not in found:
            item = retry_case(plan, {"path": folder, "strategy": strategy}, c, source, timeout)
            if item:
                found[c["case_id"]] = item
    if len(found) != len(batch):
        print(f"Still incomplete: {strategy} {sid} batch {index}", flush=True)
        return False
    items = [found[c["case_id"]] for c, _ in batch]
    for (c, source), item in zip(batch, items):
        result = study.apply_edits(source, item, c)
        target = base.refactored_path(root, c)
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(result, encoding="utf-8", newline="\n")
        diff = "".join(difflib.unified_diff(source.splitlines(keepends=True),
            result.splitlines(keepends=True), fromfile="original", tofile="refactored"))
        (root / "refactored" / c["case_id"] / "change.diff").write_text(diff, encoding="utf-8")
    base.write_json(folder / "response.json", {"cases": items})
    base.write_json(status, dict(status="complete", strategy=strategy, project=sid,
        run_id=study.RUN, model=study.MODEL, reasoning_effort=study.EFFORT,
        recovered=True, repeated_diagnostic_normalizations=normalizations,
        case_ids=[c["case_id"] for c, _ in batch]))
    return True


def recover(timeout, workers=4, failed_only=False):
    plan = base.STUDY / study.RUN
    cases = base.read_csv(plan / "case-manifest.csv")
    jobs = []
    for strategy in base.STRATEGIES:
        for sid in base.REPOS:
            selected = [c for c in cases if c["project"] == sid]
            for index, batch in enumerate(base.batches(selected, plan), 1):
                status = base.ROOT / f"results/{strategy}/{sid}/refactoring/runs/{study.RUN}/batches/{index:03d}/status.json"
                if failed_only and not status.exists():
                    continue
                if not status.exists() or json.loads(status.read_text(encoding="utf-8"))["status"] != "complete":
                    jobs.append((plan, strategy, sid, index, batch, timeout))
    failed = 0
    with ThreadPoolExecutor(max_workers=workers) as pool:
        for future in as_completed([pool.submit(recover_batch, *j) for j in jobs]):
            try:
                failed += not future.result()
            except Exception as exc:
                failed += 1
                print(f"Recovery error: {exc}", flush=True)
    print(f"Recovery finished: {len(jobs)} batches, {failed} incomplete", flush=True)


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--timeout", type=int, default=300)
    p.add_argument("--workers", type=int, default=4)
    p.add_argument("--failed-only", action="store_true")
    a = p.parse_args()
    recover(a.timeout, a.workers, a.failed_only)
