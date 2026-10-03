"""Capture the full declared style population with frozen, verified live/replay units."""
import argparse
from concurrent.futures import ThreadPoolExecutor, as_completed
from contextlib import contextmanager
import hashlib
import gzip
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
from threading import Event
ROOT=Path(__file__).resolve().parents[3]
sys.path.insert(0,str(ROOT))
from tools.refstats.full_match import verify
from tools.refstats.gate4_match_metrics import measure_series
from tools.refstats.run_match_acceptance import frozen_content
STYLES=('BASELINE','AGGRESSION_LOW','AGGRESSION_HIGH','INDEPENDENCE_LOW','INDEPENDENCE_HIGH',
        'UTILITY_FOCUS_LOW','UTILITY_FOCUS_HIGH','PATIENCE_LOW','PATIENCE_HIGH','ROLE_ENTRY','ROLE_SUPPORT')


def sha(path):
    """Hash exact retained bytes."""
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def normalized_event_hash(path):
    """Hash every parsed record, preserving values and array order across export key order."""
    digest=hashlib.sha256()
    with gzip.open(path,'rt') as stream:
        for line in stream:
            digest.update((json.dumps(json.loads(line),sort_keys=True,separators=(',',':'))+'\n').encode())
    return digest.hexdigest()


def build_inventory():
    """Declare all matched styles, maps and complete series before outcomes."""
    arms=[]
    for style in STYLES:
        for i in range(7):
            arms.append(dict(name=f'{style}-Map{i+1}',style=style,bestOf=1,count=500,
                             firstSeed=4220000000+1000*i,forceMap=f'Map{i+1}'))
        arms.append(dict(name=style+'-BO3',style=style,bestOf=3,count=200,firstSeed=4220010000,forceMap='-'))
    return dict(schemaVersion=1,arms=arms,bootstrapSamples=2000,exploratory=True,
                pool='data/match-pools/active-v1.json',totalSeries=40700)


def validate_inventory(plan):
    """Reject any omitted, unmatched or reduced arm."""
    if plan!=build_inventory():raise ValueError('Style inventory differs from complete declared protocol')
    return plan['arms']


@contextmanager
def owner_lock(output):
    """Own the campaign exclusively and release only this owner's lock."""
    output.mkdir(parents=True,exist_ok=True)
    path=output/'owner.lock'
    with path.open('x') as stream:stream.write(str(os.getpid())+'\n')
    try:yield
    finally:path.unlink()


def checked(unit,arm,index,pool):
    """Verify exact input, complete events, statistics, gear and canonical replay."""
    expected=dict(schemaVersion=1,count=1,firstSeed=arm['firstSeed']+index,
                  bestOf=arm['bestOf'],forceMap=arm['forceMap'],style=arm['style'],pool=pool)
    if json.loads((unit/'protocol.json').read_text())!=expected:raise ValueError('Style protocol mismatch')
    series=unit/'series-0001';signature=json.loads((series/'signature.json').read_text())
    gear=json.loads((series/'round-loadouts.json').read_text())
    if gear.get('schemaVersion')!=1:raise ValueError('Unsupported equipment schema')
    for round_ in gear['rounds']:
        for player in round_['players']:
            if type(player['armor']) is not int or not 0<=player['armor']<=100 or \
                not isinstance(player['primary'],str) or player['primaryCategory'] not in ('','PISTOL','SMG','RIFLE','SNIPER') or \
                bool(player['primary'])!=bool(player['primaryCategory']):raise ValueError('Malformed equipment')
    facts=verify(series);metrics=measure_series(series)
    if signature['aborted'] or signature['seed']!=expected['firstSeed'] or \
        signature['eventHash']!=facts['eventHash'] or facts['eventHash']!=metrics['eventHash'] or \
        signature['replayHash']!=sha(series/'replay.json') or \
        signature['statisticsHash']!=hashlib.sha256((series/'java-statistics.json').read_bytes().rstrip(b'\n')).hexdigest():
        raise ValueError('Style evidence identity mismatch')
    return dict(signature=signature,verified=facts,metricRounds=metrics['rounds'],
        normalizedEventSha256=normalized_event_hash(series/'events.jsonl.gz'),rawSha256={
        name:sha(series/name) for name in ('events.jsonl.gz','java-statistics.json','replay.json','round-loadouts.json')})


def freeze(pilots,output,manifest):
    """Pin exact pilot executable, current source, content and runner on resume."""
    runtime=json.loads((pilots/'runtime-manifest.json').read_text())
    pilot=json.loads((pilots/'pilot-report.json').read_text())
    if not pilot['pilot'] or not pilot['excludedFromEstimation'] or \
        pilot['runtimeManifestSha256']!=sha(pilots/'runtime-manifest.json'):raise ValueError('Unmatched pilot runtime')
    for path,value in runtime['sourceSha256'].items():
        if sha(ROOT/path)!=value:raise ValueError('Pilot source drift: '+path)
    if frozen_content(ROOT)!=pilot['contentSha256']:raise ValueError('Style content drift')
    for path,value in runtime['runtimeSha256'].items():
        if sha(pilots/path)!=value:raise ValueError('Pilot executable drift')
    sources=[Path(__file__),manifest]+[ROOT/path for path in runtime['sourceSha256']]
    sources += [p for base in ('engine/src/main','batch/src/main') for p in sorted((ROOT/base).rglob('*.java'))]
    facts=dict(sourceSha256={str(p.resolve()):sha(p) for p in sources},
        pilotSha256=sha(pilots/'pilot-report.json'),pilotRuntimeSha256=sha(pilots/'runtime-manifest.json'),
        contentSha256=pilot['contentSha256'],runtimeSha256=runtime['runtimeSha256'],
        java=subprocess.run(['java','-version'],capture_output=True,text=True,check=True).stderr.strip())
    target=output/'capture-runtime-manifest.json'
    if target.exists():
        if json.loads(target.read_text())!=facts:raise ValueError('Frozen style source/runtime drift')
    else:
        for name in ('lib','classes'):shutil.copytree(pilots/name,output/name)
        target.write_text(json.dumps(facts,sort_keys=True,indent=2)+'\n')
    actual={str(p.relative_to(output)):sha(p) for name in ('lib','classes') for p in sorted((output/name).rglob('*')) if p.is_file()}
    if actual!=runtime['runtimeSha256']:raise ValueError('Style executable inventory drift')


def verify_pilots(pilots,pool):
    """Reconcile every excluded style BO1/BO3 duplicate before fresh capture."""
    report=json.loads((pilots/'pilot-report.json').read_text())
    expected={s+'-'+m for s in STYLES for m in ('Map1','BO3')}
    if len(report['units'])!=22 or {u['name'] for u in report['units']}!=expected:raise ValueError('Incomplete style pilot')
    for unit in report['units']:
        style=unit['style'];best=1 if unit['name']==style+'-Map1' else 3
        arm=dict(style=style,bestOf=best,forceMap='Map1' if best==1 else '-',firstSeed=4204100000 if best==1 else 4204200000)
        if style not in STYLES or unit['bestOf']!=best:raise ValueError('Pilot contract mismatch')
        first=checked(pilots/'serial'/unit['name'],arm,0,pool)
        duplicate=checked(pilots/'parallel'/unit['name'],arm,0,pool)
        if first['signature']!=unit['signature'] or first['signature']!=duplicate['signature'] or \
            first['verified']!=duplicate['verified'] or first['metricRounds']!=duplicate['metricRounds'] or \
            first['normalizedEventSha256']!=duplicate['normalizedEventSha256']:
            raise ValueError('Pilot replay/duplicate mismatch')


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    for name in ('manifest','pilots','output'):parser.add_argument(name,type=Path)
    args=parser.parse_args();plan=json.loads(args.manifest.read_text());arms=validate_inventory(plan)
    args.output=args.output.resolve();args.pilots=args.pilots.resolve()
    with owner_lock(args.output):
        freeze(args.pilots,args.output,args.manifest);verify_pilots(args.pilots,plan['pool'])
        stopped=Event()
        def run(arm):
            try:
                target=args.output/arm['name'];target.mkdir(exist_ok=True)
                for index in range(arm['count']):
                    if stopped.is_set():return
                    freeze(args.pilots,args.output,args.manifest)
                    unit=target/f'unit-{index+1:04d}';record=target/f'verified-{index+1:04d}.json'
                    if record.exists():
                        if json.loads(record.read_text())!=checked(unit,arm,index,plan['pool']):raise ValueError('Retained style unit drift')
                        continue
                    if shutil.disk_usage(args.output).free<15*1024**3:raise RuntimeError('Less than 15 GiB free; evidence retained')
                    if unit.exists():
                        if not (unit/'series-0001/signature.json').exists():raise RuntimeError('Partial style unit retained: '+str(unit))
                    else:
                        command=['java','-Xmx512m','-cp',str(args.output/'classes')+':'+str(args.output/'lib/*'),
                            'io.github.unofficialret3.cssim.batch.Gate4StyleBatch',str(unit),str(arm['firstSeed']+index),
                            '1',plan['pool'],str(arm['bestOf']),arm['forceMap'],arm['style']]
                        with (target/f'java-{index+1:04d}.log').open('x') as log:
                            subprocess.run(command,cwd=ROOT,stdout=log,stderr=subprocess.STDOUT,check=True)
                    result=checked(unit,arm,index,plan['pool']);freeze(args.pilots,args.output,args.manifest)
                    with record.open('x') as stream:stream.write(json.dumps(result,sort_keys=True,indent=2)+'\n')
                    print('STYLE_VERIFIED',arm['name'],index+1,'/',arm['count'],flush=True)
            except BaseException:stopped.set();raise
        with ThreadPoolExecutor(max_workers=2) as executor:
            for future in as_completed([executor.submit(run,arm) for arm in arms]):future.result()
        print('STYLE_CAPTURE_COMPLETE',plan['totalSeries'],flush=True)

if __name__=='__main__':main()
