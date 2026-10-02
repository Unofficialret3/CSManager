"""Join exact flash sidecars to ordered neutral events and physical throw identities."""


def reconcile(events, observations, roster):
    """Retain every completed round and throw, requiring exact positive exposure joins."""
    result = []
    row_index = 0
    current = None
    throws = []
    observed_pairs = set()
    dead = set()
    for event in events:
        kind, data = event['type'], event['data']
        if kind == 'RoundLifecycle' and data['kind'] == 'STARTED':
            if current is not None:
                raise ValueError('Nested flash round')
            context = data['context']
            teams = {context['sides']['terrorists']['value']: 'T',
                     context['sides']['counterTerrorists']['value']: 'CT'}
            sides = {player: teams[team] for player, team in roster.items()}
            current = dict(mapIndex=context['mapIndex'], roundIndex=context['roundIndex'])
            throws, observed_pairs, dead = [], set(), set()
        elif kind == 'UtilityThrown':
            if current is None or data['thrower']['value'] not in roster:
                raise ValueError('Utility throw outside known round/roster')
            # Legacy unequipped molotovs bypass RoundSimulator.utilityProgress.
            if data['kind'] == 'MOLOTOV':
                continue
            if data['kind'] not in ('SMOKE', 'FLASH'):
                raise ValueError('Unknown physical utility kind')
            throws.append(dict(thrower=data['thrower']['value'], kind=data['kind'],
                               tickIndex=data['tickIndex'], enemy=False, enemyEvents=0, friendlyEvents=0))
        elif kind in ('Kill', 'FireKill'):
            if current is None:
                raise ValueError('Death outside flash round')
            dead.add(data['victim']['value'])
        elif kind == 'PlayerBlinded':
            if current is None or row_index >= len(observations):
                raise ValueError('Missing flash observation')
            row = observations[row_index]
            row_index += 1
            thrower, victim = data['thrower']['value'], data['victim']['value']
            exact = dict(schemaVersion=1, mapIndex=current['mapIndex'], roundIndex=current['roundIndex'],
                         tickIndex=data['tickIndex'], thrower=thrower, victim=victim,
                         throwerSide=sides.get(thrower), victimSide=sides.get(victim),
                         fullBlindTicks=data['fullBlindTicks'], fadeTicks=data['fadeTicks'])
            throw_id = row.get('throwId')
            if any(row.get(k) != v for k, v in exact.items()) or \
                    type(throw_id) is not int or not 0 <= throw_id < len(throws) or \
                    victim not in roster or victim in dead or thrower not in roster or \
                    data['fullBlindTicks'] < 0 or data['fadeTicks'] < 0 or \
                    data['fullBlindTicks'] + data['fadeTicks'] <= 0:
                raise ValueError('Flash observation/event/identity mismatch')
            physical = throws[throw_id]
            if physical['kind'] != 'FLASH' or physical['thrower'] != thrower or \
                    physical['tickIndex'] > data['tickIndex'] or (throw_id, victim) in observed_pairs:
                raise ValueError('Unknown, duplicate or inconsistent physical flash exposure')
            observed_pairs.add((throw_id, victim))
            enemy = sides[thrower] != sides[victim]
            physical['enemy'] |= enemy
            physical['enemyEvents' if enemy else 'friendlyEvents'] += 1
        elif kind == 'RoundLifecycle' and data['kind'] == 'COMPLETED':
            context = data['context']
            if current is None or (context['mapIndex'], context['roundIndex']) != \
                    (current['mapIndex'], current['roundIndex']):
                raise ValueError('Unpaired flash round completion')
            for side in ('T', 'CT'):
                flash = [t for t in throws if t['kind'] == 'FLASH' and sides[t['thrower']] == side]
                current[side] = dict(flashThrows=len(flash), distinctEnemyExposingThrows=sum(t['enemy'] for t in flash),
                                     enemyExposureEvents=sum(t['enemyEvents'] for t in flash),
                                     friendlyExposureEvents=sum(t['friendlyEvents'] for t in flash))
            result.append(current)
            current = None
    if current is not None or row_index != len(observations) or not result:
        raise ValueError('Incomplete/orphan flash evidence')
    return result


def measure_series(sidecar, series, replay_hash):
    """Verify exact control events/replay, then label joined effects by replay pool index."""
    import gzip
    import hashlib
    import json
    from pathlib import Path
    from tools.refstats.full_match import verify
    series, sidecar = Path(series), Path(sidecar)
    if hashlib.sha256((series / 'replay.json').read_bytes()).hexdigest() != replay_hash:
        raise ValueError('Flash replay identity mismatch')
    checked = verify(series)
    if checked['aborted']:
        raise ValueError('Aborted flash control')
    with gzip.open(series / 'events.jsonl.gz', 'rt') as stream:
        header = json.loads(next(stream))
        events = [json.loads(line) for line in stream]
    with gzip.open(sidecar, 'rt') as stream:
        observations = [json.loads(line) for line in stream]
    rows = reconcile(events, observations, {p['player']: p['team'] for p in header['roster']})
    if len(rows) != checked['completedRounds']:
        raise ValueError('Flash round count mismatch')
    replay = json.loads((series / 'replay.json').read_text())
    maps = replay['setup']['mapPool']
    for row in rows:
        index = row['mapIndex']
        if type(index) is not int or not 0 <= index < len(maps):
            raise ValueError('Flash map pool index outside replay')
        row['mapId'] = maps[index]['mapId']
    return dict(eventHash=checked['eventHash'], exposures=len(observations), rounds=rows,
                registeredMapIds=[m['mapId'] for m in maps])


def summarize(series, samples=2000, seed=20261002):
    """Retain whole-series map/side effect cells, including empty BO3 map units."""
    import random
    if not series or samples < 0:
        raise ValueError('Need complete flash series and nonnegative bootstrap budget')
    registered = sorted({m for s in series for m in s['registeredMapIds']})
    played = sorted({r['mapId'] for s in series for r in s['rounds']})

    def cell(map_id):
        units = [[r for r in s['rounds'] if map_id is None or r['mapId'] == map_id] for s in series]
        metrics = {}
        for side in ('T', 'CT'):
            totals = [(sum(r[side]['distinctEnemyExposingThrows'] for r in rows),
                       sum(r[side]['flashThrows'] for r in rows),
                       sum(r[side]['enemyExposureEvents'] for r in rows),
                       sum(r[side]['friendlyExposureEvents'] for r in rows), len(rows)) for rows in units]
            definitions = {'enemyExposingFraction': (0, 1), 'enemyExposureEventsPerThrow': (2, 1),
                           'friendlyExposureEventsPerThrow': (3, 1), 'flashThrowsPerRound': (1, 4),
                           'enemyExposingThrowsPerRound': (0, 4)}
            metrics[side] = {}
            for name, (n, d) in definitions.items():
                numerator, denominator = sum(t[n] for t in totals), sum(t[d] for t in totals)
                rng = random.Random(seed)
                draws = []
                if len(totals) > 1 and denominator:
                    for _ in range(samples):
                        chosen = [totals[rng.randrange(len(totals))] for _ in totals]
                        den = sum(t[d] for t in chosen)
                        if den:
                            draws.append(sum(t[n] for t in chosen) / den)
                draws.sort()
                ci = [draws[int(.025*(len(draws)-1))], draws[int(.975*(len(draws)-1))]] if draws else None
                metrics[side][name] = dict(numerator=numerator, denominator=denominator,
                                          value=numerator/denominator if denominator else None, ci95=ci)
        return dict(series=len(series), seriesWithPlayedMap=sum(bool(u) for u in units),
                    rounds=sum(len(u) for u in units), sides=metrics)

    return dict(series=len(series), bootstrapSamples=samples, bootstrapSeed=seed,
                unit='Complete match or BO3 series', all=cell(None),
                byMap={m: cell(m) for m in played}, unplayedMapIds=sorted(set(registered)-set(played)))
