import concurrent.futures
import hashlib
import json
import subprocess
from pathlib import Path

root = Path.cwd()
control = json.loads((root / 'data/calibration/2026-09-29-gate4/CONTROL.json').read_text())
arms = [a for a in control['arms'] if a['name'] in ('map4-bo1', 'map6-bo1')]
out = root / 'generated/gate4-diagnostic/action-zone-full'
out.mkdir(parents=True, exist_ok=True)
sha = lambda p: hashlib.sha256(Path(p).read_bytes()).hexdigest()
libs = sorted((root / 'batch/build/install/batch/lib').glob('*.jar'))
assert libs
manifest = {'schemaVersion': 1, 'purpose': 'additive action-zone diagnostic on frozen untreated control',
            'controlManifestSha256': sha(root / 'data/calibration/2026-09-29-gate4/CONTROL.json'),
            'observerSourceSha256': sha(root / 'batch/src/main/java/io/github/unofficialret3/cssim/batch/Gate4SpatialCapture.java'),
            'jars': {p.name: sha(p) for p in libs}, 'arms': arms}
manifest_path = out / 'manifest.json'
if manifest_path.exists():
    assert json.loads(manifest_path.read_text()) == manifest
else:
    manifest_path.write_text(json.dumps(manifest, indent=2, sort_keys=True) + '\n')

def capture(task):
    arm, index, expected = task
    path = out / arm['name'] / f'series-{index:04d}.jsonl.gz'
    cmd = ['java', '-Xmx768m', '-cp', str(root / 'batch/build/install/batch/lib/*'),
           'io.github.unofficialret3.cssim.batch.Gate4SpatialCapture', str(path),
           str(expected['seed']), str(root / control['pool']), '1', arm['forceMap']]
    completed = subprocess.run(cmd, cwd=root, capture_output=True, text=True, check=True)
    if completed.stdout.strip() != expected['eventHash']:
        raise ValueError(f"Event mismatch: {arm['name']} {index}")
    return {'series': index, 'seed': expected['seed'], 'eventHash': expected['eventHash'],
            'sidecarSha256': sha(path)}

for arm in arms:
    arm_out = out / arm['name']
    arm_out.mkdir(exist_ok=True)
    signatures = json.loads((root / 'generated/gate4-control' / arm['name'] / 'cohort/signatures.json').read_text())
    assert len(signatures) == arm['count']
    ledger = arm_out / 'signatures.jsonl'
    recorded = [json.loads(line) for line in ledger.read_text().splitlines()] if ledger.exists() else []
    for i, row in enumerate(recorded, 1):
        expected = signatures[i-1]
        path = arm_out / f'series-{i:04d}.jsonl.gz'
        assert row['series'] == i and row['seed'] == expected['seed'] and row['eventHash'] == expected['eventHash']
        assert path.is_file() and row['sidecarSha256'] == sha(path)
    tasks = [(arm, i, signatures[i-1]) for i in range(len(recorded)+1, arm['count']+1)]
    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
        for row in pool.map(capture, tasks):
            with ledger.open('a') as f:
                f.write(json.dumps(row, sort_keys=True) + '\n')
            if row['series'] % 25 == 0:
                print(arm['name'], row['series'], flush=True)
    print(arm['name'], 'complete', flush=True)
