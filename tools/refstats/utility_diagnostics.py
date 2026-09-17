"""Read-only H5 diagnostics; identical timing definitions for neutral demo and sim events."""
from collections import Counter, defaultdict
from .encounter_report import distribution
from .extract_sim import read_rows, validate
from .metrics import compute


def timings(data):
    """Measure first enemy damage/opening and causal revenge delays without inferring contact."""
    validate(data)
    rosters = defaultdict(dict)
    kills, damages = defaultdict(list), defaultdict(list)
    for player in data['players']:
        rosters[player['round_id']][player['player_id']] = player
    for name, target in [('kills', kills), ('damages', damages)]:
        for event in data[name]:
            roster = rosters[event['round_id']]
            if event['attacker_id'] in roster and roster[event['attacker_id']]['team'] != roster[event['victim_id']]['team']:
                target[event['round_id']].append(event)
    delays, first_damage = [], []
    for row in data['rounds']:
        rid = row['round_id']
        roster = rosters[rid]
        ordered = sorted(kills[rid], key=lambda e: int(e['event_index']))
        for i, death in enumerate(ordered):
            for revenge in ordered[i+1:]:
                delay = float(revenge['t_s']) - float(death['t_s'])
                if delay > 5 + 1e-9:
                    break
                if revenge['victim_id'] == death['attacker_id'] and roster[revenge['attacker_id']]['team'] == roster[death['victim_id']]['team']:
                    delays.append(delay)
                    break
        if damages[rid]:
            first_damage.append(min(float(e['t_s']) for e in damages[rid]))
    rounds = compute(data)['rounds']
    deaths = sum(p['deaths'] for r in rounds for p in r['players'])
    return dict(rounds=len(rounds), deaths=deaths,
                first_enemy_damage_seconds=distribution(first_damage),
                opening_seconds=distribution(r['opening_time'] for r in rounds),
                traded_death_delay_seconds=distribution(delays),
                trade_rates={str(w): sum(d <= w + 1e-9 for d in delays)/deaths if deaths else None for w in (2, 3, 5)})


def utility(directory, data):
    """Summarize raw throws/exposures; overlapping exposures are not summed into blind uptime."""
    _, rows = read_rows(directory/'utility.csv')
    players = {(p['round_id'], p['player_id']): p for p in data['players']}
    rounds = {r['round_id']: r for r in data['rounds']}
    ordinals = set()
    counts, throws, times, full, fade = Counter(), Counter(), defaultdict(list), [], []
    for row in rows:
        rid = row['round_id']
        ordinal = (rid, int(row['event_index']))
        if rid not in rounds or ordinal in ordinals or ordinal[1] < 0:
            raise ValueError('Unknown round or invalid utility event ordinal')
        ordinals.add(ordinal)
        time = float(row['t_s'])
        if not 0 <= time <= float(rounds[rid]['duration_s']):
            raise ValueError('Invalid utility time')
        event, kind = row['event'], row['kind']
        if event == 'THROWN':
            player = players[rid, row['thrower_id']]
            key = (rid, row['thrower_id'], kind)
            throws[key] += 1
            if kind not in ('SMOKE', 'FLASH') or throws[key] > (1 if kind == 'SMOKE' else 2):
                raise ValueError('Unexpected H4 utility inventory')
            counts[kind.lower()+'_throws'] += 1
            counts[player['side']+'_'+kind.lower()+'_throws'] += 1
            times[kind].append(time)
        elif event == 'BLINDED':
            thrower, victim = players[rid, row['thrower_id']], players[rid, row['victim_id']]
            relation = 'self' if row['thrower_id'] == row['victim_id'] else 'friendly' if thrower['team'] == victim['team'] else 'enemy'
            counts[relation+'_exposures'] += 1
            full.append(int(row['full_blind_ticks'])*.1)
            fade.append(int(row['fade_ticks'])*.1)
        elif event == 'ACTIVE':
            counts[kind.lower()+'_activations'] += 1
        else:
            raise ValueError('Unknown utility event')
    return dict(rounds=len(rounds), counts=dict(counts),
                per_round={k: v/len(rounds) for k, v in counts.items()},
                throw_seconds={k: distribution(v) for k, v in times.items()},
                full_blind_seconds_per_exposure=distribution(full),
                fade_seconds_per_exposure=distribution(fade),
                note='Exposures can overlap; these are neither distinct flashes nor effective blind uptime. No flash-assist attribution.')
