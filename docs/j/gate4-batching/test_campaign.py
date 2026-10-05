"""Keep the approved coarse study paired, complete, and outside earlier seed blocks."""
import unittest
from revised_campaign import build_campaign, validate_campaign


class RevisedCampaignTest(unittest.TestCase):
    def test_complete_three_value_budget_and_fresh_pairing(self):
        plan = build_campaign()
        self.assertEqual(sum(a['count'] for a in plan['arms']), 49500)
        self.assertEqual(len(plan['arms']), 264)
        self.assertEqual(len({a['axis'] for a in plan['arms']}), 11)
        self.assertEqual({a['value'] for a in plan['arms']}, {50, 70, 90})
        self.assertTrue(all(a['firstSeed'] >= 4230000000 for a in plan['arms']))
        for axis in {a['axis'] for a in plan['arms']}:
            for map_name in ['-'] + [f'Map{i+1}' for i in range(7)]:
                arms = [a for a in plan['arms'] if a['axis'] == axis and a['forceMap'] == map_name]
                self.assertEqual(len(arms), 3)
                self.assertEqual(len({(a['firstSeed'], a['count']) for a in arms}), 1)
                self.assertEqual(arms[0]['count'], 100 if map_name == '-' else 200)

    def test_omitted_or_reduced_cell_is_rejected(self):
        plan = build_campaign()
        plan['arms'][0]['count'] = 199
        with self.assertRaises(ValueError):
            validate_campaign(plan)
