"""Group jdk.OldObjectSample events (objects that were still in the heap - live, or promoted and
not yet collected - when the recording ended) by allocating project frames and class.
Usage: python3 jfr_old_objects.py REC.jfr [N] [DEPTH]"""
import json, subprocess, sys, collections
rec = sys.argv[1]; n = int(sys.argv[2]) if len(sys.argv) > 2 else 40; depth = int(sys.argv[3]) if len(sys.argv) > 3 else 2
out = subprocess.run(['jfr', 'print', '--json', '--stack-depth', '64', '--events', 'jdk.OldObjectSample', rec],
                     capture_output=True, text=True, check=True).stdout
evs = json.loads(out)['recording']['events']
by = collections.Counter(); top = collections.Counter()
for e in evs:
    fr = [(f['method']['type']['name'].split('/')[-1] + '.' + f['method']['name'], f.get('lineNumber'))
          for f in (e['values'].get('stackTrace') or {}).get('frames', [])]
    p = [f"{a}:{b}" for a, b in fr if 'cssim' in str(e) and not a.startswith(('ArrayList', 'LinkedHash', 'HashMap', 'Arrays', 'Double', 'Integer'))]
    proj = [f"{a}:{b}" for a, b in fr]
    projonly = [x for x in proj if any(x.startswith(c) for c in PROJ)] if False else None
    t = (e['values'].get('object') or {}).get('type', {}).get('name', '?').split('/')[-1]
    frames = [f for f in fr]
    # project frames only (engine/batch classes have no java/ jdk/ prefix in the full name)
    full = [(f['method']['type']['name'], f.get('lineNumber'), f['method']['name'])
            for f in (e['values'].get('stackTrace') or {}).get('frames', [])]
    pj = [f"{nm.split('/')[-1]}.{m}:{ln}" for nm, ln, m in full if 'cssim' in nm]
    key = ' < '.join(pj[:depth]) if pj else '(no project frame)'
    by[(key, t)] += 1
    # outermost engine "phase" frame for coarse attribution
    phase = next((x for x in pj if any(s in x for s in ('MatchInputs.load', 'resolveObjectives', 'SpatialAtlasRepository.resolve'))), None)
    top[phase or (pj[-4] if len(pj) >= 4 else key)] += 1
print(f'{len(evs)} old-object samples')
for (k, t), v in by.most_common(n): print(f'{v:5d}  {t:40s} {k}')
