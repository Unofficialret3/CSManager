"""Exact throw identities must survive same-player simultaneous effects."""
import copy
import unittest
from flash_metrics import reconcile


def event(event_type, **data):
    return dict(type=event_type, data=data)


def fixture():
    context = dict(mapIndex=0, roundIndex=0,
                   sides=dict(terrorists=dict(value='A'), counterTerrorists=dict(value='B')))
    events = [event('RoundLifecycle', kind='STARTED', context=context),
              event('UtilityThrown', tickIndex=0, thrower=dict(value=1), kind='SMOKE'),
              event('UtilityThrown', tickIndex=0, thrower=dict(value=1), kind='FLASH'),
              event('UtilityThrown', tickIndex=0, thrower=dict(value=1), kind='FLASH')]
    rows = []
    for throw in (1, 2):
        for victim, side in ((1, 'T'), (2, 'CT')):
            events.append(event('PlayerBlinded', tickIndex=2, thrower=dict(value=1),
                                victim=dict(value=victim), fullBlindTicks=5, fadeTicks=3))
            rows.append(dict(schemaVersion=1,mapIndex=0,roundIndex=0,throwId=throw,
                             tickIndex=2,thrower=1,throwerSide='T',victim=victim,
                             victimSide=side,fullBlindTicks=5,fadeTicks=3))
    events.append(event('RoundLifecycle', kind='COMPLETED', context=context))
    return events, rows, {1:'A',2:'B'}


class FlashTest(unittest.TestCase):
    def test_distinct_throws_not_enemy_exposure_count(self):
        e,r,p = fixture()
        result = reconcile(e,r,p)[0]
        self.assertEqual(result['T']['flashThrows'],2)
        self.assertEqual(result['T']['distinctEnemyExposingThrows'],2)
        self.assertEqual(result['T']['enemyExposureEvents'],2)
        self.assertEqual(result['T']['friendlyExposureEvents'],2)

    def test_zero_effect_throw_remains_in_denominator(self):
        e,r,p = fixture()
        e.insert(4,event('UtilityThrown',tickIndex=0,thrower=dict(value=2),kind='FLASH'))
        self.assertEqual(reconcile(e,r,p)[0]['CT']['flashThrows'],1)
        self.assertEqual(reconcile(e,r,p)[0]['CT']['distinctEnemyExposingThrows'],0)

    def test_missing_or_orphan_or_wrong_event_rejected(self):
        e,r,p = fixture()
        for changed in (r[:-1],r+[r[0]],list(reversed(r))):
            with self.assertRaises(ValueError):reconcile(e,changed,p)
        r[0]['fullBlindTicks']=99
        with self.assertRaises(ValueError):reconcile(e,r,p)

    def test_wrong_identity_side_or_duplicate_victim_rejected(self):
        for field,value in [('throwId',0),('throwId',99),('victimSide','CT'),('throwerSide','CT')]:
            e,r,p = fixture();r[0][field]=value
            with self.assertRaises(ValueError):reconcile(e,r,p)
        e,r,p=fixture();r[2]['throwId']=1
        with self.assertRaises(ValueError):reconcile(e,r,p)

    def test_dead_victim_or_incomplete_round_rejected(self):
        e,r,p=fixture();e.insert(4,event('Kill',tickIndex=1,killer=dict(value=1),victim=dict(value=2)))
        with self.assertRaises(ValueError):reconcile(e,r,p)
        e,r,p=fixture()
        with self.assertRaises(ValueError):reconcile(e[:-1],r,p)

    def test_legacy_molotov_does_not_consume_smoke_flash_identity(self):
        e,r,p=fixture()
        e.insert(2,event('UtilityThrown',tickIndex=0,thrower=dict(value=1),kind='MOLOTOV'))
        self.assertEqual(reconcile(e,r,p)[0]['T']['distinctEnemyExposingThrows'],2)

    def test_whole_series_map_cells_and_empty_eligibility(self):
        from flash_metrics import summarize
        def unit(map_, throws, useful):
            return dict(registeredMapIds=['Map1','Map2','Map3'],rounds=[dict(mapId=map_,
                T=dict(flashThrows=throws,distinctEnemyExposingThrows=useful,enemyExposureEvents=useful,friendlyExposureEvents=0),
                CT=dict(flashThrows=0,distinctEnemyExposingThrows=0,enemyExposureEvents=0,friendlyExposureEvents=0))])
        result=summarize([unit('Map1',1,1),unit('Map1',3,0),unit('Map2',0,0)],samples=100)
        cell=result['byMap']['Map1']
        self.assertEqual(cell['series'],3)
        self.assertEqual(cell['seriesWithPlayedMap'],2)
        self.assertEqual(cell['sides']['T']['enemyExposingFraction']['value'],.25)
        self.assertEqual(cell['sides']['T']['flashThrowsPerRound']['value'],2)
        self.assertIsNone(cell['sides']['CT']['enemyExposingFraction']['value'])
        self.assertEqual(result['unplayedMapIds'],['Map3'])
        self.assertEqual(result,summarize([unit('Map1',1,1),unit('Map1',3,0),unit('Map2',0,0)],samples=100))
