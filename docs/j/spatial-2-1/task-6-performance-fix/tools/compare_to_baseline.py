import json,sys,statistics as st,re
base=json.load(open('docs/j/spatial-2-1/baseline/measurements.json'))
cur=json.load(open(sys.argv[1]+'/measurements.json'))
def med(rows,f,k): 
    r=[x for x in rows if x['fixture']==f]; return st.median(x[k]/x['ticks'] for x in r), r[0]['ticks'], r[0]['rounds'], max(x['heapPoolPeakBytes'] for x in r)
fx=[]; [fx.append(r['fixture']) for r in cur if r['fixture'] not in fx]
print("fixture ticks(b/c) rounds(b/c) cpu/tick us(b/c) ratio wall/tick us(b/c) ratio heapPeakMiB")
for f in fx:
    bc,bt,br,_=med(base,f,'cpuNanos'); cc,ct,cr,hp=med(cur,f,'cpuNanos')
    bw,*_=med(base,f,'wallNanos'); cw,*_=med(cur,f,'wallNanos')
    print(f"{f} {bt}/{ct} {br}/{cr} {bc/1e3:.1f}/{cc/1e3:.1f} {cc/bc:.2f} {bw/1e3:.1f}/{cw/1e3:.1f} {cw/bw:.2f} {hp/1048576:.0f}")
if len(sys.argv)>2:
    t=open(sys.argv[2]).read(); rss=int(re.search(r'(\d+)\s+maximum resident',t).group(1))
    print(f"peak RSS {rss} ({rss/1048576:.1f} MiB) delta vs baseline 321552384: {(rss-321552384)/1048576:+.1f} MiB")
p=json.load(open(sys.argv[1]+'/protocol.json')); print("cold load cpu ms",p['coldLoadCpuNanos']//10**6,"wall ms",p['coldLoadWallNanos']//10**6)
