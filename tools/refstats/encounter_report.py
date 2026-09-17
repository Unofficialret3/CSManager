"""Reduce read-only encounter audits into timing, opportunity and trade-action diagnostics."""
import argparse
from collections import Counter, defaultdict
import csv
import hashlib
import json
import math
from pathlib import Path


def read(path):
    """Read CSV as strings so missing measurements remain distinguishable from zero."""
    with Path(path).open(newline='', encoding='utf-8') as stream:
        return list(csv.DictReader(stream))


def distribution(values):
    """Summarize only observed values and report their denominator explicitly."""
    values=sorted(float(v) for v in values if v is not None and v!='')
    if not values:return dict(n=0,mean=None,p10=None,p50=None,p90=None,min=None,max=None)
    n=len(values)
    return dict(n=n,mean=sum(values)/n,p10=values[math.ceil(.1*n)-1],p50=values[math.ceil(.5*n)-1],
                p90=values[math.ceil(.9*n)-1],min=values[0],max=values[-1])


def rate(rows,key):
    """Count booleans among applicable rows only; unknown is not false."""
    selected=[r for r in rows if r[key]!='']
    successes=sum(r[key]=='true' for r in selected)
    return dict(n=len(selected),count=successes,rate=successes/len(selected) if selected else None)


def summarize(directory):
    """Preserve distinct geometry/contact/combat times and distinguish trade actions from revenge kills."""
    rounds=read(directory/'encounters.csv');deaths=read(directory/'deaths.csv');combat=read(directory/'combat.csv');actions=read(directory/'actions.csv')
    if not rounds or len({r['seed'] for r in rounds})!=len(rounds):raise ValueError('Empty or duplicate round seeds')
    known={r['seed'] for r in rounds}
    if any(r['seed'] not in known for r in deaths+combat+actions):raise ValueError('Unknown diagnostic seed')
    by_seed=defaultdict(list)
    for r in combat:by_seed[r['seed']].append(r)
    opening_fires=[]
    for r in rounds:
        matches=[e for e in by_seed[r['seed']] if e['kind']=='FIRED' and e['player']==r['opening_killer']
                 and e['target']==r['opening_victim'] and float(e['t_s'])<=float(r['first_kill_exact_s'])+1e-7]
        if r['opening_killer'] and not matches:raise ValueError('Opening has no matching fire')
        if matches:opening_fires.append(matches[-1])
    traded=[r for r in deaths if r['traded_5s']=='true']
    timing={k:distribution(r[k] for r in rounds) for k in ['first_los_s','first_directed_s','first_mutual_s','first_acquired_s','first_fired_s','first_kill_tick_s','first_kill_exact_s']}
    for name,a,b in [('los_to_directed','first_los_s','first_directed_s'),('directed_to_acquired','first_directed_s','first_acquired_s'),
                     ('acquired_to_first_fire','first_acquired_s','first_fired_s'),('first_fire_to_first_kill','first_fired_s','first_kill_exact_s')]:
        timing[name]=distribution(float(r[b])-float(r[a]) for r in rounds if r[a] and r[b])
    classification={}
    for label,rows in [('all_deaths',deaths),('traded_deaths',traded)]:
        classification[label]=dict(n=len(rows),distance=distribution(r['distance'] for r in rows),
                                  nearest_living_mate=distribution(r['victim_nearest_mate_distance'] for r in rows),
                                  same_position_as_living_mate=sum(r['victim_nearest_mate_distance']!='' and float(r['victim_nearest_mate_distance'])<1e-6 for r in rows),
                                  killer_exposed_to_survivors=distribution(r['killer_exposed_to_survivors'] for r in rows),
                                  teammates_already_targeting=distribution(r['victim_teammates_targeting_killer'] for r in rows))
    opportunities=[]
    for count in [0,1,2]:
        selected=[r for r in deaths if (int(r['killer_exposed_to_survivors'])==count if count<2 else int(r['killer_exposed_to_survivors'])>=2)]
        opportunities.append(dict(exposed_to=str(count) if count<2 else '2+',**rate(selected,'traded_5s')))
    result=dict(rounds=len(rounds),deaths=len(deaths),ct_wins=sum(r['winner']=='CT' for r in rounds),timing=timing,
                first_observer_side=dict(Counter(next(e['side'] for e in by_seed[r['seed']] if e['kind']=='ACQUIRED') for r in rounds if r['first_acquired_s'])),
                opening_victim_sees_killer=rate(opening_fires,'target_sees_player'),
                trade_windows={str(w):rate(deaths,f'traded_{w}s') for w in [2,3,5]},
                trade_diagnostics={k:rate(traded,k) for k in ['trader_already_targeting','trader_already_fired','trader_trade_action_at_death','trader_trade_action_after_death','trader_already_sees_killer']},
                trade_delay=distribution(r['trade_delay_exact_s'] for r in traded),
                trader_distance_to_victim=distribution(r['trader_distance_to_victim'] for r in traded),
                killer_exposed_fraction=distribution(r['killer_exposed_fraction_after_kill'] for r in traded),
                killer_displacement=distribution(r['killer_displacement_until_trade'] for r in traded),
                context=classification,trade_by_exposure=opportunities,
                action_transitions=dict(Counter(r['action'].split('[')[0] for r in actions)),
                input_hashes={p.name:hashlib.sha256(p.read_bytes()).hexdigest() for p in sorted(directory.iterdir()) if p.suffix=='.csv'})
    return result,rounds,deaths,combat,actions


def main():
    """Generate a new report directory; preserve old measurements rather than replacing them."""
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--audit',nargs='+',type=Path,required=True)
    parser.add_argument('--out',type=Path,required=True)
    args=parser.parse_args();args.out.mkdir(parents=True,exist_ok=False)
    reports={};text=['# Encounter audit','',
        'Post-movement/pre-utility/pre-combat observations; no new RNG draws or event emissions. LOS uses static map geometry; directed visibility also consults the sight cone and current smoke/blind state. '
        'Utility advances after the sampled frame, so activation, expiry or flash detonation can change visibility before combat in that tick. Frame visibility is a sampled opportunity, not exact visibility at a later fire event or a measured human reaction time. Global first-event times can involve different pairs. '
        'FIRED is an expected landed-hit quantum, not a physical shot. Kill sub-tick time comes from its matching FIRED event; trade-window eligibility retains the existing inclusive tick-based definition.','']
    for directory in args.audit:
        report,rounds,deaths,combat,actions=summarize(directory);reports[directory.name]=report
        text+=['## '+directory.name,'',f"{report['rounds']} rounds; {report['deaths']} deaths; {report['ct_wins']} CT wins.",'',
               '| Time (s) | n | Mean | p10 | p50 | p90 |','|---|---:|---:|---:|---:|---:|']
        for k,v in report['timing'].items():text.append('| '+k+' | '+str(v['n'])+' | '+' | '.join('N/A' if v[f] is None else f'{v[f]:.3f}' for f in ['mean','p10','p50','p90'])+' |')
        text+=['','| Trade window | Traded deaths | All deaths | Rate |','|---|---:|---:|---:|']
        for k,v in report['trade_windows'].items():
            formatted='N/A' if v['rate'] is None else f"{v['rate']:.3%}"
            text.append(f"| {k} s | {v['count']} | {v['n']} | {formatted} |")
        text+=['','| Among 5-second traded deaths | Count | Applicable n | Rate |','|---|---:|---:|---:|']
        for k,v in report['trade_diagnostics'].items():text.append(f"| {k} | {v['count']} | {v['n']} | {v['rate']:.3%} |" if v['n'] else f"| {k} | 0 | 0 | N/A |")
        text+=['','A Trade action is an observed zone-based commitment, not proof of causal intent toward this particular death. '
               'Already-targeting/fired are reconstructed at the exact death event ordinal. Post-kill exposure uses subsequent tick samples only; same-tick revenge has no post-kill geometry sample. '
               'Exposure fractions are conditioned on the killer being traded, not on all killers. Displacement is endpoint distance, not path length.','',
               '### Representative seeds','']
        selected={}
        selected[min(rounds,key=lambda r:float(r['first_kill_exact_s']) if r['first_kill_exact_s'] else math.inf)['seed']]='earliest opening'
        selected[max(rounds,key=lambda r:float(r['first_kill_exact_s']) if r['first_kill_exact_s'] else -1)['seed']]='latest opening'
        for label,predicate in [('CT win',lambda r:r['winner']=='CT')]:
            match=next((r for r in rounds if predicate(r)),None)
            if match:selected[match['seed']]=label
        for label,key in [('already-engaged trade','trader_already_targeting'),('Trade action after death','trader_trade_action_after_death')]:
            match=next((r for r in deaths if r['traded_5s']=='true' and r[key]=='true'),None)
            if match:selected[match['seed']]=label
        for seed,label in selected.items():
            r=next(r for r in rounds if r['seed']==seed)
            text += [f"#### Seed {seed}: {label}",'',f"Winner {r['winner']}; first LOS {r['first_los_s']} s; directed visibility {r['first_directed_s']} s; first kill {r['first_kill_exact_s']} s. Event hash `{r['event_hash']}`.",'',
                     '| s | Event | Player → target | Positions | Actions / context |','|---:|---|---|---|---|']
            first_contacts=[e for e in combat if e['seed']==seed and e['kind']=='ACQUIRED'][:6]
            for e in first_contacts:
                text.append(f"| {float(e['t_s']):.3f} | ACQUIRED | {e['player']} → {e['target']} | ({float(e['x']):.0f},{float(e['y']):.0f}) → ({float(e['target_x']):.0f},{float(e['target_y']):.0f}) | {e['action']}; target sees attacker: {e['target_sees_player']}; facings {float(e['facing']):.0f}° / {float(e['target_facing']):.0f}° |")
            for d in [e for e in deaths if e['seed']==seed]:
                text.append(f"| {float(d['t_s']):.3f} | KILL | {d['killer']} → {d['victim']} | ({float(d['killer_x']):.0f},{float(d['killer_y']):.0f}) → ({float(d['victim_x']):.0f},{float(d['victim_y']):.0f}) | victim {d['victim_action']}; traded={d['traded_5s']}; trader={d['trader']}; already targeting={d['trader_already_targeting']}; Trade after={d['trader_trade_action_after_death']} |")
            text.append('')
        report['representative_seeds']=selected
    (args.out/'summary.json').write_text(json.dumps(reports,indent=2,allow_nan=False)+'\n')
    (args.out/'REPORT.md').write_text('\n'.join(text)+'\n')


if __name__=='__main__':main()
