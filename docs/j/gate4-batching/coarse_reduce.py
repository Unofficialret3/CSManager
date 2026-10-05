"""Coarse three-value contrasts with complete-seed bootstrap within map strata."""
import math
import random
CONTRASTS={'50_TO_70':(-1,1,0),'70_TO_90':(0,-1,1),'50_TO_90':(-1,0,1),'CURVATURE':(1,-2,1)}

def estimates(rows, samples=2000, seed=20261005):
    """Resample fixed map counts and entire three-value vectors together."""
    if not rows or type(samples) is not int or samples<1 or any(len(v)!=3 or any(
        len(c)!=2 or any(not math.isfinite(x) or x<0 for x in c) for c in v) for _,v in rows):
        raise ValueError('Complete finite three-value vectors and positive draws required')
    strata={}
    for map_,vector in rows:strata.setdefault(map_,[]).append(vector)
    def calculate(vectors):
        totals=[[0.,0.] for _ in range(3)]
        for vector in vectors:
            for i,(n,d) in enumerate(vector):totals[i][0]+=n;totals[i][1]+=d
        rates=[n/d if d else None for n,d in totals]
        effects={k:sum(w*rates[i] for i,w in enumerate(weights) if w) if all(
            rates[i] is not None for i,w in enumerate(weights) if w) else None for k,weights in CONTRASTS.items()}
        return totals,rates,effects
    totals,rates,points=calculate(v for _,v in rows);draws={k:[] for k in CONTRASTS};rng=random.Random(seed)
    for _ in range(samples):
        _,_,current=calculate(s[rng.randrange(len(s))] for s in strata.values() for _ in s)
        for k,v in current.items():
            if v is not None:draws[k].append(v)
    result={}
    for k,point in points.items():
        ordered=sorted(draws[k]);result[k]=dict(delta=point,ci95=[ordered[int(.025*(len(ordered)-1))],
            ordered[int(.975*(len(ordered)-1))]] if point is not None and len(rows)>1 and ordered else None,
            matchedSeeds=len(rows),strata={k:len(v) for k,v in strata.items()},eligibleDraws=len(ordered),
            bootstrapSamples=samples,arms=[dict(value=rate,numerator=n,denominator=d) for rate,(n,d) in zip(rates,totals)])
    return result
