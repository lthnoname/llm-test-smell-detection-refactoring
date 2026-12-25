"""Archive effective retry prompts and recovery inputs for the published run."""
import csv
import hashlib
import json
from pathlib import Path
import shutil

from run_refactoring_study import ROOT, STUDY, STRATEGIES


def normalized_hash(path):
    return hashlib.sha256(path.read_bytes().replace(b"\r\n", b"\n")).hexdigest()


def main():
    out = STUDY / "refactor-20261225-02"
    records = []
    for strategy in STRATEGIES:
        for status in sorted((ROOT / "results" / strategy).glob(
                "S*/refactoring/runs/refactor-20261225-02/batches/*/status.json")):
            data = json.loads(status.read_text(encoding="utf-8"))
            folder = status.parent
            project = data["project"]
            expected = data.get("prompt_sha256", "")
            root_hash = normalized_hash(folder / "prompt.txt")
            archive = out / "batch-provenance" / strategy / project / folder.name
            effective = "batch root"
            if data.get("recovered"):
                effective = "recovered from archived inputs"
                candidates = list((folder / "attempts").glob("*/*"))
                candidates += list((folder / "recovery").glob("*/*/*"))
                for src in candidates:
                    if src.name not in ("prompt.txt", "response.json"):
                        continue
                    dest = archive / src.relative_to(folder)
                    dest.parent.mkdir(parents=True, exist_ok=True)
                    shutil.copyfile(src, dest)
            elif expected and expected != root_hash:
                matches = [p for p in (folder / "attempts").glob("*/prompt.txt")
                           if normalized_hash(p) == expected]
                if not matches:
                    raise ValueError(f"Missing effective prompt: {status}")
                effective = str((archive / "effective-prompt.txt").relative_to(ROOT)).replace("\\", "/")
                archive.mkdir(parents=True, exist_ok=True)
                shutil.copyfile(matches[-1], archive / "effective-prompt.txt")
            records.append(dict(strategy=strategy, project=project, batch=folder.name,
                recovered=bool(data.get("recovered")), root_prompt_sha256_lf=root_hash,
                status_prompt_sha256=expected, effective_prompt_or_method=effective,
                final_response_sha256_lf=normalized_hash(folder / "response.json")))
    with (out / "batch-prompt-provenance.csv").open("w", encoding="utf-8", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=list(records[0]))
        writer.writeheader()
        writer.writerows(records)
    print("Recorded", len(records), "batches")


if __name__ == "__main__":
    main()
