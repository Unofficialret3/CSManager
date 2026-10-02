"""Reconcile the complete control before reporting rifle/armor budget tradeoffs."""
import argparse
from concurrent.futures import ProcessPoolExecutor
import gzip
import hashlib
import json
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT))
from tools.refstats.gate4_buy_tradeoffs import measure_buy_tradeoffs, summarize_tradeoffs, verify_control_content  # noqa: E402
from tools.refstats.gate4_control import validate_manifest  # noqa: E402
from tools.refstats.run_match_acceptance import frozen_content  # noqa: E402

SOURCES = ('docs/j/gate4-buy/reduce.py', 'docs/j/gate4-buy/PROTOCOL.md',
           'tools/refstats/gate4_buy_tradeoffs.py', 'tools/refstats/gate4_match_metrics.py',
           'tools/refstats/full_match.py', 'tools/refstats/gate4_control.py',
           'tools/refstats/run_match_acceptance.py')


def digest(path):
    """Identify exact input/report bytes."""
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def reduce_arm(task):
    """Verify and summarize independent series in one declared arm."""
    arm, control, destination, weapons, armor_cost = task
    directory = Path(control) / arm['name'] / 'cohort'
    signatures = json.loads((directory / 'signatures.json').read_text())
    if len(signatures) != arm['count']:
        raise ValueError('Incomplete control arm')
    units, evidence, examples = [], [], []
    for index, expected in enumerate(signatures, 1):
        series = directory / f'series-{index:04d}'
        if expected['seed'] != arm['firstSeed'] + index - 1 or expected['aborted']:
            raise ValueError('Control seed/abort mismatch')
        if digest(series / 'replay.json') != expected['replayHash']:
            raise ValueError('Control replay/map identity mismatch')
        replay = json.loads((series / 'replay.json').read_text())
        map_ids = [m['mapId'] for m in replay['setup']['mapPool']]
        measured = measure_buy_tradeoffs(series, weapons, armor_cost)
        if measured['eventHash'] != expected['eventHash']:
            raise ValueError('Independently verified control event mismatch')
        units.append(measured)
        evidence.append(dict(arm=arm['name'], index=index, seed=expected['seed'],
                             eventHash=expected['eventHash'], replayHash=expected['replayHash'],
                             rounds=measured['rounds'], eligible=len(measured['facts']),
                             eventsSha256=digest(series / 'events.jsonl.gz'),
                             postBuySha256=digest(series / 'round-loadouts.json')))
        for fact in measured['facts']:
            if fact['crowdedOut'] and len(examples) < 5:
                examples.append(dict(seed=expected['seed'], mapId=map_ids[fact['mapIndex']], **fact))
    summary = summarize_tradeoffs(units)
    by_map = {}
    for map_index, map_id in enumerate(map_ids):
        if arm['forceMap'] and map_id != arm['forceMap']:
            continue
        rows = [dict(facts=[f for f in u['facts'] if f['mapIndex'] == map_index]) for u in units]
        cell = summarize_tradeoffs(rows) if not arm['forceMap'] else dict(summary)
        cell['seriesWithPlayedMap'] = sum(map_index in u['playedMapIndexes'] for u in units)
        by_map[map_id] = cell
    summary['byMap'] = by_map
    output = Path(destination) / f"{arm['name']}.json"
    output.write_text(json.dumps(dict(metrics=summary, examples=examples, inputs=evidence),
                                      sort_keys=True, indent=2) + '\n')
    print('BUY_BUDGET_REDUCED', arm['name'], len(units), flush=True)
    return arm['name'], digest(output)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('manifest', type=Path)
    parser.add_argument('control', type=Path)
    parser.add_argument('output', type=Path)
    parser.add_argument('--workers', type=int, default=4)
    args = parser.parse_args()
    if not 1 <= args.workers <= 8:
        raise ValueError('Workers must be 1..8')
    arms = validate_manifest(json.loads(args.manifest.read_text()))
    args.output.mkdir(parents=True, exist_ok=False)
    content = frozen_content(ROOT)
    original_manifests = verify_control_content(args.control, arms, content)
    source = {p: digest(ROOT / p) for p in SOURCES}
    pool_file = ROOT / json.loads(args.manifest.read_text())['pool']
    pool = json.loads(pool_file.read_text())
    rules_file = (pool_file.parent / pool['rules']).resolve()
    armor_cost = json.loads(rules_file.read_text())['equipment']['kevlarHelmetPrice']
    weapons = {w['id']: w for w in json.loads((ROOT / 'data/weapons.json').read_text())['weapons']}
    tasks = [(arm, str(args.control.resolve()), str(args.output.resolve()), weapons, armor_cost) for arm in arms]
    with ProcessPoolExecutor(max_workers=args.workers) as workers:
        completed = dict(workers.map(reduce_arm, tasks))
    output = dict(schemaVersion=1, controlManifestSha256=digest(args.manifest),
                  controlReportSha256=digest(args.control / 'control-report.json'),
                  contentSha256=content, sourceSha256=source, armorPackageCost=armor_cost,
                  controlArmManifestSha256=original_manifests,
                  rulesSha256=digest(rules_file), catalogSha256=digest(ROOT / 'data/weapons.json'),
                  arms={})
    inputs = []
    for arm in arms:
        path = args.output / f"{arm['name']}.json"
        if digest(path) != completed[arm['name']]:
            raise ValueError('Arm reduction drift')
        data = json.loads(path.read_text())
        inputs.extend(data.pop('inputs'))
        output['arms'][arm['name']] = data
    if len(inputs) != sum(a['count'] for a in arms) or content != frozen_content(ROOT) or \
            source != {p: digest(ROOT / p) for p in SOURCES} or \
            original_manifests != verify_control_content(args.control, arms, content):
        raise ValueError('Diagnostic population/source/content drift')
    with (args.output / 'inputs.jsonl.gz').open('xb') as raw:
        with gzip.GzipFile(fileobj=raw, mode='wb', filename='', mtime=0) as stream:
            for record in inputs:
                stream.write((json.dumps(record, sort_keys=True) + '\n').encode())
    output['inputLedgerSha256'] = digest(args.output / 'inputs.jsonl.gz')
    path = args.output / 'report.json'
    path.write_text(json.dumps(output, sort_keys=True, indent=2) + '\n')
    print('BUY_BUDGET_READY', digest(path), flush=True)


if __name__ == '__main__':
    main()
