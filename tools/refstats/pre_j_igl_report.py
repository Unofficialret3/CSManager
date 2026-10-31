"""Reduce the frozen IGL matrix without treating absent timings as zero or independent repeated observations."""
import argparse
import csv
import hashlib
import json
import math
from pathlib import Path
import statistics


def estimate(values):
    """Arithmetic mean and pointwise normal interval for independent round-level values."""
    n = len(values)
    if not n:
        return dict(n=0, mean=None, ci95=None)
    mean = statistics.mean(values)
    if n < 2:
        return dict(n=n, mean=mean, ci95=None)
    half = 1.95996398454 * statistics.stdev(values) / math.sqrt(n)
    return dict(n=n, mean=mean, ci95=[mean-half, mean+half])


def metric(row, name):
    """One round is the sampling unit, including for multiple blind/diagnostic events."""
    if name == 'ct_win': return float(row['winner'] == 'CT')
    if name == 'correct_ct_choice': return float(row['selected_ct'] == 'stack-a')
    if name == 'release': return float(int(row['request_effects']) > 0 and int(row['calls']) > 0 and int(row['fallbacks']) == 0)
    if name.endswith('_observed'): return float(metric(row,name[:-9]) >= 0)
    if name in ('first_throw_s','same_zone_repeat_throws'):
        throws=[entry.split(':',3) for entry in row['throw_detail'].split(';') if entry]
        if name=='first_throw_s': return min((int(t[0])/10 for t in throws),default=-1)
        repeats=0
        for i,t in enumerate(throws):
            if any(0<=int(t[0])-int(p[0])<=50 and (int(t[1])<=5)==(int(p[1])<=5)
                   and t[2:]==p[2:] for p in throws[:i]): repeats+=1
        return float(repeats)
    return float(row[name])


def paired(left, right, name):
    """Return right-minus-left; timing differences use only pairs observed in both arms."""
    if [r['seed'] for r in left] != [r['seed'] for r in right]:
        raise ValueError('Unpaired rows')
    values = []
    for a, b in zip(left, right):
        x, y = metric(a, name), metric(b, name)
        if name in ('contact_s', 'opening_s', 'plant_s', 'release_tick', 'first_throw_s') and (x < 0 or y < 0):
            continue
        values.append(y-x)
    return estimate(values)


def main():
    """Retain all arms and predeclared comparisons, including null or adverse findings."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--run', type=Path, required=True)
    parser.add_argument('--out', type=Path, required=True)
    args = parser.parse_args()
    if not (args.run/'complete.json').exists(): raise ValueError('Run is incomplete')
    metrics = ['ct_win', 'correct_ct_choice', 'duration_s', 'contact_s', 'opening_s', 'plant_s',
               'contact_s_observed', 'opening_s_observed', 'plant_s_observed', 'igl_kills', 'igl_damage',
               'throws', 'first_throw_s', 'first_throw_s_observed', 'same_zone_repeat_throws', 'enemy_blinds', 'friendly_blinds', 'self_blinds', 'request_throws', 'request_effects',
               'release', 'release_tick', 'fallbacks', 'infeasible', 'delayed', 'declined']
    arms, comparisons, raw_hashes = {}, [], {}
    for map_name, expected in [('arena_01',1000), ('control_01',1000), ('Map1',500)]:
        rows = {}
        for path in sorted((args.run/map_name).glob('*.csv')):
            data = list(csv.DictReader(path.open()))
            if len(data) != expected or len({r['seed'] for r in data}) != expected:
                raise ValueError('Incomplete or duplicate seeds: '+str(path))
            name = data[0]['arm']; rows[name] = data
            raw_hashes[path.relative_to(args.run).as_posix()] = hashlib.sha256(path.read_bytes()).hexdigest()
            summary = {}
            for key in metrics:
                values = [metric(r,key) for r in data]
                if key in ('contact_s','opening_s','plant_s','release_tick','first_throw_s'): values = [x for x in values if x >= 0]
                summary[key] = estimate(values)
            arms[map_name+'/'+name] = summary
        if len(rows) != 19: raise ValueError('Expected 19 arms on '+map_name)
        pairs = [('style-fast','style-slow'), ('cost-off','cost-on'), ('quality-50','quality-90'),
                 ('utility-poor-50','utility-good-50'), ('utility-poor-90','utility-good-90'),
                 ('utility-good-50','utility-good-90'), ('utility-poor-50','utility-poor-90'),
                 ('discipline-50','discipline-90')]
        for left, right in pairs:
            comparisons.append(dict(map=map_name,left=left,right=right,
                                    metrics={key: paired(rows[left],rows[right],key) for key in metrics}))
    args.out.mkdir(parents=True, exist_ok=True)
    result = dict(arms=arms, comparisons=comparisons, rawHashes=raw_hashes,
                  method='Independent rounds; seed-paired right-minus-left differences, pointwise normal 95% intervals. Conditional timing uses only pairs observed in both arms. No multiplicity correction. Raw blind events can overlap; not assists or effective uptime.')
    (args.out/'igl-results.json').write_text(json.dumps(result,indent=2,allow_nan=False)+'\n')
    (args.out/'igl-runtime-manifest.json').write_text((args.run/'manifest.json').read_text())
    lines = ['# Held-out executable IGL measurements', '', result['method'], '',
             'Frozen runtime and external content hashes: `igl-runtime-manifest.json`; all arms and secondary endpoints: `igl-results.json`.', '',
             '| Map | Right minus left | Metric | Δ [95% CI] | Pairs |', '|---|---|---|---:|---:|']
    primary = {'style-fast':['duration_s','opening_s_observed','opening_s','plant_s_observed','plant_s'],
               'cost-off':['igl_damage','igl_kills'], 'quality-50':['correct_ct_choice','ct_win'],
               'utility-poor-50':['release','ct_win'], 'utility-poor-90':['release','ct_win'],
               'utility-good-50':['release','ct_win','enemy_blinds','friendly_blinds','self_blinds'],
               'discipline-50':['release','ct_win','delayed']}
    for c in comparisons:
        for key in primary[c['left']]:
            e=c['metrics'][key]
            text='unobserved' if e['ci95'] is None else f"{e['mean']:+.4f} [{e['ci95'][0]:+.4f}, {e['ci95'][1]:+.4f}]"
            lines.append(f"| {c['map']} | {c['right']} − {c['left']} | {key} | {text} | {e['n']} |")
    lines += ['', '## Utility execution diagnostics', '',
              '| Map / arm | Throws / round | First throw s (observed rounds) | Same-zone repeats / round | Release probability |',
              '|---|---:|---:|---:|---:|']
    for map_name in ['arena_01','control_01','Map1']:
        for arm in ['utility-good-50','utility-good-90','utility-poor-50','utility-poor-90']:
            a=arms[map_name+'/'+arm];time=a['first_throw_s']
            timing='unobserved' if time['mean'] is None else f"{time['mean']:.3f} (n={time['n']})"
            lines.append(f"| {map_name} / {arm} | {a['throws']['mean']:.3f} | {timing} | {a['same_zone_repeat_throws']['mean']:.3f} | {a['release']['mean']:.3f} |")
    lines += ['', 'Same-zone repeats are a descriptive overlap proxy: another own-team throw of the same kind into the same zone within 50 ticks. '
              'They are not a count of proven wasted grenades; zone size and actual effect overlap differ. This proxy is excluded from acceptance gates.', '']
    lines += ['', '## Leadership curve' , '', '| Map | Leadership | P(stack A) | CT win rate | n |', '|---|---:|---:|---:|---:|']
    for map_name in ['arena_01','control_01','Map1']:
        for leadership in range(50,91,5):
            a=arms[f'{map_name}/quality-{leadership}']
            lines.append(f"| {map_name} | {leadership} | {a['correct_ct_choice']['mean']:.4f} | {a['ct_win']['mean']:.4f} | {a['ct_win']['n']} |")
    lines += ['', 'The quality fixture supplies a permitted synthetic A-site tendency (four observations, estimate 0.75); '
              'it measures response to evidence, not acquisition of that evidence. Actual observation-to-next-selection feedback has a separate production regression. '
              'Map1 saturation cannot establish an outcome benefit there. Cost fixes both plans and changes only the T caller designation. '
              'Utility good/poor changes only the requested target; positive local opportunity is still required. '
              'A deadline or a round ending before release is not successful coordination. Higher adherence need not improve wins under a poor call.', '']
    (args.out/'IGL.md').write_text('\n'.join(lines))


if __name__ == '__main__': main()
