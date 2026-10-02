"""Tests for post-loss equipment classification at map and side boundaries."""
import unittest

from tools.refstats.gate4_loss_recovery import classify_post_loss, summarize_post_loss


class PostLossTests(unittest.TestCase):
    def test_previous_loser_uses_team_identity_across_side_switch(self):
        roster = {1: 'alpha', 2: 'bravo'}
        rounds = [
            dict(mapIndex=0, roundIndex=0, winnerSide='T', lossRecoveryEligible=0,
                 loserRecovered=0, tPurchaseSpend=100, ctPurchaseSpend=200),
            dict(mapIndex=0, roundIndex=1, winnerSide='T', lossRecoveryEligible=1,
                 loserRecovered=1, tPurchaseSpend=300, ctPurchaseSpend=400),
        ]
        sides = {(0, 0): {'T': 'alpha', 'CT': 'bravo'},
                 (0, 1): {'T': 'bravo', 'CT': 'alpha'}}
        loadouts = {(0, 0): {1: (0, ''), 2: (0, '')},
                    (0, 1): {1: (100, 'RIFLE'), 2: (100, 'RIFLE')}}
        actual = classify_post_loss(rounds, sides, loadouts, roster)
        self.assertEqual(actual, [dict(mapIndex=0, roundIndex=1, side='T',
                                       gear=1, spend=300, recovered=1)])

    def test_new_map_resets_eligibility(self):
        roster = {1: 'alpha', 2: 'bravo'}
        rounds = [dict(mapIndex=0, roundIndex=0, winnerSide='T',
                       lossRecoveryEligible=0, loserRecovered=0,
                       tPurchaseSpend=0, ctPurchaseSpend=0),
                  dict(mapIndex=1, roundIndex=0, winnerSide='CT',
                       lossRecoveryEligible=0, loserRecovered=0,
                       tPurchaseSpend=0, ctPurchaseSpend=0)]
        sides = {(0, 0): {'T': 'alpha', 'CT': 'bravo'},
                 (1, 0): {'T': 'alpha', 'CT': 'bravo'}}
        loadouts = {(0, 0): {1: (0, ''), 2: (0, '')},
                    (1, 0): {1: (0, ''), 2: (0, '')}}
        self.assertEqual(classify_post_loss(rounds, sides, loadouts, roster), [])

    def test_missing_snapshot_fails_closed(self):
        roster = {1: 'alpha', 2: 'bravo'}
        rounds = [dict(mapIndex=0, roundIndex=0, winnerSide='T',
                       lossRecoveryEligible=0, loserRecovered=0,
                       tPurchaseSpend=0, ctPurchaseSpend=0),
                  dict(mapIndex=0, roundIndex=1, winnerSide='CT',
                       lossRecoveryEligible=1, loserRecovered=0,
                       tPurchaseSpend=0, ctPurchaseSpend=0)]
        sides = {(0, 0): {'T': 'alpha', 'CT': 'bravo'},
                 (0, 1): {'T': 'alpha', 'CT': 'bravo'}}
        with self.assertRaises(ValueError):
            classify_post_loss(rounds, sides, {(0, 0): {1: (0, ''), 2: (0, '')}}, roster)

    def test_summary_uses_series_eligible_counts(self):
        records = [[dict(side='CT', gear=0, spend=200, recovered=1)],
                   [dict(side='CT', gear=0, spend=400, recovered=0),
                    dict(side='CT', gear=0, spend=600, recovered=0)]]
        result = summarize_post_loss(records, bootstrap_samples=0)
        cell = result['cells']['CT-gear-0-1']
        self.assertEqual((cell['recovered'], cell['eligible']), (1, 3))
        self.assertAlmostEqual(cell['meanSpend'], 400)
        self.assertIsNone(cell['ci95'])


if __name__ == '__main__':
    unittest.main()
