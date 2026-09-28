"""Task 6 allocation-reduction comparison (frozen spatial §2.1 protocol).

Usage (repository root): python3 docs/j/spatial-2-1/task-6-allocation/perf/compare.py
Per fixture, pools every measured repeat of every run of a code state and takes the median
CPU/tick and wall/tick; ratios are final / reference. Footprint and max RSS come from each
run's `/usr/bin/time -l` log. Budget metric: median peak footprint over runs, at most the
pooled baseline median + 128 MiB (DECISIONS.md 2026-09-28; the pooled 7-run baseline of
47c89c7 is the owner-chosen reference). Max RSS is reported alongside, never hidden.
"""
import json, re, statistics as st, pathlib

ROOT = pathlib.Path('docs/j/spatial-2-1')
FIX = ROOT / 'task-6-performance-fix'
PREV = ROOT / 'task-6-final/perf'
HERE = ROOT / 'task-6-allocation/perf'
MIB = 1048576
BUDGET = 128.0

RUNS = {
    'pooled-baseline-47c89c7 (7 runs, earlier sessions)':
        [FIX / f'rebaseline-47c89c7-run{i}' for i in range(1, 5)] + [PREV / f'control-47c89c7-run{i}' for i in range(1, 4)],
    'control-47c89c7 (this session)': [HERE / f'control-47c89c7-run{i}' for i in range(1, 4)],
    'previous-final-89799d9': [PREV / f'final-89799d9-run{i}' for i in range(1, 4)],
    'final-2c3dff0': [HERE / f'final-2c3dff0-run{i}' for i in range(1, 4)],
}

def time_log(run_dir):
    return run_dir.parent / f'{run_dir.name}-time.log'

def rows(state):
    out = []
    for d in RUNS[state]:
        out += json.loads((d / 'measurements.json').read_text())
    return out

def per_fixture(state):
    r = rows(state); res = {}
    for f in dict.fromkeys(x['fixture'] for x in r):
        xs = [x for x in r if x['fixture'] == f]
        res[f] = dict(cpu=st.median(x['cpuNanos'] / x['ticks'] for x in xs),
                      wall=st.median(x['wallNanos'] / x['ticks'] for x in xs),
                      ticks=sorted({x['ticks'] for x in xs}), rounds=sorted({x['rounds'] for x in xs}),
                      hashes=sorted({x['eventHash'] for x in xs}),
                      heap=max(x['heapPoolPeakBytes'] for x in xs),
                      completed=all(x['completed'] for x in xs))
    return res

def mem(state):
    fp, rss = [], []
    for d in RUNS[state]:
        text = time_log(d).read_text()
        rss.append(int(re.search(r'(\d+)\s+maximum resident', text).group(1)) / MIB)
        fp.append(int(re.search(r'(\d+)\s+peak memory footprint', text).group(1)) / MIB)
    return fp, rss

final = per_fixture('final-2c3dff0')
for ref in ['pooled-baseline-47c89c7 (7 runs, earlier sessions)', 'control-47c89c7 (this session)', 'previous-final-89799d9']:
    base = per_fixture(ref)
    print(f'\n## final-2c3dff0 vs {ref}')
    print('fixture      ticks(ref/final)  cpu/tick us ref->final  ratio  wall/tick us ref->final  ratio')
    worst = 0
    for f, v in final.items():
        b = base[f]; rc = v['cpu'] / b['cpu']; rw = v['wall'] / b['wall']; worst = max(worst, rc, rw)
        print(f"{f:12} {b['ticks'][0]:>6}/{v['ticks'][0]:<6}  {b['cpu']/1e3:7.1f} -> {v['cpu']/1e3:7.1f}  {rc:5.2f}  "
              f"{b['wall']/1e3:7.1f} -> {v['wall']/1e3:7.1f}  {rw:5.2f}")
    print(f'worst ratio {worst:.2f} (budget 1.35 per fixture)')

print('\n## event hashes / completion, final-2c3dff0 vs previous-final-89799d9 (behavior neutrality)')
prev = per_fixture('previous-final-89799d9')
allsame = True
for f, v in final.items():
    same = v['hashes'] == prev[f]['hashes'] and len(v['hashes']) == 1
    allsame &= same and v['completed'] and v['rounds'] == prev[f]['rounds'] and v['ticks'] == prev[f]['ticks']
    print(f"{f:12} final={v['hashes'][0][:12]} rounds={v['rounds']} ticks={v['ticks']} completed={v['completed']} "
          f"identical-to-89799d9={same}")
print(f'all 8 fixtures identical (hash, ticks, rounds, completed): {allsame}')

print('\n## Java heap-pool peak (max heapPoolPeakBytes over each run, MiB)')
for s in RUNS:
    peaks = [max(x['heapPoolPeakBytes'] for x in json.loads((d / 'measurements.json').read_text())) / MIB for d in RUNS[s]]
    print(f"{s:52} {['%.1f' % p for p in peaks]}")

print('\n## memory (MiB)')
for s in RUNS:
    fp, rss = mem(s)
    print(f"{s:52} footprint={['%.1f' % x for x in fp]} median={st.median(fp):.1f}  "
          f"maxRSS={['%.1f' % x for x in rss]} median={st.median(rss):.1f}")
pooled_fp, pooled_rss = mem('pooled-baseline-47c89c7 (7 runs, earlier sessions)')
ctrl_fp, ctrl_rss = mem('control-47c89c7 (this session)')
ffp, frss = mem('final-2c3dff0')
pb = st.median(pooled_fp); cb = st.median(ctrl_fp); fm = st.median(ffp)
print(f'\nfootprint (budget metric) vs pooled baseline median {pb:.1f}: final median {fm:.1f} = {fm - pb:+.1f} MiB '
      f'(budget +{BUDGET:.0f}, limit {pb + BUDGET:.1f}) -> {"PASS" if fm - pb <= BUDGET else "FAIL"}, margin {BUDGET - (fm - pb):.1f} MiB')
print('  per-run deltas vs pooled: ' + ', '.join(f'{x - pb:+.1f}' for x in ffp))
cp = st.median(pooled_fp + ctrl_fp)
print(f'footprint vs this session control median {cb:.1f}: {fm - cb:+.1f} MiB (per-run: ' + ', '.join(f'{x - cb:+.1f}' for x in ffp) + ')')
print(f'footprint vs pooled 10-run baseline (7 earlier + 3 this session) median {cp:.1f}: {fm - cp:+.1f} MiB')
print(f'max RSS (reported, not the operative metric): final median {st.median(frss):.1f}, pooled baseline median '
      f'{st.median(pooled_rss):.1f} ({st.median(frss) - st.median(pooled_rss):+.1f}), this session control median '
      f'{st.median(ctrl_rss):.1f} ({st.median(frss) - st.median(ctrl_rss):+.1f})')
for d in RUNS['final-2c3dff0']:
    p = json.loads((d / 'protocol.json').read_text())
    print(f"{d.name}: cold load cpu {p['coldLoadCpuNanos']//10**6} ms, wall {p['coldLoadWallNanos']//10**6} ms, "
          f"java {p['java']}, jvm {p['jvmArguments']}")
