"""Join selected no-six explosions to CT last-alive distance and death time.

This is an exploratory, seed-prefix trace probe. It uses the independently
verified event reducer and exact spatial sidecars; it does not infer LOS,
weapon exposure, route quality, or the cause of any death.
"""
import argparse
from bisect import bisect_right
import gzip
import hashlib
import json
import math
from pathlib import Path
import statistics
import sys

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT))
from tools.refstats.gate4_match_metrics import measure_series  # noqa: E402
from tools.refstats.gate4_spatial_metrics import measure_spatial  # noqa: E402


def sha256(path):
    """Hash exact sidecar bytes against the frozen capture ledger."""
    digest = hashlib.sha256()
    with Path(path).open('rb') as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b''):
            digest.update(chunk)
    return digest.hexdigest()


def event_deaths(path, selected):
    """Extract planted ticks and post-plant deaths from selected complete rounds."""
    rounds = {key: {'plantTick': None, 'deaths': []} for key in selected}
    current = None
    with gzip.open(path, 'rt', encoding='utf-8') as stream:
        next(stream)
        for line in stream:
            event = json.loads(line)
            kind, data = event['type'], event['data']
            if kind == 'RoundLifecycle' and data['kind'] == 'STARTED':
                context = data['context']
                current = (context['mapIndex'], context['roundIndex'])
            elif kind == 'RoundLifecycle' and data['kind'] == 'COMPLETED':
                current = None
            elif current in rounds:
                row = rounds[current]
                if kind == 'BombPlanted':
                    row['plantTick'] = data['tickIndex']
                elif kind in ('Kill', 'FireKill') and row['plantTick'] is not None \
                        and data['tickIndex'] >= row['plantTick']:
                    row['deaths'].append((data['victim']['value'], data['tickIndex']))
    if any(row['plantTick'] is None for row in rounds.values()):
        raise ValueError('Selected no-six explosion lacks a plant event')
    return rounds


def spatial_tracks(path, selected):
    """Keep only living CT locations after plant in selected spatial rounds."""
    rounds = {key: {'cellSize': None, 'plantTick': None, 'initial': set(),
                    'tracks': {}, 'bomb': None} for key in selected}
    with gzip.open(path, 'rt', encoding='utf-8') as stream:
        for line in stream:
            row = json.loads(line)
            key = row['mapIndex'], row['roundIndex']
            if key not in rounds:
                continue
            observed = rounds[key]
            if row['kind'] == 'round':
                observed['cellSize'] = row['cellSize']
                continue
            if row['kind'] != 'player' or row['bombX'] is None:
                continue
            tick = row['tick']
            if observed['plantTick'] is None:
                observed['plantTick'] = tick
                observed['bomb'] = (row['bombX'], row['bombY'])
            if row['side'] != 'CT':
                continue
            if tick == observed['plantTick'] and row['alive']:
                observed['initial'].add(row['player'])
            if row['alive']:
                distance = math.hypot(row['x'] / observed['cellSize'] - observed['bomb'][0],
                                      row['y'] / observed['cellSize'] - observed['bomb'][1])
                observed['tracks'].setdefault(row['player'], []).append((tick, distance))
    if any(row['cellSize'] is None or row['plantTick'] is None or len(row['initial']) < 2
           for row in rounds.values()):
        raise ValueError('Incomplete selected planted-round spatial track')
    return rounds


def probe_series(series, sidecar):
    """Return exact selected-round rows after event and sidecar verification."""
    measured = measure_series(series)
    spatial = measure_spatial(sidecar)
    facts = {(row['mapIndex'], row['roundIndex']): row for row in measured['rounds']}
    postplant = {(row['mapIndex'], row['roundIndex']): row['postPlantCt'] for row in spatial}
    selected = {(row['mapIndex'], row['roundIndex']) for row in spatial
                if facts[row['mapIndex'], row['roundIndex']]['outcomeReason'] == 'BOMB_EXPLODED'
                and row['postPlantCt']['classification'] != 'ineligible'
                and not row['postPlantCt']['anyCtWithinSixCellsPostPlant']}
    events = event_deaths(series / 'events.jsonl.gz', selected)
    tracks = spatial_tracks(sidecar, selected)
    output = []
    for key in sorted(selected):
        event, track = events[key], tracks[key]
        if event['plantTick'] != track['plantTick']:
            raise ValueError('Event and spatial plant ticks differ')
        dead = []
        for victim, tick in event['deaths']:
            if victim not in track['initial']:
                continue
            points = track['tracks'].get(victim, [])
            prior = bisect_right([point[0] for point in points], tick) - 1
            dead.append({'player': victim, 'deathTick': tick,
                         'secondsAfterPlant': (tick - event['plantTick']) / 10,
                         'lastAliveDistanceCells': points[prior][1] if prior >= 0 else None})
        if len({row['player'] for row in dead}) != len(dead):
            raise ValueError('Duplicate post-plant death')
        if len(dead) > len(track['initial']) or \
                (len(dead) == len(track['initial'])) != postplant[key]['allCtAtPlantDeadByLastTick']:
            raise ValueError('Death events disagree with the spatial survivor classification')
        output.append({'mapIndex': key[0], 'roundIndex': key[1],
                       'ctAtPlant': len(track['initial']), 'ctDiedAfterPlant': len(dead),
                       'deaths': dead})
    return measured['eventHash'], output


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('arm', type=Path)
    parser.add_argument('--count', type=int, default=20)
    args = parser.parse_args()
    if args.count < 1:
        raise ValueError('Need at least one complete series')
    signatures = json.loads((args.arm / 'cohort/signatures.json').read_text())
    ledger = [json.loads(line) for line in (args.arm / 'spatial-signatures.jsonl').read_text().splitlines()]
    if len(signatures) != len(ledger) or args.count > len(signatures):
        raise ValueError('Incomplete arm or invalid probe count')
    rounds = []
    for index in range(1, args.count + 1):
        series = args.arm / 'cohort' / f'series-{index:04d}'
        sidecar = args.arm / 'spatial' / f'series-{index:04d}.jsonl.gz'
        signature, record = signatures[index - 1], ledger[index - 1]
        if signature['aborted'] or signature['eventHash'] != record['eventHash'] \
                or signature['seed'] != record['seed'] or sha256(sidecar) != record['sidecarSha256']:
            raise ValueError(f'Frozen signature mismatch at series {index}')
        event_hash, rows = probe_series(series, sidecar)
        if event_hash != signature['eventHash']:
            raise ValueError(f'Event content mismatch at series {index}')
        for row in rows:
            row['seed'] = signature['seed']
        rounds.extend(rows)
    deaths = [death for row in rounds for death in row['deaths']]
    observed = [death for death in deaths if death['lastAliveDistanceCells'] is not None]
    print(json.dumps({'schemaVersion': 1, 'arm': str(args.arm),
                      'series': args.count, 'selectedNoSixExplosions': len(rounds),
                      'ctAliveAtPlant': sum(row['ctAtPlant'] for row in rounds),
                      'ctDeathsAfterPlant': len(deaths),
                      'allInitialCtDead': sum(row['ctAtPlant'] == row['ctDiedAfterPlant']
                                              for row in rounds),
                      'deathDistanceObserved': len(observed),
                      'medianLastAliveDistanceCells': statistics.median(
                          death['lastAliveDistanceCells'] for death in observed) if observed else None,
                      'medianSecondsPlantToDeath': statistics.median(
                          death['secondsAfterPlant'] for death in deaths) if deaths else None,
                      'rounds': rounds}, sort_keys=True))


if __name__ == '__main__':
    main()
