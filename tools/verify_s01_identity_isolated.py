"""Run opt-in S01 identity tests against a disposable, loopback-only PostgreSQL."""
import os
import subprocess
import sys
import time
import uuid

from run_refactoring_study import ROOT


def main():
    name = "smell-review-identity-" + uuid.uuid4().hex[:12]
    container = None
    try:
        container = subprocess.check_output(
            ["docker", "run", "-d", "--rm", "--name", name, "-p", "127.0.0.1:15432:5432",
             "-e", "POSTGRES_DB=identity_tests", "-e", "POSTGRES_USER=identity_tests",
             "-e", "POSTGRES_PASSWORD=identity_tests_local_only", "postgres:17-alpine"],
            text=True, timeout=180).strip()
        for _ in range(60):
            ready = subprocess.run(["docker", "exec", container, "pg_isready", "-U", "identity_tests",
                                    "-d", "identity_tests"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
            if ready.returncode == 0:
                break
            time.sleep(2)
        else:
            raise RuntimeError("Disposable PostgreSQL did not become ready")
        env = os.environ.copy()
        env.update(TEST_DB_URL="jdbc:postgresql://127.0.0.1:15432/identity_tests",
                   TEST_DB_USER="identity_tests", TEST_DB_PASSWORD="identity_tests_local_only")
        subprocess.run([sys.executable, "tools/verify_refactoring_study.py", "--run-id", "refactor-20261225-02",
                        "--projects", "S01", "--cases", "S01-029", "S01-030", "S01-031",
                        "--tag", "diagnostic-S01-identity", "--timeout", "900"],
                       cwd=ROOT, env=env, check=True)
    finally:
        if container:
            # Stop only the container ID created by this script. --rm removes its anonymous data.
            subprocess.run(["docker", "stop", "--time", "10", container], check=False)


if __name__ == "__main__":
    main()
