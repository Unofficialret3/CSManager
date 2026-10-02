"""Check physical sight aggregate counts against complete neutral control rounds.

Geometry and movement cannot be independently reconstructed from neutral events.
Their evidence is the reviewed observer; this reducer checks identity, sampling
opportunity, sequential deaths, arithmetic and physical smoke identities.
"""

PLAYER_COUNTERS = ('aliveTicks RUNNING WALKING JUST_STOPPED STANDING exposedTicks '
                   'exposedJustStoppedTicks exposedStandingTicks directedPairTicks '
                   'actualSightPairTicks withoutSmokePairTicks smokeOccludedPairTicks '
                   'unknownSmokePairTicks bombPhaseAliveTicks bombSeenTicks').split()


def integer(value):
    """Reject booleans, negative counts and missing values."""
    if type(value) is not int or value < 0:
        raise ValueError('Invalid nonnegative integral sight counter')
    return value


def reconcile(events, observations, roster):
    """Require one complete aggregate per round, with exact actual sides/death ticks."""
    result, seen = [], set()
    current = None
    for event in events:
        kind, data = event['type'], event['data']
        if kind == 'RoundLifecycle' and data['kind'] == 'STARTED':
            context = data['context']
            key = context['mapIndex'], context['roundIndex']
            if current is not None or key in seen:
                raise ValueError('Nested or repeated sight round')
            seen.add(key)
            teams = {context['sides']['terrorists']['value']: 'T',
                     context['sides']['counterTerrorists']['value']: 'CT'}
            sides = {p: teams[team] for p, team in roster.items()}
            current = context
            deaths, throws = {}, []
        elif kind in ('Kill', 'FireKill'):
            victim = data['victim']['value']
            if current is None or victim not in roster or victim in deaths:
                raise ValueError('Unknown or repeated sight death')
            deaths[victim] = (data['tickIndex'], kind)
        elif kind == 'UtilityThrown':
            if current is None or data['thrower']['value'] not in roster:
                raise ValueError('Unknown sight throw')
            if data['kind'] == 'MOLOTOV':
                continue
            if data['kind'] not in ('SMOKE', 'FLASH'):
                raise ValueError('Unknown physical utility kind')
            throws.append(data)
        elif kind == 'RoundLifecycle' and data['kind'] == 'COMPLETED':
            if current is None or len(result) >= len(observations):
                raise ValueError('Missing sight round')
            row = observations[len(result)]
            if data['context'] != current or any(row.get(k) != current[k] for k in
                    ('mapIndex', 'roundIndex', 'startTick')) or type(row.get('schemaVersion')) is not int or row['schemaVersion'] != 1:
                raise ValueError('Sight round context mismatch')
            ticks = integer(row.get('ticks'))
            if ticks <= 0 or ticks != data['tickIndex'] - current['startTick']:
                raise ValueError('Sight completed-tick count mismatch')
            bomb = integer(row.get('bombTicks'))
            defusing = integer(row.get('defusingTicks'))
            coverage = integer(row.get('defuserSeenTicks'))
            if not coverage <= defusing <= bomb <= ticks:
                raise ValueError('Bomb opportunity bounds mismatch')
            players = row.get('players')
            alive = {p: ticks if p not in deaths else deaths[p][0] - current['startTick'] +
                     (1 if deaths[p][1] == 'Kill' else 0) for p in roster}
            # A pre-sample first-tick fire death has no physical observation.
            # Retain its exact zero opportunity explicitly, without inventing sight.
            if isinstance(players, list):
                present = [p.get('player') for p in players]
                if any(type(p) is not int for p in present) or present != sorted(set(present)):
                    raise ValueError('Unordered or duplicate sampled player')
                players = players + [dict(player=p, side=sides[p], **dict.fromkeys(PLAYER_COUNTERS, 0))
                                     for p in sorted(roster) if alive[p] == 0 and p not in present]
                players.sort(key=lambda p: p.get('player', -1))
            if not isinstance(players, list) or [p.get('player') for p in players] != sorted(roster):
                raise ValueError('Missing, unordered or duplicate sight player')
            if any(not 0 <= value <= ticks for value in alive.values()):
                raise ValueError('Death outside sampled round')
            # Pair opportunity is min(lifetimes), because all players spawn at round start.
            for player in players:
                identity = player['player']
                if type(identity) is not int or player.get('side') != sides[identity]:
                    raise ValueError('Sight player/side mismatch')
                values = {k: integer(player.get(k)) for k in PLAYER_COUNTERS}
                opportunities = sum(min(alive[identity], alive[other]) for other in roster
                                    if sides[identity] != sides[other])
                if values['aliveTicks'] != alive[identity] or \
                        sum(values[k] for k in ('RUNNING', 'WALKING', 'JUST_STOPPED', 'STANDING')) != alive[identity] or \
                        values['directedPairTicks'] != opportunities or \
                        values['actualSightPairTicks'] + values['smokeOccludedPairTicks'] != values['withoutSmokePairTicks'] or \
                        values['withoutSmokePairTicks'] > opportunities or \
                        values['unknownSmokePairTicks'] != 0 or \
                        values['exposedTicks'] > alive[identity] or \
                        values['exposedJustStoppedTicks'] > values['JUST_STOPPED'] or \
                        values['exposedStandingTicks'] > values['STANDING'] or \
                        values['exposedJustStoppedTicks'] + values['exposedStandingTicks'] > values['exposedTicks'] or \
                        values['bombSeenTicks'] > values['bombPhaseAliveTicks'] or \
                        values['bombPhaseAliveTicks'] > min(bomb, alive[identity]):
                    raise ValueError('Sight eligibility/counter mismatch')
            smoke_rows = row.get('smokes')
            if not isinstance(smoke_rows, list):
                raise ValueError('Missing smoke identity counts')
            ids = [s.get('throwId') for s in smoke_rows]
            if any(type(i) is not int for i in ids) or ids != sorted(set(ids)):
                raise ValueError('Unordered or duplicate smoke identity')
            for smoke in smoke_rows:
                identity = smoke['throwId']
                if not 0 <= identity < len(throws) or throws[identity]['kind'] != 'SMOKE':
                    raise ValueError('Unknown physical smoke identity')
                for side in ('T', 'CT'):
                    count = integer(smoke.get(side))
                    if count > sum(p['smokeOccludedPairTicks'] for p in players if p['side'] == side):
                        raise ValueError('Smoke per-identity attribution exceeds blocked directions')
            for side in ('T', 'CT'):
                blocked = sum(p['smokeOccludedPairTicks'] for p in players if p['side'] == side)
                if sum(s[side] for s in smoke_rows) < blocked:
                    raise ValueError('Missing known smoke attribution for blocked directions')
            # All released smokes stay in the denominator, including zero observed occlusion.
            row = dict(row)
            row['players'] = players
            row['smokeThrows'] = [dict(throwId=i, thrower=t['thrower']['value'],
                                      throwerSide=sides[t['thrower']['value']])
                                  for i, t in enumerate(throws) if t['kind'] == 'SMOKE']
            result.append(row)
            current = None
    if current is not None or len(result) != len(observations) or not result:
        raise ValueError('Incomplete or orphan sight evidence')
    return result


def measure_series(sidecar, series, replay_hash):
    """Verify the complete neutral series before joining aggregate observations."""
    import gzip
    import hashlib
    import json
    from pathlib import Path
    from tools.refstats.full_match import verify
    sidecar, series = Path(sidecar), Path(series)
    if hashlib.sha256((series / 'replay.json').read_bytes()).hexdigest() != replay_hash:
        raise ValueError('Sight replay identity mismatch')
    checked = verify(series)
    if checked['aborted']:
        raise ValueError('Aborted sight control')
    with gzip.open(series / 'events.jsonl.gz', 'rt') as stream:
        header = json.loads(next(stream))
        events = [json.loads(line) for line in stream]
    with gzip.open(sidecar, 'rt') as stream:
        observations = [json.loads(line) for line in stream]
    rows = reconcile(events, observations, {p['player']: p['team'] for p in header['roster']})
    if len(rows) != checked['completedRounds']:
        raise ValueError('Sight completed-round mismatch')
    replay = json.loads((series / 'replay.json').read_text())
    maps = replay['setup']['mapPool']
    for row in rows:
        index = row['mapIndex']
        if type(index) is not int or not 0 <= index < len(maps):
            raise ValueError('Sight map outside replay pool')
        row['mapId'] = maps[index]['mapId']
    return dict(eventHash=checked['eventHash'], rounds=rows,
                registeredMapIds=[m['mapId'] for m in maps])


def summarize(series, samples=2000, seed=20261002):
    """Report exact sampled opportunity ratios with complete-series uncertainty."""
    import random
    if not series or type(samples) is not int or samples < 0:
        raise ValueError('Need complete sight series and nonnegative bootstrap budget')
    definitions = {
        'smokeOccludedEligibleSightFraction': ('smokeOccludedPairTicks', 'withoutSmokePairTicks'),
        'justStoppedExposedFraction': ('exposedJustStoppedTicks', 'JUST_STOPPED'),
        'standingExposedFraction': ('exposedStandingTicks', 'STANDING'),
        'aliveExposedFraction': ('exposedTicks', 'aliveTicks'),
        'bombPhasePlayerSightFraction': ('bombSeenTicks', 'bombPhaseAliveTicks'),
        'enemySightOccludingSmokeFraction': ('enemyOccludingSmokes', 'smokeThrows'),
        'friendlySightOccludingSmokeFraction': ('friendlyOccludingSmokes', 'smokeThrows')}
    registered = sorted({m for s in series for m in s['registeredMapIds']})
    played = sorted({r['mapId'] for s in series for r in s['rounds']})

    def ratio(totals):
        n, d = sum(t[0] for t in totals), sum(t[1] for t in totals)
        draws, rng = [], random.Random(seed)
        if d and len(totals) > 1:
            for _ in range(samples):
                chosen = [totals[rng.randrange(len(totals))] for _ in totals]
                den = sum(t[1] for t in chosen)
                if den:
                    draws.append(sum(t[0] for t in chosen) / den)
        draws.sort()
        ci = [draws[int(.025*(len(draws)-1))], draws[int(.975*(len(draws)-1))]] if draws else None
        return dict(numerator=n, denominator=d, value=n/d if d else None, ci95=ci)

    def cell(map_id):
        units = [[r for r in s['rounds'] if map_id is None or r['mapId'] == map_id] for s in series]
        sides = {}
        for side in ('T', 'CT'):
            totals = []
            for rounds in units:
                counts = dict.fromkeys(PLAYER_COUNTERS + ['smokeThrows', 'enemyOccludingSmokes', 'friendlyOccludingSmokes'], 0)
                for row in rounds:
                    for player in row['players']:
                        if player['side'] == side:
                            for key in PLAYER_COUNTERS: counts[key] += player[key]
                    effects = {s['throwId']: s for s in row['smokes']}
                    for throw in row['smokeThrows']:
                        if throw['throwerSide'] == side:
                            counts['smokeThrows'] += 1
                            effect = effects.get(throw['throwId'], dict(T=0, CT=0))
                            counts['enemyOccludingSmokes'] += effect['CT' if side == 'T' else 'T'] > 0
                            counts['friendlyOccludingSmokes'] += effect[side] > 0
                totals.append(counts)
            sides[side] = {name: ratio([(t[n], t[d]) for t in totals]) for name, (n, d) in definitions.items()}
        return dict(series=len(series), seriesWithPlayedMap=sum(bool(r) for r in units),
                    rounds=sum(len(r) for r in units), sides=sides,
                    defuserSeenByEnemyFraction=ratio([(sum(r['defuserSeenTicks'] for r in rows),
                                                      sum(r['defusingTicks'] for r in rows)) for rows in units]))
    return dict(series=len(series), bootstrapSamples=samples, bootstrapSeed=seed,
                unit='Complete match or BO3 series', sampleMilliseconds=100, all=cell(None),
                byMap={m: cell(m) for m in played}, unplayedMapIds=sorted(set(registered)-set(played)))
