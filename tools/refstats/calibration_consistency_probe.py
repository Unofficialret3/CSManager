"""Reproduce the exploratory H5 Consistency/flash-score interaction; never selects weights."""
import argparse
import json
import os
from pathlib import Path
import subprocess


def main():
    """Keep both arms, fresh paired seeds, inputs and exact replay commands."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--run', type=Path, required=True)
    parser.add_argument('--seed', type=int, default=800042)
    args = parser.parse_args()
    root = args.run/'consistency-probe'
    root.mkdir(exist_ok=False)
    weights = json.loads(Path('data/ai_weights.json').read_text())
    weights['weights']['ThrowFlash']['teamCommitment'] = 0
    weights['revision'] = 'h5-diagnostic-zero-flash-score'
    (root/'zero-flash-score.json').write_text(json.dumps(weights, indent=2)+'\n')
    commands = []
    for value in (50, 90):
        roster = json.loads((args.run/'sweeps/a.json').read_text())
        for player in roster['players']:
            player['attributes']['consistency'] = value
        path = root/f'a-{value}.json'
        path.write_text(json.dumps(roster, indent=2)+'\n')
        for arm in ('baseline', 'zero-flash-score'):
            output = root/f'{arm}-{value}'
            output.mkdir()
            executable = args.run/'sweeps/runtime/bin'/('batch.bat' if os.name == 'nt' else 'batch')
            command = [str(executable), '--a', str(path), '--b', str(args.run/'sweeps/b.json'),
                       '--map', 'arena_01', '--n', '500', '--seed', str(args.seed),
                       '--events-out', str(output/'events'), '--out', str(output/'rounds.csv')]
            if arm != 'baseline':
                command += ['--ai-weights', str(root/'zero-flash-score.json')]
            commands.append(command)
            (root/'commands.json').write_text(json.dumps(commands, indent=2)+'\n')
            print(arm, value, flush=True)
            with (output/'run.log').open('w') as log:
                subprocess.run(command, stdout=log, stderr=subprocess.STDOUT, check=True,
                               env=dict(os.environ, JAVA_OPTS='-Xmx768m'))


if __name__ == '__main__':
    main()
