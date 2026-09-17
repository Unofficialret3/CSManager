"""Compare local utility policy with a frozen H5 baseline on fresh paired seeds."""
import argparse
import csv
import json
import os
from pathlib import Path
import shutil
import subprocess

from .calibration_reference import file_hash
from .calibration_sweeps import prepare_rosters, paired_endpoint
from .extract_sim import load
from .utility_diagnostics import utility, timings


def main():
    """Preserve commands, runtime hashes and diagnostics; this does not fit weights."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--baseline-runtime', type=Path, required=True)
    parser.add_argument('--out', type=Path, required=True)
    parser.add_argument('--n', type=int, default=500)
    parser.add_argument('--seed', type=int, default=900042)
    parser.add_argument('--consistency-seed', type=int, default=950042)
    args = parser.parse_args()
    if args.n < 2:
        parser.error('--n must be at least 2')
    args.out.mkdir(parents=True, exist_ok=False)
    for arm, source in [('before', args.baseline_runtime), ('after', Path('batch/build/install/batch'))]:
        shutil.copytree(source, args.out/arm/'runtime')
    a, b = prepare_rosters(args.out)
    rosters = {80: a}
    for value in (50, 90):
        roster = json.loads(a.read_text())
        for player in roster['players']:
            player['attributes']['consistency'] = value
        rosters[value] = args.out/f'a-{value}.json'
        rosters[value].write_text(json.dumps(roster, indent=2)+'\n')
    results, commands, endpoints = [], [], {}
    fixtures = [('arena_01', 80), ('control_01', 80), ('data/maps/Map1.json', 80),
                ('arena_01', 50), ('arena_01', 90)]
    for arm in ('before', 'after'):
        endpoint_rows = []
        for map_id, value in fixtures:
            root = args.out/arm/f'{Path(map_id).stem}-{value}'
            root.mkdir()
            seed = args.seed if value == 80 else args.consistency_seed
            executable = args.out/arm/'runtime/bin'/('batch.bat' if os.name == 'nt' else 'batch')
            command = [str(executable), '--a', str(rosters[value]), '--b', str(b), '--map', map_id,
                       '--n', str(args.n), '--seed', str(seed), '--events-out', str(root/'events'),
                       '--out', str(root/'rounds.csv')]
            commands.append(command)
            (args.out/'commands.json').write_text(json.dumps(commands, indent=2)+'\n')
            print(arm, map_id, value, flush=True)
            with (root/'run.log').open('w') as log:
                subprocess.run(command, stdout=log, stderr=subprocess.STDOUT, check=True,
                               env=dict(os.environ, JAVA_OPTS='-Xmx768m'))
            with (root/'rounds.csv').open() as stream:
                rows = list(csv.DictReader(stream))
            assert [int(row['seed']) for row in rows] == list(range(seed, seed+args.n))
            data = load(root/'events')
            results.append(dict(arm=arm, map=map_id, consistency=value, seed=seed, n=len(rows),
                                wins=sum(row['winner'] == row['a_side'] for row in rows),
                                utility=utility(root/'events', data), timings=timings(data),
                                source=data['source'], hashes={p.name: file_hash(p) for p in sorted((root/'events').iterdir())}))
            (args.out/'results.json').write_text(json.dumps(results, indent=2)+'\n')
            if value != 80:
                for row in rows:
                    row['value'] = str(value)
                endpoint_rows.extend(rows)
        endpoints[arm] = paired_endpoint(endpoint_rows)
    evidence = dict(results=results, consistency=endpoints, commands=commands,
                    runtimes={str(p): file_hash(p) for p in sorted(args.out.glob('*/runtime/lib/*.jar'))},
                    limitation='Focused pre-I regression evidence; no weight fitting or full realism acceptance. '
                               'Fresh seeds are paired within each policy; endpoint intervals are pointwise.')
    (args.out/'evidence.json').write_text(json.dumps(evidence, indent=2)+'\n')


if __name__ == '__main__':
    main()
