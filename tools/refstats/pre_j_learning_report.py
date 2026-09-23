"""Estimate learning effects across independent sequence replicates, never pooled dependent rounds."""
import argparse
import csv
import hashlib
import json
from pathlib import Path
from .pre_j_igl_report import estimate


def main():
    """Validate complete per-sequence histories and publish paired sequence-level differences."""
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--run',type=Path,required=True)
    parser.add_argument('--out',type=Path,required=True)
    args=parser.parse_args()
    rows=list(csv.DictReader((args.run/'learning.csv').open()))
    if len(rows)!=4800: raise ValueError('Need 4,800 complete round rows')
    independent_seeds=[int(r['seed']) for r in rows if float(r['adaptability'])==0.0]
    if len(independent_seeds)!=2400 or len(set(independent_seeds))!=2400:
        raise ValueError('Sequence replicates must use disjoint seed ranges')
    manifest=json.loads((args.run/'manifest.json').read_text())
    for name,digest in manifest.items():
        if hashlib.sha256((args.run/name).read_bytes()).hexdigest()!=digest: raise ValueError('Frozen input changed')
    results=[]
    for pattern in ['stationary','switch']:
        arms={}
        for adaptation in [0.0,0.8]:
            summaries=[]
            for sequence in range(100):
                data=[r for r in rows if r['pattern']==pattern and float(r['adaptability'])==adaptation and int(r['sequence'])==sequence]
                if [int(r['round']) for r in data]!=list(range(12)):raise ValueError('Missing or duplicate sequence rounds')
                seeds=[int(r['seed']) for r in data]
                if seeds!=list(range(seeds[0],seeds[0]+12)):raise ValueError('Nonconsecutive round seeds')
                summaries.append(dict(firstSeed=seeds[0],late_a_choice=sum(r['selected_ct']=='stack-a' for r in data[6:])/6,
                                      late_b_choice=sum(r['selected_ct']=='stack-b' for r in data[6:])/6,
                                      final_a_estimate=float(data[-1]['estimate']),
                                      observed_a=sum(r['observed']=='A_SITE' for r in data),
                                      observed_b=sum(r['observed']=='B_SITE' for r in data)))
            arms[str(adaptation)]=summaries
        if [r['firstSeed'] for r in arms['0.0']]!=[r['firstSeed'] for r in arms['0.8']]:raise ValueError('Unpaired sequence seeds')
        keys=['late_a_choice','late_b_choice','final_a_estimate','observed_a','observed_b']
        results.append(dict(pattern=pattern,sequenceSummaries=arms,arms={arm:{key:estimate([r[key] for r in values]) for key in keys} for arm,values in arms.items()},
                            adaptationEffect={key:estimate([b[key]-a[key] for a,b in zip(arms['0.0'],arms['0.8'])]) for key in keys}))
    result=dict(sequences=400,rounds=4800,results=results,
                firstSeedByPattern={p:min(int(r['seed']) for r in rows if r['pattern']==p) for p in ['stationary','switch']},
                command=['java','-Xmx768m','-Djava.util.concurrent.ForkJoinPool.common.parallelism=6','-cp','runtime/lib/*',
                         'io.github.unofficialret3.cssim.batch.IglLearningAcceptance','learning.csv','100',str(min(int(r['seed']) for r in rows))],
                workingDirectory=str(args.run.resolve()),
                method='Paired adaptation 0.8 minus 0.0 across 100 independent sequence replicates per pattern; pointwise normal 95% intervals. Twelve rounds within a sequence are dependent.',
                rawSha256=hashlib.sha256((args.run/'learning.csv').read_bytes()).hexdigest(),runtime=manifest)
    args.out.mkdir(parents=True,exist_ok=True)
    (args.out/'learning.json').write_text(json.dumps(result,indent=2)+'\n')
    lines=['# Observation-driven sequence learning','',result['method'],'',
           'The opponent is instructed to hit A for twelve rounds, or A for six and then B for six. '
           'The CT engine reads actual plant observations only, never this experimental label. '
           'Observed A/B counts below check whether the instructed pattern actually occurred.', '',
           '| Pattern | Metric | Adaptation 0 | Adaptation 0.8 | Paired change [95% CI] |', '|---|---|---:|---:|---:|']
    for row in results:
        for key,e in row['adaptationEffect'].items():
            a=row['arms']['0.0'][key]['mean'];b=row['arms']['0.8'][key]['mean']
            lines.append(f"| {row['pattern']} | {key} | {a:.4f} | {b:.4f} | {e['mean']:+.4f} [{e['ci95'][0]:+.4f}, {e['ci95'][1]:+.4f}] |")
    lines+=['','This remains a fixed-loadout seed+i sequence experiment. It does not claim J match-owned RNG, clock, economy, halftime, or match replay. '
            'A selection change demonstrates feedback, not a universal win-rate benefit. No-observation rounds leave the read unchanged.','']
    (args.out/'LEARNING.md').write_text('\n'.join(lines))


if __name__=='__main__':main()
