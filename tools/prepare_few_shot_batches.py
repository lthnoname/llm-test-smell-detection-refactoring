"""Prepare few-shot identification prompts using the exact zero-shot target batches."""

import argparse
import csv
import hashlib
import json
import re
from datetime import datetime, timezone
from pathlib import Path

from prepare_zero_shot_batches import PROJECTS, ROOT, replace_section
from prepare_s01_zero_shot_batch import MARKER, section

EXAMPLES = ROOT / "tools/few_shot_identification_examples.json"
SMELLS = ["Assertion Roulette", "Conditional Test Logic", "Duplicate Assert", "Magic Number Test"]
ABSENT_REASONS = {
    "Assertion Roulette": "No test method has two assertions without individual messages.",
    "Conditional Test Logic": "No qualifying control flow occurs in the test method.",
    "Duplicate Assert": "No redundant checks of the same state occur in the test method.",
    "Magic Number Test": "No qualifying unnamed numeric literal occurs in the test method.",
}


def digest(data):
    return hashlib.sha256(data).hexdigest()


def demonstrations():
    examples = json.loads(EXAMPLES.read_text(encoding="utf-8-sig"))["examples"]
    if len(examples) != 8 or [x["positive_smell"] for x in examples[:4]] != SMELLS:
        raise ValueError("Expected four positive and four negative demonstrations.")
    rendered = ["The following fixed synthetic examples demonstrate the labeling format. "
                "They are not evaluation targets. Never include them in results. "
                "Apply the same definitions to the target classes independently."]
    for example in examples:
        lines = example["source"]
        positive = example["positive_smell"]
        if positive is not None and positive not in SMELLS:
            raise ValueError("Unknown demonstration smell")
        predictions = {}
        for smell in SMELLS:
            if smell == positive:
                start, end = example["lines"]
                if not 1 <= start <= end <= len(lines):
                    raise ValueError("Invalid demonstration evidence range")
                excerpt = "\n".join(lines[start - 1:end]).strip()
                predictions[smell] = dict(label=1, evidence=[dict(test_method=example["method"],
                    line_start=start, line_end=end, code_excerpt=excerpt)], reason=example["reason"])
            else:
                reason = ABSENT_REASONS[smell]
                if positive is None:
                    reason += " " + example["reason"]
                predictions[smell] = dict(label=0, evidence=[], reason=reason)
        numbered = "\n".join(f"{n:04d} | {line}" for n, line in enumerate(lines, 1))
        rendered.append(f"DEMONSTRATION INPUT — {example['class']}\n{numbered}\n\n"
                        "DEMONSTRATION OUTPUT — predictions field only\n" +
                        json.dumps(predictions, ensure_ascii=False, indent=2))
    return section("FEW-SHOT DEMONSTRATIONS", "\n\n".join(rendered))


def prepare(sid, force=False):
    zero = ROOT / f"results/zero-shot/{sid}/identification"
    dest = ROOT / f"results/few-shot/{sid}/identification"
    if dest.exists() and any(dest.iterdir()) and not force:
        raise ValueError(f"{dest} is not empty. Use --force to replace generated files.")
    meta = json.loads((zero / "run-metadata.json").read_text(encoding="utf-8-sig"))
    zero_prompt = (zero / "prompt.txt").read_bytes()
    if digest(zero_prompt) != meta["prompt_sha256"]:
        raise ValueError(f"{sid}: zero-shot prompt hash mismatch")
    with (zero / "batch-manifest.csv").open(encoding="utf-8-sig", newline="") as stream:
        manifest = list(csv.DictReader(stream))
    count = meta["batch_size"]
    if len(manifest) != count or len({r['test_class'] for r in manifest}) != count:
        raise ValueError(f"{sid}: invalid target manifest")
    text = zero_prompt.decode("utf-8-sig")
    match = re.search(r"----- BEGIN TEST FILE 01 -----\n.*----- END TEST FILE \d+ -----", text, re.S)
    if not match:
        raise ValueError(f"{sid}: target source block missing")
    source_block = match.group(0)
    if source_block.count("----- BEGIN TEST FILE ") != count:
        raise ValueError(f"{sid}: target source count mismatch")
    for row in manifest:
        if f"Test Class: {row['test_class']}\nSource Path: {row['source_path']}\n" not in source_block:
            raise ValueError(f"{sid}: target missing from prompt: {row['test_class']}")
    template = (zero / "prompt-template.txt").read_text(encoding="utf-8-sig")
    if template.count("<JAVA_TEST_FILES>") != 1:
        raise ValueError(f"{sid}: invalid zero-shot template")
    template = replace_section(template, "TASK", f"""Perform few-shot identification for all {count} Java test classes in {sid}.
Use the fixed demonstrations below to interpret the four smell definitions.
Identify Assertion Roulette, Conditional Test Logic, Duplicate Assert, and Magic Number Test.
Analyze each target class independently using only its supplied source.
Return {count} class results and {count * 4} binary predictions. Do not score demonstrations.""")
    header = f"{MARKER}\nSCOPE OF ANALYSIS\n{MARKER}\n\n"
    if template.count(header) != 1:
        raise ValueError(f"{sid}: missing scope section")
    demos = demonstrations()
    template = template.replace(header, demos + header, 1)
    prompt = template.replace("<JAVA_TEST_FILES>", source_block).encode("utf-8")
    metadata = dict(status="prepared_not_run", project_id=sid, strategy="few-shot", task="identification",
        batch_size=count, expected_predictions=count * 4, source_commit=meta["source_commit"],
        example_count=8, examples_sha256=digest(EXAMPLES.read_bytes()),
        zero_shot_prompt_sha256=digest(zero_prompt), prompt_sha256=digest(prompt),
        prepared_at_utc=datetime.now(timezone.utc).isoformat(), model=None, generation_settings=None)
    dest.mkdir(parents=True, exist_ok=True)
    (dest / "prompt-template.txt").write_text(template, encoding="utf-8", newline="\n")
    (dest / "prompt.txt").write_bytes(prompt)
    (dest / "batch-manifest.csv").write_bytes((zero / "batch-manifest.csv").read_bytes())
    (dest / "run-metadata.json").write_text(json.dumps(metadata, indent=2) + "\n", encoding="utf-8")
    readme = dest.parent / "README.md"
    if not readme.exists():
        readme.write_text(f"# Few-shot {sid}\n\n"
            "Send `identification/prompt.txt` to the model. The template, target manifest and "
            "preparation metadata are alongside it. Eight fixed synthetic demonstrations are included.\n\n"
            f"Regenerate with `python tools/prepare_few_shot_batches.py {sid} --force`.\n",
            encoding="utf-8")
    print(f"{sid}: {count} target classes, {count * 4} expected predictions")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("projects", nargs="*", choices=["S01", *PROJECTS])
    parser.add_argument("--force", action="store_true")
    args = parser.parse_args()
    for project in args.projects or ["S01", *PROJECTS]:
        prepare(project, args.force)
