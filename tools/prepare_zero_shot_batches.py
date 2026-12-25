"""Prepare zero-shot identification batches for the remaining study projects."""

import argparse
import csv
import hashlib
import json
import re
import subprocess
from datetime import datetime, timezone
from pathlib import Path

from prepare_s01_zero_shot_batch import MARKER, schema, section

ROOT = Path(__file__).resolve().parents[1]
CORPUS = ROOT.parent / "springboot-corpus"
TEMPLATE = ROOT / "results/zero-shot/S01/identification/prompt-template.txt"
PROJECTS = {
    "S02": ("piggymetrics", "Piggymetrics", "6bb2cf9ddbca980b664d3edbb6ff775d75369278", 25),
    "S03": ("pomodoro-tracker", "Pomodoro Tracker", "9437cd251a80701952e3e460d5528c2d0573e16b", 11),
    "S04": ("spring-boot-realworld-example-app", "Spring Boot Realworld Example App", "ee17e31aafe733d98c4853c8b9a74d7f2f6c924a", 20),
    "S05": ("spring-boot-starter-kit", "Spring Boot Starter Kit", "45891c8f24c79fff062e09941a0b96b1848ee632", 2),
    "S06": ("spring-petclinic", "Spring Petclinic", "3be767b4d6ebde5e331302c546d31a3e6884737c", 18),
    "S07": ("spring-petclinic-rest", "Spring Petclinic REST", "476026ae8bc519b197bc70d55f936b3c6449972d", 13),
    "S08": ("springboot-rest-api-demo", "Spring Boot REST API Demo", "6e1c9a70004cb3eb0f62cc677bacf7a5e93c7f0a", 6),
    "S09": ("SpringCart", "SpringCart", "37f209c9ad76fdb56161002b15621e7f117a5b69", 6),
}


def read_csv(path, delimiter=","):
    with path.open(encoding="utf-8-sig", newline="") as stream:
        return list(csv.DictReader(stream, delimiter=delimiter))


def digest(data):
    return hashlib.sha256(data).hexdigest()


def replace_section(template, title, body):
    header = f"{MARKER}\n{title}\n{MARKER}\n\n"
    pattern = re.escape(header) + r".*?(?=\n\n" + re.escape(MARKER) + r")"
    result, count = re.subn(pattern, lambda _: header + body.strip(), template, count=1, flags=re.S)
    if count != 1:
        raise ValueError(f"Missing template section {title}")
    return result


def write_project_readme(sid):
    path = ROOT / f"results/zero-shot/{sid}/README.md"
    if not path.exists():
        path.write_text(
            f"# Zero-shot {sid}\n\n"
            "`identification/prompt.txt` is the complete English batch prompt. "
            "The template, source manifest and preparation metadata are stored alongside it.\n\n"
            "The batch is prepared and has not been run. Regenerate with "
            f"`python tools/prepare_zero_shot_batches.py {sid} --force` from the repository root.\n",
            encoding="utf-8",
        )


def selected_sources(sid, repo, commit, expected_count):
    if sid in ("S02", "S03"):
        path = ROOT / f"results/tsdetect/{sid}/input-project-tests-target-smells.csv"
        with path.open(encoding="utf-8-sig", newline="") as stream:
            rows = list(csv.reader(stream))
        sources = [(Path(row[1]).relative_to(repo).as_posix(), None) for row in rows if row]
    else:
        rows = read_csv(ROOT / f"results/{sid}/ground-truth-manifest.csv")
        if any(row["revision"] != commit for row in rows):
            raise ValueError(f"{sid}: manifest revision mismatch")
        sources = [(row["source_path"].replace("\\", "/"), row["sha256"].lower()) for row in rows]
    names = {Path(path).stem for path, _ in sources}
    reviewed = {row["test_class"] for row in read_csv(ROOT / f"results/{sid}/tsdetect-review.csv")}
    jnose_dir = ROOT / f"results/jnose/{sid}"
    if sid == "S02":
        jnose_file = jnose_dir / "S02-JNose-result-by-class-clean.csv"
    else:
        jnose_file = next(jnose_dir.glob("*verified.csv"))
    jnose = {row["TestFileName"].removesuffix(".java") for row in read_csv(jnose_file, ";")}
    if len(sources) != expected_count or len(names) != expected_count or names != reviewed or names != jnose:
        raise ValueError(f"{sid}: selected class sets do not match the detector inputs")
    return sorted(sources)


def prepare(sid, force=False):
    repo_name, display_name, commit, count = PROJECTS[sid]
    repo = CORPUS / repo_name
    dest = ROOT / f"results/zero-shot/{sid}/identification"
    if dest.exists() and any(dest.iterdir()) and not force:
        raise ValueError(f"{dest} is not empty. Use --force to replace generated files.")
    sources = selected_sources(sid, repo, commit, count)
    blocks, manifest = [], []
    for index, (relative, expected_hash) in enumerate(sources, 1):
        if relative.startswith("/") or ".." in Path(relative).parts:
            raise ValueError(f"Invalid path {relative}")
        blob = subprocess.check_output(["git", "-C", str(repo), "show", f"{commit}:{relative}"])
        variants = [blob]
        if b"\r\n" not in blob:
            variants.append(blob.replace(b"\n", b"\r\n"))
        worktree = repo / relative
        if worktree.is_file():
            candidate = worktree.read_bytes()
            if candidate.replace(b"\r\n", b"\n") == blob.replace(b"\r\n", b"\n"):
                variants.insert(0, candidate)
        data = next((v for v in variants if not expected_hash or digest(v) == expected_hash), None)
        if data is None:
            raise ValueError(f"{sid}: source hash mismatch for {relative}")
        name = Path(relative).stem
        code = data.decode("utf-8-sig")
        numbered = "\n".join(f"{n:04d} | {line}" for n, line in enumerate(code.splitlines(), 1))
        blocks.append(f"----- BEGIN TEST FILE {index:02d} -----\nTest Class: {name}\n"
                      f"Source Path: {relative}\nJava Source Code:\n{numbered}\n"
                      f"----- END TEST FILE {index:02d} -----")
        manifest.append(dict(project_id=sid, test_class=name, source_path=relative,
                             commit=commit, sha256=digest(data)))
    template = TEMPLATE.read_text(encoding="utf-8-sig")
    task = (f"Analyze all {count} Java test classes provided for {sid}, {display_name}.\n"
            "Identify Assertion Roulette, Conditional Test Logic, Duplicate Assert, and Magic Number Test.\n"
            "Use only the supplied source code. Assign one binary label per class and smell.\n"
            "Label 1 means at least one declared test method satisfies the smell definition.\n"
            "Label 0 means no qualifying evidence was found in that class.\n"
            f"Analyze each class independently. Return {count} class results and {count * 4} binary predictions.")
    output = (f"Return one valid JSON object conforming to the schema below. Return exactly\n"
              f"{count} results in input order, with every supplied class appearing once. Each result\n"
              "must contain all four predictions, using integer labels 0 or 1. Copy project_id,\n"
              "test_class, and source_path from the input. Do not include Markdown, commentary,\n"
              "refactoring suggestions, or text outside the JSON object.")
    spec = schema()
    spec["properties"]["results"].update(minItems=count, maxItems=count)
    spec["$defs"]["classResult"]["properties"]["project_id"]["const"] = sid
    template = replace_section(template, "TASK", task)
    template = replace_section(template, "OUTPUT REQUIREMENTS", output)
    template = replace_section(template, "JSON SCHEMA", json.dumps(spec, indent=2))
    template = replace_section(template, "INPUT DATA", f"Project ID: {sid}\nProject Name: {display_name}\n"
                               f"Expected Test Classes: {count}\n\n<JAVA_TEST_FILES>")
    if template.count("<JAVA_TEST_FILES>") != 1:
        raise ValueError("Expected exactly one source placeholder")
    prompt = template.replace("<JAVA_TEST_FILES>", "\n\n".join(blocks)).encode("utf-8")
    metadata = dict(status="prepared_not_run", project_id=sid, strategy="zero-shot", task="identification",
                    batch_size=count, expected_predictions=count * 4, source_commit=commit,
                    prepared_at_utc=datetime.now(timezone.utc).isoformat(), model=None,
                    generation_settings=None, prompt_sha256=digest(prompt))
    dest.mkdir(parents=True, exist_ok=True)
    (dest / "prompt-template.txt").write_text(template, encoding="utf-8", newline="\n")
    (dest / "prompt.txt").write_bytes(prompt)
    with (dest / "batch-manifest.csv").open("w", encoding="utf-8", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=list(manifest[0]))
        writer.writeheader()
        writer.writerows(manifest)
    (dest / "run-metadata.json").write_text(json.dumps(metadata, indent=2) + "\n", encoding="utf-8")
    write_project_readme(sid)
    print(f"{sid}: {count} classes, {count * 4} expected predictions")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("projects", nargs="*", choices=list(PROJECTS))
    parser.add_argument("--force", action="store_true")
    args = parser.parse_args()
    for project in args.projects or PROJECTS:
        prepare(project, args.force)
