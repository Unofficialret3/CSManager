"""Summarise jdk.ObjectAllocationSample / jdk.OldObjectSample from a JFR recording.

Usage: python3 jfr_sim_alloc.py REC.jfr [N]
Prints sampled allocation weight by innermost project frame, by project method (any
depth, inclusive), by class, and old-object samples by allocating project frame.
"""
import json, subprocess, sys, collections
rec = sys.argv[1]; n = int(sys.argv[2]) if len(sys.argv) > 2 else 25
MIB = 1048576
def events(name):
    out = subprocess.run(['jfr', 'print', '--json', '--stack-depth', '64', '--events', name, rec],
                         capture_output=True, text=True, check=True).stdout
    return json.loads(out)['recording']['events']
def frames(e):
    st = e['values'].get('stackTrace') or {}
    return [(f['method']['type']['name'] + '.' + f['method']['name'], f.get('lineNumber')) for f in st.get('frames', [])]
def proj(fr):
    return [f for f in fr if 'cssim' in f[0]]
alloc = events('jdk.ObjectAllocationSample')
tot = 0; leaf = collections.Counter(); incl = collections.Counter(); cls = collections.Counter(); leafcls = collections.Counter()
for e in alloc:
    w = e['values']['weight']; tot += w
    fr = frames(e); p = proj(fr)
    c = e['values']['objectClass']['name']
    cls[c] += w
    k = f"{p[0][0].split('.')[-2]}.{p[0][0].split('.')[-1]}:{p[0][1]}" if p else '(no project frame)'
    leaf[k] += w; leafcls[(k, c.split('.')[-1])] += w
    for m in dict.fromkeys(f"{x[0].split('.')[-2]}.{x[0].split('.')[-1]}" for x in p): incl[m] += w
print(f'total sampled allocation weight {tot/MIB:.0f} MiB ({len(alloc)} samples)')
print('-- innermost project frame (MiB, %)')
for k, v in leaf.most_common(n): print(f'{v/MIB:9.0f} {100*v/tot:5.1f}%  {k}')
print('-- inclusive by project method (MiB, %)')
for k, v in incl.most_common(n): print(f'{v/MIB:9.0f} {100*v/tot:5.1f}%  {k}')
print('-- by class')
for k, v in cls.most_common(15): print(f'{v/MIB:9.0f} {100*v/tot:5.1f}%  {k}')
print('-- innermost project frame x class')
for k, v in leafcls.most_common(n): print(f'{v/MIB:9.0f} {100*v/tot:5.1f}%  {k[0]}  {k[1]}')
old = events('jdk.OldObjectSample')
oc = collections.Counter()
for e in old:
    p = proj(frames(e))
    obj = e['values'].get('object') or {}
    t = (obj.get('type') or {}).get('name', '?')
    oc[(f"{p[0][0].split('.')[-2]}.{p[0][0].split('.')[-1]}:{p[0][1]}" if p else '(none)', t.split('.')[-1])] += 1
print(f'-- old-object samples ({len(old)}) by allocating project frame, class')
for k, v in oc.most_common(n): print(f'{v:5d}  {k[0]}  {k[1]}')
