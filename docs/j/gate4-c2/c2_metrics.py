"""Predeclared C2 terminal-survival and event/loadout endpoint totals."""


def series_totals(verified_rounds, metric_rounds, loadouts):
    """Join already-verified complete rounds, respecting persistent identity and actual side."""
    checked = {(r['context']['mapIndex'], r['context']['roundIndex']): r for r in verified_rounds}
    facts = {(r['mapIndex'], r['roundIndex']): r for r in metric_rounds}
    gear = {(r['mapIndex'], r['roundIndex']): r for r in loadouts}
    if not checked or any(len(rows) != len(indexed) for rows, indexed in
                          ((verified_rounds, checked), (metric_rounds, facts), (loadouts, gear))) or \
            set(checked) != set(facts) or set(checked) != set(gear):
        raise ValueError('Incomplete or duplicate C2 round join')
    ct_survivors = positive_armor = traded = deaths = 0
    for key, round_ in checked.items():
        players = round_['players']
        ids = [p['id']['value'] for p in players]
        ct_team = round_['context']['sides']['counterTerrorists']['value']
        ct = [p for p in players if p['team']['value'] == ct_team]
        snapshot = {p['player']: p for p in gear[key]['players']}
        if len(players) != 10 or len(set(ids)) != 10 or len(ct) != 5 or \
                len(snapshot) != len(gear[key]['players']) or set(ids) != set(snapshot):
            raise ValueError('Incomplete or duplicate C2 player/gear identity')
        fact = facts[key]
        if fact['defused'] not in (0, 1) or fact['plantEligible'] not in (0, 1) or \
                fact['defused'] > fact['plantEligible']:
            raise ValueError('Defuse without eligible plant')
        ct_survivors += sum(p['survived'] for p in ct)
        positive_armor += sum(snapshot[p['id']['value']]['armor'] > 0 for p in ct)
        traded += sum(p['tradedDeath'] for p in players)
        deaths += sum(not p['survived'] for p in players)
    count = len(checked)
    return {
        'ctSurvival': (ct_survivors, 5 * count),
        'defuseGivenPlant': (sum(f['defused'] for f in metric_rounds),
                             sum(f['plantEligible'] for f in metric_rounds)),
        'ctPositiveArmor': (positive_armor, 5 * count),
        'ctArmoredRiflePlayers': (sum(f['ctArmoredRiflePlayers'] for f in metric_rounds), 5 * count),
        'ctWinRate': (sum(f['ctWin'] for f in metric_rounds), count),
        'plantRate': (sum(f['plantEligible'] for f in metric_rounds), count),
        'tradedDeathRate': (traded, deaths),
        'openingMeanSeconds': (sum(f['openingSecondsTotal'] for f in metric_rounds),
                               sum(f['openingObserved'] for f in metric_rounds)),
        'durationMeanSeconds': (sum(f['durationSeconds'] for f in metric_rounds), count),
    }


def validate_pair_manifests(baseline, candidate, arm, pool):
    """Reject content/protocol/Java drift and undeclared production/analysis source changes."""
    for key in ('protocol', 'java', 'contentSha256'):
        if baseline[key] != candidate[key]:
            raise ValueError(f'C2 paired {key} mismatch')
    protocol = baseline['protocol']
    expected = dict(series=arm['count'], firstSeed=arm['firstSeed'], bestOf=arm['bestOf'],
                    forceMap=arm['forceMap'], pool=pool)
    if any(protocol[k] != value for k, value in expected.items()):
        raise ValueError('C2 protocol differs from declared arm')
    old, new = baseline['sourceSha256'], candidate['sourceSha256']
    if set(old) != set(new):
        raise ValueError('C2 source set changed')
    changed = {key for key in old if old[key] != new[key]}
    if changed != {'engine/src/main/java/io/github/unofficialret3/cssim/engine/economy/BuyPlanner.java'}:
        raise ValueError('C2 source change is outside the declared planner candidate')
