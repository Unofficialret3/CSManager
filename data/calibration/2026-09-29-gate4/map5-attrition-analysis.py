"""Count exact CT survivors at plant in paired-design control Map3/Map5 arms."""
from pathlib import Path
import gzip
import json
import random

ROOT = Path(__file__).resolve().parents[3] / 'generated/gate4-c1/training/baseline'


def series(path):
    counts = [[0, 0] for _ in range(6)]
    with gzip.open(path, 'rt', encoding='utf-8') as source:
        roster = {p['player']: p['team'] for p in json.loads(next(source))['roster']}
        alive = None
        planted = None
        for line in source:
            event = json.loads(line)
            kind, data = event['type'], event['data']
            if kind == 'RoundLifecycle' and data['kind'] == 'STARTED':
                ct = data['context']['sides']['counterTerrorists']['value']
                alive = {player for player, team in roster.items() if team == ct}
                planted = None
            elif kind in ('Kill', 'FireKill') and alive is not None:
                alive.discard(data['victim']['value'])
            elif kind == 'BombPlanted':
                if planted is not None:
                    raise ValueError('Repeated plant')
                planted = len(alive)
            elif kind == 'RoundEnded' and planted is not None:
                counts[planted][0] += 1
                counts[planted][1] += data['outcome']['reason'] == 'BOMB_DEFUSED'
            elif kind == 'RoundLifecycle' and data['kind'] == 'COMPLETED':
                alive = None
                planted = None
    return counts


def bootstrap(units, predicate, samples=2000):
    rng = random.Random(20261001)
    point = sum(sum(predicate(k, n, d) for k, (n, d) in enumerate(row)) for row in units)
    denom = sum(sum(n for n, _ in row) for row in units)
    values = []
    for _ in range(samples):
        chosen = [units[rng.randrange(len(units))] for _ in units]
        n = sum(sum(predicate(k, p, d) for k, (p, d) in enumerate(row)) for row in chosen)
        total = sum(sum(p for p, _ in row) for row in chosen)
        values.append(n / total)
    values.sort()
    return {'numerator': point, 'denominator': denom, 'rate': point / denom,
            'ci95': [values[49], values[1949]]}


def main():
    """Read both already-verified arms and report whole-match intervals."""
    result = {}
    for name in ('map3-bo1', 'map5-bo1'):
        arm = ROOT / name
        verified = json.loads((arm / 'python-verification.json').read_text())
        if len(verified) != 500:
            raise ValueError('Expected 500 independently verified complete matches')
        paths = [arm / 'cohort' / f'series-{i:04d}' / 'events.jsonl.gz'
                 for i in range(1, 501)]
        if set(verified) != {p.parent.name for p in paths}:
            raise ValueError('Verified and measured match IDs differ')
        units = [series(path) for path in paths]
        result[name] = {'units': len(units),
                        'ctAliveAtPlant': [[sum(row[k][0] for row in units),
                                            sum(row[k][1] for row in units)] for k in range(6)],
                        'fourOrFiveAlive': bootstrap(units, lambda k, n, d: n if k >= 4 else 0),
                        'zeroToTwoAlive': bootstrap(units, lambda k, n, d: n if k <= 2 else 0)}
    print(json.dumps(result, indent=2))


if __name__ == '__main__':
    main()
