"""Replay frozen Gate 4 control arms for exact physical end-round equipment."""
import argparse
from concurrent.futures import ThreadPoolExecutor
import gzip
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
    """Hash exact sidecar bytes."""
    digest = hashlib.sha256()
    with Path(path).open('rb') as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b''):
            digest.update(chunk)
    return digest.hexdigest()


def validate_sidecar(sidecar, series):
    """Require ten ordered physical inventories for every verified round."""
    expected = json.loads((series / 'round-loadouts.json').read_text())['rounds']
    with gzip.open(sidecar, 'rt', encoding='utf-8') as stream:
        rows = [json.loads(line) for line in stream]
    if len(rows) != 10 * len(expected):
        raise ValueError(f'Incomplete end-round equipment: {sidecar}')
    for index, round_row in enumerate(expected):
        group = rows[index * 10:(index + 1) * 10]
        key = round_row['mapIndex'], round_row['roundIndex']
        if [row['player'] for row in group] != list(range(1, 11)) or \
                any(row['schemaVersion'] != 1 or (row['mapIndex'], row['roundIndex']) != key
                    or row['armor'] < 0 or row['smokes'] < 0 or row['flashes'] < 0
                    for row in group):
            raise ValueError(f'Invalid ordered end-round equipment: {sidecar} {key}')
    return len(expected)


def capture_arm(control, output_root, arm, pool, class_dir):
    """Resume one arm only after confirming content, events and recorded sidecars."""
    name = arm['name']
    directory = control / name
    frozen = json.loads((directory / 'manifest.json').read_text())
    if frozen['contentSha256'] != frozen_content(ROOT):
        raise ValueError(f'Frozen content drift before {name}')
    signatures = json.loads((directory / 'cohort/signatures.json').read_text())
    if len(signatures) != arm['count'] or any(row['aborted'] for row in signatures):
        raise ValueError(f'Incomplete or aborted control arm: {name}')
    target = output_root / name
    spatial = target / 'equipment'
    spatial.mkdir(parents=True, exist_ok=True)
    ledger = target / 'equipment-signatures.jsonl'
    records = [json.loads(line) for line in ledger.read_text().splitlines()] if ledger.exists() else []
    if len(records) > arm['count']:
        raise ValueError(f'Equipment ledger exceeds declared arm: {name}')
    for index, record in enumerate(records, 1):
        expected = signatures[index - 1]
        sidecar = spatial / f'series-{index:04d}.jsonl.gz'
        if record['seed'] != expected['seed'] or record['eventHash'] != expected['eventHash'] \
                or record['sidecarSha256'] != sha256(sidecar):
            raise ValueError(f'Recorded equipment drift: {name} {index}')
    for first in range(len(records) + 1, arm['count'] + 1, 50):
        last = min(first + 49, arm['count'])
        command = ['java', '-Xmx768m', '-cp', f'{class_dir}:{directory / "lib"}/*',
                   'Gate4EquipmentBatch', str(spatial), str(arm['firstSeed']),
                   str(first), str(last), str(ROOT / pool), str(arm['bestOf'])]
        if arm['forceMap']:
            command.append(arm['forceMap'])
        process = subprocess.Popen(command, cwd=ROOT, stdout=subprocess.PIPE,
                                   stderr=subprocess.PIPE, text=True)
        count = 0
        for line in process.stdout:
            fields = line.strip().split()
            if len(fields) != 3:
                process.kill()
                raise ValueError(f'Malformed equipment batch output: {line!r}')
            index, seed, event_hash = int(fields[0]), int(fields[1]), fields[2]
            expected = signatures[index - 1]
            if index != first + count or seed != expected['seed'] or event_hash != expected['eventHash']:
                process.kill()
                raise ValueError(f'Equipment replay mismatch: {name} {index}')
            sidecar = spatial / f'series-{index:04d}.jsonl.gz'
            rounds = validate_sidecar(sidecar, directory / 'cohort' / f'series-{index:04d}')
            record = {'seed': seed, 'eventHash': event_hash, 'rounds': rounds,
                      'sidecarSha256': sha256(sidecar)}
            with ledger.open('a') as writer:
                writer.write(json.dumps(record, sort_keys=True) + '\n')
            count += 1
        error = process.stderr.read()
        if process.wait() != 0 or count != last - first + 1:
            raise RuntimeError(f'Equipment batch failed: {name} {first}-{last}: {error}')
        print('EQUIPMENT_CHUNK', name, first, last, flush=True)
    if frozen['contentSha256'] != frozen_content(ROOT):
        raise ValueError(f'Frozen content drift after {name}')
    print('EQUIPMENT_READY', name, len(records) if len(records) == arm['count'] else arm['count'], flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('manifest', type=Path)
    parser.add_argument('control', type=Path)
    parser.add_argument('output', type=Path)
    parser.add_argument('--workers', type=int, default=5)
    args = parser.parse_args()
    if not 1 <= args.workers <= 8:
        raise ValueError('workers must be 1..8')
    manifest = json.loads(args.manifest.read_text())
    arms = validate_manifest(manifest)
    class_dir = Path('/tmp/gate4-equipment-helper')
    class_dir.mkdir(exist_ok=True)
    subprocess.run(['javac', '-cp', str(ROOT / 'batch/build/install/batch/lib/*'),
                    '-d', str(class_dir), str(ROOT / 'docs/j/gate4-equipment/Gate4EquipmentBatch.java')],
                   cwd=ROOT, check=True)
    args.output.mkdir(parents=True, exist_ok=True)
    with ThreadPoolExecutor(max_workers=args.workers) as workers:
        list(workers.map(lambda arm: capture_arm(args.control, args.output, arm,
                                                manifest['pool'], class_dir), arms))


if __name__ == '__main__':
    main()
