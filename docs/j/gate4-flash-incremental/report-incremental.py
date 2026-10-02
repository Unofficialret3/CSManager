"""Reverify every frozen marginal flash sidecar before reporting complete-series uncertainty."""
import argparse
import hashlib
import json
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT))
from tools.refstats.gate4_control import validate_manifest  # noqa: E402
from incremental import measure_series as measure_flash_series, summarize as summarize_flashes, validate_primary_report  # noqa: E402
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
    destination = args.capture / 'incremental-report.json'
    if destination.exists():
        raise FileExistsError(destination)
    primary = args.capture / 'report.json'
    if not primary.exists():
        raise ValueError('Full primary flash report must finish before marginal reduction')
    arms = validate_manifest(json.loads(args.manifest.read_text()))
    validate_primary_report(json.loads(primary.read_text()), sha256(args.manifest),
                            sha256(args.capture / 'runtime-manifest.json'),
                            sha256(args.control / 'control-report.json'),
                            sha256(ROOT / 'docs/j/gate4-flash/report-flashes.py'),
                            {a['name']: (a['count'], sha256(args.capture / a['name'] / 'flash-signatures.jsonl'))
                             for a in arms})
    sources = [Path(__file__), Path(__file__).with_name('incremental.py'),
               Path(__file__).with_name('PROTOCOL.md'),
               ROOT / 'engine/src/main/java/io/github/unofficialret3/cssim/engine/core/Player.java']
    marginal_freeze = dict(schemaVersion=1, primaryFlashReportSha256=sha256(primary),
                          flashRuntimeManifestSha256=sha256(args.capture / 'runtime-manifest.json'),
                          sourceSha256={str(p.relative_to(ROOT)): sha256(p) for p in sources})
    metadata = args.capture / 'incremental-runtime-manifest.json'
    if metadata.exists():
        if json.loads(metadata.read_text()) != marginal_freeze:
            raise ValueError('Frozen marginal flash source/input drift')
    else:
        with metadata.open('x') as stream:
            stream.write(json.dumps(marginal_freeze, sort_keys=True, indent=2) + '\n')
    arms = validate_manifest(json.loads(args.manifest.read_text()))
    frozen = json.loads((args.capture / 'runtime-manifest.json').read_text())
    if frozen['controlManifestSha256'] != sha256(args.manifest) or frozen['contentSha256'] != frozen_content(ROOT):
        raise ValueError('Frozen flash input content drift')
    for relative, digest in frozen['analysisSourceSha256'].items():
        if sha256(ROOT / relative) != digest:
            raise ValueError(f'Frozen flash observer source drift: {relative}')
    actual_runtime = {str(p.relative_to(args.capture)): sha256(p) for folder in ('lib', 'classes')
                      for p in sorted((args.capture / folder).rglob('*')) if p.is_file()}
    if actual_runtime != frozen['runtimeSha256']:
        raise ValueError('Frozen flash runtime drift')
    output = dict(schemaVersion=1, controlManifestSha256=sha256(args.manifest),
                  controlReportSha256=sha256(args.control / 'control-report.json'),
                  runtimeManifestSha256=sha256(args.capture / 'runtime-manifest.json'),
                  reportSourceSha256=sha256(Path(__file__)),
                  marginalRuntimeManifestSha256=sha256(metadata),
                  primaryFlashReportSha256=sha256(primary), arms={})
    for arm in arms:
        name = arm['name']
        directory = args.control / name / 'cohort'
        expected = json.loads((directory / 'signatures.json').read_text())
        ledger = args.capture / name / 'flash-signatures.jsonl'
        records = [json.loads(line) for line in ledger.read_text().splitlines()]
        sidecars = args.capture / name / 'flashes'
        if len(records) != arm['count'] or len(expected) != arm['count'] or \
                len(list(sidecars.glob('series-*.jsonl.gz'))) != arm['count']:
            raise ValueError(f'Incomplete or orphan flash evidence: {name}')
        measured = []
        for index, (signature, record) in enumerate(zip(expected, records), 1):
            series = directory / f'series-{index:04d}'
            sidecar = sidecars / f'series-{index:04d}.jsonl.gz'
            if signature['aborted'] or record['index'] != index or \
                    record['seed'] != arm['firstSeed'] + index - 1 or any(record[k] != signature[k]
                    for k in ('seed', 'eventHash', 'statisticsHash', 'replayHash')) or \
                    record['sidecarSha256'] != sha256(sidecar) or \
                    record['postBuySha256'] != sha256(series / 'round-loadouts.json'):
                raise ValueError(f'Exact flash signature/input drift: {name} {index}')
            facts = measure_flash_series(sidecar, series, signature['replayHash'])
            if facts['eventHash'] != record['eventHash'] or len(facts['rounds']) != record['rounds'] or \
                    facts['exposures'] != record['exposures']:
                raise ValueError(f'Independent flash reconciliation drift: {name} {index}')
            measured.append(facts)
        output['arms'][name] = dict(signatureSha256=sha256(ledger), metrics=summarize_flashes(measured))
        print('MARGINAL_FLASH_REDUCED', name, flush=True)
    if any(sha256(ROOT / relative) != digest for relative, digest in marginal_freeze['sourceSha256'].items()) or sha256(primary) != marginal_freeze['primaryFlashReportSha256']:
        raise ValueError('Marginal flash source/input drift during reduction')
    destination.write_text(json.dumps(output, indent=2, sort_keys=True) + '\n')
    print('MARGINAL_FLASH_REPORT_READY', sha256(destination), flush=True)


if __name__ == '__main__':
    main()
