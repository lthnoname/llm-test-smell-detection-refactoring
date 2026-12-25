"""Verify generated refactorings in disposable checkouts; never edit corpus sources."""
import argparse
import csv
import json
import os
import re
import shutil
import subprocess
import tempfile
import xml.etree.ElementTree as ET
from collections import defaultdict
from pathlib import Path

from run_refactoring_study import ROOT, CORPUS, STUDY, REPOS, STRATEGIES, read_csv, write_json, refactored_path

INHERITED_S07 = {
    "AbstractClinicServiceTests": ["ClinicServiceH2JdbcTests", "ClinicServiceHsqlJdbcTests",
                                   "ClinicServiceJpaTests", "ClinicServiceSpringDataJpaTests"],
    "AbstractUserServiceTests": ["UserServiceH2JdbcTests", "UserServiceHsqlJdbcTests",
                                "UserServiceJpaTests", "UserServiceSpringDataJpaTests"],
}


def command(args, cwd, log, timeout, env=None):
    try:
        with log.open("wb") as out:
            p = subprocess.Popen(args, cwd=cwd, stdout=out, stderr=subprocess.STDOUT, env=env)
            try:
                return p.wait(timeout=timeout)
            except subprocess.TimeoutExpired:
                if os.name == "nt":
                    subprocess.run(["taskkill", "/PID", str(p.pid), "/T", "/F"],
                                   stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
                else:
                    p.kill()
                p.wait()
                out.write(b"\nVerification timed out.\n")
                return 124
    except subprocess.TimeoutExpired:
        with log.open("ab") as out:
            out.write(b"\nVerification timed out.\n")
        return 124
    except OSError as exc:
        log.write_text(str(exc), encoding="utf-8")
        return 127


def module_for(checkout, relative):
    path = (checkout / relative).parent
    while path.is_relative_to(checkout):
        if (path / "pom.xml").is_file():
            return path, "maven"
        if (path / "build.gradle").is_file() or (path / "build.gradle.kts").is_file():
            return path, "gradle"
        if path == checkout:
            break
        path = path.parent
    raise ValueError(f"No build file for {relative}")


def reports(module, kind):
    folder = module / ("target/surefire-reports" if kind == "maven" else "build/test-results/test")
    return folder


def run_tests(module, kind, cases, log, timeout, java17=None, java8=None, compile_only=False, clean=False,
              skip_format=False):
    report_dir = reports(module, kind)
    # This directory belongs to the temporary checkout only.
    if report_dir.exists():
        for xml in report_dir.glob("TEST-*.xml"):
            xml.unlink()
    names = sorted({name for c in cases for name in c.get("execution_classes", [c["test_class"]])})
    env = os.environ.copy()
    java_home = java8 if kind == "maven" and java8 else java17 if kind == "gradle" else None
    if java_home:
        env["JAVA_HOME"] = java_home
        env["PATH"] = str(Path(java_home) / "bin") + os.pathsep + env["PATH"]
    if kind == "maven":
        mvn = shutil.which("mvn")
        if not mvn:
            return 127, {}
        args = [mvn, "-s", str(ROOT / "tools/maven-central-settings.xml"),
                "-Daether.connector.connectTimeout=10000", "-Daether.connector.requestTimeout=20000",
                "-q", "-Dtest=" + ",".join(names), "-Dsurefire.failIfNoSpecifiedTests=false"]
        if skip_format:
            args.append("-Dspring-javaformat.validate.skip=true")
        if clean:
            args.append("clean")
        args.append("test-compile" if compile_only else "test")
        if java8:
            args[1:1] = ["-Djacoco.skip=true", "-DforkCount=0"]
    else:
        wrapper = module / ("gradlew.bat" if os.name == "nt" else "gradlew")
        args = [str(wrapper), "--no-daemon", "--build-cache"]
        if clean:
            args.append("clean")
        args.append("testClasses" if compile_only else "test")
        if not compile_only:
            for name in names:
                args.extend(["--tests", "*" + name])
    rc = command(args, module, log, timeout, env)
    counts = defaultdict(lambda: dict(tests=0, failures=0, errors=0, skipped=0))
    if report_dir.exists():
        for xml in report_dir.glob("TEST-*.xml"):
            try:
                root = ET.parse(xml).getroot()
                name = root.attrib.get("name", "").split(".")[-1]
                if name in names:
                    for key in counts[name]:
                        counts[name][key] += int(root.attrib.get(key, 0))
            except (ET.ParseError, ValueError):
                continue
    return rc, dict(counts)


def outcome(rc, counts, name):
    c = counts.get(name)
    if c:
        if c["failures"] or c["errors"]:
            return "FAIL"
        if c["skipped"] and c["tests"] > c["skipped"]:
            return "PARTIAL_SKIP"
        if c["tests"] > c["skipped"]:
            return "PASS"
        return "SKIPPED"
    return "BLOCKED" if rc else "NOT_RUN"


def case_counts(counts, case):
    names = case.get("execution_classes", [case["test_class"]])
    if len(names) == 1:
        return counts.get(names[0], {})
    if any(name not in counts for name in names):
        return {}
    return {key: sum(counts[name][key] for name in names)
            for key in ("tests", "failures", "errors", "skipped")}


def case_outcome(rc, counts, case):
    names = case.get("execution_classes", [case["test_class"]])
    if any(name not in counts for name in names):
        return "BLOCKED" if rc else "NOT_RUN"
    return outcome(rc, {case["test_class"]: case_counts(counts, case)}, case["test_class"])


def verify(run_id, projects, strategies, timeout, java17, only_case, tag, overrides, only_overrides,
           inherited_tests=False, skip_format=False, case_ids=None, s09_cache_fixture=False):
    plan = STUDY / run_id
    cases = read_csv(plan / "case-manifest.csv")
    output = plan / "verification"
    if tag:
        output = output / tag
    output.mkdir(parents=True, exist_ok=True)
    rows = []
    java8 = None
    if "S02" in projects:
        try:
            java8 = subprocess.check_output(["mise", "where", "java@8"], text=True).strip()
        except (OSError, subprocess.CalledProcessError):
            pass
    for sid in projects:
        selected = [c for c in cases if c["project"] == sid and
                    (not only_case or c["case_id"] == only_case)
                    and (not case_ids or c["case_id"] in case_ids)]
        if inherited_tests:
            selected = [dict(c, execution_classes=INHERITED_S07[c["test_class"]]) for c in selected
                        if sid == "S07" and c["test_class"] in INHERITED_S07]
        if only_overrides and overrides:
            selected = [c for c in selected if any(
                (Path(overrides) / st / c["case_id"] / Path(c["source_path"]).name).is_file() for st in strategies)]
        if not selected:
            continue
        with tempfile.TemporaryDirectory(prefix="verify-refactoring-") as tmp:
            checkout = Path(tmp) / "checkout"
            rev = selected[0]["revision"]
            subprocess.run(["git", "clone", "--shared", "--no-checkout", "--quiet",
                            str(CORPUS / REPOS[sid]), str(checkout)], check=True)
            subprocess.run(["git", "-C", str(checkout), "checkout", "--quiet", "--detach", rev], check=True)
            def with_fixture(data):
                if not (s09_cache_fixture and sid == "S09"):
                    return data
                text = data.decode("utf-8")
                text, count = re.subn(
                    r"(\bclass\s+ProductServiceImplTest\s*\{)",
                    r"\1\n    @org.mockito.Mock private org.springframework.cache.CacheManager cacheManager;\n",
                    text, count=1)
                if count != 1:
                    raise ValueError("Could not locate S09 test class for cache fixture")
                return text.encode("utf-8")

            if s09_cache_fixture and sid == "S09":
                for source in {c["source_path"] for c in selected}:
                    target = checkout / source
                    target.write_bytes(with_fixture(target.read_bytes()))
            groups = defaultdict(list)
            for c in selected:
                module, kind = module_for(checkout, c["source_path"])
                groups[(module, kind)].append(c)
            for group_index, ((module, kind), group) in enumerate(groups.items(), 1):
                prefix = f"{sid}-module{group_index:02}"
                baseline_log = output / f"{prefix}-baseline.log"
                selected_java8 = java8 if sid == "S02" else None
                rc, baseline = run_tests(module, kind, group, baseline_log, timeout, java17, selected_java8,
                                         clean=True, skip_format=skip_format)
                print(f"{prefix} baseline exit={rc}", flush=True)
                by_file = defaultdict(list)
                for c in group:
                    by_file[c["source_path"]].append(c)
                for strategy in strategies:
                    for round_index in range(max(map(len, by_file.values()))):
                        current = [items[round_index] for items in by_file.values() if len(items) > round_index]
                        active, originals = [], {}
                        for c in current:
                            run_root = ROOT / f"results/{strategy}/{sid}/refactoring/runs/{run_id}"
                            generated = refactored_path(run_root, c)
                            if overrides:
                                candidate = Path(overrides) / strategy / c["case_id"] / Path(c["source_path"]).name
                                if candidate.is_file():
                                    generated = candidate
                                elif only_overrides:
                                    continue
                            if generated.is_file():
                                target = checkout / c["source_path"]
                                originals[target] = target.read_bytes()
                                target.write_bytes(with_fixture(generated.read_bytes()))
                                active.append(c)
                        test_rc, counts = None, {}
                        def baseline_state(case):
                            return case_outcome(rc, baseline, case)
                        log = output / f"{prefix}-{strategy}-round{round_index + 1:02}.log"
                        compile_failures = {}
                        remaining = active[:]
                        try:
                            for attempt in range(len(active) + 1):
                                if not remaining:
                                    break
                                eligible = [c for c in remaining if baseline_state(c) in ("PASS", "PARTIAL_SKIP")]
                                compile_only = rc == 124 or not eligible
                                attempt_log = log if not attempt else log.with_name(log.stem + f"-isolate{attempt:02}.log")
                                test_rc, counts = run_tests(module, kind, eligible or remaining, attempt_log, timeout, java17,
                                                           selected_java8, compile_only=compile_only,
                                                           skip_format=skip_format)
                                print(f"{prefix} {strategy} round {round_index + 1} exit={test_rc}", flush=True)
                                if not test_rc:
                                    break
                                text = attempt_log.read_text(encoding="utf-8", errors="replace").replace("\\", "/")
                                error_lines = [line for line in text.splitlines()
                                               if ".java:[" in line or (".java:" in line and "error" in line.lower())]
                                offenders = [c for c in remaining if any(c["source_path"] in line for line in error_lines)]
                                if not offenders:
                                    break
                                for c in offenders:
                                    target = checkout / c["source_path"]
                                    target.write_bytes(originals[target])
                                    compile_failures[c["case_id"]] = attempt_log.name
                                    remaining.remove(c)
                                log = attempt_log
                        finally:
                            for target, data in originals.items():
                                target.write_bytes(data)
                        for c in current:
                            if only_overrides and c not in active:
                                continue
                            name = c["test_class"]
                            b = case_counts(baseline, c)
                            t = case_counts(counts, c)
                            rows.append(dict(project=sid, strategy=strategy, case_id=c["case_id"],
                                target_smell=c["target_smell"], baseline=case_outcome(rc, baseline, c),
                                baseline_exit=rc, generated=c in active,
                                refactored=("COMPILE_FAIL" if c["case_id"] in compile_failures else
                                            "COMPILED_TESTS_NOT_RUN" if compile_only and test_rc == 0 else
                                            "BASELINE_FAIL" if baseline_state(c) == "FAIL" and test_rc != 124
                                            and (test_rc == 0 or counts) else
                                            "SKIPPED" if baseline_state(c) == "SKIPPED" and (test_rc == 0 or counts) else
                                            case_outcome(test_rc, counts, c)) if c in active else "NOT_GENERATED",
                                test_exit=test_rc if c in active else "",
                                baseline_tests=b.get("tests", ""), refactored_tests=t.get("tests", ""),
                                smell_removed="PENDING_REVIEW", baseline_log=baseline_log.name,
                                test_log=compile_failures.get(c["case_id"], attempt_log.name) if c in active else ""))
    if rows:
        suffix = "-pilot" if only_case else ""
        with (output / f"verification{suffix}.csv").open("w", encoding="utf-8", newline="") as stream:
            writer = csv.DictWriter(stream, fieldnames=list(rows[0]))
            writer.writeheader()
            writer.writerows(rows)
        print(f"Recorded {len(rows)} verification rows in {output}", flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--run-id", default="refactor-20261225-01")
    parser.add_argument("--projects", nargs="+", choices=list(REPOS), default=list(REPOS))
    parser.add_argument("--strategies", nargs="+", choices=STRATEGIES, default=list(STRATEGIES))
    parser.add_argument("--timeout", type=int, default=300)
    parser.add_argument("--java17", help="JDK 17 home for the Gradle 7.4 project")
    parser.add_argument("--case", dest="only_case")
    parser.add_argument("--cases", nargs="+", help="Restrict verification to the listed case IDs")
    parser.add_argument("--tag", help="Separate output directory for a scoped verification run")
    parser.add_argument("--overrides", help="Optional supplemental candidates by strategy/case/file")
    parser.add_argument("--only-overrides", action="store_true")
    parser.add_argument("--inherited-tests", action="store_true", help="S07 abstract tests via concrete subclasses")
    parser.add_argument("--skip-format-validation", action="store_true",
                        help="Diagnostic only, bypass Spring Java Format validation in the temporary checkout")
    parser.add_argument("--s09-cache-fixture", action="store_true",
                        help="Diagnostic only, inject a mocked CacheManager into S09 tests")
    args = parser.parse_args()
    verify(args.run_id, args.projects, args.strategies, args.timeout, args.java17, args.only_case, args.tag,
           args.overrides, args.only_overrides, args.inherited_tests, args.skip_format_validation, args.cases,
           args.s09_cache_fixture)
