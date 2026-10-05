"""Reconcile complete matched style populations independently of their scheduler."""
import argparse
from concurrent.futures import ProcessPoolExecutor
import gzip
import hashlib
import importlib.util
import json
from pathlib import Path
import sys
ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT))
sys.path.insert(0, str(ROOT / 'docs/j/gate4-pressure'))
sys.path.insert(0, str(ROOT / 'docs/j/gate4-c1'))
from reduce_core import summarize
from gate4_pair_core import paired_rate_delta
from tools.refstats.full_match import verify
from style_capture import checked, freeze, validate_inventory, verify_pilots


def reduce_unit(job):
    """Recompute one complete unit from raw events with its original input contract."""
    root, arm, index, pool = job
    parent = Path(root) / arm['name']
    unit = parent / f'unit-{index+1:04d}'
    record = parent / f'verified-{index+1:04d}.json'
    facts = checked(unit, arm, index, pool)
    if facts != json.loads(record.read_text()):
        raise ValueError('Style evidence drift: ' + str(unit))
    series = unit / 'series-0001'
    independently = verify(series, include_rounds=True)
    replay = json.loads((series / 'replay.json').read_text())
    with gzip.open(series / 'events.jsonl.gz', 'rt') as stream:
        header = json.loads(next(stream))
    totals = summarize(facts['metricRounds'], independently['verifiedRounds'],
                       replay['setup']['teamA']['id'], header['winner'])
    return dict(arm=arm['name'], index=index, seed=arm['firstSeed']+index,
        signature=facts['signature'], recordSha256=hashlib.sha256(record.read_bytes()).hexdigest(), totals=totals)


def reduce_cell(job):
    """Bootstrap paired complete series rather than dependent rounds."""
    key, pairs, samples = job
    return key, paired_rate_delta(pairs, samples, 20261005)


def main():
    """Fail closed on partial capture and retain every map, side, null and adverse cell."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('root', type=Path)
    parser.add_argument('output', type=Path)
    parser.add_argument('--workers', type=int, default=2)
    args = parser.parse_args()
    if not 1 <= args.workers <= 4:
        raise ValueError('workers must be 1..4')
    manifest = Path(__file__).with_name('campaign.json')
    plan = json.loads(manifest.read_text())
    arms = validate_inventory(plan)
    expected = {args.root / a['name'] / f'verified-{i+1:04d}.json' for a in arms for i in range(a['count'])}
    if set(args.root.glob('*/verified-*.json')) != expected:
        raise ValueError('Full 40700-unit style population required')
    sources = (Path(__file__), ROOT / 'docs/j/gate4-pressure/reduce_core.py', ROOT / 'docs/j/gate4-c1/gate4_pair_core.py')
    pins = {str(p.relative_to(ROOT)): hashlib.sha256(p.read_bytes()).hexdigest() for p in sources}
    pilots = ROOT / 'generated/gate4-style-pilot'
    freeze(pilots, args.root.resolve(), manifest)
    verify_pilots(pilots, plan['pool'])
    jobs = [(str(args.root), a, i, plan['pool']) for a in arms for i in range(a['count'])]
    units = {}
    with ProcessPoolExecutor(max_workers=args.workers) as pool:
        for count, unit in enumerate(pool.map(reduce_unit, jobs, chunksize=8), 1):
            key = (unit['arm'], unit['index'])
            if key in units:
                raise ValueError('Duplicate style population identity')
            units[key] = unit
            if count % 100 == 0:
                print('STYLE_RAW_REVERIFIED', count, '/', len(jobs), flush=True)
    cell_jobs = []
    for arm in arms:
        if arm['style'] == 'BASELINE':
            continue
        base_name = 'BASELINE-' + ('BO3' if arm['bestOf'] == 3 else arm['forceMap'])
        pairs = [(units[base_name, i], units[arm['name'], i]) for i in range(arm['count'])]
        if any(base['seed'] != treatment['seed'] for base,treatment in pairs):
            raise ValueError('Unmatched style seeds')
        for group, metrics in pairs[0][0]['totals'].items():
            for metric in metrics:
                key = f'{arm["name"]}/{group}/{metric}'
                cells = [(base['totals'][group][metric], treatment['totals'][group][metric]) for base,treatment in pairs]
                cell_jobs.append((key, cells, plan['bootstrapSamples']))
    cells = {}
    with ProcessPoolExecutor(max_workers=args.workers) as pool:
        for count, (key, result) in enumerate(pool.map(reduce_cell, cell_jobs, chunksize=8), 1):
            cells[key] = result
            if count % 100 == 0:
                print('STYLE_PAIRED_REDUCED', count, '/', len(cell_jobs), flush=True)
    freeze(pilots, args.root.resolve(), manifest)
    report = dict(schemaVersion=1, exploratory=True, verifiedSeries=len(units), bootstrapSeed=20261005,
        unit='Paired complete BO1/BO3 series; pointwise intervals; forced-map BO1 arms separate; BO3 aggregates actual played maps',
        scope={'dispositions': 'Persistent team A only', 'patience': 'Both-side caller profiles',
               'roles': 'Slot zero across active phases on both sides'},
        limitations=['Conditional side/gear strata are descriptive; their denominators can change.',
            'Throw counts are not useful utility. Event outcomes are not observed tactical support.',
            'Readable full-identity traces are separate; no policy superiority or Gate 4 sign-off.'],
        cells=cells, signatures=[{k:v for k,v in u.items() if k!='totals'} for u in units.values()])
    if pins != {str(p.relative_to(ROOT)): hashlib.sha256(p.read_bytes()).hexdigest() for p in sources}:
        raise ValueError('Reducer source changed during execution')
    report['reducerSha256'] = pins
    with args.output.open('x') as stream:
        json.dump(report, stream, sort_keys=True, indent=2)
        stream.write('\n')
    print('STYLE_POPULATION_REPORT_COMPLETE', args.output, flush=True)


if __name__ == '__main__':
    main()
