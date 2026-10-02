"""Ordered marginal flash windows, following the unchanged Player.applyFlash maxima.

These describe effects on a fixed observed trajectory. They do not estimate the
counterfactual match without a throw, reaction penalty magnitude or tactical utility.
"""
import importlib.util
from pathlib import Path

SPEC = importlib.util.spec_from_file_location('gate4_exact_flash',
        Path(__file__).resolve().parents[1] / 'gate4-flash/flash_metrics.py')
EXACT = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(EXACT)


def additions(previous, tick, full, fade, living_end):
    """Return exact extended deadlines and newly allocated sampled living intervals.

    Full blindness and any-effect endpoint are nested windows, not additive bins.
    Their maxima match Player.applyFlash; allocation is clipped to the fixed
    victim's sampled living end and completed round. The any-effect endpoint is
    not a count of newly added fade-only or reaction-penalty intervals.
    """
    if len(previous) != 2 or any(type(v) is not int or v < 0
                                 for v in (*previous, tick, full, fade, living_end)) or previous[0] > previous[1]:
        raise ValueError('Invalid physical flash window')
    after = max(previous[0], tick + full), max(previous[1], tick + full + fade)
    new_full = max(0, min(after[0], living_end) - max(tick, previous[0]))
    new_end = max(0, min(after[1], living_end) - max(tick, previous[1]))
    return after, new_full, new_end


def reconcile(events, observations, roster):
    """First require exact flash joins, then allocate ordered marginal living windows."""
    exact = EXACT.reconcile(events, observations, roster)
    by_round = {}
    for row in observations:
        by_round.setdefault((row['mapIndex'], row['roundIndex']), []).append(row)
    current, result = None, []
    for event in events:
        kind, data = event['type'], event['data']
        if kind == 'RoundLifecycle' and data['kind'] == 'STARTED':
            current = data['context']
            teams = {current['sides']['terrorists']['value']: 'T',
                     current['sides']['counterTerrorists']['value']: 'CT'}
            sides = {p: teams[team] for p, team in roster.items()}
            throws, deaths = [], {}
        elif kind == 'UtilityThrown' and data['kind'] in ('SMOKE', 'FLASH'):
            throws.append(dict(thrower=data['thrower']['value'], kind=data['kind'],
                               enemy=False, friendly=False, enemyFull=0, enemyEnd=0,
                               friendlyFull=0, friendlyEnd=0))
        elif kind in ('Kill', 'FireKill'):
            deaths[data['victim']['value']] = data['tickIndex'] + (1 if kind == 'Kill' else 0)
        elif kind == 'RoundLifecycle' and data['kind'] == 'COMPLETED':
            windows = {}
            key = current['mapIndex'], current['roundIndex']
            for row in by_round.get(key, []):
                victim = row['victim']
                end = min(data['tickIndex'], deaths.get(victim, data['tickIndex']))
                windows[victim], full, endpoint = additions(windows.get(victim, (0, 0)),
                        row['tickIndex'], row['fullBlindTicks'], row['fadeTicks'], end)
                throw = throws[row['throwId']]
                relation = 'enemy' if sides[throw['thrower']] != sides[victim] else 'friendly'
                throw[relation] |= full > 0 or endpoint > 0
                throw[relation + 'Full'] += full
                throw[relation + 'End'] += endpoint
            measured = dict(mapIndex=key[0], roundIndex=key[1])
            for side in ('T', 'CT'):
                eligible = [t for t in throws if t['kind'] == 'FLASH' and sides[t['thrower']] == side]
                measured[side] = dict(flashThrows=len(eligible),
                     distinctEnemyExtendingThrows=sum(t['enemy'] for t in eligible),
                     distinctFriendlyExtendingThrows=sum(t['friendly'] for t in eligible),
                     enemyFullBlindLivingTicksAdded=sum(t['enemyFull'] for t in eligible),
                     enemyAffectedEndpointLivingTicksAdded=sum(t['enemyEnd'] for t in eligible),
                     friendlyFullBlindLivingTicksAdded=sum(t['friendlyFull'] for t in eligible),
                     friendlyAffectedEndpointLivingTicksAdded=sum(t['friendlyEnd'] for t in eligible))
                if len(eligible) != exact[len(result)][side]['flashThrows']:
                    raise ValueError('Marginal flash denominator drift')
            result.append(measured)
            current = None
    return result


def measure_series(sidecar, series, replay_hash):
    """Reverify exact exposures and complete series before allocating living windows."""
    import gzip
    import json
    series, sidecar = Path(series), Path(sidecar)
    exact = EXACT.measure_series(sidecar, series, replay_hash)
    with gzip.open(series / 'events.jsonl.gz', 'rt') as stream:
        header = json.loads(next(stream))
        events = [json.loads(line) for line in stream]
    with gzip.open(sidecar, 'rt') as stream:
        observations = [json.loads(line) for line in stream]
    rows = reconcile(events, observations, {p['player']: p['team'] for p in header['roster']})
    if len(rows) != len(exact['rounds']):
        raise ValueError('Marginal flash round count drift')
    for row, original in zip(rows, exact['rounds']):
        row['mapId'] = original['mapId']
    return dict(eventHash=exact['eventHash'], exposures=exact['exposures'], rounds=rows,
                registeredMapIds=exact['registeredMapIds'])


def summarize(series, samples=2000, seed=20261002):
    """Retain whole-series, map and side ratios for window allocations."""
    import random
    if not series or type(samples) is not int or samples < 0:
        raise ValueError('Need complete marginal flash series and nonnegative bootstrap budget')
    registered = sorted({m for s in series for m in s['registeredMapIds']})
    played = sorted({r['mapId'] for s in series for r in s['rounds']})
    fields = ['flashThrows', 'distinctEnemyExtendingThrows', 'distinctFriendlyExtendingThrows',
              'enemyFullBlindLivingTicksAdded', 'enemyAffectedEndpointLivingTicksAdded',
              'friendlyFullBlindLivingTicksAdded', 'friendlyAffectedEndpointLivingTicksAdded']

    def cell(map_id):
        units = [[r for r in s['rounds'] if map_id is None or r['mapId'] == map_id] for s in series]
        sides = {}
        for side in ('T', 'CT'):
            totals = [{k: sum(r[side][k] for r in rows) for k in fields} for rows in units]
            metrics = {}
            for name in fields[1:]:
                n, d = sum(t[name] for t in totals), sum(t['flashThrows'] for t in totals)
                draws, rng = [], random.Random(seed)
                if d and len(totals) > 1:
                    for _ in range(samples):
                        chosen = [totals[rng.randrange(len(totals))] for _ in totals]
                        den = sum(t['flashThrows'] for t in chosen)
                        if den: draws.append(sum(t[name] for t in chosen) / den)
                draws.sort()
                ci = [draws[int(.025*(len(draws)-1))], draws[int(.975*(len(draws)-1))]] if draws else None
                metrics[name + 'PerThrow'] = dict(numerator=n, denominator=d, value=n/d if d else None, ci95=ci)
            sides[side] = metrics
        return dict(series=len(series), seriesWithPlayedMap=sum(bool(u) for u in units),
                    rounds=sum(len(u) for u in units), sides=sides)
    return dict(series=len(series), bootstrapSamples=samples, bootstrapSeed=seed,
                unit='Complete match or BO3 series', sampleMilliseconds=100, all=cell(None),
                byMap={m: cell(m) for m in played}, unplayedMapIds=sorted(set(registered)-set(played)))


def validate_primary_report(report, manifest_sha, runtime_sha, control_sha, report_source_sha, arms):
    """Require a completed primary report from these exact inputs and full arm ledgers."""
    expected = dict(controlManifestSha256=manifest_sha, runtimeManifestSha256=runtime_sha,
                    controlReportSha256=control_sha, reportSourceSha256=report_source_sha)
    if not isinstance(report, dict) or type(report.get('schemaVersion')) is not int or \
            report['schemaVersion'] != 1 or any(report.get(k) != v for k, v in expected.items()) or \
            not isinstance(report.get('arms'), dict) or set(report['arms']) != set(arms):
        raise ValueError('Incomplete or unrelated primary flash report')
    for name, (count, ledger_sha) in arms.items():
        arm = report['arms'][name]
        if not isinstance(arm, dict) or arm.get('signatureSha256') != ledger_sha or \
                not isinstance(arm.get('metrics'), dict) or type(arm['metrics'].get('series')) is not int or \
                arm['metrics']['series'] != count:
            raise ValueError('Primary flash arm count/ledger mismatch')
