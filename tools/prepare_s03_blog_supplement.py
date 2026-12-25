"""Preserve assertion descriptions using Hamcrest's supported matcher API."""
import re
from pathlib import Path

from run_refactoring_study import ROOT, STUDY


def closing_paren(text, start):
    depth, quote, escaped = 1, None, False
    for i in range(start, len(text)):
        ch = text[i]
        if quote:
            if escaped:
                escaped = False
            elif ch == "\\":
                escaped = True
            elif ch == quote:
                quote = None
        elif ch in ('"', "'"):
            quote = ch
        elif ch == "(":
            depth += 1
        elif ch == ")":
            depth -= 1
            if depth == 0:
                return i
    raise ValueError("Unclosed body call")


def main():
    base = STUDY / "refactor-20261225-02"
    relative = "backend/src/test/java/org/pomodoro/blog/BlogIT.java"
    source = ROOT / "results/zero-shot/S03/refactoring/runs/refactor-20261225-02/refactored/S03-072" / relative
    text = source.read_text(encoding="utf-8")
    pattern = re.compile(r'\.body\(\s*("(?:\\.|[^"\\])*")\s*,\s*("(?:\\.|[^"\\])*"(?:\s*\.formatted\([^)]*\))?)\s*,\s*')
    count, pos = 0, 0
    while match := pattern.search(text, pos):
        end = closing_paren(text, match.end())
        replacement = (".body( " + match[2] + ", org.hamcrest.core.DescribedAs.describedAs( "
                       + match[1] + ", " + text[match.end():end] + " ) )")
        text = text[:match.start()] + replacement + text[end + 1:]
        pos = match.start() + len(replacement)
        count += 1
    if not count:
        raise ValueError("No unsupported described body assertions found")
    output = base / "supplemental-corrections/zero-shot/S03-072/BlogIT.java"
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(text, encoding="utf-8")
    (output.parent / "reason.txt").write_text(
        f"Converted {count} unsupported three-argument body calls to Hamcrest DescribedAs. "
        "Keys, matchers and descriptions are retained. Verify with the isolated PostgreSQL runner.\n",
        encoding="utf-8")
    print("Prepared", count, "assertions in", output)


if __name__ == "__main__":
    main()
