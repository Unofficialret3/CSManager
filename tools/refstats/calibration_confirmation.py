"""Estimate seed-paired uncertainty on the predeclared F7 loss before promoting a weight change."""
import argparse
import json
import math
from pathlib import Path
from .calibration_reference import measurements
from .calibration_weights import METRICS, loss
from .extract_sim import load
from .metrics import compute


def influence(rounds, reference):
    """Delta-method influence for ratio metrics, preserving within-round dependence."""
    observed=measurements(rounds)
    mean_deaths=sum(p['deaths'] for r in rounds for p in r['players'])/len(rounds)
    scores=[]
    for r in rounds:
        ps=r['players'];deaths=sum(p['deaths'] for p in ps)
        deviations=dict(kast=sum(p['kast'] for p in ps)/len(ps)-observed['kast'],
                        survival=sum(p['survived'] for p in ps)/len(ps)-observed['survival'],
                        multikill_player_round_rate=sum(p['kills']>=2 for p in ps)/len(ps)-observed['multikill_player_round_rate'],
                        traded_death_rate=(sum(p['traded'] for p in ps)-observed['traded_death_rate']*deaths)/mean_deaths)
        value=0
        for key in METRICS:
            scale=max(.05,(reference['ci95'][key][1]-reference['ci95'][key][0])/2)
            value+=2*(observed[key]-reference['metrics'][key])*deviations[key]/(len(METRICS)*scale*scale)
        scores.append(value)
    return observed,scores


def paired_loss(baseline,variant,reference):
    """Return variant-minus-baseline loss and a conditional-on-reference paired 95% interval."""
    if len(baseline)!=len(variant) or len(baseline)<2:
        raise ValueError('Need matching seed pairs')
    a,ia=influence(baseline,reference);b,ib=influence(variant,reference)
    delta=loss(b,reference)-loss(a,reference)
    values=[y-x for x,y in zip(ia,ib)];n=len(values);mean=sum(values)/n
    se=math.sqrt(sum((x-mean)**2 for x in values)/(n*(n-1)))
    return dict(pairs=n,baselineLoss=loss(a,reference),variantLoss=loss(b,reference),change=delta,
                ci95=[delta-1.95996398454*se,delta+1.95996398454*se])


def main():
    """Pair raw exports by verified source seed/count, separately on each geometry."""
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--confirmation',type=Path,required=True)
    parser.add_argument('--reference',type=Path,required=True)
    args=parser.parse_args()
    reference=json.loads(args.reference.read_text())
    results=json.loads((args.confirmation/'results.json').read_text())
    maps=list(dict.fromkeys(r['map'] for r in results));rows=[]
    for map_id in maps:
        arms=[r for r in results if r['map']==map_id]
        if len(arms)!=2:raise ValueError('Confirmation must finish both arms')
        arms.sort(key=lambda r:r['candidate']!='baseline')
        exports=[]
        for arm in arms:
            source=load(args.confirmation/f"confirmation-{Path(map_id).stem}-{arm['candidate']}"/'events')
            if source['source']['firstSeed']!=arm['seed'] or source['source']['rounds']!=arm['n']:
                raise ValueError('Seed/count mismatch')
            exports.append(compute(source)['rounds'])
        if arms[0]['seed']!=arms[1]['seed']:raise ValueError('Unpaired seeds')
        result=dict(map=map_id,**paired_loss(*exports,reference));rows.append(result)
        print(result,flush=True)
    output=dict(method='Seed-paired delta-method 95% CI on loss difference, conditional on the fixed reference sample; not a simultaneous interval or a bootstrap of the fitted selection process.',
                maps=rows,promote=all(r['ci95'][1]<0 for r in rows),
                policy='Require a resolved improvement on all three confirmation geometries; otherwise retain baseline weights.')
    (args.confirmation/'decision.json').write_text(json.dumps(output,indent=2)+'\n')


if __name__=='__main__':main()
