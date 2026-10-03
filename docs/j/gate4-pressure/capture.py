"""Capture all declared fixed-importance units after complete, matching pilot proof."""
import argparse
from concurrent.futures import ThreadPoolExecutor,as_completed
from contextlib import contextmanager
import json
import os
from pathlib import Path
import shutil
import subprocess
from threading import Event
from campaign import validate_campaign
from pipeline import ROOT,UNITS,sha,prepare,normalized_event_hash,validate_duplicate


@contextmanager
def owner_lock(output):
    """Hold one exclusive campaign owner; never remove another owner's lock."""
    output.mkdir(parents=True,exist_ok=True);path=output/'owner.lock'
    with path.open('x') as stream:stream.write(str(os.getpid())+'\n')
    try:yield
    finally:path.unlink()


def validate_pilot(mode,report):
    """Require complete excluded baseline/attribute BO1/BO3 contexts for one mode."""
    expected={c+'-'+m for c in ('baseline','composure90','consistency90') for m in ('Map1','BO3')}
    contracts={}
    for contrast in ('baseline','composure90','consistency90'):
        for map_name in ('Map1','BO3'):
            name=contrast+'-'+map_name
            contracts[name]=dict(name=name,skill='CONSISTENCY' if contrast=='consistency90' else 'COMPOSURE',
                value=50 if contrast=='baseline' else 90,scope='TEAM',bestOf=1 if map_name=='Map1' else 3,
                forceMap='Map1' if map_name=='Map1' else '-',firstSeed=4204100000 if map_name=='Map1' else 4204200000,count=1)
    units=report.get('units',[])
    if not report.get('pilot') or not report.get('excludedFromEstimation') or len(units)!=6 or \
            {u['arm']['name'] for u in units}!=expected or any(u['arm']!=contracts.get(u['arm']['name']) or u['mode']!=mode or
            len(u['executions'])!=2 or any(e['signature']['aborted'] for e in u['executions']) for u in units):
        raise ValueError('Complete matching excluded pressure pilot required')


def checked(unit,arm,index,mode):
    """Independently verify all export facts and explicit clamp in canonical replay."""
    result=UNITS.check_unit(unit,arm,index,'data/match-pools/active-v1.json')
    replay=unit/'series-0001/replay.json';policy=json.loads(replay.read_text())['pressurePolicy']
    marker='gate4-fixed-importance-'+mode+';fixedImportance='+('0' if mode=='LOW' else '43/60')
    if marker not in policy:raise ValueError('Wrong canonical pressure clamp')
    result['normalizedEventSha256']=normalized_event_hash(unit/'series-0001/events.jsonl.gz')
    return result


def verify_pilot(mode,directory,mechanism):
    """Recheck each retained pilot's frozen runtime and both raw executions."""
    prepare(mode,Path(mechanism['modes'][mode]['worktree']),directory,mechanism)
    report=json.loads((directory/'pilot-report.json').read_text());validate_pilot(mode,report)
    for unit in report['units']:
        current=[]
        for stage,stored in zip(('first','duplicate'),unit['executions']):
            actual=checked(directory/stage/unit['arm']['name'],unit['arm'],0,mode)
            if actual!=stored:raise ValueError('Retained pressure pilot artifact drift')
            current.append(actual)
        validate_duplicate(*current)


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('manifest',type=Path);parser.add_argument('mechanism',type=Path)
    parser.add_argument('pilots',type=Path);parser.add_argument('output',type=Path)
    args=parser.parse_args();plan=json.loads(args.manifest.read_text());arms=validate_campaign(plan)
    mechanism=json.loads(args.mechanism.read_text())
    if mechanism['productionCompatible'] or mechanism['unclassifiedFailures']!=0 or \
            mechanism['campaignSha256']!=sha(args.manifest):raise ValueError('Frozen reviewed diagnostic required')
    pins={str(p.resolve()):sha(p) for p in (Path(__file__),args.manifest,args.mechanism)}
    args.output=args.output.resolve();args.pilots=args.pilots.resolve()
    with owner_lock(args.output):
        for mode in ('LOW','HIGH'):verify_pilot(mode,args.pilots/mode,mechanism)
        facts=dict(pins=pins,pilots={mode:{name:sha(args.pilots/mode/name) for name in
                   ('pilot-report.json','runtime-manifest.json')} for mode in ('LOW','HIGH')})
        metadata=args.output/'capture-runtime-manifest.json'
        if metadata.exists():
            if json.loads(metadata.read_text())!=facts:raise ValueError('Frozen capture runner/card/pilot drift')
        else:metadata.write_text(json.dumps(facts,sort_keys=True,indent=2)+'\n')
        stopped=Event()
        def run(mode):
            output=args.output/mode;worktree=Path(mechanism['modes'][mode]['worktree'])
            try:
                prepare(mode,worktree,output,mechanism)
                for arm in [a for a in arms if a['mode']==mode]:
                    target=output/arm['name'];target.mkdir(exist_ok=True)
                    for index in range(arm['count']):
                        if stopped.is_set():return
                        if any(sha(p)!=h for p,h in pins.items()):raise ValueError('Capture runner/card/mechanism drift')
                        prepare(mode,worktree,output,mechanism)
                        unit=target/f'unit-{index+1:04d}';record=target/f'verified-{index+1:04d}.json'
                        if record.exists():
                            if json.loads(record.read_text())!=checked(unit,arm,index,mode):raise ValueError('Retained pressure unit drift')
                            continue
                        if shutil.disk_usage(args.output).free<15*1024**3:raise RuntimeError('Less than 15 GiB free; retain all evidence')
                        if unit.exists():
                            if not (unit/'series-0001/signature.json').exists():raise RuntimeError('Partial pressure evidence retained: '+str(unit))
                        else:
                            command=['java','-Xmx512m','-cp',str(output/'classes')+':'+str(output/'lib/*'),
                              'io.github.unofficialret3.cssim.batch.Gate4SweepBatch',str(unit),str(arm['firstSeed']+index),'1',
                              plan['pool'],str(arm['bestOf']),arm['forceMap'],arm['skill'],str(arm['value']),arm['scope']]
                            with (target/f'java-{index+1:04d}.log').open('x') as log:
                                subprocess.run(command,cwd=ROOT,stdout=log,stderr=subprocess.STDOUT,check=True)
                        result=checked(unit,arm,index,mode);prepare(mode,worktree,output,mechanism)
                        with record.open('x') as stream:stream.write(json.dumps(result,sort_keys=True,indent=2)+'\n')
                        print('PRESSURE_VERIFIED',arm['name'],index+1,'/',arm['count'],flush=True)
            except BaseException:stopped.set();raise
        with ThreadPoolExecutor(max_workers=2) as executor:
            futures=[executor.submit(run,mode) for mode in ('LOW','HIGH')]
            for future in as_completed(futures):future.result()
        print('PRESSURE_CAPTURE_COMPLETE',plan['totalMatches'],flush=True)


if __name__=='__main__':main()
