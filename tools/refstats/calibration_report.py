"""Publish compact calibration evidence while leaving raw simulations and archives under generated/."""
import argparse
import csv
import json
import shutil
from pathlib import Path
from .calibration_sweeps import SKILLS, paired_endpoint

LABELS = {'kast':'KAST','survival':'Survival','traded_death_rate':'Traded deaths (5 s)',
          'multikill_player_round_rate':'2+ kills / player-round','opening_mean_seconds':'Opening mean (s)',
          'adr_gun':'Gun ADR','duration_mean_seconds':'Round duration (s)','plant_rate':'Plant rate','ct_win_rate':'CT win rate'}
T1 = {'kast','survival','traded_death_rate','multikill_player_round_rate','opening_mean_seconds'}


def verdict(key, value, reference):
    """Apply the contract's max(CI half-width, tolerance) band; never promote J-gated rows."""
    if key not in T1:
        return 'N/A (gated: J)'
    target = reference['metrics'][key]
    tolerance = 5 if key.endswith('seconds') else .05
    half = max(target-reference['ci95'][key][0],reference['ci95'][key][1]-target,tolerance)
    return 'MATCH' if abs(value-target) <= half else 'OUT'


def main():
    """Write complete nine-point curves, paired effects and reference comparisons as reviewable files."""
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--sweeps',type=Path,nargs='+',required=True)
    parser.add_argument('--reference',type=Path,required=True)
    parser.add_argument('--weights',type=Path,required=True)
    parser.add_argument('--confirmation',type=Path,required=True)
    parser.add_argument('--roles',type=Path,required=True)
    parser.add_argument('--out',type=Path,required=True)
    parser.add_argument('--h5', action='store_true', help='Label the post-utility rerun and its remaining gates')
    parser.add_argument('--pre-j', action='store_true', help='Label the repeated no-plan control after executable tactics integration')
    args=parser.parse_args()
    if args.pre_j: args.h5 = True
    args.out.mkdir(parents=True,exist_ok=False)
    reference=json.loads(args.reference.read_text())
    if args.h5:
        reference['gates']['T3'] = 'N/A (gated): J armor/economy and full matches absent; H utility alone does not open this gate'
        reference['gateReview'] = 'This rerun updates the simulation capability label only; audited reference measurements and intervals are unchanged.'
    results=json.loads((args.weights/'results.json').read_text())
    confirmation=json.loads((args.confirmation/'results.json').read_text())
    selection=json.loads((args.weights/'selection.json').read_text())
    decision=json.loads((args.confirmation/'decision.json').read_text())
    curves=sum([json.loads((p/'curves.json').read_text()) for p in args.sweeps],[])
    seen=set()
    for c in curves:
        key=c['map'],c['side'],c['skill']
        if key in seen: raise ValueError('Duplicate curve')
        seen.add(key)
    if args.h5 and seen != {(m, s, k) for m in ('arena_01', 'control_01') for s in ('T', 'CT') for k in SKILLS}:
        raise ValueError('H5 needs all 32 map/side/attribute curves')
    inputs=args.out/'role-inputs';inputs.mkdir()
    for name in ['Anchor-a.json','Entry-a.json']:
        shutil.copyfile(args.roles/name,inputs/name)
    # Older runs kept the neutral opponent beside the main sweeps.
    neutral_b=args.roles/'b.json'
    if not neutral_b.exists(): neutral_b=args.sweeps[0]/'b.json'
    shutil.copyfile(neutral_b,inputs/'b.json')
    role_curves=[]
    for name in ['anchor','entry']:
        with (args.roles/(name+'.csv')).open() as stream:
            raw=list(csv.DictReader(stream))
        with (args.roles/(name+'-summary.csv')).open() as stream:
            summary=list(csv.DictReader(stream))
        role_curves.append(dict(map='control_01',side='CT' if name=='anchor' else 'T',skill='DISCIPLINE',
                                fixture=name,curve=summary,endpoint=paired_endpoint(raw)))
    for name,value in [('reference.json',reference),('weight-trials.json',results),('confirmation.json',confirmation),
                       ('selection.json',selection),('decision.json',decision),('curves.json',curves),('role-curves.json',role_curves)]:
        (args.out/name).write_text(json.dumps(value,indent=2,allow_nan=False)+'\n')
    rows=[]
    for c in curves+role_curves:
        for point in c['curve']:
            if point['team']!='A': continue
            rows.append(dict(map=c['map'],side=c['side'],skill=c['skill'],fixture=c.get('fixture','support' if c['skill']=='DISCIPLINE' else 'neutral'),
                             value=point['value'],n=point['rounds'],wins=point['wins'],win_rate=point['win_rate'],
                             ci95_low=point['ci95_low'],ci95_high=point['ci95_high'],scenario_hash=point['scenario_hash']))
    with (args.out/'curves.csv').open('w',newline='') as stream:
        writer=csv.DictWriter(stream,fieldnames=list(rows[0]));writer.writeheader();writer.writerows(rows)
    sweep_n = curves[0]['endpoint']['n']
    with (args.sweeps[0]/f"{curves[0]['map']}-{curves[0]['side']}-{curves[0]['skill']}.csv").open() as stream:
        sweep_seed = next(csv.DictReader(stream))['seed']
    training = next(r for r in results if r['phase'] == 'training')
    validation = next(r for r in results if r['phase'] == 'validation')
    text=['# '+('Pre-J no-plan calibration control — 2026-09-22' if args.pre_j else 'H5 post-utility calibration — 2026-09-16' if args.h5 else 'F7 / G calibration evidence — 2026-09-15'),'',
          'Independent rounds, not full matches. These measurements use eight implemented attributes; Composure awaits J.', '',
          '## G1: complete win-rate curves','',
          f"All five A players vary one attribute; all other attributes and B stay at 80. Same {sweep_n:,} seeds ({sweep_seed}–{int(sweep_seed)+sweep_n-1}) at every point. "
          'AWPING uses AWP; other curves use AK-47. Discipline uses identical Support roles and conflicting dispositions on both teams. '
          'Other curves have neutral dispositions and no assigned roles. Values below are A round-win percentages; pointwise Wilson intervals and setup hashes are in `curves.csv`.','',
          '| Map / side / attribute | 50 | 55 | 60 | 65 | 70 | 75 | 80 | 85 | 90 | Δ90−50 pp [paired 95% CI] |',
          '|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|']
    for c in curves+role_curves:
        points=[p for p in c['curve'] if p['team']=='A']
        if [float(p['value']) for p in points] != list(range(50,91,5)): raise ValueError('Incomplete nine-point curve')
        e=c['endpoint'];label=f"{c['map']} / {c['side']} / {c['skill']}"+(f" ({c['fixture']}, n={e['n']})" if 'fixture' in c else '')
        text.append('| '+label+' | '+' | '.join(f"{100*float(p['win_rate']):.2f}" for p in points)+f" | {100*e['change']:+.2f} [{100*e['ci95'][0]:+.2f}, {100*e['ci95'][1]:+.2f}] |")
    text+=['','Intervals are pointwise, not simultaneous across all curves. Different branches can desynchronize RNG draws; paired uncertainty is measured from actual seed outcomes. '
           'A nonsignificant endpoint is not proof of no mechanic, and adherence to a bad role assignment need not improve wins.','']
    if args.h5:
        text += ['## G2: attribute effects', '',
                 'Counts below classify each fixture by whether its pointwise paired 95% endpoint interval excludes zero. '
                 'These are fixture-specific observations, not simultaneous guarantees or universal skill rankings. '
                 'Discipline includes the two additional role probes; other attributes have four map/side fixtures.', '',
                 '| Attribute | Positive endpoints | Negative endpoints | Unresolved endpoints |', '|---|---:|---:|---:|']
        unresolved_skills = []
        for skill in SKILLS:
            endpoints = [c['endpoint'] for c in curves+role_curves if c['skill'] == skill]
            positive = sum(e['ci95'][0] > 0 for e in endpoints)
            negative = sum(e['ci95'][1] < 0 for e in endpoints)
            text.append(f'| {skill} | {positive} | {negative} | {len(endpoints)-positive-negative} |')
            if not positive+negative:
                unresolved_skills.append(skill)
        text += ['', ('No resolved endpoint for: '+', '.join(unresolved_skills)+'. Investigate the mechanic or add a targeted fixture before interpreting this as no effect.'
                      if unresolved_skills else 'All eight measured attributes have a resolved effect in at least one fixture. Negative endpoints remain diagnostic findings; they do not justify deleting an attribute or reversing its mechanic. No attribute or coefficient is changed in this measurement pass.'), '',
                 ('The Consistency/utility follow-up is recorded separately; the historical H5 inversion is not assumed to recur in this rerun. Leadership is measured separately with active tactics; these eight-axis curves deliberately have no designated IGL. '
                  if args.pre_j else 'The Arena T Consistency inversion is investigated separately in `UTILITY.md`; the flash-score ablation supports a policy interaction. ') +
                 'Negative Discipline effects can reflect adherence to a poor assignment. Composure awaits J.', '']
    text+=['## F7: bounded weight experiment','',
           f"{len(selection['trainingLoss'])} predeclared candidates, {training['n']:,} training seeds starting at {training['seed']}, then the best mean loss on {validation['n']:,} untouched seeds starting at {validation['seed']}. "
           'Loss averages squared residuals for KAST, survival, traded-death rate and multi-kill rate, scaled by max(cluster-CI half-width, 0.05). '
           'Opening time and all J-gated aggregates are excluded from selection. `weight-trials.json` retains every candidate and exact command.','',
           '| Candidate | Mean training loss |','|---|---:|']
    text += [f'| {k} | {v:.4f} |' for k,v in selection['trainingLoss'].items()]
    text+=['','## Independent confirmation and G3 comparisons','',
           f"{confirmation[0]['n']:,} new seeds starting at {confirmation[0]['seed']} per map/arm, including the user-built Map1 as a third geometry. "
           f"Reference: {reference['rounds']} loadout-filtered rounds from {reference['clusters']} Mirage match maps; 2,000 whole-map bootstrap resamples. "
           'MATCH uses target ± max(asymmetric bootstrap extent, 5 percentage points); opening-time tolerance is 5 seconds. '
           'These bands are provisional practical tolerances, not claims that a synthetic map should reproduce Mirage. '
           'J-gated rows are shown for diagnosis and cannot justify coefficient changes.','',
           '| Map | Candidate | Metric | Sim | Demo | Demo 95% CI | Verdict |','|---|---|---|---:|---:|---|---|']
    for r in confirmation:
        for k,label in LABELS.items():
            value=r['metrics'][k];lo,hi=reference['ci95'][k]
            text.append(f"| {r['map']} | {r['candidate']} | {label} | {value:.4f} | {reference['metrics'][k]:.4f} | [{lo:.4f}, {hi:.4f}] | {verdict(k,value,reference)} |")
    text+=['','## Weight decision','',
           ('Promote the confirmed candidate.' if decision['promote'] else 'Retain the existing weights: the candidate does not pass the independent confirmation rule.'),
           '',decision['method'],'',decision['policy'],'',
           '| Map | Loss change (candidate − baseline) | Paired 95% CI |','|---|---:|---|']
    for r in decision['maps']:
        text.append(f"| {r['map']} | {r['change']:+.4f} | [{r['ci95'][0]:+.4f}, {r['ci95'][1]:+.4f}] |")
    text+=['','## Reference eligibility and remaining limits','',
           reference['filter']+'. '+reference['filterLimit'], '',
           'The source manifest is `data/reference/cologne-mirage-v2/manifest.json`; v1 is not added again. '
           'Multipart scores/round counters/Steam IDs are audited. `reference.json` records accepted round IDs, exclusions, archive/neutral hashes, '
           '2/3-second trade sensitivity and reversed-same-tick-order sensitivity. Raw archives stay under generated/reference/.','',
           'No missed-shot target, role intention, communication quality or player attribute is inferred from demo state. '
           'Level-A combat fitting remains unavailable under the existing contract: flash/recoil/penetration, target assignment and health-capping need controlled extraction. '
           'Head-hit observations already parked at Q are not promoted. Combat coefficients, the fixed aim movement ladder and the professional attribute anchor remain unchanged.','',
           ('These controls use fixed inventory and deliberately disable tactical calls; active IGL results are separate. Molotov AI, hazard-aware routes, armor/economy/full matches, walking/stealth and official-map geometry remain separate capabilities. ' if args.pre_j else 'Smoke/flash AI is enabled with a fixed inventory; Molotov AI and hazard-aware routes remain deferred. Armor/economy/full matches, tactical calls, walking/stealth and official-map geometry remain separate capabilities. ' if args.h5 else
            'Utility, armor/economy/full matches, tactical calls, walking/stealth and official-map geometry remain separate capabilities. ') +
           'The exposed gaps require follow-up calibration; this report does not certify full professional realism.','']
    (args.out/'REPORT.md').write_text('\n'.join(text))


if __name__=='__main__': main()
