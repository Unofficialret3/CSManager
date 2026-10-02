"""Exact ordered firearm-impact joins for Gate 4, outside the event/replay schema."""
import gzip
import hashlib
import json
import math
from pathlib import Path
import random

from .full_match import verify

FIELDS = {'schemaVersion', 'mapIndex', 'roundIndex', 'tickIndex', 'offsetMs',
          'shooter', 'target', 'targetSide', 'armorBefore', 'armorUsed', 'helmet',
          'healthDamage', 'targetSeesShooter', 'supportingTeammates'}


def impact_facts(impacts, events, roster, starting_armor, map_ids):
    """Join every impact to ordered raw fire/damage and the round's first death."""
    rows, current, pending, last, index = [], None, None, None, 0
    seen = set()
    for event in events:
        kind, data = event['type'], event['data']
        if kind == 'RoundLifecycle' and data['kind'] == 'STARTED':
            context = data['context']
            key = context['mapIndex'], context['roundIndex']
            if current is not None or key in seen or key not in starting_armor or key[0] not in map_ids:
                raise ValueError(f'Invalid or missing impact round context: {key}')
            seen.add(key)
            teams = {side: context['sides'][name]['value'] for side, name in
                     (('T', 'terrorists'), ('CT', 'counterTerrorists'))}
            armor = dict(starting_armor[key])
            alive = set(roster)
            current = dict(mapIndex=key[0], mapId=map_ids[key[0]], roundIndex=key[1], impacts=[],
                           openingType='NONE', openingSide=None, openingImpact=None)
            last = None
        elif kind == 'RoundLifecycle' and data['kind'] == 'COMPLETED':
            key = data['context']['mapIndex'], data['context']['roundIndex']
            if current is None or key != (current['mapIndex'], current['roundIndex']) or pending is not None:
                raise ValueError('Incomplete or mismatched impact round')
            rows.append(current)
            current = None
        elif kind == 'CombatActivity' and data['kind'] == 'FIRED':
            if current is None or pending is not None:
                raise ValueError('Fire outside round or unmatched previous fire')
            pending = data
        elif kind == 'Damage':
            if current is None or pending is None or index >= len(impacts):
                raise ValueError('Missing impact or firing record')
            shooter, target = data['attacker']['value'], data['victim']['value']
            if pending['player']['value'] != shooter or pending['target']['value'] != target or \
                    pending['tickIndex'] != data['tickIndex']:
                raise ValueError('Ordered firing record does not match damage')
            record = dict(impacts[index])
            index += 1
            if set(record) != FIELDS or type(record['schemaVersion']) is not int or record['schemaVersion'] != 1 or \
                    any(type(record[k]) is not int for k in ('mapIndex', 'roundIndex', 'tickIndex', 'shooter', 'target')):
                raise ValueError('Unsupported impact observation schema')
            target_side = next((side for side, team in teams.items() if team == roster[target]), None)
            expected = dict(mapIndex=current['mapIndex'], roundIndex=current['roundIndex'],
                            tickIndex=data['tickIndex'], offsetMs=pending['offsetMs'],
                            shooter=shooter, target=target, targetSide=target_side, healthDamage=data['amount'])
            if any(record[k] != value for k, value in expected.items()) or \
                    shooter not in alive or target not in alive or roster[shooter] == roster[target]:
                raise ValueError('Impact differs from exact ordered enemy firearm damage')
            if not math.isfinite(record['offsetMs']) or not 0 <= record['offsetMs'] < 100 or \
                    not math.isfinite(record['healthDamage']) or record['healthDamage'] < 0 or \
                    type(record['targetSeesShooter']) is not bool:
                raise ValueError('Invalid impact time, damage or visibility')
            before, used, helmet = record['armorBefore'], record['armorUsed'], record['helmet']
            if target not in armor:
                raise ValueError('Missing target post-buy armor')
            if before is None:
                if used is not None or helmet is not None or armor[target] is not None:
                    raise ValueError('Missing physical armor for an economic target')
            elif type(before) is not int or type(used) is not int or type(helmet) is not bool or \
                    before < 0 or not 0 <= used <= before or before != armor[target]:
                raise ValueError('Impact armor does not match sequential depletion')
            else:
                armor[target] -= used
            support = record['supportingTeammates']
            if not isinstance(support, list) or any(type(p) is not int for p in support) or \
                    support != sorted(set(support)) or any(p not in alive or p == target or
                    roster.get(p) != roster[target] for p in support):
                raise ValueError('Invalid supporting teammate identities')
            current['impacts'].append(record)
            last = record
            pending = None
        elif kind in ('Kill', 'FireKill'):
            if current is None:
                raise ValueError('Death outside impact round')
            victim = data['victim']['value']
            if victim not in alive:
                raise ValueError('Repeated death in impact round')
            if kind == 'Kill' and (last is None or last['target'] != victim or
                    last['shooter'] != data['killer']['value'] or last['tickIndex'] != data['tickIndex']):
                raise ValueError('Lethal firearm impact does not match kill')
            if current['openingType'] == 'NONE':
                current['openingType'] = 'FIREARM' if kind == 'Kill' else 'FIRE'
                current['openingSide'] = next(side for side, team in teams.items() if team == roster[victim])
                current['openingImpact'] = last if kind == 'Kill' else None
            alive.remove(victim)
    if current is not None or pending is not None or index != len(impacts) or seen != set(starting_armor):
        raise ValueError('Incomplete rounds or orphan impact/loadout observations')
    return rows


def measure_impact_series(sidecar, series_dir, expected_replay_hash):
    """Verify a complete series before reducing its exact impact sidecar."""
    directory = Path(series_dir)
    checked = verify(directory)
    if checked['aborted']:
        raise ValueError('Aborted series cannot enter impact analysis')
    replay_bytes = (directory / 'replay.json').read_bytes()
    if hashlib.sha256(replay_bytes).hexdigest() != expected_replay_hash:
        raise ValueError('Map identity replay differs from frozen canonical replay signature')
    replay = json.loads(replay_bytes)
    if replay.get('schemaVersion') != 2 or replay.get('finalEventHash') != checked['eventHash']:
        raise ValueError('Map identity replay does not match verified completed series')
    map_ids = {index: slot['mapId'] for index, slot in enumerate(replay['setup']['mapPool'])}
    if len(set(map_ids.values())) != len(map_ids) or any(not isinstance(m, str) or not m for m in map_ids.values()):
        raise ValueError('Invalid replay map-pool identities')
    with gzip.open(directory / 'events.jsonl.gz', 'rt', encoding='utf-8') as stream:
        header = json.loads(next(stream))
        events = [json.loads(line) for line in stream]
    with gzip.open(sidecar, 'rt', encoding='utf-8') as stream:
        impacts = [json.loads(line) for line in stream]
    snapshots = json.loads((directory / 'round-loadouts.json').read_text())
    if snapshots.get('schemaVersion') != 1:
        raise ValueError('Unsupported post-buy snapshot schema')
    roster = {p['player']: p['team'] for p in header['roster']}
    armor = {}
    for row in snapshots['rounds']:
        key = row['mapIndex'], row['roundIndex']
        players = row['players']
        if key in armor or len(players) != len(roster) or {p['player'] for p in players} != set(roster):
            raise ValueError('Duplicate or incomplete post-buy snapshot')
        armor[key] = {p['player']: p['armor'] for p in players}
    rounds = impact_facts(impacts, events, roster, armor, map_ids)
    if len(rounds) != checked['completedRounds']:
        raise ValueError('Impact round count differs from independently verified events')
    return dict(series=directory.name, eventHash=checked['eventHash'], rounds=rounds, mapIds=list(map_ids.values()))


def _summarize_impacts(series, bootstrap_samples=2000, seed=20261002):
    """Summarize victim-side opening/armor observations at whole-series uncertainty."""
    if not series or bootstrap_samples < 0 or len({s['series'] for s in series}) != len(series):
        raise ValueError('Need complete series and nonnegative bootstrap count')
    output = {'unit': 'complete match or BO3 series', 'series': len(series),
              'bootstrapSamples': bootstrap_samples, 'rounds': sum(len(s['rounds']) for s in series),
              'sides': {}}
    rng = random.Random(seed)
    for side in ('CT', 'T'):
        totals = []
        for unit in series:
            rounds = unit['rounds']
            opening = [r['openingImpact'] for r in rounds if r['openingSide'] == side and
                       r['openingType'] == 'FIREARM']
            impacts = [i for r in rounds for i in r['impacts'] if i['targetSide'] == side]
            known = [i for i in impacts if i['armorBefore'] is not None]
            armored = [i for i in known if i['armorBefore'] > 0]
            bare = [i for i in known if i['armorBefore'] == 0]
            totals.append({
                'openingVictimSeesShooter': (sum(i['targetSeesShooter'] for i in opening), len(opening)),
                'openingWithVisibleSupport': (sum(bool(i['supportingTeammates']) for i in opening), len(opening)),
                'knownArmorImpactFraction': (len(known), len(impacts)),
                'armoredHealthDamagePerImpact': (sum(i['healthDamage'] for i in armored), len(armored)),
                'unarmoredHealthDamagePerImpact': (sum(i['healthDamage'] for i in bare), len(bare)),
                'armorConsumedPerKnownImpact': (sum(i['armorUsed'] for i in known), len(known)),
            })
        side_output = {'fireFirstOpeningRounds': sum(r['openingType'] == 'FIRE' and r['openingSide'] == side
                         for s in series for r in s['rounds']), 'metrics': {}}
        for name in totals[0]:
            cells = [t[name] for t in totals]
            n, d = sum(t[0] for t in cells), sum(t[1] for t in cells)
            values = []
            if d:
                for _ in range(bootstrap_samples):
                    sample = [cells[rng.randrange(len(cells))] for _ in cells]
                    sn, sd = sum(t[0] for t in sample), sum(t[1] for t in sample)
                    if sd:
                        values.append(sn / sd)
            values.sort()
            side_output['metrics'][name] = dict(numerator=n, denominator=d, value=n / d if d else None,
                ci95=[values[int(.025 * (len(values) - 1))], values[int(.975 * (len(values) - 1))]]
                if len(series) > 1 and values else None)
        output['sides'][side] = side_output
    output['roundsWithoutDeath'] = sum(r['openingType'] == 'NONE' for s in series for r in s['rounds'])
    return output


def summarize_impacts(series, bootstrap_samples=2000, seed=20261002):
    """Retain all played-map cells, including complete series with no such map."""
    output = _summarize_impacts(series, bootstrap_samples, seed)
    played = sorted({r['mapId'] for unit in series for r in unit['rounds']})
    registered = {m for unit in series for m in unit.get('mapIds', [])}
    by_map = {}
    for map_id in played:
        selected = [dict(unit, rounds=[r for r in unit['rounds'] if r['mapId'] == map_id]) for unit in series]
        by_map[map_id] = dict(output) if len(played) == 1 else _summarize_impacts(selected, bootstrap_samples, seed)
        by_map[map_id]['seriesWithPlayedMap'] = sum(bool(unit['rounds']) for unit in selected)
    output['byMap'] = by_map
    output['unplayedMapIds'] = sorted(registered - set(played))
    return output
