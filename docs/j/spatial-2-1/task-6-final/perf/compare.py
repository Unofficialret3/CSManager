"""Task 6 final performance comparison (frozen spatial §2.1 protocol).

Usage (repository root): python3 docs/j/spatial-2-1/task-6-final/perf/compare.py
Per fixture, pools every measured repeat of every run of a code state and takes the
median CPU/tick and wall/tick; ratios are final / reference. Footprint and max RSS come
from each run's `/usr/bin/time -l` log; the budget metric is the median peak footprint
over runs (DECISIONS.md 2026-09-28), max RSS is reported alongside, never hidden.
"""
import json, re, statistics as st, pathlib

ROOT = pathlib.Path('docs/j/spatial-2-1')
FIX = ROOT / 'task-6-performance-fix'
HERE = ROOT / 'task-6-final/perf'
STATES = {
    'frozen-baseline-9f78e2a': [ROOT / 'baseline'],
    'rebaseline-47c89c7 (4 runs, 2026-09-28 perf fix)': [FIX / f'rebaseline-47c89c7-run{i}' for i in range(1, 5)],
    'control-47c89c7 (same session)': [HERE / f'control-47c89c7-run{i}' for i in range(1, 4)],
    'after-37e9620 (perf-fix commit)': [FIX / f'after-37e9620-run{i}' for i in range(1, 4)],
    'final-89799d9': [HERE / f'final-89799d9-run{i}' for i in range(1, 4)],
}
TIME = {
    'frozen-baseline-9f78e2a': [ROOT / 'baseline-time.log'],
    'rebaseline-47c89c7 (4 runs, 2026-09-28 perf fix)': [FIX / f'rebaseline-47c89c7-run{i}-time.log' for i in range(1, 5)],
    'control-47c89c7 (same session)': [HERE / f'control-47c89c7-run{i}-time.log' for i in range(1, 4)],
    'after-37e9620 (perf-fix commit)': [FIX / f'after-37e9620-run{i}-time.log' for i in range(1, 4)],
    'final-89799d9': [HERE / f'final-89799d9-run{i}-time.log' for i in range(1, 4)],
}
MIB = 1048576

def rows(state):
    out = []
    for d in STATES[state]:
        out += json.loads((d / 'measurements.json').read_text())
    return out

def per_fixture(state):
    r = rows(state); res = {}
    for f in dict.fromkeys(x['fixture'] for x in r):
        xs = [x for x in r if x['fixture'] == f]
        res[f] = dict(cpu=st.median(x['cpuNanos'] / x['ticks'] for x in xs),
                      wall=st.median(x['wallNanos'] / x['ticks'] for x in xs),
                      ticks=sorted({x['ticks'] for x in xs}), rounds=sorted({x['rounds'] for x in xs}),
                      hashes=sorted({x['eventHash'][:12] for x in xs}),
                      completed=all(x['completed'] for x in xs))
    return res

def mem(state):
    fp, rss = [], []
    for t in TIME[state]:
        text = t.read_text()
        rss.append(int(re.search(r'(\d+)\s+maximum resident', text).group(1)) / MIB)
        m = re.search(r'(\d+)\s+peak memory footprint', text)
        if m: fp.append(int(m.group(1)) / MIB)
    return fp, rss

final = per_fixture('final-89799d9')
for ref in ['frozen-baseline-9f78e2a', 'rebaseline-47c89c7 (4 runs, 2026-09-28 perf fix)', 'control-47c89c7 (same session)']:
    base = per_fixture(ref)
    print(f'\n## final-89799d9 vs {ref}')
    print('fixture      ticks(ref/final)  cpu/tick us ref->final  ratio  wall/tick us ref->final  ratio')
    worst = 0
    for f, v in final.items():
        b = base[f]; rc = v['cpu'] / b['cpu']; rw = v['wall'] / b['wall']; worst = max(worst, rc, rw)
        print(f"{f:12} {b['ticks'][0]:>6}/{v['ticks'][0]:<6}  {b['cpu']/1e3:7.1f} -> {v['cpu']/1e3:7.1f}  {rc:5.2f}  "
              f"{b['wall']/1e3:7.1f} -> {v['wall']/1e3:7.1f}  {rw:5.2f}")
    print(f'worst ratio {worst:.2f} (budget 1.35 per fixture)')

print('\n## event hashes / completion, final-89799d9 vs after-37e9620')
after = per_fixture('after-37e9620 (perf-fix commit)')
for f, v in final.items():
    print(f"{f:12} final={v['hashes']} rounds={v['rounds']} completed={v['completed']} same-as-37e9620={v['hashes'] == after[f]['hashes']}")

print('\n## memory (MiB)')
for s in TIME:
    fp, rss = mem(s)
    print(f"{s:50} footprint={['%.1f' % x for x in fp]} median={st.median(fp) if fp else float('nan'):.1f}  "
          f"maxRSS={['%.1f' % x for x in rss]} median={st.median(rss):.1f}")
bfp = st.median(mem('rebaseline-47c89c7 (4 runs, 2026-09-28 perf fix)')[0])
ffp, frss = mem('final-89799d9')
print(f'\nfootprint delta (budget metric): median {st.median(ffp):.1f} - rebaseline median {bfp:.1f} = {st.median(ffp) - bfp:+.1f} MiB (budget +128)')
print('per-run footprint deltas: ' + ', '.join(f'{x - bfp:+.1f}' for x in ffp))
brss = st.median(mem('rebaseline-47c89c7 (4 runs, 2026-09-28 perf fix)')[1])
print(f'max RSS delta (reported, not the operative metric): median {st.median(frss):.1f} - {brss:.1f} = {st.median(frss) - brss:+.1f} MiB')
cfp, crss = mem('control-47c89c7 (same session)')
print(f'same-session control footprint median {st.median(cfp):.1f}: final median delta vs control median {st.median(ffp) - st.median(cfp):+.1f} MiB (per-run: ' + ', '.join(f'{x - st.median(cfp):+.1f}' for x in ffp) + ')')
for d in STATES['final-89799d9']:
    p = json.loads((d / 'protocol.json').read_text())
    print(f"{d.name}: cold load cpu {p['coldLoadCpuNanos']//10**6} ms, wall {p['coldLoadWallNanos']//10**6} ms, jvm {p['jvmArguments']}")
