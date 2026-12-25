"""Run LLM refactoring as exact source edits, retaining full Java files and attempts."""
import argparse
import difflib
import json
import shutil
import subprocess
import tempfile
from concurrent.futures import ThreadPoolExecutor, as_completed
from datetime import datetime, timezone
from pathlib import Path

import run_refactoring_study as base

RUN = "refactor-20261225-02"
MODEL = "gpt-6-luna"
EFFORT = "high"
EDIT_RULES = """Return only exact text edits for each case, in order. Each old_text must be
an exact, nonempty, contiguous substring of the original source or the result of
the preceding edits. Include enough context to make it unique, or set replace_all
only when every occurrence should change identically. new_text is the replacement.
Use an empty edits array for unchanged cases. Never return a whole file when a
small edit suffices. Preserve behavior and test coverage. Do not use tools."""


def schema():
    string = {"type": "string"}
    edit = {"type": "object", "additionalProperties": False,
            "required": ["old_text", "new_text", "replace_all"],
            "properties": {"old_text": string, "new_text": string, "replace_all": {"type": "boolean"}}}
    case = {"type": "object", "additionalProperties": False,
            "required": ["case_id", "status", "edits", "summary"],
            "properties": {"case_id": string, "status": {"type": "string", "enum": ["refactored", "unchanged"]},
                           "edits": {"type": "array", "items": edit}, "summary": string}}
    return {"type": "object", "additionalProperties": False, "required": ["cases"],
            "properties": {"cases": {"type": "array", "items": case}}}


def prepare():
    plan = base.STUDY / RUN
    if plan.exists():
        raise SystemExit(f"Plan exists: {plan}")
    old = base.STUDY / "refactor-20261225-01"
    plan.mkdir(parents=True)
    shutil.copy2(old / "case-manifest.csv", plan / "case-manifest.csv")
    shutil.copytree(old / "sources", plan / "sources")
    base.write_json(plan / "response-schema.json", schema())
    base.write_json(plan / "plan.json", dict(run_id=RUN, strategies=base.STRATEGIES,
        target_pairs=len(base.read_csv(plan / "case-manifest.csv")), model=MODEL, reasoning_effort=EFFORT,
        source_plan=old.name, labels="results/evaluation/labels.csv:reviewed_label (provisional)",
        method="Independent class-smell cases; exact edits applied to pinned originals",
        few_shot="Four fixed synthetic demonstrations in prompt",
        created_utc=datetime.now(timezone.utc).isoformat()))
    print(f"Prepared {plan}", flush=True)


def prompt_for(strategy, batch):
    # Replace the full-source response instruction in the shared prompt.
    common = base.COMMON.replace("Return the complete Java file for\neach case, with no Markdown fences.",
                                 "Return exact text edits for each case.")
    extra = base.EXAMPLES if strategy == "few-shot" else base.WORKFLOW if strategy == "structured" else ""
    parts = [f"Strategy: {strategy}", common, "Smell definitions\n" + base.DEFINITIONS, EDIT_RULES, extra,
             "Return cases in the supplied order. Each case has its own original source."]
    for c, source in batch:
        parts.append(f"BEGIN CASE {c['case_id']}\nTarget smell: {c['target_smell']}\n"
                     f"Class: {c['test_class']}\nJava source:\n{source}\nEND CASE {c['case_id']}")
    return "\n\n".join(parts)


def apply_edits(source, item, c):
    if item["status"] == "unchanged" and item["edits"]:
        raise ValueError(f"{c['case_id']}: unchanged with edits")
    if item["status"] == "refactored" and not item["edits"]:
        raise ValueError(f"{c['case_id']}: refactored without edits")
    for edit in item["edits"]:
        old, new = edit["old_text"], edit["new_text"]
        count = source.count(old) if old else 0
        if not count or (count != 1 and not edit["replace_all"]):
            raise ValueError(f"{c['case_id']}: old_text matched {count} times")
        source = source.replace(old, new, -1 if edit["replace_all"] else 1)
    if f"class {c['test_class']}" not in source:
        raise ValueError(f"{c['case_id']}: missing target class")
    return source


def run_batch(plan, strategy, sid, index, batch, timeout):
    dest = base.ROOT / f"results/{strategy}/{sid}/refactoring/runs/{RUN}"
    folder = dest / "batches" / f"{index:03d}"
    folder.mkdir(parents=True, exist_ok=True)
    status_path = folder / "status.json"
    if status_path.exists() and json.loads(status_path.read_text(encoding="utf-8"))["status"] == "complete":
        return True
    prompt = prompt_for(strategy, batch)
    (folder / "prompt.txt").write_text(prompt, encoding="utf-8")
    codex = shutil.which("codex")
    if not codex:
        raise RuntimeError("Codex CLI unavailable")
    cmd = [codex, "exec", "--no-subagents", "--no-read-memories", "--ephemeral", "--sandbox", "read-only",
           "--skip-git-repo-check", "--model", MODEL, "--config", f'model_reasoning_effort="{EFFORT}"',
           "--output-schema", str(plan / "response-schema.json"), "--json"]
    error = None
    for attempt in range(1, 4):
        adir = folder / "attempts" / f"{attempt:02d}"
        if adir.exists():
            continue
        adir.mkdir(parents=True)
        attempt_prompt = prompt if not error else prompt + "\nPrevious attempt validation error: " + error + "\nReturn a corrected response."
        (adir / "prompt.txt").write_text(attempt_prompt, encoding="utf-8")
        response = adir / "response.json"
        with tempfile.TemporaryDirectory(prefix="refactor-codex-") as cwd:
            try:
                with (adir / "events.jsonl").open("wb") as out, (adir / "stderr.log").open("wb") as err:
                    p = subprocess.run(cmd + ["--output-last-message", str(response), "-"],
                        input=attempt_prompt.encode("utf-8"), stdout=out, stderr=err, cwd=cwd, timeout=timeout)
                if p.returncode or not response.is_file():
                    raise ValueError(f"Codex exit {p.returncode}; inspect stderr.log")
                items = json.loads(response.read_text(encoding="utf-8-sig"))["cases"]
                if [i["case_id"] for i in items] != [c["case_id"] for c, _ in batch]:
                    raise ValueError("Case IDs or order differ")
                outputs = [(c, src, apply_edits(src, item, c)) for (c, src), item in zip(batch, items)]
                for c, src, result in outputs:
                    target = base.refactored_path(dest, c)
                    target.parent.mkdir(parents=True, exist_ok=True)
                    target.write_text(result, encoding="utf-8", newline="\n")
                    diff = "".join(difflib.unified_diff(src.splitlines(keepends=True),
                        result.splitlines(keepends=True), fromfile="original", tofile="refactored"))
                    (dest / "refactored" / c["case_id"] / "change.diff").write_text(diff, encoding="utf-8")
                shutil.copy2(response, folder / "response.json")
                base.write_json(status_path, dict(status="complete", strategy=strategy, project=sid, run_id=RUN,
                    model=MODEL, reasoning_effort=EFFORT, attempt=attempt,
                    prompt_sha256=base.digest(attempt_prompt.encode("utf-8")), case_ids=[c["case_id"] for c, _ in batch]))
                print(f"Complete {strategy} {sid} batch {index}: {len(batch)} cases", flush=True)
                return True
            except (ValueError, KeyError, subprocess.TimeoutExpired) as exc:
                error = str(exc)
                print(f"Retry {strategy} {sid} batch {index} attempt {attempt}: {error}", flush=True)
    base.write_json(status_path, dict(status="failed", error=error, strategy=strategy, project=sid,
        run_id=RUN, model=MODEL, case_ids=[c["case_id"] for c, _ in batch]))
    return False


def run(workers, limit, timeout):
    plan = base.STUDY / RUN
    cases = base.read_csv(plan / "case-manifest.csv")
    jobs = []
    for strategy in base.STRATEGIES:
        for sid in base.REPOS:
            selected = [c for c in cases if c["project"] == sid]
            for index, batch in enumerate(base.batches(selected, plan), 1):
                status = base.ROOT / f"results/{strategy}/{sid}/refactoring/runs/{RUN}/batches/{index:03d}/status.json"
                if status.exists() and json.loads(status.read_text(encoding="utf-8"))["status"] == "complete":
                    continue
                jobs.append((plan, strategy, sid, index, batch, timeout))
    if limit:
        jobs = jobs[:limit]
    failed = 0
    with ThreadPoolExecutor(max_workers=workers) as pool:
        futures = [pool.submit(run_batch, *job) for job in jobs]
        for f in as_completed(futures):
            try:
                failed += not f.result()
            except Exception as exc:
                failed += 1
                print(f"Batch error: {exc}", flush=True)
    print(f"Finished {len(jobs)} batches, {failed} failed", flush=True)
    if failed:
        raise SystemExit(1)


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("action", choices=["prepare", "run"])
    p.add_argument("--workers", type=int, default=4)
    p.add_argument("--limit", type=int, default=0)
    p.add_argument("--timeout", type=int, default=300)
    args = p.parse_args()
    prepare() if args.action == "prepare" else run(args.workers, args.limit, args.timeout)
