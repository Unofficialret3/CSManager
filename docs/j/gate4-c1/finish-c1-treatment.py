"""Finish exact C1 spatial captures and report after all event arms verify."""
from pathlib import Path
import hashlib
import json
import subprocess
import sys
import time

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT))
sys.path.insert(0, str(Path(__file__).resolve().parent))
from gate4_pair_report import validate_pair_identity  # noqa: E402
from tools.refstats.run_match_acceptance import frozen_content  # noqa: E402

MANIFEST = ROOT / 'docs/j/gate4-c1/training.json'
BASELINE = ROOT / 'generated/gate4-c1/training/baseline'
TREATMENT = ROOT / 'generated/gate4-c1/training/c1'
ARMS = json.loads(MANIFEST.read_text())['arms']


def sha256(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


while True:
    ready = True
    for arm in ARMS:
        file = TREATMENT / arm['name'] / 'python-verification.json'
        if not file.is_file():
            ready = False
            break
        try:
            verified = json.loads(file.read_text())
        except json.JSONDecodeError:
            ready = False
            break
        if len(verified) != arm['count']:
            ready = False
            break
    if ready:
        time.sleep(10)
        if all(len(json.loads((TREATMENT / arm['name'] / 'python-verification.json').read_text()))
               == arm['count'] for arm in ARMS):
            break
    time.sleep(30)

for arm in ARMS:
    validate_pair_identity(BASELINE, TREATMENT, arm['name'])
    frozen = json.loads((TREATMENT / arm['name'] / 'manifest.json').read_text())
    if frozen['contentSha256'] != frozen_content(ROOT):
        raise RuntimeError(f"Treatment content drift: {arm['name']}")
    if not all(not row['aborted'] for row in json.loads(
            (TREATMENT / arm['name'] / 'cohort/signatures.json').read_text())):
        raise RuntimeError(f"Aborted treatment series: {arm['name']}")
print('ALL_TREATMENT_EVENTS_VERIFIED', flush=True)
subprocess.run([sys.executable, str(ROOT / 'docs/j/gate4-c1/capture-spatial-batch.py'),
                str(MANIFEST), str(TREATMENT), '--workers', '5'], cwd=ROOT, check=True)
subprocess.run([sys.executable, '-m', 'tools.refstats.gate4_control',
                str(MANIFEST), str(TREATMENT), '--report'], cwd=ROOT, check=True)
print('TREATMENT_READY', sha256(TREATMENT / 'control-report.json'), flush=True)
