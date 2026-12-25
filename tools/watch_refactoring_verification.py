"""Verify completed projects, with bounded build concurrency."""
import argparse
import json
import subprocess
import sys
import time
from concurrent.futures import ThreadPoolExecutor

from run_refactoring_study import ROOT, STUDY, REPOS, STRATEGIES, read_csv


def verify_project(run_id, sid, java17, timeout):
    plan = STUDY / run_id
    logs = plan / "verification-watch"
    tag = f"all-{sid}"
    cmd = [sys.executable, "-B", str(ROOT / "tools/verify_refactoring_study.py"),
           "--run-id", run_id, "--projects", sid, "--strategies", *STRATEGIES,
           "--tag", tag, "--timeout", str(timeout)]
    if java17:
        cmd.extend(["--java17", java17])
    print(f"Verifying {tag}", flush=True)
    with (logs / f"{tag}.log").open("wb") as out:
        p = subprocess.run(cmd, stdout=out, stderr=subprocess.STDOUT, cwd=ROOT)
    (logs / f"{tag}.done").write_text(f"exit_code={p.returncode}\n", encoding="utf-8")
    print(f"Verification {tag} exit={p.returncode}", flush=True)
    return p.returncode


def ready(run_id, sid, cases):
    selected = {c["case_id"] for c in cases if c["project"] == sid}
    for strategy in STRATEGIES:
        root = ROOT / f"results/{strategy}/{sid}/refactoring/runs/{run_id}"
        completed = set()
        for status in (root / "batches").glob("*/status.json"):
            try:
                meta = json.loads(status.read_text(encoding="utf-8"))
                if meta["status"] == "complete":
                    completed.update(meta["case_ids"])
            except (OSError, ValueError, KeyError):
                pass
        if not selected or not selected <= completed:
            return False
    return True


def watch(run_id, java17, timeout, workers, external):
    plan = STUDY / run_id
    cases = read_csv(plan / "case-manifest.csv")
    logs = plan / "verification-watch"
    logs.mkdir(exist_ok=True)
    running = {}
    attempted = set()
    with ThreadPoolExecutor(max_workers=workers) as pool:
        while len(attempted) < len(REPOS) or running:
            for sid, future in list(running.items()):
                if future.done():
                    future.result()
                    del running[sid]
            external_active = 0
            for sid in external:
                if (plan / f"verification/all-{sid}/verification.csv").exists():
                    attempted.add(sid)
                elif sid not in attempted:
                    external_active += 1
            for sid in REPOS:
                if sid in attempted or sid in running:
                    continue
                if (plan / f"verification/all-{sid}/verification.csv").exists() or (logs / f"all-{sid}.done").exists():
                    attempted.add(sid)
                    continue
                if sid in external or len(running) + external_active >= workers:
                    continue
                if ready(run_id, sid, cases):
                    attempted.add(sid)
                    running[sid] = pool.submit(verify_project, run_id, sid, java17, timeout)
            if not running and len(attempted) == len(REPOS):
                break
            if not running and (plan / "generation-finished.txt").exists() and not external_active:
                print("Some projects have incomplete generation.", flush=True)
                break
            time.sleep(10)


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--run-id", default="refactor-20261225-02")
    p.add_argument("--java17")
    p.add_argument("--timeout", type=int, default=240)
    p.add_argument("--workers", type=int, default=2)
    p.add_argument("--external", nargs="*", choices=list(REPOS), default=[])
    a = p.parse_args()
    watch(a.run_id, a.java17, a.timeout, a.workers, a.external)
