"""Resume exact Gate 4 spatial sidecars with one loaded content bundle per 50 series."""
import argparse
from concurrent.futures import ThreadPoolExecutor
import hashlib
import json
from pathlib import Path
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT))
from tools.refstats.gate4_control import validate_manifest  # noqa: E402
from tools.refstats.run_match_acceptance import frozen_content  # noqa: E402


def sha256(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def capture_arm(root, arm, pool, class_dir):
    """Resume one verified arm, rejecting drift and recording each complete output."""
    directory = root / arm['name']
    frozen = json.loads((directory / 'manifest.json').read_text())
    if frozen['contentSha256'] != frozen_content(ROOT):
        raise ValueError(f"Content changed before {arm['name']}")
    signatures = json.loads((directory / 'cohort/signatures.json').read_text())
    if len(signatures) != arm['count'] or any(row['aborted'] for row in signatures):
        raise ValueError(f"Incomplete/aborted acceptance signatures: {arm['name']}")
    spatial = directory / 'spatial'
    spatial.mkdir(exist_ok=True)
    ledger = directory / 'spatial-signatures.jsonl'
    records = [json.loads(line) for line in ledger.read_text().splitlines()] if ledger.exists() else []
    for index, record in enumerate(records, 1):
        signature = signatures[index - 1]
        output = spatial / f'series-{index:04d}.jsonl.gz'
        if record['seed'] != signature['seed'] or record['eventHash'] != signature['eventHash'] or not output.is_file() or record['sidecarSha256'] != sha256(output):
            raise ValueError(f"Recorded sidecar mismatch: {arm['name']} {index}")
    if len(records) > arm['count']:
        raise ValueError('Spatial ledger exceeds declared count')
    for first in range(len(records) + 1, arm['count'] + 1, 50):
        last = min(first + 49, arm['count'])
        args = ['java', '-Xmx768m', '-cp', f'{class_dir}:{directory / "lib"}/*',
                'Gate4SpatialBatch', str(spatial), str(arm['firstSeed']),
                str(first), str(last), str(ROOT / pool), str(arm['bestOf'])]
        if arm['forceMap']:
            args.append(arm['forceMap'])
        process = subprocess.Popen(args, cwd=ROOT, stdout=subprocess.PIPE,
                                   stderr=subprocess.PIPE, text=True)
        count = 0
        for line in process.stdout:
            fields = line.strip().split()
            if len(fields) != 3:
                process.kill()
                raise ValueError(f"Malformed spatial batch output: {line!r}")
            index, seed, event_hash = int(fields[0]), int(fields[1]), fields[2]
            expected = signatures[index - 1]
            if index != first + count or seed != expected['seed'] or event_hash != expected['eventHash']:
                process.kill()
                raise ValueError(f"Spatial/event mismatch: {arm['name']} {index}")
            output = spatial / f'series-{index:04d}.jsonl.gz'
            record = {'seed': seed, 'eventHash': event_hash,
                      'sidecarSha256': sha256(output)}
            with ledger.open('a') as writer:
                writer.write(json.dumps(record, sort_keys=True) + '\n')
            count += 1
        error = process.stderr.read()
        if process.wait() != 0 or count != last - first + 1:
            raise RuntimeError(f"Spatial batch failed: {arm['name']} {first}-{last}: {error}")
        print('SPATIAL_CHUNK', arm['name'], first, last, flush=True)
    if frozen['contentSha256'] != frozen_content(ROOT):
        raise ValueError(f"Content changed during {arm['name']}")
    print('SPATIAL_READY', arm['name'], len(signatures), flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('manifest', type=Path)
    parser.add_argument('root', type=Path)
    parser.add_argument('--workers', type=int, default=5)
    args = parser.parse_args()
    if not 1 <= args.workers <= 8:
        raise ValueError('workers must be 1..8')
    manifest = json.loads(args.manifest.read_text())
    arms = validate_manifest(manifest)
    helper = ROOT / 'docs/j/gate4-c1/Gate4SpatialBatch.java'
    class_dir = Path('/tmp/gate4-c1-helper')
    class_dir.mkdir(exist_ok=True)
    subprocess.run(['javac', '-cp', str(ROOT / 'batch/build/install/batch/lib/*'),
                    '-d', str(class_dir), str(helper)], cwd=ROOT, check=True)
    with ThreadPoolExecutor(max_workers=args.workers) as workers:
        list(workers.map(lambda arm: capture_arm(args.root, arm, manifest['pool'], class_dir), arms))


if __name__ == '__main__':
    main()
