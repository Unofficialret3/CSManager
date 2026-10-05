"""Independently reduce the complete six-arm controlled-importance population."""
import argparse
import gzip
import json
from pathlib import Path
from capture import checked, verify_pilot
from campaign import validate_campaign
from pipeline import sha, ROOT
from reduce_core import matched_estimates, summarize
from tools.refstats.full_match import verify


def require_inventory(root, arms):
    """Reject incomplete capture before calculating any population estimate."""
    expected = {root / a['mode'] / a['name'] / f'verified-{i+1:04d}.json'
                for a in arms for i in range(a['count'])}
    actual = set(root.glob('*/*/verified-*.json'))
    if actual != expected:
        raise ValueError(f'Incomplete pressure inventory: {len(actual & expected)}/{len(expected)}; '
                         f'missing={len(expected-actual)}, unexpected={len(actual-expected)}')


def main():
    """Verify every raw unit, then retain all matched pointwise bootstrap cells."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('root', type=Path)
    parser.add_argument('output', type=Path)
    parser.add_argument('--pilots', type=Path, default=ROOT / 'generated/gate4-pressure-pilot-final')
    args = parser.parse_args()
    manifest = Path(__file__).with_name('campaign.json')
    plan = json.loads(manifest.read_text())
    arms = validate_campaign(plan)
    require_inventory(args.root, arms)
    capture_manifest = json.loads((args.root / 'capture-runtime-manifest.json').read_text())
    mechanism = json.loads((ROOT / 'data/calibration/2026-09-29-gate4/PRESSURE-MECHANISM.json.txt').read_text())

    def provenance():
        if any(sha(path) != digest for path, digest in capture_manifest['pins'].items()):
            raise ValueError('Frozen pressure capture/card/mechanism drift')
        for mode in ('LOW', 'HIGH'):
            if any(sha(args.pilots / mode / name) != digest for name, digest in
                   capture_manifest['pilots'][mode].items()):
                raise ValueError('Frozen pressure pilot identity drift')
            verify_pilot(mode, args.pilots / mode, mechanism)

    provenance()
    units = {}
    signatures = []
    for arm in arms:
        for index in range(arm['count']):
            parent = args.root / arm['mode'] / arm['name']
            unit = parent / f'unit-{index+1:04d}'
            current = checked(unit, arm, index, arm['mode'])
            record = parent / f'verified-{index+1:04d}.json'
            if json.loads(record.read_text()) != current:
                raise ValueError('Pressure raw evidence drift: ' + str(unit))
            series = unit / 'series-0001'
            replay = json.loads((series / 'replay.json').read_text())
            with gzip.open(series / 'events.jsonl.gz', 'rt') as stream:
                header = json.loads(next(stream))
            independently = verify(series, include_rounds=True)
            key = (arm['firstSeed'] + index, arm['mode'], arm['contrast'])
            if key in units:
                raise ValueError('Duplicate matched seed identity')
            units[key] = dict(map=arm['forceMap'], totals=summarize(current['metricRounds'],
                independently['verifiedRounds'], replay['setup']['teamA']['id'], header['winner']))
            signatures.append(dict(mode=key[1], contrast=key[2],
                recordSha256=sha(record), **current['signature']))
        print('PRESSURE_RAW_REVERIFIED', arm['name'], arm['count'], flush=True)
    seeds = sorted({key[0] for key in units})
    order = [(mode, contrast) for mode in ('LOW', 'HIGH')
             for contrast in ('baseline', 'composure90', 'consistency90')]
    vectors = []
    for seed in seeds:
        vector = [units[seed, mode, contrast] for mode, contrast in order]
        if len({row['map'] for row in vector}) != 1:
            raise ValueError('Unmatched six-arm map')
        vectors.append(vector)
    cells = {}
    for map_name in ['ALL'] + [f'Map{i+1}' for i in range(7)]:
        selected = [v for v in vectors if map_name == 'ALL' or v[0]['map'] == map_name]
        for group, metrics in selected[0][0]['totals'].items():
            for metric in metrics:
                rows = [[row['totals'][group][metric] for row in vector] for vector in selected]
                cells[f'{map_name}/{group}/{metric}'] = matched_estimates(
                    rows, plan['bootstrapSamples'], plan['bootstrapSeed'])
        print('PRESSURE_PAIRED_REDUCED', map_name, len(selected), flush=True)
    report = dict(schemaVersion=1, exploratory=True, acceptedPolicyChanged=False,
        controlsTotalPressure=False, matchedSeeds=len(seeds), verifiedExecutions=len(units),
        armOrder=order, campaignSha256=sha(manifest), captureManifestSha256=sha(
            args.root / 'capture-runtime-manifest.json'),
        reducerSha256={str(p.relative_to(ROOT)): sha(p) for p in
            (Path(__file__), Path(__file__).with_name('reduce_core.py'))},
        uncertainty='Complete six-arm seed vectors; pointwise 95%; 2000 draws, seed 20261003',
        limitations=['Public importance is controlled; living-count deficits remain endogenous.',
            'Side and gear strata can change with treatment; conditional effects are descriptive.',
            'No policy promotion, held-out verdict, or Gate 4 sign-off.'],
        signatures=signatures, cells=cells)
    provenance()
    with args.output.open('x') as stream:
        json.dump(report, stream, sort_keys=True, indent=2)
        stream.write('\n')
    print('PRESSURE_REPORT_COMPLETE', args.output, flush=True)


if __name__ == '__main__':
    main()
