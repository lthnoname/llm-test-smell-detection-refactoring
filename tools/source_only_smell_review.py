"""Create a prediction-blind, source-only second-pass review of pinned Java tests."""
import argparse
import csv
import hashlib
import json
import re
import subprocess
from collections import Counter
from pathlib import Path

from tree_sitter import Language, Parser
import tree_sitter_java
from run_refactoring_study import ROOT, CORPUS, REPOS, SMELLS, read_csv

OUT = ROOT / "results/source-only-review"
TEST = re.compile(r"@(Test|ParameterizedTest|RepeatedTest|TestFactory|TestTemplate|Theory|Property)\b")
CONTROL = {"if_statement", "switch_expression", "switch_statement", "for_statement",
           "enhanced_for_statement", "while_statement", "do_statement", "ternary_expression"}
NUM = {"decimal_integer_literal", "hex_integer_literal", "octal_integer_literal",
       "binary_integer_literal", "decimal_floating_point_literal", "hex_floating_point_literal"}
TECH = re.compile(r"^(verify|times|timeout|after|atLeast|atMost|only|sleep|ofSeconds|ofMillis|"
                  r"get|set|charAt|substring|subList|statusCode|isEqualToHttpStatusCode)$", re.I)


def walk(node, stop=()):
    yield node
    if node.type not in stop:
        for child in node.named_children:
            yield from walk(child, stop)


def txt(node):
    return node.text.decode("utf-8", errors="replace") if node else ""


def invocation(node):
    return txt(node.child_by_field_name("name")) if node and node.type == "method_invocation" else ""


def chain(node):
    names = []
    current = node
    while current.parent and current.parent.type == "method_invocation":
        parent = current.parent
        if parent.child_by_field_name("object") != current:
            break
        names.append(invocation(parent))
        current = parent
    return names


def in_lambda(node, body):
    current = node.parent
    while current and current != body:
        if current.type == "lambda_expression":
            return True
        current = current.parent
    return False


def message(name, args, node, imports):
    if name in {"assertThat", "assertThatThrownBy", "assertThatCode"}:
        return bool(set(chain(node)) & {"as", "describedAs", "withFailMessage", "overridingErrorMessage"})
    if name in {"andExpect", "body", "status", "statusCode", "statusLine", "contentType", "header"}:
        return False
    if not args:
        return False
    base = 1 if name in {"assertTrue", "assertFalse", "assertNull", "assertNotNull"} else 2
    if name in {"assertDoesNotThrow"}:
        base = 1
    def is_message(a):
        return a.type in {"string_literal", "text_block", "lambda_expression", "method_reference"} or bool(
            re.fullmatch(r"(?:\w*Message|message|msg)", txt(a), re.I))
    if len(args) <= base:
        return False
    if "org.junit.jupiter" in imports:
        return is_message(args[-1])
    if "org.junit.Assert" in imports or "org.junit.*" in imports:
        return is_message(args[0])
    return is_message(args[0]) or is_message(args[-1])


def inspect(source, parser):
    tree = parser.parse(source)
    root = tree.root_node
    imports = "\n".join(txt(n) for n in root.named_children if n.type == "import_declaration")
    methods = []
    for method in walk(root):
        if method.type != "method_declaration":
            continue
        modifiers = next((n for n in method.named_children if n.type == "modifiers"), None)
        name = txt(method.child_by_field_name("name"))
        body = method.child_by_field_name("body")
        if not body or not (TEST.search(txt(modifiers)) or re.match(r"test[A-Z_]", name)):
            continue
        calls, controls, numbers, duplicate, uncertain_dup = [], [], [], [], []
        nodes = list(walk(body, {"class_declaration", "method_declaration"}))
        for n in nodes:
            if n.type in CONTROL and not in_lambda(n, body):
                controls.append(dict(line=n.start_point.row + 1, kind=n.type, text=txt(n)[:120]))
            if n.type == "method_invocation":
                call = invocation(n)
                args_node = n.child_by_field_name("arguments")
                args = list(args_node.named_children) if args_node else []
                is_assert = bool(re.fullmatch(r"assert(?:Equals|NotEquals|True|False|Null|NotNull|"
                     r"Same|NotSame|ArrayEquals|IterableEquals|LinesMatch|Throws|ThrowsExactly|"
                     r"DoesNotThrow|Timeout|TimeoutPreemptively|That|ThatThrownBy|ThatCode|InstanceOf|NotSame)", call))
                if call == "andExpect" or (call in {"body", "statusCode", "statusLine", "contentType", "header"}
                                           and re.search(r"\bthen\s*\(", txt(n))):
                    is_assert = True
                if is_assert:
                    checks = 1
                    if call in {"assertThat", "assertThatThrownBy", "assertThatCode"}:
                        terminals = [x for x in chain(n) if re.match(
                            r"^(is|has|contains|doesNot|matches|startsWith|endsWith)", x)]
                        checks = max(1, len(terminals))
                    calls.append(dict(line=n.start_point.row + 1, name=call,
                                      checks=checks, message=message(call, args, n, imports), text=txt(n)[:200]))
            if n.type in NUM:
                literal = txt(n).replace("_", "")
                try:
                    value = float(literal.rstrip("lLfFdD")) if any(c in literal.lower() for c in ".ep") else int(literal.rstrip("lL"), 0)
                except ValueError:
                    try:
                        value = int(literal.rstrip("lL"), 10)
                    except ValueError:
                        continue
                if abs(value) <= 1:
                    continue
                p, contexts = n.parent, []
                while p and p != body:
                    if p.type == "method_invocation":
                        contexts.append(invocation(p))
                    elif p.type == "object_creation_expression":
                        contexts.append("new " + txt(p.child_by_field_name("type")))
                    p = p.parent
                context = contexts[0] if contexts else ""
                excluded = bool(context and TECH.fullmatch(context))
                if any(re.search(r"status|http", x, re.I) for x in contexts) and value in {
                    200, 201, 202, 204, 301, 302, 400, 401, 403, 404, 409, 500, 503}:
                    excluded = True
                numbers.append(dict(line=n.start_point.row + 1, literal=literal, context=contexts[:3],
                                    excluded=excluded, text=txt(n.parent)[:130]))
        for block in (n for n in nodes if n.type == "block"):
            previous = None
            seen = set()
            for statement in block.named_children:
                text = re.sub(r"\s+", "", txt(statement))
                if statement.type == "expression_statement" and re.match(r"assert\w*\(", text):
                    simple = bool(re.fullmatch(r"assert\w*\([\w.$,\s!<>=+\"-]+\);", text))
                    if text == previous and simple:
                        duplicate.append(dict(line=statement.start_point.row + 1, text=txt(statement)[:150]))
                    elif text in seen:
                        uncertain_dup.append(dict(line=statement.start_point.row + 1, text=txt(statement)[:150]))
                    seen.add(text)
                    previous = text
                else:
                    previous = None
        methods.append(dict(name=name, line=method.start_point.row + 1, assertions=calls,
                            controls=controls, numbers=numbers, duplicates=duplicate,
                            uncertain_duplicates=uncertain_dup))
    roulette = [m for m in methods if sum(a["checks"] for a in m["assertions"] if not a["message"]) >= 2]
    conditional = [m for m in methods if m["controls"]]
    duplicates = [m for m in methods if m["duplicates"]]
    possible_duplicates = [m for m in methods if m["uncertain_duplicates"]]
    nums = [n for m in methods for n in m["numbers"] if not n["excluded"]]
    # Small counts and literals outside a clear business/assertion context need review.
    strong_nums = [n for n in nums if n["context"] and
                   re.search(r"^(assert|isEqual|isGreater|isLess|new )", n["context"][0], re.I)
                   and n["literal"] not in {"2", "3"}]
    labels = {
        SMELLS[0]: "1" if roulette else "0",
        SMELLS[1]: "1" if conditional else "0",
        SMELLS[2]: "1" if duplicates else "REVIEW" if possible_duplicates else "0",
        SMELLS[3]: "1" if strong_nums else "REVIEW" if nums else "0",
    }
    if root.has_error or not methods:
        labels = {k: "REVIEW" for k in SMELLS}
    return dict(parse_error=root.has_error, test_methods=methods, labels=labels)


def write_csv(path, rows):
    with path.open("w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=list(rows[0]))
        w.writeheader()
        w.writerows(rows)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--replace", action="store_true")
    parser.add_argument("--from-snapshots", action="store_true", help="Reuse and hash-check saved source snapshots")
    args = parser.parse_args()
    if OUT.exists() and not args.replace:
        raise SystemExit(f"{OUT} exists. Use --replace to regenerate source-only outputs.")
    OUT.mkdir(parents=True, exist_ok=True)
    # Only identity fields are used. No existing labels or predictions enter inspect().
    identities = {(r["project"], r["test_class"], r["source_path"], r["revision"])
                  for r in read_csv(ROOT / "results/evaluation/labels.csv")}
    java = Parser(Language(tree_sitter_java.language()))
    mapping, decisions = [], []
    cached = {r["blind_id"]: r for r in read_csv(OUT / "identity-map.csv")} if args.from_snapshots else {}
    sources = OUT / "sources"
    sources.mkdir(exist_ok=True)
    with (OUT / "evidence.jsonl").open("w", encoding="utf-8") as evidence:
        for project, cls, path, revision in sorted(identities):
            blind = hashlib.sha256(f"{project}/{path}/{revision}".encode()).hexdigest()[:16]
            if args.from_snapshots:
                source = (sources / f"{blind}.java").read_bytes()
                if hashlib.sha256(source).hexdigest() != cached[blind]["sha256"]:
                    raise ValueError(f"Snapshot hash mismatch: {blind}")
            else:
                source = subprocess.check_output(["git", "-C", str(CORPUS / REPOS[project]), "show", f"{revision}:{path}"])
            (sources / f"{blind}.java").write_bytes(source)
            result = inspect(source, java)
            result["blind_id"] = blind
            evidence.write(json.dumps(result, ensure_ascii=False) + "\n")
            mapping.append(dict(blind_id=blind, project=project, test_class=cls, source_path=path,
                                revision=revision, sha256=hashlib.sha256(source).hexdigest()))
            for smell, label in result["labels"].items():
                decisions.append(dict(blind_id=blind, smell=smell, source_only_label=label))
    write_csv(OUT / "identity-map.csv", mapping)
    write_csv(OUT / "source-only-labels.csv", decisions)
    print(f"Reviewed {len(mapping)} classes, {len(decisions)} class-smell pairs: {Counter(r['source_only_label'] for r in decisions)}")


if __name__ == "__main__":
    main()
