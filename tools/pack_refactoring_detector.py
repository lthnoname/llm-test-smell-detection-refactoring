"""Archive detector evidence after checking every archived file against its source."""
import argparse
import hashlib
import zipfile
from pathlib import Path

from run_refactoring_study import STUDY


def pack(run_id):
    root = (STUDY / run_id / "detector").resolve()
    if not (root / "target-smell-comparison.csv").is_file():
        raise SystemExit("Detector comparison is missing")
    archive = root / "raw-detector-evidence.zip"
    if archive.exists():
        raise SystemExit(f"Archive already exists: {archive}")
    files = []
    for path in root.rglob("*"):
        if not path.is_file() or path.name in ("coverage.txt", "target-smell-comparison.csv"):
            continue
        resolved = path.resolve()
        if not resolved.is_relative_to(root) or path.is_symlink():
            raise ValueError(f"Unexpected path: {path}")
        files.append(path)
    with zipfile.ZipFile(archive, "w", zipfile.ZIP_DEFLATED, compresslevel=6) as z:
        for path in files:
            z.write(path, path.relative_to(root).as_posix())
    with zipfile.ZipFile(archive) as z:
        for path in files:
            name = path.relative_to(root).as_posix()
            if hashlib.sha256(z.read(name)).digest() != hashlib.sha256(path.read_bytes()).digest():
                raise ValueError(f"Archive verification failed: {name}")
    # Only the exact, verified files under the detector result directory are removed.
    for path in files:
        if not path.resolve().is_relative_to(root):
            raise ValueError(f"Unexpected path: {path}")
        path.unlink()
    for folder in sorted((p for p in root.rglob("*") if p.is_dir()), key=lambda p: len(p.parts), reverse=True):
        try:
            folder.rmdir()
        except OSError:
            pass
    print(f"Archived {len(files)} files in {archive}")


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--run-id", default="refactor-20261225-02")
    pack(p.parse_args().run_id)
