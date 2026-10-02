"""Verify the frozen Gate 4 control and summarize next-round post-loss buys."""
import argparse
import gzip
import hashlib
import json
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT))
from tools.refstats.gate4_control import validate_manifest  # noqa: E402
from tools.refstats.gate4_loss_recovery import classify_post_loss, summarize_post_loss  # noqa: E402
from tools.refstats.gate4_match_metrics import measure_series  # noqa: E402
from tools.refstats.run_match_acceptance import frozen_content  # noqa: E402


def digest(path):
    """Return the exact SHA-256 of one retained artifact."""
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def side_and_gear_context(series):
    """Read side assignments, roster and post-buy gear from one verified series."""
    with gzip.open(series / 'events.jsonl.gz', 'rt', encoding='utf-8') as stream:
        header = json.loads(next(stream))
        roster = {p['player']: p['team'] for p in header['roster']}
        sides = {}
        for line in stream:
            event = json.loads(line)
            if event['type'] == 'RoundLifecycle' and event['data']['kind'] == 'STARTED':
                context = event['data']['context']
                key = context['mapIndex'], context['roundIndex']
                if key in sides:
                    raise ValueError(f'Duplicate round side context: {key}')
                assignment = context['sides']
                sides[key] = {'T': assignment['terrorists']['value'],
                              'CT': assignment['counterTerrorists']['value']}
    snapshots = json.loads((series / 'round-loadouts.json').read_text())
    if snapshots.get('schemaVersion') != 1:
        raise ValueError('Unsupported post-buy loadout schema')
    loadouts = {}
    for round_ in snapshots['rounds']:
        key = round_['mapIndex'], round_['roundIndex']
        if key in loadouts:
            raise ValueError(f'Duplicate post-buy snapshot: {key}')
        loadouts[key] = {p['player']: (p['armor'], p['primaryCategory'])
                         for p in round_['players']}
        if len(loadouts[key]) != len(round_['players']):
            raise ValueError(f'Duplicate player in post-buy snapshot: {key}')
    return sides, loadouts, roster


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('manifest', type=Path)
    parser.add_argument('control', type=Path)
    parser.add_argument('output', type=Path)
    args = parser.parse_args()
    if args.output.exists():
        raise FileExistsError(args.output)
    arms = validate_manifest(json.loads(args.manifest.read_text()))
    frozen = frozen_content(ROOT)
    output = {'schemaVersion': 1, 'controlManifestSha256': digest(args.manifest),
              'controlReportSha256': digest(args.control / 'control-report.json'),
              'sourceSha256': {str(p.relative_to(ROOT)): digest(p) for p in (
                  ROOT / 'docs/j/gate4-loss/reduce.py',
                  ROOT / 'tools/refstats/gate4_loss_recovery.py')}, 'arms': {}}
    for arm in arms:
        name = arm['name']
        directory = args.control / name
        manifest = json.loads((directory / 'manifest.json').read_text())
        if manifest['contentSha256'] != frozen:
            raise ValueError(f'Frozen input drift: {name}')
        signatures = json.loads((directory / 'cohort/signatures.json').read_text())
        if len(signatures) != arm['count']:
            raise ValueError(f'Incomplete arm: {name}')
        all_rows = []
        for index, signature in enumerate(signatures, 1):
            series = directory / 'cohort' / f'series-{index:04d}'
            if signature['aborted'] or signature['seed'] != arm['firstSeed'] + index - 1:
                raise ValueError(f'Aborted or wrong-seed series: {name} {index}')
            measured = measure_series(series)
            if measured['eventHash'] != signature['eventHash']:
                raise ValueError(f'Exact event signature mismatch: {name} {index}')
            sides, loadouts, roster = side_and_gear_context(series)
            all_rows.append(classify_post_loss(measured['rounds'], sides, loadouts, roster))
        output['arms'][name] = summarize_post_loss(all_rows)
        print('POST_LOSS_REDUCED', name, flush=True)
    args.output.write_text(json.dumps(output, sort_keys=True, indent=2) + '\n')
    print('POST_LOSS_REPORT_READY', digest(args.output), flush=True)


if __name__ == '__main__':
    main()
