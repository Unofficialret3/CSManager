"""Conservative exact-budget evidence for rifle purchases crowding out armor."""
import gzip
import hashlib
import json
from pathlib import Path
import random

from .gate4_match_metrics import measure_series


def buy_tradeoffs(events, loadouts, roster, weapons, helmet_cost):
    """Classify players whose first spending action is a self-paid rifle purchase.

    A crowded-out package means cash could have bought the cheapest legal rifle and
    a full armor/helmet package, the actual rifle left less than that package cost,
    and the exact post-buy physical snapshot has zero armor. It is a package budget
    tradeoff, not an inferred buy mode, causal armor effect or professional target.
    """
    if not isinstance(helmet_cost, int) or helmet_cost <= 0:
        raise ValueError('Need a positive full-package armor price')
    seen, result = set(), []
    for event in events:
        if event['type'] != 'EconomyAdjusted':
            continue
        entry = event['data']['entry']
        if entry['reason'] != 'PURCHASE':
            continue
        context = entry['context']
        key = (context['mapIndex'], context['roundIndex'])
        payer = entry['player']['value']
        if payer not in roster or entry['team']['value'] != roster[payer]:
            raise ValueError('Purchase payer/team mismatch')
        player_key = (*key, payer)
        if player_key in seen:
            continue
        seen.add(player_key)
        parts = entry['detail'].split(':')
        if len(parts) != 3 or not parts[2].startswith('recipient='):
            raise ValueError('Unsupported purchase detail')
        recipient = int(parts[2].split('=', 1)[1])
        if parts[0] != 'WEAPON' or recipient != payer:
            continue
        weapon = weapons.get(parts[1])
        if weapon is None:
            raise ValueError('Unknown purchased firearm')
        if weapon['category'] != 'RIFLE':
            continue
        if entry['appliedDelta'] != -weapon['price']:
            raise ValueError('Purchased rifle price mismatch')
        sides = {side: context['sides'][field]['value'] for side, field in
                 (('T', 'terrorists'), ('CT', 'counterTerrorists'))}
        side = next((side for side, team in sides.items() if team == roster[payer]), None)
        if side is None or side not in weapon['purchaseSides']:
            raise ValueError('Purchased rifle side mismatch')
        if key not in loadouts or payer not in loadouts[key]:
            raise ValueError('Missing physical post-buy snapshot')
        gear = loadouts[key][payer]
        if gear['primary'] != parts[1]:
            # A later replacement/gift is outside this first-self-purchase contract.
            continue
        eligible = [w['price'] for w in weapons.values() if w['category'] == 'RIFLE'
                    and side in w['purchaseSides']]
        if not eligible:
            raise ValueError('Missing legal rifle catalog')
        cheapest = min(eligible)
        before = entry['balance'] - entry['appliedDelta']
        after = entry['balance']
        if after < 0 or before < weapon['price']:
            raise ValueError('Invalid purchase balance')
        result.append(dict(mapIndex=key[0], roundIndex=key[1], player=payer, side=side,
                           weapon=parts[1], cashBefore=before, cashAfterWeapon=after,
                           cheapestRifle=cheapest, armorPackageCost=helmet_cost,
                           unarmored=gear['armor'] == 0,
                           crowdedOut=gear['armor'] == 0 and before >= cheapest + helmet_cost
                           and after < helmet_cost))
    return result


def measure_buy_tradeoffs(directory, weapons, helmet_cost):
    """Independently verify complete event/statistic exports before budget classification."""
    directory = Path(directory)
    measured = measure_series(directory)
    with gzip.open(directory / 'events.jsonl.gz', 'rt', encoding='utf-8') as stream:
        header = json.loads(next(stream))
        events = [json.loads(line) for line in stream]
    loadouts = json.loads((directory / 'round-loadouts.json').read_text())
    snapshots = {(r['mapIndex'], r['roundIndex']): {p['player']: p for p in r['players']}
                 for r in loadouts['rounds']}
    roster = {p['player']: p['team'] for p in header['roster']}
    return dict(eventHash=measured['eventHash'], rounds=len(measured['rounds']),
                playedMapIndexes=sorted({r['mapIndex'] for r in measured['rounds']}),
                facts=buy_tradeoffs(events, snapshots, roster, weapons, helmet_cost))

def summarize_tradeoffs(series, bootstrap_samples=2000, bootstrap_seed=20261002):
    """Resample complete series, retaining zero-eligible series in each side's units."""
    if not series or bootstrap_samples < 0:
        raise ValueError('Need complete series and nonnegative bootstrap count')
    cells = {}
    for side in ('CT', 'T'):
        units = []
        for record in series:
            facts = [fact for fact in record['facts'] if fact['side'] == side]
            units.append((sum(f['crowdedOut'] for f in facts), sum(f['unarmored'] for f in facts),
                          len(facts)))
        crowded, unarmored, total = [sum(u[index] for u in units) for index in range(3)]
        samples = []
        if total and len(units) > 1:
            rng = random.Random(bootstrap_seed)
            for _ in range(bootstrap_samples):
                sample = [units[rng.randrange(len(units))] for _ in units]
                denominator = sum(u[2] for u in sample)
                if denominator:
                    samples.append(sum(u[0] for u in sample) / denominator)
        samples.sort()
        cells[side] = dict(crowdedOut=crowded, unarmored=unarmored,
                           selfPaidFirstRiflePurchases=total,
                           fraction=crowded / total if total else None,
                           ci95=[samples[int(p * (len(samples) - 1))] for p in (.025, .975)]
                           if samples else None)
    return dict(series=len(series), bootstrapSamples=bootstrap_samples, sides=cells)


def verify_control_content(control, arms, content_hashes):
    """Require classification catalog/rules to match every original control content freeze."""
    manifests = {}
    for arm in arms:
        path = Path(control) / arm['name'] / 'manifest.json'
        raw = path.read_bytes()
        frozen = json.loads(raw)
        if frozen['contentSha256'] != content_hashes:
            raise ValueError(f"Original control content drift: {arm['name']}")
        manifests[arm['name']] = hashlib.sha256(raw).hexdigest()
    return manifests
