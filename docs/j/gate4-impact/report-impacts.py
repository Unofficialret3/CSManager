"""Reverify every frozen impact sidecar before reporting complete-series uncertainty."""
import argparse
import hashlib
import json
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT))
from tools.refstats.gate4_control import validate_manifest  # noqa: E402
from tools.refstats.gate4_impact_metrics import measure_impact_series, summarize_impacts  # noqa: E402
from tools.refstats.run_match_acceptance import frozen_content  # noqa: E402


def sha256(path):
    """Hash exact artifact bytes."""
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('manifest', type=Path)
    parser.add_argument('control', type=Path)
    parser.add_argument('capture', type=Path)
    args = parser.parse_args()
    destination = args.capture / 'report.json'
    if destination.exists():
        raise FileExistsError(destination)
    arms = validate_manifest(json.loads(args.manifest.read_text()))
    frozen = json.loads((args.capture / 'runtime-manifest.json').read_text())
    if frozen['contentSha256'] != frozen_content(ROOT):
        raise ValueError('Frozen impact input content drift')
    for relative, digest in frozen['analysisSourceSha256'].items():
        if sha256(ROOT / relative) != digest:
            raise ValueError(f'Frozen impact observer source drift: {relative}')
    actual_runtime = {str(p.relative_to(args.capture)): sha256(p) for folder in ('lib', 'classes')
                      for p in sorted((args.capture / folder).rglob('*')) if p.is_file()}
    if actual_runtime != frozen['runtimeSha256']:
        raise ValueError('Frozen impact runtime drift')
    output = dict(schemaVersion=1, controlManifestSha256=sha256(args.manifest),
                  controlReportSha256=sha256(args.control / 'control-report.json'),
                  runtimeManifestSha256=sha256(args.capture / 'runtime-manifest.json'),
                  reportSourceSha256=sha256(Path(__file__)), arms={})
    for arm in arms:
        name = arm['name']
        directory = args.control / name / 'cohort'
        expected = json.loads((directory / 'signatures.json').read_text())
        ledger = args.capture / name / 'impact-signatures.jsonl'
        records = [json.loads(line) for line in ledger.read_text().splitlines()]
        sidecars = args.capture / name / 'impacts'
        if len(records) != arm['count'] or len(expected) != arm['count'] or \
                len(list(sidecars.glob('series-*.jsonl.gz'))) != arm['count']:
            raise ValueError(f'Incomplete or orphan impact evidence: {name}')
        measured = []
        for index, (signature, record) in enumerate(zip(expected, records), 1):
            series = directory / f'series-{index:04d}'
            sidecar = sidecars / f'series-{index:04d}.jsonl.gz'
            if signature['aborted'] or record['index'] != index or \
                    record['seed'] != arm['firstSeed'] + index - 1 or any(record[k] != signature[k]
                    for k in ('seed', 'eventHash', 'statisticsHash', 'replayHash')) or \
                    record['sidecarSha256'] != sha256(sidecar) or \
                    record['postBuySha256'] != sha256(series / 'round-loadouts.json'):
                raise ValueError(f'Exact impact signature/input drift: {name} {index}')
            facts = measure_impact_series(sidecar, series, signature['replayHash'])
            if facts['eventHash'] != record['eventHash'] or len(facts['rounds']) != record['rounds'] or \
                    sum(len(r['impacts']) for r in facts['rounds']) != record['impacts']:
                raise ValueError(f'Independent impact reconciliation drift: {name} {index}')
            measured.append(facts)
        output['arms'][name] = dict(signatureSha256=sha256(ledger), metrics=summarize_impacts(measured))
        print('IMPACT_REDUCED', name, flush=True)
    destination.write_text(json.dumps(output, indent=2, sort_keys=True) + '\n')
    print('IMPACT_REPORT_READY', sha256(destination), flush=True)


if __name__ == '__main__':
    main()
