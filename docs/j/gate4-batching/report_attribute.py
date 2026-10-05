"""Reconcile all approved coarse-study units and retain every paired effect cell."""
import argparse
from concurrent.futures import ProcessPoolExecutor
import gzip
import json
from pathlib import Path
import sys
from capture_batches import ROOT, SWEEP
from revised_campaign import validate_campaign
from coarse_reduce import estimates
sys.path.insert(0,str(ROOT / 'docs/j/gate4-pressure'))
from reduce_core import summarize
from tools.refstats.full_match import verify

def reduce_unit(job):
    """Reverify original raw unit; join actual persistent team and side outcomes."""
    root,arm,index,pool=job;parent=Path(root)/arm['name'];unit=parent/f'unit-{index+1:04d}'
    record=parent/f'verified-{index+1:04d}.json';facts=SWEEP.check_unit(unit,arm,index,pool)
    if facts!=json.loads(record.read_text()):raise ValueError('Attribute evidence drift: '+str(unit))
    series=unit/'series-0001';rounds=verify(series,include_rounds=True)['verifiedRounds']
    replay=json.loads((series/'replay.json').read_text())
    with gzip.open(series/'events.jsonl.gz','rt') as stream:header=json.loads(next(stream))
    return dict(arm=arm['name'],index=index,seed=arm['firstSeed']+index,signature=facts['signature'],
        recordSha256=SWEEP.sha(record),totals=summarize(facts['metricRounds'],rounds,replay['setup']['teamA']['id'],header['winner']))

def reduce_cell(job):
    """Estimate a complete three-value cohort with fixed map strata."""
    key,rows,samples=job;return key,estimates(rows,samples)

def main():
    """Refuse incomplete studies and changed sources; preserve null and adverse results."""
    parser=argparse.ArgumentParser(description=__doc__);parser.add_argument('root',type=Path);parser.add_argument('output',type=Path)
    parser.add_argument('--workers',type=int,default=2);args=parser.parse_args()
    if not 1<=args.workers<=4:raise ValueError('workers must be 1..4')
    manifest=Path(__file__).with_name('attribute-campaign.json');plan=json.loads(manifest.read_text());arms=validate_campaign(plan)
    expected={args.root/a['name']/f'verified-{i+1:04d}.json' for a in arms for i in range(a['count'])}
    if set(args.root.glob('*/verified-*.json'))!=expected:raise ValueError('Full approved 49500-unit attribute population required')
    sources=[Path(__file__),Path(__file__).with_name('coarse_reduce.py'),ROOT/'docs/j/gate4-pressure/reduce_core.py',manifest]
    pins={str(p.resolve()):SWEEP.sha(p) for p in sources};scheduler=json.loads((args.root/'batch-scheduler-manifest.json').read_text())
    def provenance():
        if any(SWEEP.sha(p)!=v for p,v in {**pins,**scheduler['sourceSha256']}.items()):raise ValueError('Attribute source/card drift')
        SWEEP.freeze(Path(scheduler['runtime']),ROOT/'docs/j/gate4-sweeps/campaign.json')
        if SWEEP.sha(Path(scheduler['runtime'])/'runtime-manifest.json')!=scheduler['runtimeManifestSha256']:
            raise ValueError('Attribute frozen runtime drift')
    provenance();units={};jobs=[(str(args.root),a,i,plan['pool']) for a in arms for i in range(a['count'])]
    with ProcessPoolExecutor(max_workers=args.workers) as pool:
        for count,u in enumerate(pool.map(reduce_unit,jobs,chunksize=8),1):
            units[u['arm'],u['index']]=u
            if count%100==0:print('ATTRIBUTE_RAW_REVERIFIED',count,'/',len(jobs),flush=True)
    cohorts={}
    for a in arms:cohorts.setdefault((a['axis'],a['forceMap']),{})[a['value']]=a
    cell_jobs=[];pooled={}
    for (axis,map_),values in cohorts.items():
        vectors=[]
        for i in range(values[50]['count']):
            vector=[units[values[v]['name'],i] for v in (50,70,90)]
            if len({u['seed'] for u in vector})!=1:raise ValueError('Unmatched three-value seeds')
            vectors.append(vector)
        if map_!='-':pooled.setdefault(axis,[]).extend((map_,v) for v in vectors)
        for group,metrics in vectors[0][0]['totals'].items():
            for metric in metrics:cell_jobs.append((f'{axis}/{map_ if map_!="-" else "BO3"}/{group}/{metric}',
                [(map_,[u['totals'][group][metric] for u in vector]) for vector in vectors],plan['bootstrapSamples']))
    for axis,vectors in pooled.items():
        for group,metrics in vectors[0][1][0]['totals'].items():
            for metric in metrics:cell_jobs.append((f'{axis}/POOLED_BO1/{group}/{metric}',
                [(map_,[u['totals'][group][metric] for u in v]) for map_,v in vectors],plan['bootstrapSamples']))
    cells={}
    with ProcessPoolExecutor(max_workers=args.workers) as pool:
        for count,(key,value) in enumerate(pool.map(reduce_cell,cell_jobs,chunksize=4),1):
            cells[key]=value
            if count%100==0:print('ATTRIBUTE_COARSE_REDUCED',count,'/',len(cell_jobs),flush=True)
    provenance();report=dict(schemaVersion=1,exploratory=True,acceptedPolicyChanged=False,verifiedSeries=len(units),
        primary='Persistent-team-A complete-series win fraction',bootstrapSeed=20261005,bootstrapSamples=plan['bootstrapSamples'],
        sourceSha256=pins,campaignSha256=SWEEP.sha(manifest),cells=cells,
        rawProfiles='Original verified records retain all secondary event/gear/pressure profiles; summaries do not replace these.',
        limitations=['Three-point characterization only; no detailed curve, intermediate monotonicity or optimal level.',
            'Pointwise intervals; complete three-value seed vectors; pooled BO1 resamples within map strata.',
            'Forced-map BO1 is separate; BO3 combines its played maps. Side/gear strata are descriptive.',
            'Throw counts are not usefulness; support is unmeasured; no policy promotion or Gate 4 closure.'],
        signatures=[{k:v for k,v in u.items() if k!='totals'} for u in units.values()])
    with args.output.open('x') as stream:json.dump(report,stream,sort_keys=True,indent=2);stream.write('\n')
    print('ATTRIBUTE_COARSE_REPORT_COMPLETE',args.output,flush=True)

if __name__=='__main__':main()
