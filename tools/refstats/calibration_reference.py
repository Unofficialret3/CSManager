"""Audit existing Mirage extracts and derive loadout-filtered F7 observations from archived freeze ticks."""
import argparse
from collections import Counter
import csv
import copy
import hashlib
import json
from pathlib import Path
import random
from .cohort import merge_match, summarize, TABLES
from .extract_sim import load
from .metrics import compute

PRIMARY = {'AK-47', 'M4A4', 'M4A1-S', 'Galil AR', 'FAMAS', 'AUG', 'SG 553', 'AWP', 'SSG 08', 'SCAR-20', 'G3SG1'}


def file_hash(path):
    """Hash streamed archive bytes without loading player trajectories into memory."""
    h = hashlib.sha256()
    with path.open('rb') as stream:
        for block in iter(lambda: stream.read(1024*1024), b''):
            h.update(block)
    return h.hexdigest()


def full_buy_rounds(data, archive):
    """Require all ten starting players to have armor and a rifle/sniper at exact freeze end.

    This is an observed loadout definition, not inferred spending intent. Unknown states
    are excluded. Pistol/OT rounds are excluded by the audited game round counter.
    """
    meta = json.loads((archive/'archive.json').read_text())
    if meta['demoSha256'] != data['source']['demoSha256']:
        raise ValueError('Archive and neutral source differ')
    path = archive/'player_ticks.csv'
    if file_hash(path) != meta['tables']['player_ticks.csv']['sha256']:
        raise ValueError('Archive player_ticks checksum mismatch')
    starts = {int(r['round_id'].split(':')[-1]): r for r in data['rounds']}
    states = {}
    with path.open(encoding="utf-8", newline="") as stream:
        for row in csv.DictReader(stream):
            tick = int(row['tick'])
            if tick in starts:
                key = (tick, row['steamid'])
                if key in states:
                    raise ValueError('Duplicate freeze-end player state')
                states[key] = row
    accepted, reasons = [], Counter()
    for tick, r in starts.items():
        number = int(r['round_number'])
        if number in (1, 13) or number > 24:
            reasons['pistol_or_overtime'] += 1
            continue
        players = [p for p in data['players'] if p['round_id'] == r['round_id']]
        eligible = True
        for p in players:
            state = states.get((tick, p['player_id']))
            if state is None or not state['armor_value'] or not state['inventory']:
                reasons['missing_start_state'] += 1
                eligible = False
                break
            if float(state['armor_value']) <= 0 or not PRIMARY.intersection(json.loads(state['inventory'])):
                reasons['not_all_ten_armor_and_primary'] += 1
                eligible = False
                break
        if eligible:
            accepted.append(r['round_id'])
    return accepted, dict(reasons)


def select(data, ids):
    """Select complete rounds while preserving event ordering and roster relationships."""
    ids = set(ids)
    return dict(source=dict(data['source'], rounds=len(ids)),
                **{name: [r for r in data[name] if r['round_id'] in ids] for name in TABLES})


def reverse_ties(data):
    """Stress normalized demo ordering by reversing cross-table events within each tick."""
    result = copy.deepcopy(data)
    groups = {}
    for table in ('kills', 'damages'):
        for row in result[table]:
            groups.setdefault((row['round_id'], row['tick']), []).append(row)
    for rows in groups.values():
        indices = sorted(int(row['event_index']) for row in rows)
        for row, index in zip(sorted(rows, key=lambda r: int(r['event_index'])), reversed(indices)):
            row['event_index'] = str(index)
    return result


def measurements(rounds):
    """Reduce shared per-round facts into explicit F7/G3 observables."""
    ps = [p for r in rounds for p in r['players']]
    deaths = sum(p['deaths'] for p in ps)
    openings = [r['opening_time'] for r in rounds if r['opening_time'] is not None]
    if not rounds:
        raise ValueError('No eligible reference rounds')
    return dict(kast=sum(p['kast'] for p in ps)/len(ps), survival=sum(p['survived'] for p in ps)/len(ps),
                traded_death_rate=sum(p['traded'] for p in ps)/deaths if deaths else None,
                multikill_player_round_rate=sum(p['kills'] >= 2 for p in ps)/len(ps),
                opening_mean_seconds=sum(openings)/len(openings) if openings else None,
                adr_gun=sum(p['gun_damage'] for p in ps)/len(ps),
                duration_mean_seconds=sum(r['duration_s'] for r in rounds)/len(rounds),
                plant_rate=sum(r['planted'] for r in rounds)/len(rounds),
                ct_win_rate=sum(r['winner_side']=='CT' for r in rounds)/len(rounds))


def cluster_intervals(clusters, repetitions=2000):
    """Resample whole match maps, keeping correlated players/rounds together (fixed analysis seed)."""
    rng = random.Random(20260915)
    samples = {k: [] for k in measurements(sum(clusters, []))}
    for _ in range(repetitions):
        rows = sum([clusters[rng.randrange(len(clusters))] for _ in clusters], [])
        for k, v in measurements(rows).items():
            if v is not None:
                samples[k].append(v)
    return {k: [sorted(v)[int(.025*len(v))], sorted(v)[min(len(v)-1,int(.975*len(v)))]] if v else None for k,v in samples.items()}


def main():
    """Write a new immutable aggregate report with cohort audit, eligibility and uncertainty."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--manifest', type=Path, default=Path('data/reference/cologne-mirage-v2/manifest.json'))
    parser.add_argument('--neutral', type=Path, default=Path('generated/reference/cologne-mirage-v2'))
    parser.add_argument('--archive', type=Path, default=Path('generated/reference/telemetry-v1'))
    parser.add_argument('--out', type=Path, required=True)
    args = parser.parse_args()
    if args.out.exists():
        raise ValueError('Refusing to replace reference report')
    manifest = json.loads(args.manifest.read_text())
    audit = summarize(manifest, args.neutral)
    clusters, details, sensitivity = [], [], {2: [], 3: []}
    reversed_rounds, integrity = [], []
    for match in manifest['matches']:
        entries = [d for d in manifest['demos'] if d['matchId'] == match['matchId']]
        parts, ids, exclusions = [], [], Counter()
        for entry in entries:
            data = load(args.neutral/entry['sha256'])
            accepted, reasons = full_buy_rounds(data, args.archive/entry['sha256'])
            parts.append(data); ids.extend(accepted); exclusions.update(reasons)
            integrity.append(dict(demoSha256=entry['sha256'],
                                  archivePlayerTicksSha256=json.loads((args.archive/entry['sha256']/'archive.json').read_text())['tables']['player_ticks.csv']['sha256'],
                                  neutralHashes={name: file_hash(args.neutral/entry['sha256']/(name+'.csv')) for name in TABLES}))
        merged, _ = merge_match(parts, match)
        chosen = select(merged, ids)
        details.append(dict(matchId=match['matchId'], eligible=len(ids), excluded=dict(exclusions), rounds=ids))
        if ids:
            clusters.append(compute(chosen)['rounds'])
            reversed_rounds.extend(compute(reverse_ties(chosen))['rounds'])
            for window in sensitivity:
                sensitivity[window].extend(compute(chosen, window)['rounds'])
        print(match['matchId'], len(ids), dict(exclusions), flush=True)
    rounds = sum(clusters, [])
    report = dict(schemaVersion=1, source='professional-demo-archives', manifest=str(args.manifest),
                  manifestSha256=file_hash(args.manifest), map=manifest['map'], gameBuild=manifest['gameBuild'],
                  filter='Regulation excluding rounds 1/13; all ten at freeze end have armor > 0 and rifle/sniper inventory; exact states only',
                  filterLimit='Loadout-based full-buy proxy includes saved equipment and light sniper/rifle buys; no spending-intent label is inferred.',
                  rounds=len(rounds), clusters=len(clusters), cohortRounds=audit['metrics']['all']['rounds'],
                  metrics=measurements(rounds), ci95=cluster_intervals(clusters),
                  denominators=dict(rounds=len(rounds),playerRounds=sum(len(r['players']) for r in rounds),
                                    deaths=sum(p['deaths'] for r in rounds for p in r['players']),
                                    openingRounds=sum(r['opening_time'] is not None for r in rounds)),
                  uncertainty='2000 whole-match-map bootstrap resamples, seed 20260915; round-weighted ratios; small cluster count limits precision',
                  tradeSensitivity={str(w):measurements(rs)['traded_death_rate'] for w,rs in sensitivity.items()},
                  sameTickReverse=measurements(reversed_rounds), inputIntegrity=integrity,
                  matches=details, gates=dict(T1='E/F implemented; eligible for provisional AI comparisons, geometry/loadout confounders remain',
                                            T3='N/A (gated): J armor/economy and full matches absent; H utility alone does not open this gate',
                                            T0='N/A (gated): no validated missed-shot target assignment or controlled damage/head-hit fit'))
    args.out.parent.mkdir(parents=True,exist_ok=True)
    args.out.write_text(json.dumps(report,indent=2,allow_nan=False)+'\n')


if __name__ == '__main__':
    main()
