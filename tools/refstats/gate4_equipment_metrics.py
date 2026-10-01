"""Independent whole-series reduction of physical end-round survivor gear."""
import gzip
import json
from pathlib import Path
import random


def reduce_round(end_rows, start_round):
    """Join ten ordered physical inventories to one post-buy round context."""
    if len(end_rows) != 10 or [row['player'] for row in end_rows] != list(range(1, 11)):
        raise ValueError('Expected ten end-round players in ascending ID order')
    start = {row['player']: row for row in start_round['players']}
    if set(start) != set(range(1, 11)):
        raise ValueError('Incomplete post-buy loadouts')
    key = start_round['mapIndex'], start_round['roundIndex']
    if any(row['schemaVersion'] != 1 or (row['mapIndex'], row['roundIndex']) != key
           or row['armor'] < 0 or row['smokes'] < 0 or row['flashes'] < 0
           for row in end_rows):
        raise ValueError('Invalid end-round physical equipment')
    if any(row['primary'] != start[row['player']]['primary'] for row in end_rows):
        raise ValueError('End-round primary differs from post-buy category join')
    if sorted(row['side'] for row in end_rows) != ['CT'] * 5 + ['T'] * 5:
        raise ValueError('Expected five players per side')
    gear = sum(row['armor'] > 0 and row['primaryCategory'] in ('RIFLE', 'SNIPER')
               for row in start.values())
    sides = {}
    for side in ('T', 'CT'):
        survivors = [row for row in end_rows if row['side'] == side and row['alive']]
        sides[side] = {'survivors': len(survivors),
                       'armored': sum(row['armor'] > 0 for row in survivors),
                       'rifleSniper': sum(start[row['player']]['primaryCategory'] in ('RIFLE', 'SNIPER')
                                          for row in survivors),
                       'kits': sum(row['kit'] for row in survivors),
                       'armorUnits': sum(row['armor'] for row in survivors),
                       'smokes': sum(row['smokes'] for row in survivors),
                       'flashes': sum(row['flashes'] for row in survivors)}
    return {'mapIndex': key[0], 'roundIndex': key[1],
            'postBuyArmoredRiflePlayers': gear, 'sides': sides}


def measure_equipment_series(sidecar, loadouts):
    """Read one sidecar and require one ordered ten-player group per round."""
    start = json.loads(Path(loadouts).read_text())
    if start.get('schemaVersion') != 1:
        raise ValueError('Unsupported round-loadout schema')
    with gzip.open(sidecar, 'rt', encoding='utf-8') as stream:
        rows = [json.loads(line) for line in stream]
    if len(rows) != 10 * len(start['rounds']):
        raise ValueError('End-round equipment count differs from verified rounds')
    return {'rounds': [reduce_round(rows[index * 10:(index + 1) * 10], round_)
                       for index, round_ in enumerate(start['rounds'])]}


def _interval(units, side, field, conditional, samples, rng):
    """Resample complete matches/series from sufficient equipment totals."""
    totals = []
    for series in units:
        rounds = series['rounds']
        numerator = sum(row['sides'][side][field] for row in rounds)
        denominator = sum(row['sides'][side]['survivors'] for row in rounds) \
            if conditional else 5 * len(rounds)
        totals.append((numerator, denominator))
    numerator = sum(cell[0] for cell in totals)
    denominator = sum(cell[1] for cell in totals)
    values = []
    for _ in range(samples):
        sampled = [totals[rng.randrange(len(totals))] for _ in totals]
        n, d = sum(cell[0] for cell in sampled), sum(cell[1] for cell in sampled)
        if d:
            values.append(n / d)
    values.sort()
    return {'numerator': numerator, 'denominator': denominator,
            'value': numerator / denominator if denominator else None,
            'ci95': [values[int(.025 * (len(values) - 1))],
                     values[int(.975 * (len(values) - 1))]]
            if len(units) > 1 and values else None}


def aggregate_equipment(series, bootstrap_samples=2000, bootstrap_seed=20261001):
    """Report survivor equipment by map, side and post-buy gear stratum."""
    if not series or bootstrap_samples < 0 or any(not row['rounds'] for row in series):
        raise ValueError('Need complete series and nonnegative bootstrap count')
    grouped = {'all': series}
    for map_index in sorted({round_['mapIndex'] for unit in series for round_ in unit['rounds']}):
        subset = [{'rounds': [row for row in unit['rounds'] if row['mapIndex'] == map_index]}
                  for unit in series]
        grouped[f'map-{map_index}'] = [unit for unit in subset if unit['rounds']]
    for label, low, high in (('gear-0-1', 0, 1), ('gear-2-5', 2, 5),
                             ('gear-6-9', 6, 9), ('gear-10', 10, 10)):
        subset = [{'rounds': [row for row in unit['rounds']
                              if low <= row['postBuyArmoredRiflePlayers'] <= high]}
                  for unit in series]
        grouped[label] = [unit for unit in subset if unit['rounds']]
    definitions = {'survivalRate': ('survivors', False),
                   'armoredGivenSurvival': ('armored', True),
                   'rifleSniperGivenSurvival': ('rifleSniper', True),
                   'kitGivenSurvival': ('kits', True),
                   'armorUnitsPerSurvivor': ('armorUnits', True),
                   'smokesPerSurvivor': ('smokes', True),
                   'flashesPerSurvivor': ('flashes', True)}
    rng = random.Random(bootstrap_seed)
    output = {'unit': 'complete match or BO3 series',
              'bootstrapSamples': bootstrap_samples}
    for label, units in grouped.items():
        if not units:
            continue
        output[label] = {'seriesUnits': len(units),
                         'rounds': sum(len(unit['rounds']) for unit in units)}
        for side in ('T', 'CT'):
            output[label][side] = {metric: _interval(units, side, field, conditional,
                                                    bootstrap_samples, rng)
                                    for metric, (field, conditional) in definitions.items()}
    return output
