"""Verify all frozen Gate 4 equipment replays and summarize survivor gear."""
import argparse
import csv
import gzip
import hashlib
import json
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT))
from tools.refstats.gate4_control import validate_manifest  # noqa: E402
from tools.refstats.gate4_equipment_metrics import (  # noqa: E402
    aggregate_equipment, measure_equipment_series)
from tools.refstats.run_match_acceptance import frozen_content  # noqa: E402


def sha256(path):
    """Hash exact evidence bytes without loading a complete file."""
    digest = hashlib.sha256()
    with Path(path).open('rb') as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b''):
            digest.update(chunk)
    return digest.hexdigest()


def verify_survivor_counts(sidecar, players_csv):
    """Reconcile physical alive rows to frozen per-player series statistics."""
    observed = {player: 0 for player in range(1, 11)}
    with gzip.open(sidecar, 'rt', encoding='utf-8') as stream:
        for line in stream:
            row = json.loads(line)
            observed[row['player']] += int(row['alive'])
    with Path(players_csv).open(newline='', encoding='utf-8') as stream:
        expected = {int(row['player']): int(row['survived']) for row in csv.DictReader(stream)}
    if observed != expected:
        raise ValueError(f'Physical survivor counts differ from verified series statistics: {sidecar}')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('manifest', type=Path)
    parser.add_argument('control', type=Path)
    parser.add_argument('equipment', type=Path)
    args = parser.parse_args()
    arms = validate_manifest(json.loads(args.manifest.read_text()))
    output = {'schemaVersion': 1, 'controlManifestSha256': sha256(args.manifest),
              'controlReportSha256': sha256(args.control / 'control-report.json'),
              'analysisSourceSha256': {str(path.relative_to(ROOT)): sha256(path) for path in (
                  ROOT / 'docs/j/gate4-equipment/Gate4EquipmentBatch.java',
                  ROOT / 'docs/j/gate4-equipment/capture-equipment.py',
                  ROOT / 'docs/j/gate4-equipment/report-equipment.py',
                  ROOT / 'tools/refstats/gate4_equipment_metrics.py')},
              'arms': {}}
    content = frozen_content(ROOT)
    for arm in arms:
        name = arm['name']
        control = args.control / name
        equipment = args.equipment / name
        frozen = json.loads((control / 'manifest.json').read_text())
        if frozen['contentSha256'] != content:
            raise ValueError(f'Frozen content drift: {name}')
        signatures = json.loads((control / 'cohort/signatures.json').read_text())
        ledger = [json.loads(line) for line in
                  (equipment / 'equipment-signatures.jsonl').read_text().splitlines()]
        if len(signatures) != arm['count'] or len(ledger) != arm['count']:
            raise ValueError(f'Incomplete declared equipment arm: {name}')
        measured = []
        for index, (signature, record) in enumerate(zip(signatures, ledger), 1):
            sidecar = equipment / 'equipment' / f'series-{index:04d}.jsonl.gz'
            series = control / 'cohort' / f'series-{index:04d}'
            if signature['aborted'] or signature['seed'] != record['seed'] or \
                    signature['eventHash'] != record['eventHash'] or \
                    record['sidecarSha256'] != sha256(sidecar):
                raise ValueError(f'Event or sidecar drift: {name} {index}')
            facts = measure_equipment_series(sidecar, series / 'round-loadouts.json')
            verify_survivor_counts(sidecar, series / 'players.csv')
            if len(facts['rounds']) != record['rounds']:
                raise ValueError(f'Round-count drift: {name} {index}')
            measured.append(facts)
        output['arms'][name] = {'series': len(measured),
                                'equipmentSignaturesSha256': sha256(
                                    equipment / 'equipment-signatures.jsonl'),
                                'survivorEquipment': aggregate_equipment(measured)}
        print('EQUIPMENT_REDUCED', name, flush=True)
    destination = args.equipment / 'report.json'
    if destination.exists():
        raise FileExistsError(destination)
    destination.write_text(json.dumps(output, indent=2, sort_keys=True) + '\n')
    print('EQUIPMENT_REPORT_READY', sha256(destination), flush=True)


if __name__ == '__main__':
    main()
