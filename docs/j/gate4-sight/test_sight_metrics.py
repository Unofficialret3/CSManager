"""Independent hand-counted physical interval joins."""
import copy
import unittest
from sight_metrics import reconcile, summarize


class SightJoinTest(unittest.TestCase):
    def fixture(self):
        context = dict(mapIndex=0, roundIndex=0, startTick=10,
                       sides=dict(terrorists=dict(value='a'), counterTerrorists=dict(value='b')))
        events = [dict(type='RoundLifecycle', data=dict(kind='STARTED', context=context, tickIndex=10)),
                  dict(type='UtilityThrown', data=dict(thrower=dict(value=0), kind='SMOKE', tickIndex=10)),
                  dict(type='Kill', data=dict(victim=dict(value=0), tickIndex=11)),
                  dict(type='RoundLifecycle', data=dict(kind='COMPLETED', context=context, tickIndex=12))]
        fields = 'aliveTicks RUNNING WALKING JUST_STOPPED STANDING exposedTicks exposedJustStoppedTicks exposedStandingTicks directedPairTicks actualSightPairTicks withoutSmokePairTicks smokeOccludedPairTicks unknownSmokePairTicks bombPhaseAliveTicks bombSeenTicks'.split()
        players = []
        for player, side in ((0, 'T'), (5, 'CT')):
            row = dict.fromkeys(fields, 0)
            row.update(player=player, side=side, aliveTicks=2, STANDING=2, directedPairTicks=2,
                       actualSightPairTicks=1, withoutSmokePairTicks=2, smokeOccludedPairTicks=1)
            players.append(row)
        rows = [dict(schemaVersion=1, mapIndex=0, roundIndex=0, startTick=10, ticks=2,
                     players=players, smokes=[dict(throwId=0, T=1, CT=1)], bombTicks=0, defusingTicks=0, defuserSeenTicks=0)]
        return events, rows, {0: 'a', 5: 'b'}

    def test_firearm_death_includes_sampled_death_tick(self):
        events, rows, roster = self.fixture()
        self.assertEqual(len(reconcile(events, rows, roster)), 1)

    def test_fire_death_excludes_sampled_death_tick(self):
        events, rows, roster = self.fixture()
        events[2]['type'] = 'FireKill'
        with self.assertRaises(ValueError): reconcile(events, rows, roster)
        rows[0]['players'][0].update(aliveTicks=1, STANDING=1, directedPairTicks=1,
                                  actualSightPairTicks=0, withoutSmokePairTicks=1)
        rows[0]['players'][1].update(directedPairTicks=1, actualSightPairTicks=0, withoutSmokePairTicks=1)
        self.assertEqual(len(reconcile(events, rows, roster)), 1)

    def test_missing_duplicate_round_and_tick_gap(self):
        events, rows, roster = self.fixture()
        for bad in ([], rows + rows, [dict(rows[0], ticks=3)]):
            with self.assertRaises(ValueError): reconcile(events, bad, roster)

    def test_side_and_player_identity(self):
        events, rows, roster = self.fixture()
        for field, value in (('side', 'CT'), ('player', 99)):
            bad = copy.deepcopy(rows); bad[0]['players'][0][field] = value
            with self.assertRaises(ValueError): reconcile(events, bad, roster)

    def test_counter_algebra_and_types(self):
        events, rows, roster = self.fixture()
        for field, value in (('smokeOccludedPairTicks', 2), ('aliveTicks', True),
                             ('exposedJustStoppedTicks', 1), ('bombSeenTicks', 1)):
            bad = copy.deepcopy(rows); bad[0]['players'][0][field] = value
            with self.assertRaises(ValueError): reconcile(events, bad, roster)

    def test_unknown_and_non_smoke_attribution(self):
        events, rows, roster = self.fixture()
        bad = copy.deepcopy(rows); bad[0]['smokes'] = [dict(throwId=1, T=1, CT=0)]
        with self.assertRaises(ValueError): reconcile(events, bad, roster)
        bad = copy.deepcopy(rows); bad[0]['players'][0]['unknownSmokePairTicks'] = 1
        with self.assertRaises(ValueError): reconcile(events, bad, roster)

    def test_zero_opportunity_fire_death_retained(self):
        events, rows, roster = self.fixture()
        events[2]['type'] = 'FireKill'; events[2]['data']['tickIndex'] = 10
        rows[0]['players'] = [rows[0]['players'][1]]
        rows[0]['players'][0].update(directedPairTicks=0, actualSightPairTicks=0,
                                   withoutSmokePairTicks=0, smokeOccludedPairTicks=0)
        rows[0]['smokes'] = []
        result = reconcile(events, rows, roster)
        self.assertEqual(result[0]['players'][0]['aliveTicks'], 0)

    def test_population_empty_maps_and_zero_opportunities(self):
        events, rows, roster = self.fixture()
        rows = reconcile(events, rows, roster)
        rows[0]['mapId'] = 'Map1'
        series = [dict(rounds=rows, registeredMapIds=['Map1', 'Map2']),
                  dict(rounds=[], registeredMapIds=['Map1', 'Map2'])]
        result = summarize(series, samples=20)
        self.assertEqual(result, summarize(series, samples=20))
        self.assertEqual(result['unplayedMapIds'], ['Map2'])
        self.assertEqual(result['byMap']['Map1']['series'], 2)
        self.assertEqual(result['byMap']['Map1']['seriesWithPlayedMap'], 1)
        self.assertIsNone(result['all']['sides']['T']['justStoppedExposedFraction']['value'])
        self.assertEqual(result['all']['sides']['T']['smokeOccludedEligibleSightFraction']['value'], .5)


if __name__ == '__main__': unittest.main()
