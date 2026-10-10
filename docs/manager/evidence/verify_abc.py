from pathlib import Path
import hashlib,json,math,sys

# Compare two independently produced active-pool months; timing is diagnostic.
if len(sys.argv)!=4:
 raise SystemExit("Usage: python3 verify_abc.py RUN_1 RUN_2 OUTPUT_JSON")
first=Path(sys.argv[1]);second=Path(sys.argv[2]);output=Path(sys.argv[3])
s=json.loads((first/'summary.json').read_text())
assert len(s['world']['clubs'])==8 and len(s['world']['players'])==40
assert len(s['series'])==len(s['rankingHistory'])==28
assert s['phase']=='SEASON_FINISHED'
ratings={c['id']:1000 for c in s['world']['clubs']}
ownership={p:c['id'] for c in s['world']['clubs'] for p in c['roster']}
assert len(ownership)==40
seen=[]
major_snapshot=None
for n,(result,event) in enumerate(zip(s['series'],s['rankingHistory']),1):
 assert result['fixture']==event['fixture'] and result['winner']==event['winner']
 assert len(result['players'])==10 and len({p['careerId'] for p in result['players']})==10
 team_a={ownership[p['careerId']] for p in result['players'] if p['localTeam']=='manager_a'}
 team_b={ownership[p['careerId']] for p in result['players'] if p['localTeam']=='manager_b'}
 assert len(team_a)==len(team_b)==1 and team_a!=team_b
 a,b=next(iter(team_a)),next(iter(team_b))
 assert result['teamAClub']==a and result['teamBClub']==b
 exported=json.loads((first/'series'/result['fixture']/'result.json').read_text())
 assert exported==result
 winner=a if result['scoreA']>result['scoreB'] else b
 assert max(result['scoreA'],result['scoreB'])==2 and min(result['scoreA'],result['scoreB'])<2
 assert winner==result['winner'] and event['loser']==(b if winner==a else a)
 expected=1/(1+10**((ratings[event['loser']]-ratings[winner])/400))
 delta=math.floor(24*(1-expected)+.5)
 assert delta==event['delta']
 ratings[winner]+=delta;ratings[event['loser']]-=delta
 seen.append(event['fixture'])
 if n==21:major_snapshot=sorted(ratings,key=lambda c:(-ratings[c],c))
 assert len(result['eventHash'])==64
 replay=json.loads((first/result['replay']).read_text());assert replay['finalEventHash']==result['eventHash']
assert len(set(seen))==28
assert sum(ratings.values())==8000
assert s['ranking']==[{'club':c,'rating':ratings[c]} for c in sorted(ratings,key=lambda c:(-ratings[c],c))]
assert s['tournaments'][3]['seeding']==major_snapshot
pairs=[(0,7),(3,4),(1,6),(2,5)]
for q,(a,b) in zip(s['tournaments'][3]['fixtures'][:4],pairs):
 assert (q['clubA'],q['clubB'])==(major_snapshot[a],major_snapshot[b])
for tournament in s['tournaments']:
 assert len(tournament['fixtures'])==7 and len(set(tournament['seeding']))==8
 for i,fixture in enumerate(tournament['fixtures']):
  assert fixture['winner'] in [fixture['clubA'],fixture['clubB']]
  if i<6:
   parent=tournament['fixtures'][4+i//2 if i<4 else 6]
   assert parent['clubA' if i%2==0 else 'clubB']==fixture['winner']
 assert tournament['champion']==tournament['fixtures'][6]['winner']
assert second.exists(),'Second run has not finished'
comparisons={}
for path in sorted(first.rglob('*')):
 if path.is_file() and path.name!='timing.json':
  rel=path.relative_to(first);other=second/rel
  assert other.exists() and path.read_bytes()==other.read_bytes(),str(rel)
  comparisons[str(rel)]=hashlib.sha256(path.read_bytes()).hexdigest()
assert {str(p.relative_to(first)) for p in first.rglob('*') if p.is_file()}=={str(p.relative_to(second)) for p in second.rglob('*') if p.is_file()}
replay=json.loads((first/s['series'][0]['replay']).read_text())
identities={k:v for k,v in replay.items() if 'Revision' in k or 'Hash' in k}
identities['mapPool']=replay['setup']['mapPool']
result={'worldSeed':s['worldSeed'],'rules':s['rules'],'contentIdentities':identities,'finalRanking':s['ranking'],'champions':[t['champion'] for t in s['tournaments']],'independentRankingBracketOwnershipVerification':'PASS','byteIdenticalFiles':len(comparisons),'sha256':comparisons,'run1Timing':json.loads((first/'timing.json').read_text()),'run2Timing':json.loads((second/'timing.json').read_text())}
output.write_text(json.dumps(result,indent=2)+'\n')
print('PASS: independent ranking, bracket, career ownership and Major-after-21 verification; byte-identical canonical files:',len(comparisons))
