"""Reproduce G1 curves with common seeds, explicit role fixtures, and paired endpoint uncertainty."""
import argparse
import csv
import json
import math
import os
from pathlib import Path
import subprocess
import shutil

SKILLS = ('AIM', 'RIFLING', 'AWPING', 'REACTION', 'GAME_SENSE', 'CONSISTENCY', 'COMMUNICATION', 'DISCIPLINE')


def prepare_rosters(root, role=False):
    """Fix other skills at the controlled 80 baseline; these are not inferred pro attributes."""
    paths = []
    for label in ('a', 'b'):
        roster = json.loads(Path(f'data/rosters/team_{label}.json').read_text())
        for i, p in enumerate(roster['players']):
            p['attributes'] = {k: 80 for k in (*p['attributes'], 'discipline')}
            if role:
                # Same assignment on both teams: side-independent Support exercises preference bonuses.
                p.update(role='Support', disposition=dict(aggression=0.7, independence=0.5, utilityFocus=0.5))
        path = root / f'{label}{"-roles" if role else ""}.json'
        path.write_text(json.dumps(roster, indent=2)+'\n')
        paths.append(path)
    return paths


def paired_endpoint(rows):
    """Normal 95% interval on seed-paired win differences, rather than independent-arm errors."""
    groups = {}
    for row in rows:
        groups.setdefault(float(row['value']), {})[row['seed']] = row
    low, high = groups[min(groups)], groups[max(groups)]
    if low.keys() != high.keys():
        raise ValueError('Unpaired sweep seeds')
    # Inspect the CSV's explicit winner label, never assume a side is team A.
    differences = [int(high[s]['winner'] == high[s]['a_side'])-int(low[s]['winner'] == low[s]['a_side']) for s in low]
    n = len(differences)
    mean = sum(differences)/n
    se = math.sqrt(sum((v-mean)**2 for v in differences)/(n*(n-1))) if n > 1 else None
    return dict(n=n, change=mean, ci95=None if se is None else [mean-1.95996398454*se, mean+1.95996398454*se],
                changed_event_streams=sum(low[s]['event_hash'] != high[s]['event_hash'] for s in low))


def main():
    """Run each complete curve serially; the Java runner parallelizes independent rounds."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--out', type=Path, required=True)
    parser.add_argument('--n', type=int, default=2000)
    parser.add_argument('--seed', type=int, default=42)
    parser.add_argument('--maps', nargs='+', default=['arena_01', 'control_01'])
    parser.add_argument('--sides', nargs='+', choices=['T','CT'], default=['T','CT'])
    parser.add_argument('--ai-weights',type=Path)
    parser.add_argument('--role-probes',action='store_true',help='Run the two zone-role Discipline curves; use --n 5000 for the recorded audit')
    parser.add_argument('--runtime', type=Path, default=Path('batch/build/install/batch'))
    args = parser.parse_args()
    args.out.mkdir(parents=True, exist_ok=False)
    plain, roles = prepare_rosters(args.out), prepare_rosters(args.out, True)
    # Freeze the runtime: installDist may be rebuilt while a long experiment is running.
    runtime = args.out/'runtime'
    shutil.copytree(args.runtime, runtime)
    executable = (runtime/'bin'/('batch.bat' if os.name == 'nt' else 'batch')).resolve()
    if args.role_probes:
        for role, side in [('Anchor','CT'),('Entry','T')]:
            roster=json.loads(plain[0].read_text())
            for slot,player in enumerate(roster['players']):
                player.update(role=role, zone='A_SITE' if slot%2==0 else 'B_SITE',
                              disposition=dict(aggression=.8,independence=.4,utilityFocus=.3))
            path=args.out/f'{role}-a.json';path.write_text(json.dumps(roster,indent=2)+'\n')
            command=[str(executable),'--a',str(path),'--b',str(plain[1]),'--map','control_01','--a-side',side,
                     '--sweep','DISCIPLINE','--n',str(args.n),'--seed',str(args.seed),'--out',str(args.out/(role.lower()+'.csv'))]
            if args.ai_weights: command.extend(['--ai-weights',str(args.ai_weights)])
            print(role,flush=True)
            with (args.out/(role.lower()+'.log')).open('w') as log:
                subprocess.run(command,stdout=log,stderr=subprocess.STDOUT,check=True,
                               env=dict(os.environ,JAVA_OPTS='-Xmx768m -Djava.util.concurrent.ForkJoinPool.common.parallelism=6'))
        return
    results = []
    for map_id in args.maps:
        for side in args.sides:
            for skill in SKILLS:
                roster = roles if skill == 'DISCIPLINE' else plain
                weapon = 'awp' if skill == 'AWPING' else 'ak_47'
                stem = f'{map_id}-{side}-{skill}'
                output = args.out / (stem+'.csv')
                command = [str(executable), '--a', str(roster[0]), '--b', str(roster[1]), '--map', map_id,
                           '--a-side', side, '--weapon', weapon, '--sweep', skill, '--from', '50', '--to', '90',
                           '--step', '5', '--n', str(args.n), '--seed', str(args.seed), '--out', str(output)]
                if args.ai_weights:
                    command.extend(['--ai-weights',str(args.ai_weights)])
                print(stem, flush=True)
                with (args.out/(stem+'.log')).open('w') as log:
                    subprocess.run(command, stdout=log, stderr=subprocess.STDOUT, check=True,
                                   env=dict(os.environ, JAVA_OPTS='-Xmx768m -Djava.util.concurrent.ForkJoinPool.common.parallelism=6'))
                rows = list(csv.DictReader(output.open()))
                # Column names come from the installed report format.
                endpoint = paired_endpoint(rows)
                summary = list(csv.DictReader(output.with_name(stem+'-summary.csv').open()))
                results.append(dict(map=map_id, side=side, skill=skill, weapon=weapon, command=command,
                                    endpoint=endpoint, curve=summary))
                (args.out/'curves.json').write_text(json.dumps(results,indent=2)+'\n')


if __name__ == '__main__':
    main()
