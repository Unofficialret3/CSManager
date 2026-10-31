"""Freeze installed jars and JSON content, run a J cohort, then reconcile events.

No compilation or parameter tuning occurs during a cohort. The default is the
bundled diagnostic pool; --pool selects a content-addressed repository pool.
"""
import argparse
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
from .full_match import verify

ROOT = Path(__file__).resolve().parents[2]


def sha256(path):
    """Fingerprint exact executable/source bytes."""
    return hashlib.sha256(path.read_bytes()).hexdigest()


def frozen_content(root):
    """Fingerprint every repository JSON input that could affect a match."""
    return {path.relative_to(root).as_posix(): sha256(path)
            for path in sorted((root / "data").rglob("*.json")) if path.is_file()}


def main():
    """Create a fresh, self-contained executable snapshot before evaluating any seeds."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("out", type=Path)
    parser.add_argument("--count", type=int, default=20)
    parser.add_argument("--seed", type=int, default=1101100000)
    parser.add_argument("--pool", type=Path, help="Pool JSON under repository data/")
    parser.add_argument("--best-of", type=int, choices=(1, 3, 5), default=3)
    parser.add_argument("--force-map", help="Map ID to select in every BO1")
    args = parser.parse_args()
    args.out = args.out.resolve()
    if not 1 <= args.count <= 1000 or not -(2**63) <= args.seed <= 2**63 - args.count:
        parser.error("Invalid series count or 64-bit seed range")
    if args.force_map and args.best_of != 1:
        parser.error("--force-map requires --best-of 1")
    pool = None
    pool_name = "bundled diagnostic"
    if args.pool is not None:
        pool = (ROOT / args.pool).resolve()
        try:
            pool.relative_to((ROOT / "data").resolve())
        except ValueError:
            parser.error("--pool must be inside repository data/")
        if not pool.is_file() or pool.suffix != ".json":
            parser.error("--pool must name an existing JSON file")
        pool_name = pool.relative_to(ROOT).as_posix()
        if args.force_map and args.force_map not in {entry["id"] for entry in json.loads(pool.read_text())["maps"]}:
            parser.error("--force-map is not in selected pool")
    content_before = frozen_content(ROOT)
    jars = sorted((ROOT / "batch/build/install/batch/lib").glob("*.jar"))
    if len(jars) != 2:
        parser.error("Run ./gradlew :batch:installDist first (expected engine and batch jars)")
    args.out.mkdir(parents=True, exist_ok=False)
    libs = args.out / "lib"
    libs.mkdir()
    before = {p.name: sha256(p) for p in jars}
    for source in jars:
        shutil.copyfile(source, libs / source.name)
    if before != {p.name: sha256(p) for p in jars} or before != {p.name: sha256(libs / p.name) for p in jars}:
        raise RuntimeError("Installed artifacts changed during freeze; do not use this snapshot")
    java = str(Path(os.environ["JAVA_HOME"]) / "bin/java") if "JAVA_HOME" in os.environ else "java"
    version = subprocess.run([java, "-version"], capture_output=True, text=True, check=True)
    sources = sorted(p for base in ("engine/src/main", "batch/src/main", "tools/refstats")
                     for p in (ROOT / base).rglob("*") if p.is_file() and p.suffix in (".java", ".py"))
    manifest = dict(schemaVersion=1, purpose="Frozen J-series evidence; no tuning",
                    baseCommit=subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=ROOT, text=True).strip(),
                    workingTree="Includes uncommitted work; executable jar hashes are authoritative",
                    java=(version.stdout + version.stderr).strip(), jars=before,
                    contentSha256=content_before,
                    sourceSha256={p.relative_to(ROOT).as_posix(): sha256(p) for p in sources},
                    protocol=dict(series=args.count, firstSeed=args.seed, bestOf=args.best_of,
                                  forceMap=args.force_map or "", pool=pool_name,
                                  serialBudget=2000, parallelBudget=37, replayBudget=1, parallelWorkers=2))
    (args.out / "manifest.json").write_text(json.dumps(manifest, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    subprocess.run([java, "-Xmx768m", "-cp", str(libs / "*"),
                    "io.github.unofficialret3.cssim.batch.MatchAcceptance", str(args.out / "cohort"),
                    str(args.count), str(args.seed), str(pool) if pool is not None else "diagnostic",
                    str(args.best_of), *([args.force_map] if args.force_map else [])], cwd=ROOT, check=True)
    results = {p.name: verify(p) for p in sorted((args.out / "cohort").glob("series-*"))}
    if len(results) != args.count:
        raise AssertionError("Missing cohort output")
    (args.out / "python-verification.json").write_text(json.dumps(results, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    if before != {p.name: sha256(libs / p.name) for p in jars}:
        raise RuntimeError("Frozen executable changed during cohort")
    if content_before != frozen_content(ROOT):
        raise RuntimeError("Repository JSON content changed during cohort")
    print(f"Verified frozen artifacts and all metrics for {len(results)} series.")


if __name__ == "__main__":
    main()
