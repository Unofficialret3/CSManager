"""Reject incomplete or altered readable evidence independently of signatures."""
import copy
import unittest
from trace_validation import validate_rows, validate_selection, pilot_identity

class ValidationTest(unittest.TestCase):
    def fixture(self):
        contexts=[dict(mapIndex=0,roundIndex=i,startTick=i*21,sides=dict(terrorists=dict(value='a'),counterTerrorists=dict(value='b'))) for i in range(2)]
        events=[dict(type='RoundLifecycle',data=dict(context=c,kind='COMPLETED',tickIndex=c['startTick']+21)) for c in contexts]
        replay=dict(setup=dict(teamA=dict(id='a',players=list(range(1,6))),teamB=dict(id='b',players=list(range(6,11))),mapPool=[dict(mapId='Map1')]),vetoJournal=[])
        rows=[]
        for i,c in enumerate(contexts):
            rows.append(dict(kind='round',mapIndex=0,roundIndex=i,startTick=c['startTick'],map='Map1',sides=dict(T='a',CT='b'),bindings=dict(T=list(range(1,6)),CT=list(range(6,11)))))
            for t in range(c['startTick']+(10 if i==0 else 0),c['startTick']+21,10):
                rows.append(dict(kind='sample',mapIndex=0,roundIndex=i,tick=t,players=[dict(player=p,side='T' if p<6 else 'CT') for p in range(1,11)]))
        return rows,events,replay
    def test_complete(self):
        validate_rows(*self.fixture())
    def test_no_samples_and_missing_tick_rejected(self):
        rows,e,r=self.fixture()
        for bad in ([x for x in rows if x['kind']=='round'], rows[:2]+rows[3:]):
            with self.assertRaises(ValueError):validate_rows(bad,e,r)
    def test_context_binding_map_and_roster_rejected(self):
        for field,value in [('map','Map2'),('startTick',9),('bindings',dict(T=[2,1,3,4,5],CT=list(range(6,11))))]:
            rows,e,r=self.fixture(); rows[0][field]=value
            with self.assertRaises(ValueError):validate_rows(rows,e,r)
        rows,e,r=self.fixture();rows[1]['players'].pop()
        with self.assertRaises(ValueError):validate_rows(rows,e,r)
    def test_forced_map_uses_pool_context_index_not_play_order(self):
        rows,events,replay=self.fixture()
        replay['setup']['mapPool']=[dict(mapId=f'Map{i}') for i in range(1,8)]
        replay['vetoJournal']=[dict(map=f'Map{i}',action='A_BAN') for i in (7,6,5,3,2,1)]
        for row in rows:
            row['mapIndex']=3
            if row['kind']=='round':row['map']='Map4'
        for event in events:event['data']['context']['mapIndex']=3
        validate_rows(rows,events,replay)

    def test_selection_is_exact(self):
        arm=dict(name='x',firstSeed=1,style='BASELINE',bestOf=1,forceMap='Map1')
        card=dict(observations=[dict(arm='x',seed=1,style='BASELINE',bestOf=1,forceMap='Map1',populationUnit='unit-0001',completedRoundOrdinals=[0,1])])
        validate_selection(card,dict(arms=[arm]))
        for bad in ([],card['observations']*2):
            with self.assertRaises(ValueError):validate_selection(dict(observations=bad),dict(arms=[arm]))
    def test_pilot_identity_rejects_changed_class(self):
        with self.assertRaises(ValueError):pilot_identity(dict(observer=dict(classes={'x':'a'}),units=[]),dict(classes={'x':'b'}),{})

if __name__=='__main__':unittest.main()
