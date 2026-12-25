"""Exercise opt-in G11 tests with the repository's synthetic archive fixture."""
import base64
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import time
import uuid

from run_refactoring_study import ROOT, CORPUS, REPOS

REV = "77f7d67a8197c443b91cdcc336b496e000115e93"


def main():
    repo = CORPUS / REPOS["S01"]
    token = uuid.uuid4().hex[:12]
    source, verify = f"g11_{token}_source", f"g11_{token}_verify"
    container = None

    def file_at(path):
        return subprocess.check_output(["git", "-C", str(repo), "show", f"{REV}:{path}"])

    def sql(statement, db):
        return subprocess.check_output(
            ["docker", "exec", "-i", container, "psql", "-X", "-qAt", "-v",
             "ON_ERROR_STOP=1", "-U", "g1_tests", "-d", db],
            input=statement, stderr=None).decode().strip()

    try:
        container = subprocess.check_output(
            ["docker", "run", "-d", "--rm", "--name", "smell-review-g11-" + token,
             "-p", "127.0.0.1:15433:5432", "-e", "POSTGRES_USER=g1_tests",
             "-e", "POSTGRES_PASSWORD=g1_tests_local_only", "-e", "POSTGRES_DB=" + source,
             "postgres:17-alpine"], text=True, timeout=180).strip()
        for _ in range(60):
            ready = subprocess.run(["docker", "exec", container, "pg_isready", "-U",
                                    "g1_tests", "-d", source], capture_output=True)
            if ready.returncode == 0:
                break
            time.sleep(2)
        else:
            raise RuntimeError("Disposable PostgreSQL did not become ready")
        sql(b"CREATE SCHEMA IF NOT EXISTS extensions; CREATE EXTENSION IF NOT EXISTS pgcrypto WITH SCHEMA extensions;", source)
        sql(file_at("docs/database/current_db.sql"), source)
        seed = file_at("tests/test-data/g5-browser-seed.sql").decode()
        seed = seed.replace("'g5_browser_tests'", "'" + source + "'").replace("__RUN__", token)
        sql(seed.encode(), source)
        booking = sql(file_at("tests/test-data/g11-archive-fixture.sql"), source).splitlines()[-1]
        uuid.UUID(booking)
        sql(f'CREATE DATABASE "{verify}" TEMPLATE "{source}";'.encode(), "postgres")
        with tempfile.TemporaryDirectory(prefix="smell-g11-fixture-") as temp:
            temp = Path(temp)
            script = file_at("scripts/backup/g11-archive.mjs").decode()
            script = script.replace("'movie-ticket-g1-tests'", "'" + container + "'")
            # This temporary script handles synthetic data only. Preserve the
            # diagnostic reason that the production CLI intentionally hides.
            script = script.replace("console.error(error.code === 'ERR_ASSERTION' ? 'Archive eligibility, configuration or integrity validation failed.' : 'Archive operation failed.');",
                                    "console.error(error.stack);")
            (temp / "g11-archive.mjs").write_text(script, encoding="utf-8")
            (temp / "g11-archive-group.sql").write_bytes(file_at("scripts/backup/g11-archive-group.sql"))
            archive = temp / "archive"
            archive.mkdir()
            key = temp / "key"
            key.write_bytes(base64.b64encode(os.urandom(32)))
            env = os.environ.copy()
            env.update(G11_BACKUP_ISOLATED="1", G11_BACKUP_TEST_SOURCE_DB=source,
                       G11_BACKUP_TEST_VERIFY_DB=verify, G11_ARCHIVE_ROOT=str(archive),
                       G11_ARCHIVE_KEY_FILE=str(key), G11_ARCHIVE_KEY_VERSION="test-key",
                       G11_ARCHIVE_OPERATOR="test-operator",
                       TEST_DB_URL=f"jdbc:postgresql://127.0.0.1:15433/{source}",
                       TEST_DB_USER="g1_tests", TEST_DB_PASSWORD="g1_tests_local_only")
            subprocess.run(["node", str(temp / "g11-archive.mjs"), "copy", booking],
                           cwd=ROOT, env=env, check=True)
            subprocess.run([sys.executable, "tools/verify_refactoring_study.py", "--run-id",
                            "refactor-20261225-02", "--projects", "S01", "--cases",
                            "S01-011", "S01-012", "--tag", "diagnostic-S01-g11-v2", "--timeout", "900"],
                           cwd=ROOT, env=env, check=True)
    finally:
        if container:
            subprocess.run(["docker", "stop", "--time", "10", container], check=False)


if __name__ == "__main__":
    main()
