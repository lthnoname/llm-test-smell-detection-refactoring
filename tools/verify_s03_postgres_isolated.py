"""Use the project's TEST_DB_URL escape hatch with a disposable PostgreSQL."""
import os
import re
import subprocess
import sys
import time
import uuid

from run_refactoring_study import ROOT, STUDY


def main():
    name = "smell-review-pomodoro-" + uuid.uuid4().hex[:12]
    container = None
    try:
        container = subprocess.check_output(
            ["docker", "run", "-d", "--rm", "--name", name, "-p", "127.0.0.1::5432",
             "-e", "POSTGRES_DB=smell_review", "-e", "POSTGRES_USER=postgres",
             "-e", "POSTGRES_PASSWORD=postgres", "postgres:16-alpine"], text=True, timeout=180).strip()
        for _ in range(60):
            ready = subprocess.run(["docker", "exec", container, "pg_isready", "-U", "postgres",
                                    "-d", "smell_review"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
            if ready.returncode == 0:
                break
            time.sleep(2)
        else:
            raise RuntimeError("Disposable PostgreSQL did not become ready")
        port = subprocess.check_output(["docker", "port", container, "5432/tcp"], text=True).strip()
        match = re.fullmatch(r"127\.0\.0\.1:(\d+)", port)
        if not match:
            raise ValueError(f"Unexpected loopback binding: {port}")
        env = os.environ.copy()
        env.update(TEST_DB_URL=f"jdbc:postgresql://127.0.0.1:{match[1]}/smell_review",
                   TEST_DB_USERNAME="postgres", TEST_DB_PASSWORD="postgres")
        base = [sys.executable, "tools/verify_refactoring_study.py", "--run-id", "refactor-20261225-02",
                "--projects", "S03", "--timeout", "900"]
        if "--blog-supplement" in sys.argv:
            cases = ["--case", "S03-072", "--strategies", "zero-shot", "--tag", "supplemental-S03-blog-v2"]
        else:
            subprocess.run([*base, "--cases", *[f"S03-{n:03}" for n in range(69, 76)],
                            "--tag", "diagnostic-S03-postgres"], cwd=ROOT, env=env, check=True)
            cases = ["--case", "S03-070", "--strategies", "few-shot", "--tag", "supplemental-S03-postgres"]
        subprocess.run([*base, *cases, "--overrides",
                        str(STUDY / "refactor-20261225-02/supplemental-corrections"), "--only-overrides"],
                       cwd=ROOT, env=env, check=True)
    finally:
        if container:
            subprocess.run(["docker", "stop", "--time", "10", container], check=False)


if __name__ == "__main__":
    main()
