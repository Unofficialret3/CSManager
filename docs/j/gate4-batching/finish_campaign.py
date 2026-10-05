"""Complete population reductions and descriptive traces after their full captures."""
import argparse
import datetime
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
import time
ROOT=Path(__file__).resolve().parents[3]

def ready(root, arms):
    """Require released capture ownership and exactly the predeclared record paths."""
    expected={root/a['name']/f'verified-{i+1:04d}.json' for a in arms for i in range(a['count'])}
    return not (root/'owner.lock').exists() and set(root.glob('*/verified-*.json'))==expected

def alive(pid):
    """Permission denial is not evidence of owner death."""
    try:os.kill(pid,0);return True
    except ProcessLookupError:return False
    except PermissionError:return True

def needs_wait(root, arms):
    """Recheck inventory when capture releases ownership during this observation."""
    if ready(root,arms):return False
    try:pid=int((root/'owner.lock').read_text().strip())
    except FileNotFoundError:
        if ready(root,arms):return False
        raise RuntimeError('Capture ended without complete inventory; retained evidence requires audit')
    if not alive(pid):
        if ready(root,arms):return False
        raise RuntimeError('Capture owner died; retained evidence requires audit')
    return True


def main():
    """Pin analysis sources, wait for full capture, then run each required stage once."""
    parser=argparse.ArgumentParser(description=__doc__);parser.add_argument('mode',choices=('style','attribute'))
    args=parser.parse_args();style=args.mode=='style'
    root=ROOT/('generated/gate4-style' if style else 'generated/gate4-attribute-coarse')
    manifest=ROOT/('docs/j/gate4-style/campaign.json' if style else 'docs/j/gate4-batching/attribute-campaign.json')
    plan=json.loads(manifest.read_text());output=ROOT/f'generated/gate4-{args.mode}-completion'
    output.mkdir(exist_ok=True);lock=output/'owner.lock'
    with lock.open('x') as stream:stream.write(str(os.getpid())+'\n')
    stages=[('population',[sys.executable,str(ROOT/('docs/j/gate4-style/report_population.py' if style else 'docs/j/gate4-batching/report_attribute.py')),
        str(root),str(output/'population.json'),'--workers','2'])]
    if style:stages.append(('readable-traces',[sys.executable,str(ROOT/'docs/j/gate4-style/capture_traces.py'),str(root),
        str(ROOT/'generated/gate4-style-readable-v2')]))
    files=[Path(__file__),manifest,ROOT/'docs/j/gate4-pressure/reduce_core.py']
    files += [ROOT/'docs/j/gate4-c1/gate4_pair_core.py'] if style else [ROOT/'docs/j/gate4-batching/coarse_reduce.py']
    files += [Path(command[1]) for _,command in stages]
    if style:files += [ROOT/'docs/j/gate4-style'/p for p in ('trace_join.py','trace_validation.py','trace_pilot.py','trace-selection.json','Gate4StyleTrace.java')]
    pins={str(p):hashlib.sha256(p.read_bytes()).hexdigest() for p in files}
    state=dict(mode=args.mode,status='WAITING_FOR_COMPLETE_CAPTURE',sourceSha256=pins,stages=[])
    def update(status):
        state.update(status=status,updatedUtc=datetime.datetime.now(datetime.timezone.utc).isoformat())
        temp=output/'state.pending';temp.write_text(json.dumps(state,sort_keys=True,indent=2)+'\n');temp.replace(output/'state.json')
        print('COMPLETION_STAGE',args.mode,status,flush=True)
    def check_sources():
        if any(hashlib.sha256(Path(p).read_bytes()).hexdigest()!=v for p,v in pins.items()):raise ValueError('Completion analysis source drift')
    try:
        update(state['status'])
        while needs_wait(root,plan['arms']):
            check_sources();time.sleep(30)
        for name,command in stages:
            check_sources();update('RUNNING_'+name.upper())
            with (output/(name+'.log')).open('x') as log:subprocess.run(command,cwd=ROOT,stdout=log,stderr=subprocess.STDOUT,check=True)
            state['stages'].append(dict(name=name,completed=True))
        check_sources();update('COMPLETE')
    except BaseException as error:
        state['error']=str(error);update('FAILED_RETAINED_FOR_AUDIT');raise
    finally:lock.unlink()

if __name__=='__main__':main()
