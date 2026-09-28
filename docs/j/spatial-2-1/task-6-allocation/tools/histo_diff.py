"""dead-by-class = (-all histogram) - (live histogram); usage: histo_diff.py DIR [N]"""
import sys, re
def load(p):
    r = {}
    for line in open(p):
        m = re.match(r'\s*\d+:\s+(\d+)\s+(\d+)\s+(\S+)', line)
        if m: r[m.group(3)] = (int(m.group(1)), int(m.group(2)))
    return r
d = sys.argv[1]; n = int(sys.argv[2]) if len(sys.argv) > 2 else 25
a, l = load(d + '/all.txt'), load(d + '/live.txt')
dead = {k: (v[0] - l.get(k, (0, 0))[0], v[1] - l.get(k, (0, 0))[1]) for k, v in a.items()}
tot = sum(v[1] for v in dead.values()); lt = sum(v[1] for v in l.values())
print(f'dead total {tot/1048576:.1f} MiB, live total {lt/1048576:.1f} MiB')
for k, v in sorted(dead.items(), key=lambda kv: -kv[1][1])[:n]:
    print(f'{v[1]/1048576:8.2f} MiB {v[0]:9d}  {k}')
