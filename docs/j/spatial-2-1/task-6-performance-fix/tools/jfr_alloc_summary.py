import re,collections,sys
txt=open(sys.argv[1]).read()
anchor=sys.argv[2] if len(sys.argv)>2 else 'MatchInputs.load'
evs=txt.split("jdk.ObjectAllocationSample {")
by=collections.Counter(); cls=collections.Counter(); leaf=collections.Counter(); tot=0
for e in evs[1:]:
    m=re.search(r'weight = ([\d.,]+) (\w+)',e)
    w=float(m.group(1).replace('.','').replace(',','.'))*{'bytes':1,'kB':1024,'MB':1048576,'GB':1<<30}[m.group(2)]
    tot+=w
    cls[re.search(r'objectClass = (\S+)',e).group(1)]+=w
    frames=re.findall(r'^\s+([\w.$<>]+)\(.*?line: (\d+)',e,re.M)
    names=[f for f,_ in frames]
    idx=[i for i,f in enumerate(names) if anchor in f]
    top=f"{frames[idx[0]-1][0]}:{frames[idx[0]-1][1]}" if idx and idx[0]>0 else '(outside '+anchor+')'
    by[top]+=w
    cs=[f"{f}:{l}" for f,l in frames if 'cssim' in f]
    leaf[cs[0] if cs else (names[0] if names else '?')]+=w
print(f"total sampled {tot/1048576:.1f} MiB")
print("-- by direct callee of",anchor)
for k,v in by.most_common(15): print(f"{v/1048576:8.1f} {k}")
print("-- by innermost project frame")
for k,v in leaf.most_common(15): print(f"{v/1048576:8.1f} {k}")
print("-- by class")
for k,v in cls.most_common(10): print(f"{v/1048576:8.1f} {k}")
