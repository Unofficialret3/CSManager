"""Tests for actual-side terminal survival and complete C2 round joins."""
import unittest
import copy
from c2_metrics import series_totals, validate_pair_manifests


def player(id_, team, survived):
    return dict(id={'value': id_}, team={'value': team}, survived=survived, tradedDeath=False)


def round_(index, ct, survivors):
    return dict(context=dict(mapIndex=4, roundIndex=index, sides={
        'counterTerrorists': {'value': ct}, 'terrorists': {'value': 'b' if ct == 'a' else 'a'}}),
        players=[player(i, 'a' if i < 6 else 'b', i in survivors) for i in range(1, 11)])


def fact(index, plant=1, defuse=0):
    return dict(mapIndex=4, roundIndex=index, plantEligible=plant, defused=defuse,
                ctWin=defuse, openingSecondsTotal=2, openingObserved=1, durationSeconds=70,
                ctArmoredRiflePlayers=0)


def gear(index):
    return dict(mapIndex=4, roundIndex=index, players=[
        dict(player=i, armor=100 if i < 6 else 0) for i in range(1, 11)])


class C2MetricTests(unittest.TestCase):
    def test_pair_identity_allows_only_the_declared_planner_source(self):
        path = 'engine/src/main/java/io/github/unofficialret3/cssim/engine/economy/BuyPlanner.java'
        arm = dict(count=500, firstSeed=20, bestOf=1, forceMap='Map5')
        base = dict(protocol=dict(series=500, firstSeed=20, bestOf=1, forceMap='Map5',
                                  pool='data/match-pools/active-v1.json'), java='same',
                    contentSha256={'weapons': 'same'}, sourceSha256={path: 'base', 'ai': 'same'})
        changed = copy.deepcopy(base)
        changed['sourceSha256'][path] = 'candidate'
        validate_pair_manifests(base, changed, arm, 'data/match-pools/active-v1.json')
        with self.assertRaises(ValueError):
            validate_pair_manifests(base, base, arm, 'data/match-pools/active-v1.json')
        bad = copy.deepcopy(changed)
        bad['sourceSha256']['ai'] = 'unexpected'
        with self.assertRaises(ValueError):
            validate_pair_manifests(base, bad, arm, 'data/match-pools/active-v1.json')
        bad = copy.deepcopy(changed)
        bad['contentSha256']['weapons'] = 'changed'
        with self.assertRaises(ValueError):
            validate_pair_manifests(base, bad, arm, 'data/match-pools/active-v1.json')
        bad = copy.deepcopy(changed)
        bad['protocol']['firstSeed'] = 21
        with self.assertRaises(ValueError):
            validate_pair_manifests(base, bad, arm, 'data/match-pools/active-v1.json')

    def test_ct_survival_follows_actual_side_after_halftime(self):
        result = series_totals([round_(0, 'b', {1, 6, 7}), round_(12, 'a', {1, 2, 3, 4, 8})],
                               [fact(0, defuse=1), fact(12)], [gear(0), gear(12)])
        self.assertEqual(result['ctSurvival'], (6, 10))
        self.assertEqual(result['defuseGivenPlant'], (1, 2))
        self.assertEqual(result['ctPositiveArmor'], (5, 10))

    def test_no_plant_is_not_a_defuse_opportunity_and_ot_is_retained(self):
        result = series_totals([round_(24, 'a', {1, 2})], [fact(24, plant=0)], [gear(24)])
        self.assertEqual(result['defuseGivenPlant'], (0, 0))
        self.assertEqual(result['ctSurvival'], (2, 5))

    def test_missing_or_duplicate_round_fails_closed(self):
        with self.assertRaises(ValueError):
            series_totals([round_(0, 'b', set())], [], [gear(0)])
        with self.assertRaises(ValueError):
            series_totals([round_(0, 'b', set())], [fact(0), fact(0)], [gear(0)])

    def test_invalid_team_sizes_or_invented_defuse_fails_closed(self):
        short = round_(0, 'b', set())
        short['players'].pop()
        with self.assertRaises(ValueError):
            series_totals([short], [fact(0)], [gear(0)])
        with self.assertRaises(ValueError):
            series_totals([round_(0, 'b', set())], [fact(0, plant=0, defuse=1)], [gear(0)])


if __name__ == '__main__':
    unittest.main()
