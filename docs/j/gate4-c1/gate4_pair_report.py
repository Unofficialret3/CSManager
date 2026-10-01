"""Reverify and compare paired Gate 4 complete-series evidence."""
import argparse
from concurrent.futures import ProcessPoolExecutor
import gzip
import hashlib
import json
import os
from pathlib import Path

from gate4_pair_core import action_series_totals, paired_rate_delta, series_totals
from tools.refstats.gate4_match_metrics import measure_series
from tools.refstats.gate4_spatial_metrics import measure_spatial
from tools.refstats.gate4_action_zone_metrics import planted_sites, reduce_spatial_rounds

TREATMENT_TEMPLATES = {
    'data/tactics/templates/ct-heavy.json',
    'data/tactics/templates/ct-heavy-mid.json',
    'data/tactics/templates/ct-explore.json',
}


def sha256(path):
    """Hash exact evidence bytes."""
    digest = hashlib.sha256()
    with Path(path).open('rb') as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b''):
            digest.update(chunk)
    return digest.hexdigest()


def validate_pair_identity(baseline, treatment, name, require_change=True):
    """Allow only C1's three JSON templates to differ between paired arms."""
    old = json.loads((Path(baseline) / name / 'manifest.json').read_text())
    new = json.loads((Path(treatment) / name / 'manifest.json').read_text())
    for key in ('jars', 'sourceSha256', 'protocol'):
        if old[key] != new[key]:
            raise ValueError(f'Paired {key} differs: {name}')
    if set(old['contentSha256']) != set(new['contentSha256']):
        raise ValueError(f'Paired JSON input set differs: {name}')
    changed = {key for key in old['contentSha256']
               if old['contentSha256'][key] != new['contentSha256'][key]}
    if not changed <= TREATMENT_TEMPLATES or (require_change and changed != TREATMENT_TEMPLATES):
        raise ValueError(f'Unexpected C1 content difference: {name}: {sorted(changed)}')
    return {key: (old['contentSha256'][key], new['contentSha256'][key])
            for key in sorted(changed)}


def _arm_records(root, name, count):
    """Validate the complete arm ledgers before scheduling independent units."""
    arm = Path(root) / name
    signatures = json.loads((arm / 'cohort/signatures.json').read_text())
    ledger = [json.loads(line) for line in (arm / 'spatial-signatures.jsonl').read_text().splitlines()]
    if len(signatures) != len(ledger):
        raise ValueError('Event and spatial ledger lengths differ')
    if count is not None:
        if not 1 <= count <= len(signatures):
            raise ValueError('Invalid comparison subset')
        signatures, ledger = signatures[:count], ledger[:count]
    return [(arm, name, index, signature, spatial_signature)
            for index, (signature, spatial_signature) in enumerate(zip(signatures, ledger), 1)]


def _load_one_arm(record):
    """Hash-check and reduce one complete series in an independent worker."""
    arm, name, index, signature, spatial_signature = record
    if signature['aborted'] or signature['seed'] != spatial_signature['seed'] or \
            signature['eventHash'] != spatial_signature['eventHash']:
        raise ValueError(f'Invalid event/spatial identity: {name} {index}')
    series = arm / 'cohort' / f'series-{index:04d}'
    sidecar = arm / 'spatial' / f'series-{index:04d}.jsonl.gz'
    if sha256(sidecar) != spatial_signature['sidecarSha256']:
        raise ValueError(f'Spatial content drift: {name} {index}')
    measured = measure_series(series)
    if measured['eventHash'] != signature['eventHash']:
        raise ValueError(f'Event content drift: {name} {index}')
    spatial = measure_spatial(sidecar)
    return {'seed': signature['seed'], 'totals': series_totals(measured['rounds'], spatial)}


def load_arm(root, name, count=None):
    """Reduce only complete verified event/spatial exports, preserving seed order."""
    records = _arm_records(root, name, count)
    with ProcessPoolExecutor(max_workers=min(8, os.cpu_count() or 1)) as workers:
        return list(workers.map(_load_one_arm, records))


def compare_arm(baseline, treatment, name, count=None, require_change=True):
    """Return complete-pair delta and pointwise intervals for each endpoint."""
    validate_pair_identity(baseline, treatment, name, require_change)
    before = load_arm(baseline, name, count)
    after = load_arm(treatment, name, count)
    if [row['seed'] for row in before] != [row['seed'] for row in after]:
        raise ValueError('Treatment seed pairing differs')
    fields = sorted(before[0]['totals'])
    if any(sorted(row['totals']) != fields for row in before + after):
        raise ValueError('Treatment endpoint set differs')
    return {'seriesPairs': len(before), 'seedFirst': before[0]['seed'],
            'seedLast': before[-1]['seed'],
            'endpoints': {field: paired_rate_delta([
                (old['totals'][field], new['totals'][field])
                for old, new in zip(before, after)]) for field in fields}}


def _load_one_action(record):
    """Hash-check one series and reduce planted-site action-zone timing."""
    arm, name, index, signature, spatial_signature = record
    if signature['aborted'] or signature['seed'] != spatial_signature['seed'] or \
            signature['eventHash'] != spatial_signature['eventHash']:
        raise ValueError(f'Invalid event/spatial identity: {name} {index}')
    series = arm / 'cohort' / f'series-{index:04d}'
    sidecar = arm / 'spatial' / f'series-{index:04d}.jsonl.gz'
    if sha256(sidecar) != spatial_signature['sidecarSha256']:
        raise ValueError(f'Spatial content drift: {name} {index}')
    measured = measure_series(series)
    if measured['eventHash'] != signature['eventHash']:
        raise ValueError(f'Event content drift: {name} {index}')
    with gzip.open(series / 'events.jsonl.gz', 'rt', encoding='utf-8') as stream:
        next(stream)
        sites = planted_sites(map(json.loads, stream))
    outcomes = {(row['mapIndex'], row['roundIndex']): row['outcomeReason']
                for row in measured['rounds']}
    with gzip.open(sidecar, 'rt', encoding='utf-8') as stream:
        rounds = reduce_spatial_rounds(map(json.loads, stream), sites, outcomes)
    return {'seed': signature['seed'], 'totals': action_series_totals(rounds)}


def load_action_arm(root, name, count=None):
    """Reduce planted-site action timing in complete-series seed order."""
    records = _arm_records(root, name, count)
    with ProcessPoolExecutor(max_workers=min(8, os.cpu_count() or 1)) as workers:
        return list(workers.map(_load_one_action, records))


def compare_action_arm(baseline, treatment, name, count=None, require_change=True):
    """Return paired action-zone timing changes on identical complete seeds."""
    validate_pair_identity(baseline, treatment, name, require_change)
    before = load_action_arm(baseline, name, count)
    after = load_action_arm(treatment, name, count)
    if [row['seed'] for row in before] != [row['seed'] for row in after]:
        raise ValueError('Treatment seed pairing differs')
    fields = sorted(before[0]['totals'])
    return {'seriesPairs': len(before), 'seedFirst': before[0]['seed'],
            'seedLast': before[-1]['seed'],
            'endpoints': {field: paired_rate_delta([
                (old['totals'][field], new['totals'][field])
                for old, new in zip(before, after)]) for field in fields}}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('baseline', type=Path)
    parser.add_argument('treatment', type=Path)
    parser.add_argument('arm')
    args = parser.parse_args()
    print(json.dumps(compare_arm(args.baseline, args.treatment, args.arm), indent=2, sort_keys=True))


if __name__ == '__main__':
    main()
