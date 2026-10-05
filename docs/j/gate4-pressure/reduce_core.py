"""Whole-match six-arm resampling for controlled public importance."""
import math
import random

CONTRASTS = {
    'LOW_COMPOSURE': ((1, 1), (0, -1)),
    'HIGH_COMPOSURE': ((4, 1), (3, -1)),
    'LOW_CONSISTENCY': ((2, 1), (0, -1)),
    'HIGH_CONSISTENCY': ((5, 1), (3, -1)),
    'COMPOSURE_INTERACTION': ((4, 1), (3, -1), (1, -1), (0, 1)),
    'CONSISTENCY_INTERACTION': ((5, 1), (3, -1), (2, -1), (0, 1)),
}


def summarize(facts, rounds, team_a, winner):
    """Join independently verified rounds; keep actual side and gear strata descriptive."""
    keyed = {(r['context']['mapIndex'], r['context']['roundIndex']): r for r in rounds}
    if not facts or len(keyed) != len(rounds) or len(facts) != len(rounds) or set(keyed) != {
            (f['mapIndex'], f['roundIndex']) for f in facts}:
        raise ValueError('Incomplete or duplicate round join')
    names = ('roundWin', 'teamSurvival', 'teamTradeRate', 'durationSeconds',
             'openingSeconds', 'plantRate', 'defusesPerPlant', 'smokesPerRound', 'flashesPerRound')
    result = {group: {name: [0, 0] for name in names}
              for group in ('ALL', 'T', 'CT', 'A_ARMORED', 'ALL_TEN_ARMORED')}
    for fact in facts:
        row = keyed[fact['mapIndex'], fact['roundIndex']]
        sides = row['context']['sides']
        if team_a not in (sides['terrorists']['value'], sides['counterTerrorists']['value']):
            raise ValueError('Persistent team absent from actual side assignment')
        side = 'T' if sides['terrorists']['value'] == team_a else 'CT'
        players = [p for p in row['players'] if p['team']['value'] == team_a]
        if not players:
            raise ValueError('Persistent team missing verified player rounds')
        deaths = [p for p in players if not p['survived']]
        groups = ['ALL', side]
        if fact['tArmoredRiflePlayers' if side == 'T' else 'ctArmoredRiflePlayers']:
            groups.append('A_ARMORED')
        if fact['tArmoredRiflePlayers'] + fact['ctArmoredRiflePlayers'] == 10:
            groups.append('ALL_TEN_ARMORED')
        totals = dict(roundWin=(int(row['outcome']['winner'] == side), 1),
            teamSurvival=(sum(p['survived'] for p in players), len(players)),
            teamTradeRate=(sum(p['tradedDeath'] for p in deaths), len(deaths)),
            durationSeconds=(fact['durationSeconds'], 1),
            openingSeconds=(fact['openingSecondsTotal'], fact['openingObserved']),
            plantRate=(fact['plantEligible'], 1), defusesPerPlant=(fact['defused'], fact['plantEligible']),
            smokesPerRound=(fact['smokeThrows'], 1), flashesPerRound=(fact['flashThrows'], 1))
        for group in groups:
            for name, (numerator, denominator) in totals.items():
                result[group][name][0] += numerator
                result[group][name][1] += denominator
    result = {g: {k: tuple(v) for k, v in cells.items()} for g,cells in result.items()}
    result['ALL']['teamWin'] = (int(winner == team_a), 1)
    return result


def matched_estimates(rows, samples=2000, seed=20261003):
    """Resample complete seed vectors; unavailable denominators stay unavailable."""
    if not rows or type(samples) is not int or samples < 1 or any(
            len(row) != 6 or any(len(cell) != 2 or any(
                not math.isfinite(x) or x < 0 for x in cell) for cell in row)
            for row in rows):
        raise ValueError('Need complete finite nonnegative six-arm vectors and positive draws')

    def values(indices):
        totals = [[0.0, 0.0] for _ in range(6)]
        for index in indices:
            for arm, cell in enumerate(rows[index]):
                totals[arm][0] += cell[0]
                totals[arm][1] += cell[1]
        rates = [n / d if d else None for n, d in totals]
        estimates = {name: sum(rates[i] * sign for i, sign in terms)
                     if all(rates[i] is not None for i, _ in terms) else None
                     for name, terms in CONTRASTS.items()}
        return totals, rates, estimates

    totals, rates, points = values(range(len(rows)))
    draws = {name: [] for name in CONTRASTS}
    rng = random.Random(seed)
    for _ in range(samples):
        _, _, current = values(rng.randrange(len(rows)) for _ in rows)
        for name, value in current.items():
            if value is not None:
                draws[name].append(value)
    result = {}
    for name, point in points.items():
        ordered = sorted(draws[name])
        result[name] = dict(delta=point, ci95=[ordered[int(.025 * (len(ordered)-1))],
            ordered[int(.975 * (len(ordered)-1))]] if point is not None and len(rows)>1 and ordered else None,
            matchedSeeds=len(rows), bootstrapSamples=samples, eligibleDraws=len(ordered),
            arms=[dict(numerator=n, denominator=d, value=rates[i]) for i,(n,d) in enumerate(totals)])
    return result
