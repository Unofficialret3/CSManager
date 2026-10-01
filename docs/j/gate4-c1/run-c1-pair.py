"""Build a paired C1 training report after both complete arm reports exist."""
from pathlib import Path
import hashlib
import json
import sys
import time

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(Path(__file__).resolve().parent))
sys.path.insert(0, str(ROOT))
from gate4_pair_report import compare_action_arm, compare_arm  # noqa: E402

BASELINE = ROOT / 'generated/gate4-c1/training/baseline'
TREATMENT = ROOT / 'generated/gate4-c1/training/c1'
# Resolve the two separately declared target maps first. A failed target
# rejects C1 without spending hours reducing unrelated nonregression arms.
ARMS = ('map4-bo1', 'map6-bo1', 'map1-bo1', 'map2-bo1',
        'map3-bo1', 'map5-bo1', 'map7-bo1', 'active-bo3')


def sha256(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def main():
    """Wait for complete reports, then calculate and freeze paired estimates."""
    for directory in (BASELINE, TREATMENT):
        while True:
            path = directory / 'control-report.json'
            if path.is_file():
                try:
                    report = json.loads(path.read_text())
                except json.JSONDecodeError:
                    pass
                else:
                    if set(report['arms']) == set(ARMS):
                        time.sleep(10)
                        if json.loads(path.read_text()) == report:
                            break
            time.sleep(30)

    output = {
        'schemaVersion': 1,
        'unit': 'paired complete match or BO3 series',
        'baselineReportSha256': sha256(BASELINE / 'control-report.json'),
        'treatmentReportSha256': sha256(TREATMENT / 'control-report.json'),
        'analysisSourceSha256': {str(p): sha256(p) for p in
                                 (Path(__file__).resolve().parent / 'gate4_pair_core.py',
                                  Path(__file__).resolve().parent / 'gate4_pair_report.py', Path(__file__))},
        'arms': {},
        'actionArms': {},
    }
    for arm in ARMS:
        output['arms'][arm] = compare_arm(BASELINE, TREATMENT, arm)
        primary = output['arms'][arm]['endpoints']['noSixRate']
        print('PAIRED_ARM', arm, 'noSixRate', json.dumps(primary, sort_keys=True), flush=True)
    for arm in ('map4-bo1', 'map6-bo1'):
        output['actionArms'][arm] = compare_action_arm(BASELINE, TREATMENT, arm)
        print('PAIRED_ACTION_ARM', arm, flush=True)
    path = ROOT / 'generated/gate4-c1/training/paired-report.json'
    if path.exists():
        raise FileExistsError(path)
    path.write_text(json.dumps(output, indent=2, sort_keys=True) + '\n')
    print('PAIRED_READY', sha256(path), flush=True)


if __name__ == '__main__':
    main()
