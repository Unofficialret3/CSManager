"""Freeze isolated public-importance runtimes and verify excluded complete-match pilots."""
import argparse
from concurrent.futures import ThreadPoolExecutor
import hashlib
import gzip
import importlib.util
import json
from pathlib import Path
import shutil
import subprocess
import sys

ROOT=Path(__file__).resolve().parents[3]
sys.path.insert(0,str(ROOT));sys.path.insert(0,str(ROOT/'docs/j/gate4-sweeps'))
from tools.refstats.run_match_acceptance import frozen_content
SPEC=importlib.util.spec_from_file_location('unchanged_sweep_units',ROOT/'docs/j/gate4-sweeps/run-campaign.py')
UNITS=importlib.util.module_from_spec(SPEC);SPEC.loader.exec_module(UNITS)
CORE='engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundPressureContext.java'


def sha(path):
    """Hash exact executable, input or evidence bytes."""
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def validate_identity(expected,actual):
    """Reject mismatched importance mode/value, jars, content, sources or Java."""
    if actual!=expected:raise ValueError('Controlled-importance runtime/input identity drift')


def normalized_event_hash(path):
    """Hash complete parsed export data while ignoring JSON object field order only."""
    digest=hashlib.sha256()
    with gzip.open(path,'rt') as stream:
        for line in stream:
            digest.update((json.dumps(json.loads(line),sort_keys=True,separators=(',',':'))+'\n').encode())
    return digest.hexdigest()


def validate_duplicate(first,second):
    """Require identical canonical events, parsed export data, metrics and other bytes."""
    if 'normalizedEventSha256' not in first or 'normalizedEventSha256' not in second:
        raise ValueError('Complete parsed event identity required')
    def comparable(record):
        return {**record,'rawSha256':{k:v for k,v in record['rawSha256'].items() if k!='events.jsonl.gz'}}
    if comparable(first)!=comparable(second):
        raise ValueError('Duplicate independent pilot signatures/data/metrics disagree')


def prepare(mode,worktree,output,mechanism):
    """Copy reviewed runtime and compile the unchanged match/replay producer once."""
    expected=mechanism['modes'][mode]
    sources=sorted([p for folder in ('engine/src/main','batch/src/main')
                    for p in (ROOT/folder).rglob('*.java')])
    root_sources={str(p.relative_to(ROOT)):sha(p) for p in sources}
    work_sources={p:sha(worktree/p) for p in root_sources}
    if {p for p in root_sources if root_sources[p]!=work_sources[p]}!={CORE}:
        raise ValueError('Undeclared diagnostic production source change')
    if work_sources[CORE]!=expected['coreSourceSha256']:
        raise ValueError('Diagnostic core differs from reviewed clamp')
    dependencies=[Path(__file__),Path(__file__).with_name('campaign.py'),Path(__file__).with_name('PROTOCOL.md'),Path(__file__).with_name('campaign.json'),
                  ROOT/'docs/j/gate4-sweeps/Gate4SweepBatch.java',ROOT/'docs/j/gate4-sweeps/run-campaign.py',
                  ROOT/'docs/j/gate4-sweeps/campaign.py']+sorted((ROOT/'tools/refstats').glob('*.py'))
    analysis={str(p.relative_to(ROOT)):sha(p) for p in dependencies}
    jar_dir=output/'lib' if (output/'runtime-manifest.json').exists() else worktree/'batch/build/install/batch/lib'
    java=subprocess.run(['java','-version'],capture_output=True,text=True,check=True).stderr.strip()
    observed=dict(mode=mode,fixedImportance=expected['fixedImportance'],
                  jars={p.name:sha(p) for p in jar_dir.glob('*.jar')},content=frozen_content(ROOT),
                  source=work_sources,java=java)
    validate_identity(expected['identity'],observed)
    facts=dict(identity=observed,analysisSourceSha256=analysis,
               mechanismSha256=sha(ROOT/'data/calibration/2026-09-29-gate4/PRESSURE-MECHANISM.json.txt'),
               helperSha256=sha(ROOT/'docs/j/gate4-sweeps/Gate4SweepBatch.java'))
    target=output/'runtime-manifest.json'
    if target.exists():
        previous=json.loads(target.read_text())
        runtime={str(p.relative_to(output)):sha(p) for d in ('lib','classes') for p in sorted((output/d).rglob('*')) if p.is_file()}
        if previous['facts']!=facts or previous['runtimeSha256']!=runtime:
            raise ValueError('Frozen pilot analysis/runtime drift')
        return
    output.mkdir(parents=True,exist_ok=True);shutil.copytree(jar_dir,output/'lib');(output/'classes').mkdir()
    subprocess.run(['javac','-cp',str(output/'lib/*'),'-d',str(output/'classes'),
                    str(ROOT/'docs/j/gate4-sweeps/Gate4SweepBatch.java')],check=True)
    runtime={str(p.relative_to(output)):sha(p) for d in ('lib','classes') for p in sorted((output/d).rglob('*')) if p.is_file()}
    target.write_text(json.dumps(dict(facts=facts,runtimeSha256=runtime),sort_keys=True,indent=2)+'\n')


def pilot(mode,worktree,output,mechanism):
    """Verify duplicate complete live/replay units with independent original reducers."""
    prepare(mode,worktree,output,mechanism);records=[]
    for contrast,skill,value in [('baseline','COMPOSURE',50),('composure90','COMPOSURE',90),('consistency90','CONSISTENCY',90)]:
        for best_of,map_name,seed in [(1,'Map1',4204100000),(3,'-',4204200000)]:
            arm=dict(name=contrast+('-Map1' if best_of==1 else '-BO3'),skill=skill,value=value,
                     scope='TEAM',bestOf=best_of,forceMap=map_name,firstSeed=seed,count=1)
            verified=[]
            for execution in ('first','duplicate'):
                unit=output/execution/arm['name'];unit.parent.mkdir(exist_ok=True)
                if unit.exists():raise FileExistsError('Fresh pilot required; partial evidence retained: '+str(unit))
                command=['java','-Xmx512m','-cp',str(output/'classes')+':'+str(output/'lib/*'),
                         'io.github.unofficialret3.cssim.batch.Gate4SweepBatch',str(unit),str(seed),'1',
                         'data/match-pools/active-v1.json',str(best_of),map_name,skill,str(value),'TEAM']
                subprocess.run(command,cwd=ROOT,check=True,capture_output=True,text=True)
                facts=UNITS.check_unit(unit,arm,0,'data/match-pools/active-v1.json')
                facts['normalizedEventSha256']=normalized_event_hash(unit/'series-0001/events.jsonl.gz')
                policy=json.loads((unit/'series-0001/replay.json').read_text())['pressurePolicy']
                marker='gate4-fixed-importance-'+mode+';fixedImportance='+('0' if mode=='LOW' else '43/60')
                if marker not in policy:raise ValueError('Canonical replay lacks reviewed numeric pressure clamp')
                verified.append(facts);prepare(mode,worktree,output,mechanism)
            validate_duplicate(verified[0],verified[1])
            records.append(dict(mode=mode,arm=arm,executions=verified))
            print('PRESSURE_PILOT_VERIFIED',mode,arm['name'],flush=True)
    (output/'pilot-report.json').write_text(json.dumps(dict(pilot=True,excludedFromEstimation=True,units=records),sort_keys=True,indent=2)+'\n')


def main():
    parser=argparse.ArgumentParser(description=__doc__);parser.add_argument('mechanism',type=Path);parser.add_argument('output',type=Path)
    args=parser.parse_args();mechanism=json.loads(args.mechanism.read_text())
    if mechanism.get('productionCompatible') or mechanism.get('unclassifiedFailures')!=0:
        raise ValueError('Reviewed diagnostic-only failure classification required')
    with ThreadPoolExecutor(max_workers=2) as pool:
        list(pool.map(lambda mode:pilot(mode,Path(mechanism['modes'][mode]['worktree']),args.output.resolve()/mode,mechanism),('LOW','HIGH')))


if __name__=='__main__':main()
