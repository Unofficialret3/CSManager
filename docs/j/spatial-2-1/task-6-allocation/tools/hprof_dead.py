"""Attribute unreachable heap (dumped with `jcmd GC.heap_dump -all`) to 'dead roots'.

Reachable = transitively referenced from GC-root records or class statics. Dead = the rest.
A dead root is a dead object not referenced by any other dead object; every dead object is
attributed (BFS, first come) to one dead root, and dead bytes are summed per root class and
per root-class -> referencing-field path of first child. Sizes are approximate (16-byte
headers, 4-byte compressed references). Usage: hprof_dead.py DUMP [N] [SKIPCLASS...]
"""
import struct, sys, collections, mmap
path = sys.argv[1]; N = int(sys.argv[2]) if len(sys.argv) > 2 else 40; skip = set(sys.argv[3:])
f = open(path, 'rb'); m = mmap.mmap(f.fileno(), 0, access=mmap.ACCESS_READ)
p = m.find(b'\0') + 1; idsz = struct.unpack_from('>I', m, p)[0]; p += 12
assert idsz == 8
ID = struct.Struct('>Q'); U4 = struct.Struct('>I'); U2 = struct.Struct('>H')
TS = {2: 8, 4: 1, 5: 2, 6: 4, 7: 8, 8: 1, 9: 2, 10: 4, 11: 8}
PRIM = {4: 'boolean', 5: 'char', 6: 'float', 7: 'double', 8: 'byte', 9: 'short', 10: 'int', 11: 'long'}
strings = {}; classname = {}; classes = {}   # class id -> (super, [(nameid,type)])
roots = []; objcls = {}; objsize = {}; objrefs = {}
end = len(m)
while p < end:
    tag = m[p]; ln = U4.unpack_from(m, p + 5)[0]; b = p + 9; p = b + ln
    if tag == 0x01:
        strings[ID.unpack_from(m, b)[0]] = m[b + 8:b + ln].decode('utf-8', 'replace')
    elif tag == 0x02:
        classname[ID.unpack_from(m, b + 4)[0]] = ID.unpack_from(m, b + 16)[0]
    elif tag in (0x0C, 0x1C):
        q = b; e = b + ln
        while q < e:
            st = m[q]; q += 1
            if st == 0xFF or st == 0x05 or st == 0x07: roots.append(ID.unpack_from(m, q)[0]); q += 8
            elif st == 0x01: roots.append(ID.unpack_from(m, q)[0]); q += 16
            elif st in (0x02, 0x03, 0x08): roots.append(ID.unpack_from(m, q)[0]); q += 16
            elif st in (0x04, 0x06): roots.append(ID.unpack_from(m, q)[0]); q += 12
            elif st == 0x20:
                cid = ID.unpack_from(m, q)[0]; sup = ID.unpack_from(m, q + 12)[0]; q += 8 + 4 + 8 * 6 + 4
                cp = U2.unpack_from(m, q)[0]; q += 2
                for _ in range(cp):
                    t = m[q + 2]; q += 3 + TS[t]
                ns = U2.unpack_from(m, q)[0]; q += 2
                statics = []
                for _ in range(ns):
                    t = m[q + 8]
                    if t == 2: statics.append(ID.unpack_from(m, q + 9)[0])
                    q += 9 + TS[t]
                nf = U2.unpack_from(m, q)[0]; q += 2
                fields = []
                for _ in range(nf):
                    fields.append((ID.unpack_from(m, q)[0], m[q + 8])); q += 9
                classes[cid] = (sup, fields)
                roots.extend(x for x in statics if x); roots.append(cid)
            elif st == 0x21:
                oid = ID.unpack_from(m, q)[0]; cid = ID.unpack_from(m, q + 12)[0]; nb = U4.unpack_from(m, q + 20)[0]
                objcls[oid] = cid; objsize[oid] = 16 + nb; objrefs[oid] = (q + 24, nb); q += 24 + nb
            elif st == 0x22:
                oid = ID.unpack_from(m, q)[0]; n = U4.unpack_from(m, q + 12)[0]; acid = ID.unpack_from(m, q + 16)[0]
                objcls[oid] = ('arr', acid); objsize[oid] = 16 + 4 * n; objrefs[oid] = ('A', q + 24, n); q += 24 + 8 * n
            elif st == 0x23:
                oid = ID.unpack_from(m, q)[0]; n = U4.unpack_from(m, q + 12)[0]; t = m[q + 16]
                objcls[oid] = ('prim', t); objsize[oid] = 16 + TS[t] * n; q += 17 + TS[t] * n
            else:
                raise SystemExit(f'unknown subtag {st:#x}')
def cname(c):
    if isinstance(c, tuple):
        return (PRIM[c[1]] + '[]') if c[0] == 'prim' else strings.get(classname.get(c[1]), '?') + '[]'
    return strings.get(classname.get(c), '?').split('/')[-1]
layout = {}
def fields_of(cid):
    if cid in layout: return layout[cid]
    out = []; c = cid
    while c and c in classes:
        sup, fl = classes[c]; out.extend(fl); c = sup
    layout[cid] = out; return out
def refs(o):
    r = objrefs.get(o)
    if r is None: return []
    if r[0] == 'A':
        _, q, n = r
        return [x for x in (ID.unpack_from(m, q + 8 * i)[0] for i in range(n)) if x]
    q, nb = r; out = []
    for name, t in fields_of(objcls[o]):
        if t == 2:
            x = ID.unpack_from(m, q)[0]
            if x: out.append((x, strings.get(name, '?')))
        q += TS[t]
    return [x for x, _ in out]
def named_refs(o):
    r = objrefs.get(o)
    if r is None or r[0] == 'A': return [(x, '[]') for x in refs(o)]
    q, nb = r; out = []
    for name, t in fields_of(objcls[o]):
        if t == 2:
            x = ID.unpack_from(m, q)[0]
            if x: out.append((x, strings.get(name, '?')))
        q += TS[t]
    return out
live = set(); stack = [r for r in roots if r in objcls]
while stack:
    o = stack.pop()
    if o in live: continue
    live.add(o); stack.extend(x for x in refs(o) if x in objcls and x not in live)
dead = [o for o in objcls if o not in live and cname(objcls[o]) not in skip]
deadset = set(dead); indeg = collections.Counter()
for o in dead:
    for x in refs(o):
        if x in deadset: indeg[x] += 1
droots = [o for o in dead if indeg[o] == 0]
owner = {}
for r in droots:
    st = [r]
    while st:
        o = st.pop()
        if o in owner: continue
        owner[o] = r; st.extend(x for x in refs(o) if x in deadset and x not in owner)
by = collections.Counter(); cnt = collections.Counter(); comp = collections.defaultdict(collections.Counter)
for o in dead:
    r = owner.get(o)
    if r is None: continue  # dead cycles without a root: rare, ignored
    k = cname(objcls[r]); by[k] += objsize[o]; comp[k][cname(objcls[o])] += objsize[o]
for r in droots: cnt[cname(objcls[r])] += 1
tot = sum(objsize[o] for o in dead); lv = sum(objsize[o] for o in live)
print(f'live {lv/1048576:.1f} MiB, dead {tot/1048576:.1f} MiB (skipping {sorted(skip)}), dead roots {len(droots)}')
for k, v in by.most_common(N):
    top = ', '.join(f'{c} {s/1048576:.2f}' for c, s in comp[k].most_common(4))
    print(f'{v/1048576:8.2f} MiB  roots={cnt[k]:6d}  {k}   [{top}]')
if '--paths' in skip: pass

# ---- detail: classes owned by dead roots of a chosen class, and shortest field path to a target class
import os
detail = os.environ.get('DETAIL_ROOT'); target = os.environ.get('DETAIL_TARGET')
if detail:
    c = collections.Counter(); s = collections.Counter()
    for o in dead:
        r = owner.get(o)
        if r is not None and cname(objcls[r]) == detail: c[cname(objcls[o])] += 1; s[cname(objcls[o])] += objsize[o]
    print(f'-- dead objects owned by {detail} roots (count, MiB)')
    for k, v in s.most_common(30): print(f'{c[k]:9d} {v/1048576:8.2f}  {k}')
    if target:
        r0 = next(r for r in droots if cname(objcls[r]) == detail)
        prev = {r0: None}; q = collections.deque([r0]); hit = None
        while q:
            o = q.popleft()
            if cname(objcls[o]) == target: hit = o; break
            for x, nm in named_refs(o):
                if x in deadset and x not in prev: prev[x] = (o, nm); q.append(x)
        path = []
        while hit is not None and prev[hit] is not None:
            o, nm = prev[hit]; path.append(f'{cname(objcls[o])}.{nm}'); hit = o
        print('path:', ' -> '.join(reversed(path)), '->', target)

# ---- per-field retained dead bytes for instances of given classes (env FIELDS_OF=Cls1,Cls2)
fo = os.environ.get('FIELDS_OF')
if fo:
    want = set(fo.split(','))
    acc = collections.Counter(); seen = set()
    for o in dead:
        k = cname(objcls[o])
        if k not in want: continue
        for x, nm in named_refs(o):
            if x not in deadset or x in seen: continue
            st = [x]; tot = 0
            while st:
                y = st.pop()
                if y in seen or y not in deadset: continue
                seen.add(y); tot += objsize[y]
                # do not descend into other owners' structural roots
                st.extend(z for z in refs(y) if z in deadset and z not in seen and cname(objcls[z]) not in want)
            acc[f'{k}.{nm}'] += tot
    print(f'-- dead bytes retained per field of {sorted(want)} (first-come, MiB)')
    for key, v in acc.most_common(40): print(f'{v/1048576:8.2f}  {key}')
