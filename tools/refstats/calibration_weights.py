"""Evaluate bounded F7 weight candidates on training seeds, then validate the selected candidate on new seeds."""
import argparse
import json
import os
from pathlib import Path
import subprocess
import shutil
from .calibration_reference import measurements
from .extract_sim import load
from .metrics import compute

# Predeclared loss excludes J-gated aggregates and map-dependent opening time.
METRICS = ('kast', 'survival', 'traded_death_rate', 'multikill_player_round_rate')
CANDIDATES = {'baseline': None, 'hold-belief-low': ('Hold','beliefMatch',.25),
              'hold-belief-medium': ('Hold','beliefMatch',.5), 'hold-belief-high': ('Hold','beliefMatch',2),
              'push-grouped': ('Push','teamCommitment',2), 'trade-distance': ('Trade','distanceConfidence',2),
              'trade-belief-low': ('Trade','beliefMatch',.5), 'fallback-health-low': ('Fallback','healthUrgency',1)}

# A positive weight on Flash's single consideration cancels in the geometric mean.
# Smoke has two factors, so changing their ratio is an identifiable intervention.
H5_CANDIDATES = dict(CANDIDATES, **{'smoke-pressure-low': ('ThrowSmoke', 'pressure', .5),
                                 'smoke-pressure-high': ('ThrowSmoke', 'pressure', 3)})


def loss(observed, reference):
    """Equal-weight squared residuals in units of max(cluster CI half-width, five percentage points)."""
    return sum(((observed[k]-reference['metrics'][k])/max(.05,(reference['ci95'][k][1]-reference['ci95'][k][0])/2))**2 for k in METRICS)/len(METRICS)


def main():
    """Keep all inputs/results; never promote a training winner without independent validation."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--out',type=Path,required=True)
    parser.add_argument('--reference',type=Path,required=True)
    parser.add_argument('--rosters',type=Path,required=True)
    parser.add_argument('--n',type=int,default=500)
    parser.add_argument('--candidate', choices=list(H5_CANDIDATES))
    parser.add_argument('--training-seed', type=int, default=42)
    parser.add_argument('--validation-seed', type=int, default=100042)
    parser.add_argument('--confirmation-seed', type=int, default=200042)
    parser.add_argument('--h5', action='store_true', help='Include the predeclared smoke weight trials')
    parser.add_argument('--maps', nargs='+', default=['arena_01','control_01'])
    parser.add_argument('--runtime', type=Path, default=Path('batch/build/install/batch'))
    args = parser.parse_args()
    candidates = H5_CANDIDATES if args.h5 else CANDIDATES
    if args.candidate and args.candidate not in candidates:
        parser.error('Utility candidates require --h5')
    args.out.mkdir(parents=True,exist_ok=False)
    reference = json.loads(args.reference.read_text())
    weights = json.loads(Path('data/ai_weights.json').read_text())
    # Freeze the runtime: installDist may be rebuilt while a long experiment is running.
    runtime = args.out/'runtime'
    shutil.copytree(args.runtime, runtime)
    executable = (runtime/'bin'/('batch.bat' if os.name == 'nt' else 'batch')).resolve()
    all_results = []

    def run(name, map_id, phase, seed):
        """Export fresh raw events and use the same reducer as the professional sample."""
        root = args.out/f'{phase}-{Path(map_id).stem}-{name}'
        root.mkdir()
        config = json.loads(json.dumps(weights))
        if candidates[name]:
            action,key,value = candidates[name]
            config['weights'][action][key] = value
            config['revision'] = ('h5-trial-' if args.h5 else 'f7-trial-')+name
        path = root/'weights.json'; path.write_text(json.dumps(config,indent=2)+'\n')
        command = [str(executable), '--a',str(args.rosters/'a.json'),'--b',str(args.rosters/'b.json'),
                   '--ai-weights',str(path),'--map',map_id,'--n',str(args.n),'--seed',str(seed),
                   '--events-out',str(root/'events'),'--out',str(root/'rounds.csv')]
        print(phase,map_id,name,flush=True)
        with (root/'run.log').open('w') as log:
            subprocess.run(command,stdout=log,stderr=subprocess.STDOUT,check=True,env=dict(os.environ,JAVA_OPTS='-Xmx768m'))
        raw = load(root/'events')
        observed = measurements(compute(raw)['rounds'])
        result = dict(candidate=name,map=map_id,phase=phase,seed=seed,n=args.n,command=command,
                      metrics=observed,loss=loss(observed,reference))
        all_results.append(result)
        (args.out/'results.json').write_text(json.dumps(all_results,indent=2)+'\n')
        return result

    maps = args.maps
    if args.candidate:
        for name in dict.fromkeys(['baseline', args.candidate]):
            for map_id in maps:
                run(name, map_id, 'confirmation', args.confirmation_seed)
        return
    for name in candidates:
        for map_id in maps:
            run(name,map_id,'training',args.training_seed)
    mean = {name: sum(r['loss'] for r in all_results if r['candidate']==name)/len(maps) for name in candidates}
    selected = min(mean,key=mean.get)
    for name in dict.fromkeys(['baseline',selected]):
        for map_id in maps:
            run(name,map_id,'validation',args.validation_seed)
    verdict = dict(selected=selected,trainingLoss=mean,
                   policy='Only T1 loss; no fit to opening time, ADR, side win rate, plants or duration. A candidate must improve held-out loss on both maps to advance to independent confirmation.',
                   passedDirectionalValidation=selected!='baseline' and all(next(r['loss'] for r in all_results if r['phase']=='validation' and r['map']==m and r['candidate']==selected) < next(r['loss'] for r in all_results if r['phase']=='validation' and r['map']==m and r['candidate']=='baseline') for m in maps))
    (args.out/'selection.json').write_text(json.dumps(verdict,indent=2)+'\n')


if __name__ == '__main__':
    main()
