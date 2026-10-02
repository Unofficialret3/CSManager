"""Capture the frozen Gate 4 control with read-only flash effect observations."""
import argparse
from concurrent.futures import ThreadPoolExecutor
import hashlib
import json
from pathlib import Path
import shutil
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT))
from tools.refstats.gate4_control import validate_manifest  # noqa: E402
from flash_metrics import measure_series as measure_flash_series  # noqa: E402
from tools.refstats.run_match_acceptance import frozen_content  # noqa: E402

SOURCES = ('docs/j/gate4-flash/Gate4FlashBatch.java',
           'docs/j/gate4-flash/capture-flashes.py',
           'docs/j/gate4-flash/report-flashes.py',
           'docs/j/gate4-flash/flash_metrics.py',
           'tools/refstats/full_match.py',
           'tools/refstats/gate4_control.py',
           'tools/refstats/run_match_acceptance.py',
           'data/calibration/2026-09-29-gate4/FLASH-MECHANISM.json.txt',
           'docs/j/gate4-flash/PROTOCOL.md')
SOURCES += tuple(str(p.relative_to(ROOT)) for p in sorted((ROOT / 'tools/refstats').glob('*.py'))
                 if str(p.relative_to(ROOT)) not in SOURCES)


def sha256(path):
    """Hash exact artifact bytes with bounded memory."""
    digest = hashlib.sha256()
    with Path(path).open('rb') as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b''):
            digest.update(chunk)
    return digest.hexdigest()


def freeze_runtime(output, observer, manifest):
    """Freeze the built observer runtime and require its exact identity on resume."""
    source_hashes = {path: sha256(ROOT / path) for path in SOURCES}
    mechanism = json.loads((ROOT / 'data/calibration/2026-09-29-gate4/FLASH-MECHANISM.json.txt').read_text())
    observer_hashes = {path: sha256(observer / path) for path in mechanism['observerSourceSha256']}
    if observer_hashes != mechanism['observerSourceSha256']:
        raise ValueError('Reviewed flash observer source drift')
    installed = observer / 'batch/build/install/batch/lib'
    expected_jars = {name: details['observerJarSha256'] for name, details in mechanism['runtimeDelta'].items()}
    if {p.name: sha256(p) for p in installed.glob('*.jar')} != expected_jars:
        raise ValueError('Reviewed flash executable drift')
    java_version = subprocess.run(['java', '-version'], capture_output=True, text=True,
                                  check=True).stderr.strip()
    metadata = output / 'runtime-manifest.json'
    if metadata.exists():
        frozen = json.loads(metadata.read_text())
        if frozen['controlManifestSha256'] != sha256(manifest) or frozen['observerSourceSha256'] != observer_hashes or frozen['analysisSourceSha256'] != source_hashes or frozen['contentSha256'] != frozen_content(ROOT):
            raise ValueError('Flash observer source or content drift on resume')
        actual = {str(p.relative_to(output)): sha256(p) for folder in ('lib', 'classes')
                  for p in sorted((output / folder).rglob('*')) if p.is_file()}
        if actual != frozen['runtimeSha256'] or java_version != frozen['javaVersion']:
            raise ValueError('Flash runtime or Java version drift')
        return
    output.mkdir(parents=True, exist_ok=True)
    shutil.copytree(installed, output / 'lib')
    if {p.name: sha256(p) for p in (output / 'lib').glob('*.jar')} != expected_jars:
        raise ValueError('Flash executable changed during copy')
    classes = output / 'classes'
    classes.mkdir()
    subprocess.run(['javac', '-cp', str(output / 'lib/*'), '-d', str(classes),
                    str(ROOT / 'docs/j/gate4-flash/Gate4FlashBatch.java')], cwd=ROOT, check=True)
    runtime = {str(p.relative_to(output)): sha256(p)
               for folder in ('lib', 'classes') for p in sorted((output / folder).rglob('*')) if p.is_file()}
    frozen = dict(schemaVersion=1, controlManifestSha256=sha256(manifest), analysisSourceSha256=source_hashes,
                  observerSourceSha256=observer_hashes, observerCommit=mechanism["observerCommit"],
                  contentSha256=frozen_content(ROOT), runtimeSha256=runtime,
                  sourceCommit=subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=ROOT, text=True).strip(),
                  javaVersion=java_version)
    metadata.write_text(json.dumps(frozen, sort_keys=True, indent=2) + '\n')


def capture_arm(control, output, arm, pool):
    """Capture one complete arm, reconciling each unit before retaining its ledger row."""
    name = arm['name']
    directory = control / name
    frozen = json.loads((directory / 'manifest.json').read_text())
    if frozen['contentSha256'] != frozen_content(ROOT):
        raise ValueError(f'Frozen content drift: {name}')
    signatures = json.loads((directory / 'cohort/signatures.json').read_text())
    if len(signatures) != arm['count'] or any(s['aborted'] for s in signatures):
        raise ValueError(f'Incomplete or aborted control: {name}')
    target = output / name
    sidecars = target / 'flashes'
    sidecars.mkdir(parents=True, exist_ok=True)
    ledger = target / 'flash-signatures.jsonl'
    records = [json.loads(line) for line in ledger.read_text().splitlines()] if ledger.exists() else []
    if len(records) > arm['count']:
        raise ValueError(f'Too many recorded flash units: {name}')
    for index, record in enumerate(records, 1):
        expected = signatures[index - 1]
        if record['index'] != index or any(record[k] != expected[k] for k in
                ('seed', 'eventHash', 'statisticsHash', 'replayHash')) or \
                sha256(sidecars / f'series-{index:04d}.jsonl.gz') != record['sidecarSha256']:
            raise ValueError(f'Recorded flash drift: {name} {index}')
    for first in range(len(records) + 1, arm['count'] + 1, 50):
        last = min(first + 49, arm['count'])
        command = ['java', '-Xmx768m', '-cp', f'{output / "classes"}:{output / "lib"}/*',
                   'Gate4FlashBatch', str(sidecars), str(arm['firstSeed']), str(first), str(last),
                   str(ROOT / pool), str(arm['bestOf'])]
        if arm['forceMap']:
            command.append(arm['forceMap'])
        process = subprocess.Popen(command, cwd=ROOT, stdout=subprocess.PIPE,
                                   stderr=subprocess.PIPE, text=True)
        count = 0
        try:
            for line in process.stdout:
                record = json.loads(line)
                index = record['index']
                if index != first + count:
                    raise ValueError(f'Flash unit ordering drift: {name}')
                expected = signatures[index - 1]
                if expected['seed'] != arm['firstSeed'] + index - 1 or any(record[k] != expected[k]
                        for k in ('seed', 'eventHash', 'statisticsHash', 'replayHash')):
                    raise ValueError(f'Flash event/statistics/replay mismatch: {name} {index}')
                sidecar = sidecars / f'series-{index:04d}.jsonl.gz'
                series = directory / 'cohort' / f'series-{index:04d}'
                measured = measure_flash_series(sidecar, series, expected['replayHash'])
                if measured['eventHash'] != record['eventHash'] or \
                        measured['exposures'] != record['exposures']:
                    raise ValueError(f'Independent flash reconciliation failed: {name} {index}')
                record.update(rounds=len(measured['rounds']), sidecarSha256=sha256(sidecar),
                              postBuySha256=sha256(series / 'round-loadouts.json'))
                with ledger.open('a') as writer:
                    writer.write(json.dumps(record, sort_keys=True) + '\n')
                count += 1
            error = process.stderr.read()
            if process.wait() != 0 or count != last - first + 1:
                raise RuntimeError(f'Flash capture failed: {name} {first}-{last}: {error}')
        finally:
            if process.poll() is None:
                process.kill()
                process.wait()
        print('FLASH_CHUNK', name, first, last, flush=True)
    if frozen['contentSha256'] != frozen_content(ROOT):
        raise ValueError(f'Frozen content drift after arm: {name}')
    print('FLASH_READY', name, arm['count'], flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('manifest', type=Path)
    parser.add_argument('control', type=Path)
    parser.add_argument('output', type=Path)
    parser.add_argument('--observer-worktree', type=Path, required=True)
    parser.add_argument('--workers', type=int, default=4)
    args = parser.parse_args()
    if not 1 <= args.workers <= 8:
        raise ValueError('workers must be 1..8')
    manifest = json.loads(args.manifest.read_text())
    arms = validate_manifest(manifest)
    args.control = args.control.resolve()
    args.output = args.output.resolve()
    freeze_runtime(args.output, args.observer_worktree.resolve(), args.manifest)
    with ThreadPoolExecutor(max_workers=args.workers) as workers:
        list(workers.map(lambda arm: capture_arm(args.control, args.output, arm, manifest['pool']), arms))
    freeze_runtime(args.output, args.observer_worktree.resolve(), args.manifest)


if __name__ == '__main__':
    main()
