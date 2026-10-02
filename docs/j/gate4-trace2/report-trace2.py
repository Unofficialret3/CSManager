"""Reconcile every fresh paired trace-2 diagnostic unit before outcome interpretation."""
import argparse
import hashlib
import importlib.util
import json
from pathlib import Path
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0,str(ROOT)); sys.path.insert(0,str(ROOT/'docs/j/gate4-c2'))
sys.path.insert(0,str(ROOT/'docs/j/gate4-c1'))
from trace2_metrics import measure_series
from gate4_pair_core import paired_rate_delta
from tools.refstats.gate4_control import validate_manifest
SPEC = importlib.util.spec_from_file_location('gate4_complete_arm',ROOT/'docs/j/gate4-c2/run-c2-target.py')
PRODUCER = importlib.util.module_from_spec(SPEC); SPEC.loader.exec_module(PRODUCER)
CORE = 'engine/src/main/java/io/github/unofficialret3/cssim/engine/core/GeometryFacingPlanner.java'
CLASS = 'io/github/unofficialret3/cssim/engine/core/GeometryFacingPlanner.class'


def sha(path):
    """Hash exact retained bytes."""
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def validate_inputs(baseline, ablation, arm, pool, mechanism):
    """Require the reviewed one-source/one-class diagnostic and identical other inputs."""
    old = json.loads((baseline/'manifest.json').read_text())
    new = json.loads((ablation/'manifest.json').read_text())
    for key in ('protocol','java','contentSha256'):
        if old[key] != new[key]:raise ValueError('Trace-2 paired input mismatch: '+key)
    expected = dict(series=arm['count'],firstSeed=arm['firstSeed'],bestOf=1,
                    forceMap=arm['forceMap'],pool=pool)
    if any(old['protocol'].get(k)!=v for k,v in expected.items()):raise ValueError('Trace-2 undeclared protocol')
    if set(old['sourceSha256']) != set(new['sourceSha256']) or \
            {p for p in old['sourceSha256'] if old['sourceSha256'][p]!=new['sourceSha256'][p]} != {CORE}:
        raise ValueError('Trace-2 undeclared production/analysis source change')
    if old['sourceSha256'][CORE] != mechanism['coreSourceSha256']['baseline'] or \
            new['sourceSha256'][CORE] != mechanism['coreSourceSha256']['ablation']:
        raise ValueError('Trace-2 source differs from reviewed mechanism')
    if set(old['jars']) != set(new['jars']) or set(old['jars']) != set(mechanism['runtimeDelta']):
        raise ValueError('Trace-2 runtime jar set mismatch')
    changed=[]
    for name, expected_delta in mechanism['runtimeDelta'].items():
        a,b=baseline/'lib'/name,ablation/'lib'/name
        if sha(a)!=old['jars'][name] or sha(b)!=new['jars'][name] or \
                sha(a)!=expected_delta['baselineJarSha256'] or sha(b)!=expected_delta['candidateJarSha256']:
            raise ValueError('Trace-2 executable fingerprint mismatch')
        with zipfile.ZipFile(a) as left,zipfile.ZipFile(b) as right:
            before={n:left.read(n) for n in left.namelist() if n.endswith(('.class','.json'))}
            after={n:right.read(n) for n in right.namelist() if n.endswith(('.class','.json'))}
        if before.keys()!=after.keys():raise ValueError('Trace-2 executable class/content inventory mismatch')
        delta=[n for n in sorted(before) if before[n]!=after[n]]
        if delta!=expected_delta['changedClassOrJsonEntries']:raise ValueError('Trace-2 undeclared class delta')
        changed+=delta
    if changed!=[CLASS]:raise ValueError('Trace-2 expected exactly one facing planner class change')
    return old,new


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('manifest',type=Path); parser.add_argument('baseline',type=Path)
    parser.add_argument('ablation',type=Path); parser.add_argument('output',type=Path)
    parser.add_argument('--mechanism',type=Path,required=True)
    parser.add_argument('--pilot',action='store_true')
    args=parser.parse_args()
    if args.output.exists():raise FileExistsError(args.output)
    manifest=json.loads(args.manifest.read_text()); arms=validate_manifest(manifest)
    expected_maps={'Map1','Map6'}
    if len(arms)!=2 or {a['forceMap'] for a in arms}!=expected_maps or \
            any(a['bestOf']!=1 or a['count']!=(1 if args.pilot else 500) for a in arms):
        raise ValueError('Trace-2 diagnostic inventory/budget mismatch')
    mechanism=json.loads(args.mechanism.read_text())
    if not args.pilot and sha(args.manifest)!=mechanism['campaignSha256']:
        raise ValueError('Trace-2 full campaign differs from reviewed declaration')
    if mechanism['validation']['unexpectedFailures']!=0 or mechanism['validation']['productionCompatible']:
        raise ValueError('Trace-2 diagnostic compatibility declaration mismatch')
    sources=[Path(__file__),Path(__file__).with_name('trace2_metrics.py'),
             ROOT/'docs/j/gate4-c2/run-c2-target.py', ROOT/'docs/j/gate4-c2/c2_metrics.py',
             ROOT/'docs/j/gate4-c1/gate4_pair_core.py', ROOT/'tools/refstats/full_match.py',
             ROOT/'tools/refstats/gate4_match_metrics.py', args.manifest,args.mechanism]
    sources += sorted((ROOT/'tools/refstats').glob('*.py'))
    frozen={str(p.resolve()):sha(p) for p in sources}
    result=dict(schemaVersion=1,pilot=args.pilot,policyPromoted=False,
                interpretation='Exploratory paired survival sensitivity; pointwise intervals, no held-out verdict',
                manifestSha256=sha(args.manifest),mechanismSha256=sha(args.mechanism),
                sourceSha256=frozen,arms={})
    for arm in arms:
        name=arm['name']; baseline=args.baseline/name;ablation=args.ablation/name
        if not PRODUCER.ready(baseline) or not PRODUCER.ready(ablation):raise ValueError('Both complete verified arms required')
        old,new=validate_inputs(baseline,ablation,arm,manifest['pool'],mechanism)
        before,after=PRODUCER.load_arm(baseline,arm),PRODUCER.load_arm(ablation,arm)
        if [r['seed'] for r in before]!=[r['seed'] for r in after]:raise ValueError('Trace-2 pair identity mismatch')
        paired=[]
        for index,(a,b) in enumerate(zip(before,after),1):
            values=[]
            for directory,record in ((baseline,a),(ablation,b)):
                facts=measure_series(directory/'cohort'/f'series-{index:04d}')
                if facts['totals']['ctSurvival']!=tuple(record['totals']['ctSurvival']):
                    raise ValueError('Trace-2 independent terminal survival mismatch')
                values.append(dict(seed=record['seed'],totals=facts['totals'],inputs=record['inputs']))
            paired.append(values)
        endpoints={k:paired_rate_delta([(a['totals'][k],b['totals'][k]) for a,b in paired])
                   for k in paired[0][0]['totals']}
        result['arms'][name]=dict(pairs=len(paired),endpoints=endpoints,pairedInputs=paired,
                 baselineManifestSha256=sha(baseline/'manifest.json'),ablationManifestSha256=sha(ablation/'manifest.json'),
                 baselineSignaturesSha256=sha(baseline/'cohort/signatures.json'),
                 ablationSignaturesSha256=sha(ablation/'cohort/signatures.json'))
        print('TRACE2_REDUCED',name,arm['count'],flush=True)
    if any(sha(p)!=digest for p,digest in frozen.items()):raise ValueError('Trace-2 analysis/input drift during reduction')
    args.output.parent.mkdir(parents=True,exist_ok=True)
    with args.output.open('x') as stream:stream.write(json.dumps(result,sort_keys=True,indent=2)+'\n')
    print('TRACE2_REPORT_READY',sha(args.output),flush=True)


if __name__=='__main__': main()
