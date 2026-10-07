"""Join all predeclared readable traces to independently verified population units."""
import argparse
from concurrent.futures import ThreadPoolExecutor
import gzip
import hashlib
import json
import math
from pathlib import Path
import subprocess
from style_capture import ROOT, checked, freeze, sha
from trace_join import roles_at
from trace_validation import validate_rows, validate_selection, pilot_identity
from trace_pilot import observer_identity
from style_capture import STYLES


def main():
    """Retain unknown joins and compare complete identities before publishing a trace."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('population', type=Path)
    parser.add_argument('output', type=Path)
    parser.add_argument('--classes', type=Path, default=ROOT / 'generated/gate4-style-traces/classes')
    parser.add_argument('--only', default='')
    parser.add_argument('--pilot', type=Path, default=ROOT / 'generated/gate4-style-trace-pilot-v3/pilot-report.json')
    args = parser.parse_args()
    manifest = Path(__file__).with_name('campaign.json')
    selection = Path(__file__).with_name('trace-selection.json')
    card = json.loads(selection.read_text())
    plan = json.loads(manifest.read_text())
    validate_selection(card, plan)
    if card['campaignSha256'] != sha(manifest):
        raise ValueError('Trace selection differs from frozen population card')
    sources = [Path(__file__), Path(__file__).with_name('trace_join.py'), Path(__file__).with_name('trace_validation.py'),
               Path(__file__).with_name('trace_pilot.py'),
               Path(__file__).with_name('Gate4StyleTrace.java'), selection]
    facts = dict(sourceSha256={str(p.resolve()): sha(p) for p in sources},
        classesSha256={str(p.resolve()): sha(p) for p in sorted(args.classes.rglob('*.class'))},
        pilotSha256=sha(args.pilot),
        campaignSha256=sha(manifest), captureManifestSha256=sha(args.population / 'capture-runtime-manifest.json'))
    pilot = json.loads(args.pilot.read_text())
    expected = {style + suffix: json.loads((ROOT / 'generated/gate4-style-pilot/serial' /
        (style + suffix) / 'series-0001/signature.json').read_text()) for style in STYLES for suffix in ('-Map1', '-BO3')}
    pilot_identity(pilot, observer_identity(args.classes), expected)
    args.output.mkdir(parents=True, exist_ok=True)
    metadata = args.output / 'observer-manifest.json'
    if metadata.exists():
        if json.loads(metadata.read_text()) != facts:
            raise ValueError('Observer source/class/selection drift')
    else:
        metadata.write_text(json.dumps(facts, sort_keys=True, indent=2) + '\n')

    def identity():
        freeze(ROOT / 'generated/gate4-style-pilot', args.population.resolve(), manifest)
        if sha(args.pilot) != facts['pilotSha256']:
            raise ValueError('Neutrality pilot changed during capture')
        if any(sha(path) != value for collection in ('sourceSha256', 'classesSha256')
               for path,value in facts[collection].items()):
            raise ValueError('Observer changed during capture')

    def run(observation):
        arm = next(a for a in plan['arms'] if a['name'] == observation['arm'])
        if observation['seed'] != arm['firstSeed'] or observation['completedRoundOrdinals'] != [0, 1]:
            raise ValueError('Undeclared trace seed/round selection')
        unit = args.population / arm['name'] / 'unit-0001'
        record = json.loads((args.population / arm['name'] / 'verified-0001.json').read_text())
        original = checked(unit, arm, 0, plan['pool'])
        if record != original:
            raise ValueError('Trace population unit drift')
        identity()
        sidecar = args.output / (arm['name'] + '.jsonl.gz')
        retained = args.output / (arm['name'] + '-verified.json')
        if retained.exists() and json.loads(retained.read_text())['sidecarSha256'] != sha(sidecar):
            raise ValueError('Retained observer bytes changed')
        if not sidecar.exists():
            command = ['java', '-Xmx512m', '-cp', str(args.classes) + ':' +
                str(args.population / 'classes') + ':' + str(args.population / 'lib/*'),
                'io.github.unofficialret3.cssim.batch.Gate4StyleTrace', str(sidecar), str(arm['firstSeed']),
                plan['pool'], str(arm['bestOf']), arm['forceMap'], arm['style']]
            with (args.output / (arm['name'] + '.log')).open('x') as log:
                subprocess.run(command, stdout=log, stderr=subprocess.STDOUT, check=True)
        with gzip.open(sidecar, 'rt') as stream:
            rows = [json.loads(line) for line in stream]
        if [r['signature'] for r in rows if r['kind'] == 'signature'] != [original['signature']]:
            raise ValueError('Read-only observer changes complete series: ' + arm['name'])
        with gzip.open(unit / 'series-0001/events.jsonl.gz', 'rt') as stream:
            next(stream)
            events = [json.loads(line) for line in stream]
        validate_rows(rows, events, json.loads((unit / 'series-0001/replay.json').read_text()))
        rounds = {(r['mapIndex'],r['roundIndex']):r for r in rows if r['kind']=='round'}
        if len(rounds) != 2:
            raise ValueError('Incomplete selected round pair')
        current = None
        tactics = {key:[] for key in rounds}
        utility = {key:[] for key in rounds}
        for event in events:
            data = event['data']
            if event['type'] == 'RoundLifecycle' and data['kind'] == 'STARTED':
                current = (data['context']['mapIndex'],data['context']['roundIndex'])
            if current in rounds:
                if event['type'] == 'TacticEvent':
                    tactics[current].append(data)
                if event['type'] == 'UtilityThrown':
                    utility[current].append(data)
        lines = [f'# {arm["name"]}, seed {arm["firstSeed"]}', '',
            'Complete event/statistics/replay identities match the verified population unit. '
            'The first two completed rounds are displayed descriptively; rounds/contacts are not causal paired units.', '',
            'Graph roles are inferred from exact side-local bindings and delivered phase calls. '
            'Spacing is a geometric support opportunity; visibility and actual support are unmeasured. '
            'Potential crossfire uses a 45° angle and six-cell distance bound, without LOS; it is not tactical coverage.', '']
        machine = []
        unknown = 0
        for key, round_ in rounds.items():
            lines += [f'## {round_["map"]}, round {key[1]+1}', '',
                '| Seconds | Side / slot-zero player | Phase / graph role | Action | Position | Nearest teammate (cells) | Potential crossfire |',
                '| --- | --- | --- | --- | --- | --- | --- |']
            for sample in [r for r in rows if r['kind']=='sample' and (r['mapIndex'],r['roundIndex'])==key]:
                for side,binding in round_['bindings'].items():
                    role = roles_at(round_['graphs'],tactics[key],side,binding,sample['tick'])
                    for player in [p for p in sample['players'] if p['side']==side]:
                        annotated = dict(player, **role[player['player']], tick=sample['tick'],
                                         map=round_['map'],mapIndex=key[0],roundIndex=key[1])
                        unknown += annotated['activeRole'] is None
                        neighbors = [p for p in sample['players'] if p['side']==side and p['alive']
                                     and p['player']!=player['player']]
                        scale = round_['cellSize']
                        nearest = min((math.hypot(p['x']-player['x'],p['y']-player['y'])/scale for p in neighbors), default=None)
                        potential = False
                        if player['alive']:
                            for enemy in [p for p in sample['players'] if p['side']!=side and p['alive']]:
                                a = (player['x']-enemy['x'],player['y']-enemy['y'])
                                for teammate in neighbors:
                                    b = (teammate['x']-enemy['x'],teammate['y']-enemy['y'])
                                    na,nb = math.hypot(*a),math.hypot(*b)
                                    if 0 < na <= 6*scale and 0 < nb <= 6*scale:
                                        angle = math.degrees(math.acos(max(-1,min(1,(a[0]*b[0]+a[1]*b[1])/(na*nb)))))
                                        potential |= angle >= 45
                        annotated.update(nearestTeammateCells=nearest,potentialCrossfireGeometry=potential,
                                         actualSupport=None,visibleCrossfire=None)
                        machine.append(annotated)
                        elapsed = (sample['tick']-round_['startTick'])/10
                        if player['player']==binding[0] and elapsed%5==0:
                            lines.append(f'| {elapsed:g} | {side} / {player["player"]} | {annotated["phase"] or "unknown"} / '
                                f'{annotated["activeRole"] or "unknown"} | {player["action"] or "unknown"} | '
                                f'({player["x"]:.1f}, {player["y"]:.1f}) | {nearest:.2f} | {potential} |' if nearest is not None else
                                f'| {elapsed:g} | {side} / {player["player"]} | {annotated["phase"] or "unknown"} / '
                                f'{annotated["activeRole"] or "unknown"} | {player["action"] or "unknown"} | '
                                f'({player["x"]:.1f}, {player["y"]:.1f}) | N/A | {potential} |')
            lines += ['', 'Typed plan/call/utility diagnostics:', '']
            lines += [f'- t={(e["tickIndex"]-round_["startTick"])/10:g}: {e["side"]} {e["kind"]}: {e["detail"]}'
                      for e in tactics[key]]
            lines += [f'- Actual utility throw: `{json.dumps(e,sort_keys=True)}`' for e in utility[key]]
            lines += ['']
        identity()
        (args.output / (arm['name'] + '.md')).write_text('\n'.join(lines) + '\n')
        with gzip.open(args.output / (arm['name'] + '-joins.json.gz'), 'wt') as stream:
            json.dump(dict(signature=original['signature'], unknownRoleSamples=unknown, samples=machine,
                          tactics={str(k):v for k,v in tactics.items()}, utility={str(k):v for k,v in utility.items()}), stream)
        print('STYLE_READABLE_TRACE_VERIFIED', arm['name'], 'unknownRoles', unknown, flush=True)
        result = dict(arm=arm['name'], signature=original['signature'], unknownRoleSamples=unknown,
                    sidecarSha256=sha(sidecar), markdownSha256=sha(args.output / (arm['name']+'.md')))
        retained.write_text(json.dumps(result,sort_keys=True,indent=2)+'\n')
        return result

    if args.only and args.only not in {a['name'] for a in plan['arms']}:
        raise ValueError('Unknown requested trace arm')
    observations = [o for o in card['observations'] if not args.only or o['arm']==args.only]
    with ThreadPoolExecutor(max_workers=2) as pool:
        reports = list(pool.map(run, observations))
    (args.output / ('trace-report-'+('complete' if not args.only else args.only)+'.json')).write_text(
        json.dumps(dict(completeSelection=not args.only, traces=reports),sort_keys=True,indent=2)+'\n')
    if not args.only:
        links = ['# Predeclared style comparisons', '',
                 'Each style shares a complete-series seed with its baseline. Displayed round timelines are descriptive.', '']
        for report in reports:
            name = report['arm']
            context = name.split('-',1)[1]
            links.append(f'- [{name}]({name}.md) / [baseline](BASELINE-{context}.md); unknown role samples: {report["unknownRoleSamples"]}')
        (args.output / 'INDEX.md').write_text('\n'.join(links)+'\n')


if __name__ == '__main__':
    main()
