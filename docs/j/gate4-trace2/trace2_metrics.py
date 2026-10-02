"""Independent physical survival/lifetime endpoints for the trace-2 diagnostic."""


def lifetimes(events, roster):
    """Retain every completed round, actual side and sampled living opportunity.

    Firearm deaths happen after the interval's geometry sample; fire deaths occur
    before it. Terminal survival is a separate endpoint from sampled living time.
    The latter also depends on round duration and is not turn time or reaction time.
    """
    rows, seen = [], set()
    current = None
    for event in events:
        kind, data = event['type'], event['data']
        if kind == 'RoundLifecycle' and data['kind'] == 'STARTED':
            context = data['context']
            key = context['mapIndex'], context['roundIndex']
            if current is not None or key in seen:
                raise ValueError('Repeated or nested lifetime round')
            seen.add(key)
            teams = {context['sides']['terrorists']['value']: 'T',
                     context['sides']['counterTerrorists']['value']: 'CT'}
            sides = {p: teams[team] for p, team in roster.items()}
            if len(roster) != 10 or any(sum(s == side for s in sides.values()) != 5 for side in ('T', 'CT')):
                raise ValueError('Need exact ten-player actual-side roster')
            current, deaths, winner = context, {}, None
        elif kind in ('Kill', 'FireKill'):
            victim, tick = data['victim']['value'], data['tickIndex']
            if current is None or victim not in roster or victim in deaths or type(tick) is not int or tick < current['startTick']:
                raise ValueError('Unknown, repeated or invalid lifetime death')
            deaths[victim] = tick, kind
        elif kind == 'RoundEnded':
            if current is None or winner is not None or data['outcome']['winner'] not in ('T', 'CT'):
                raise ValueError('Unpaired lifetime outcome')
            winner = data['outcome']['winner']
        elif kind == 'RoundLifecycle' and data['kind'] == 'COMPLETED':
            if current is None or data['context'] != current or winner is None:
                raise ValueError('Incomplete lifetime round')
            end = data['tickIndex']
            ticks = end - current['startTick']
            if type(end) is not int or ticks <= 0 or any(tick >= end for tick, _ in deaths.values()):
                raise ValueError('Death/interval outside completed round')
            row = dict(mapIndex=current['mapIndex'], roundIndex=current['roundIndex'],
                       startTick=current['startTick'], ticks=ticks)
            for side in ('T', 'CT'):
                players = [p for p in sorted(roster) if sides[p] == side]
                living = sum(ticks if p not in deaths else deaths[p][0] - current['startTick'] +
                             (1 if deaths[p][1] == 'Kill' else 0) for p in players)
                row[side] = dict(survivors=sum(p not in deaths for p in players), players=len(players),
                                 livingTicks=living, wins=int(winner == side))
            rows.append(row)
            current = None
    if current is not None or not rows:
        raise ValueError('Incomplete lifetime evidence')
    return rows


def totals(rows):
    """Export ratio numerator/denominator pairs for whole-match paired uncertainty."""
    if not rows:
        raise ValueError('Need completed lifetime rounds')
    result = {}
    for side, label in (('T', 't'), ('CT', 'ct')):
        players = sum(r[side]['players'] for r in rows)
        result[label + 'Survival'] = (sum(r[side]['survivors'] for r in rows), players)
        result[label + 'MeanSampledLifetimeSeconds'] = (sum(r[side]['livingTicks'] for r in rows) / 10, players)
        result[label + 'WinRate'] = (sum(r[side]['wins'] for r in rows), len(rows))
    result['durationMeanSeconds'] = (sum(r['ticks'] for r in rows) / 10, len(rows))
    return result


def measure_series(directory):
    """Independently verify the neutral series and join terminal survival to Java facts."""
    import gzip
    import json
    from pathlib import Path
    from tools.refstats.full_match import verify
    directory = Path(directory)
    checked = verify(directory, include_rounds=True)
    if checked['aborted']:
        raise ValueError('Aborted trace-2 series')
    with gzip.open(directory / 'events.jsonl.gz', 'rt') as stream:
        header = json.loads(next(stream))
        events = [json.loads(line) for line in stream]
    rows = lifetimes(events, {p['player']: p['team'] for p in header['roster']})
    actual = {(r['mapIndex'], r['roundIndex']): r for r in rows}
    verified = {(r['context']['mapIndex'], r['context']['roundIndex']): r for r in checked['verifiedRounds']}
    if set(actual) != set(verified) or len(verified) != checked['completedRounds']:
        raise ValueError('Trace-2 completed-round join mismatch')
    for key, row in actual.items():
        round_ = verified[key]
        for side, field in (('T', 'terrorists'), ('CT', 'counterTerrorists')):
            team = round_['context']['sides'][field]['value']
            players = [p for p in round_['players'] if p['team']['value'] == team]
            if len(players) != row[side]['players'] or sum(p['survived'] for p in players) != row[side]['survivors']:
                raise ValueError('Trace-2 terminal survival differs from verified player facts')
    return dict(eventHash=checked['eventHash'], rounds=rows, totals=totals(rows))
