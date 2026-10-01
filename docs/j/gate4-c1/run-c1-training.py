"""Apply the predeclared C1 patch and run the exact paired training treatment."""
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
import argparse
import hashlib
import json
import subprocess
import sys
import time

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT))
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--resume-tested', action='store_true',
                    help='resume after a recorded successful offline Gradle test run')
args = parser.parse_args()
MANIFEST = ROOT / 'docs/j/gate4-c1/training.json'
BASELINE = ROOT / 'generated/gate4-c1/training/baseline'
OUT = ROOT / 'generated/gate4-c1/training/c1'
PATCH = ROOT / 'docs/j/gate4-c1/c1-template.patch'
HELPER = ROOT / 'docs/j/gate4-c1/Gate4SpatialBatch.java'
CLASS_DIR = Path('/tmp/gate4-c1-helper')
ARMS = tuple(json.loads(MANIFEST.read_text())['arms'])
EXPECTED = {
    'ct-heavy.json': '20e1f1ea26c96444ed15c89dd4a67f61fa82d5122e5c5e3645d118062b2c6915',
    'ct-heavy-mid.json': 'f76942f908ebb42764ab96adbe435e1e0a2109f6572d9f6a40d4c2c762611a55',
    'ct-explore.json': '06ff07fa8914a65d1b7752445e9b9779180aafad390dfcbe7e4ab43f9c347042',
}


def sha256(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def command(*args):
    subprocess.run(args, cwd=ROOT, check=True)


def run_arm(arm):
    command(sys.executable, '-m', 'tools.refstats.gate4_control',
            str(MANIFEST), str(OUT), '--arm', arm['name'])
    print('TREATMENT_EVENTS', arm['name'], flush=True)


def capture_arm(arm):
    name = arm['name']
    directory = OUT / name
    from tools.refstats.run_match_acceptance import frozen_content
    frozen = json.loads((directory / 'manifest.json').read_text())
    if frozen['contentSha256'] != frozen_content(ROOT):
        raise RuntimeError(f'Content changed before spatial capture: {name}')
    signatures = json.loads((directory / 'cohort/signatures.json').read_text())
    if len(signatures) != arm['count'] or any(x['aborted'] for x in signatures):
        raise RuntimeError(f'Incomplete acceptance signatures: {name}')
    spatial = directory / 'spatial'
    spatial.mkdir()
    ledger = directory / 'spatial-signatures.jsonl'
    if ledger.exists():
        raise FileExistsError(ledger)
    for first in range(1, arm['count'] + 1, 50):
        last = min(first + 49, arm['count'])
        args = ['java', '-Xmx768m', '-cp', f'{CLASS_DIR}:{directory / "lib"}/*',
                'Gate4SpatialBatch', str(spatial), str(arm['firstSeed']),
                str(first), str(last), str(ROOT / 'data/match-pools/active-v1.json'),
                str(arm['bestOf'])]
        if arm['forceMap']:
            args.append(arm['forceMap'])
        process = subprocess.Popen(args, cwd=ROOT, stdout=subprocess.PIPE,
                                   stderr=subprocess.PIPE, text=True)
        count = 0
        for line in process.stdout:
            index, seed, event_hash = line.strip().split()
            index, seed = int(index), int(seed)
            signature = signatures[index - 1]
            if index != first + count or seed != signature['seed'] or event_hash != signature['eventHash']:
                process.kill()
                raise RuntimeError(f'Spatial/event mismatch: {name} {index} {seed}')
            output = spatial / f'series-{index:04d}.jsonl.gz'
            record = {'seed': seed, 'eventHash': event_hash,
                      'sidecarSha256': sha256(output)}
            with ledger.open('a') as writer:
                writer.write(json.dumps(record, sort_keys=True) + '\n')
            count += 1
        error = process.stderr.read()
        if process.wait() != 0 or count != last - first + 1:
            raise RuntimeError(f'Spatial batch failed: {name} {first}-{last}: {error}')
        print('TREATMENT_SPATIAL_CHUNK', name, first, last, flush=True)
    if frozen['contentSha256'] != frozen_content(ROOT):
        raise RuntimeError(f'Content changed during spatial capture: {name}')
    print('TREATMENT_SPATIAL_READY', name, flush=True)


while True:
    report = BASELINE / 'control-report.json'
    if report.is_file():
        try:
            parsed = json.loads(report.read_text())
        except json.JSONDecodeError:
            pass
        else:
            if set(parsed['arms']) == {arm['name'] for arm in ARMS}:
                time.sleep(10)
                if json.loads(report.read_text()) == parsed:
                    break
    time.sleep(30)

from tools.refstats.run_match_acceptance import frozen_content  # noqa: E402
frozen = json.loads((BASELINE / 'map1-bo1/manifest.json').read_text())
if OUT.exists():
    raise FileExistsError(f'Treatment output already exists: {OUT}')
if not args.resume_tested:
    if frozen['contentSha256'] != frozen_content(ROOT):
        raise RuntimeError('Baseline JSON changed before C1 treatment')
    command('git', 'apply', '--check', str(PATCH))
    command('git', 'apply', str(PATCH))
for name, expected in EXPECTED.items():
    if sha256(ROOT / 'data/tactics/templates' / name) != expected:
        raise RuntimeError(f'C1 template hash differs: {name}')
current = frozen_content(ROOT)
changed = {key for key, digest in frozen['contentSha256'].items() if current[key] != digest}
if changed != {f'data/tactics/templates/{name}' for name in EXPECTED}:
    raise RuntimeError(f'Unexpected changed JSON: {sorted(changed)}')
print('C1_PATCH_APPLIED', flush=True)
if not args.resume_tested:
    command('./gradlew', 'test')
installed = {p.name: sha256(p) for p in (ROOT / 'batch/build/install/batch/lib').glob('*.jar')}
if installed != frozen['jars']:
    raise RuntimeError('Installed executable differs from frozen baseline jars')
print('C1_TESTS_PASSED' if not args.resume_tested else 'C1_TESTS_EXTERNALLY_VERIFIED', flush=True)
CLASS_DIR.mkdir(exist_ok=True)
command('javac', '-cp', str(ROOT / 'batch/build/install/batch/lib/*'),
        '-d', str(CLASS_DIR), str(HELPER))
OUT.mkdir()
(OUT / 'CONTROL.json').write_bytes(MANIFEST.read_bytes())
with ThreadPoolExecutor(max_workers=5) as workers:
    list(workers.map(run_arm, ARMS))
with ThreadPoolExecutor(max_workers=5) as workers:
    list(workers.map(capture_arm, ARMS))
command(sys.executable, '-m', 'tools.refstats.gate4_control',
        str(MANIFEST), str(OUT), '--report')
print('TREATMENT_READY', sha256(OUT / 'control-report.json'), flush=True)
