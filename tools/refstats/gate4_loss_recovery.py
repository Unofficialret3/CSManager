"""Read-only post-loss buy and immediate recovery classification for Gate 4."""
import random


def classify_post_loss(rounds, sides, loadouts, roster):
    """Classify each previous-round loser by its current side and post-buy gear."""
    previous_winner = {}
    previous_index = {}
    output = []
    for row in rounds:
        key = row['mapIndex'], row['roundIndex']
        if key not in sides or key not in loadouts or set(loadouts[key]) != set(roster):
            raise ValueError(f'Missing or invalid round context/loadout: {key}')
        assigned = sides[key]
        if set(assigned) != {'T', 'CT'} or len(set(assigned.values())) != 2:
            raise ValueError(f'Invalid side assignment: {key}')
        if key[1] != previous_index.get(key[0], -1) + 1:
            raise ValueError(f'Nonsequential round: {key}')
        if bool(row['lossRecoveryEligible']) != (key[0] in previous_winner):
            raise ValueError(f'Loss-recovery eligibility drift: {key}')
        if key[0] in previous_winner:
            if previous_winner[key[0]] not in assigned.values():
                raise ValueError(f'Team identity drift: {key}')
            loser = next(team for team in assigned.values() if team != previous_winner[key[0]])
            side = next(side for side, team in assigned.items() if team == loser)
            gear = sum(roster[player] == loser and armor > 0 and category in ('RIFLE', 'SNIPER')
                       for player, (armor, category) in loadouts[key].items())
            if gear > 5:
                raise ValueError(f'Too many armored rifle players: {key}')
            recovered = int(assigned[row['winnerSide']] == loser)
            if recovered != row['loserRecovered']:
                raise ValueError(f'Loss-recovery outcome drift: {key}')
            output.append(dict(mapIndex=key[0], roundIndex=key[1], side=side,
                               gear=gear, spend=row[f'{side.lower()}PurchaseSpend'],
                               recovered=recovered))
        previous_winner[key[0]] = assigned[row['winnerSide']]
        previous_index[key[0]] = key[1]
    if set(sides) != { (r['mapIndex'], r['roundIndex']) for r in rounds } or \
            set(loadouts) != set(sides):
        raise ValueError('Orphan context or post-buy loadout')
    return output


def summarize_post_loss(series_rows, bootstrap_samples=2000, seed=20261002):
    """Count recovery by current side and gear, resampling complete series."""
    if not series_rows or bootstrap_samples < 0:
        raise ValueError('Need nonempty complete series and nonnegative draws')
    groups = [(side, gear) for side in ('CT', 'T') for gear in ('0-1', '2-5')]
    output = {'unit': 'complete match or BO3 series', 'series': len(series_rows),
              'bootstrapSamples': bootstrap_samples, 'cells': {}}
    rng = random.Random(seed)
    for side, gear in groups:
        totals = []
        for rows in series_rows:
            selected = [r for r in rows if r['side'] == side and
                        (r['gear'] <= 1 if gear == '0-1' else r['gear'] >= 2)]
            totals.append((sum(r['recovered'] for r in selected), len(selected),
                           sum(r['spend'] for r in selected), sum(r['gear'] for r in selected)))
        numerator = sum(x[0] for x in totals)
        denominator = sum(x[1] for x in totals)
        spend = sum(x[2] for x in totals)
        gear_count = sum(x[3] for x in totals)
        draws = []
        for _ in range(bootstrap_samples):
            sampled = [totals[rng.randrange(len(totals))] for _ in totals]
            n, d = sum(x[0] for x in sampled), sum(x[1] for x in sampled)
            if d:
                draws.append(n / d)
        draws.sort()
        output['cells'][f'{side}-gear-{gear}'] = {
            'recovered': numerator, 'eligible': denominator,
            'rate': numerator / denominator if denominator else None,
            'meanSpend': spend / denominator if denominator else None,
            'meanArmoredRiflePlayers': gear_count / denominator if denominator else None,
            'ci95': [draws[int(.025 * (len(draws) - 1))],
                     draws[int(.975 * (len(draws) - 1))]] if len(totals) > 1 and draws else None}
    return output
