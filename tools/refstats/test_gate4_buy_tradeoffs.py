"""Checks conservative evidence for rifle purchases crowding out an armor package."""
import unittest
import tempfile
import json
from pathlib import Path
from tools.refstats.gate4_buy_tradeoffs import buy_tradeoffs, summarize_tradeoffs, verify_control_content


class BuyTradeoffTests(unittest.TestCase):
    weapons = {'famas': {'category': 'RIFLE', 'purchaseSides': ['CT'], 'price': 1950},
               'aug': {'category': 'RIFLE', 'purchaseSides': ['CT'], 'price': 3300}}

    @staticmethod
    def purchase(detail='WEAPON:aug:recipient=6', delta=-3300, balance=900):
        return {'type': 'EconomyAdjusted', 'data': {'entry': {
            'context': {'mapIndex': 4, 'roundIndex': 1, 'sides': {
                'terrorists': {'value': 'alpha'}, 'counterTerrorists': {'value': 'bravo'}}},
            'reason': 'PURCHASE', 'player': {'value': 6}, 'team': {'value': 'bravo'},
            'detail': detail, 'appliedDelta': delta, 'balance': balance}}}

    def evaluate(self, events, armor=0, primary='aug'):
        return buy_tradeoffs(events, {(4, 1): {6: {'armor': armor, 'primary': primary}}},
                            {6: 'bravo', 1: 'alpha'}, self.weapons, 1000)

    def test_full_package_affordable_before_expensive_rifle(self):
        row = self.evaluate([self.purchase()])[0]
        self.assertEqual((row['cashBefore'], row['cashAfterWeapon'], row['cheapestRifle']),
                         (4200, 900, 1950))
        self.assertEqual((row['side'], row['unarmored'], row['crowdedOut']), ('CT', True, True))

    def test_low_cash_is_not_package_crowding(self):
        self.assertFalse(self.evaluate([self.purchase(delta=-1950, balance=550,
            detail='WEAPON:famas:recipient=6')], primary='famas')[0]['crowdedOut'])

    def test_armor_and_remaining_affordability_are_not_failure(self):
        self.assertFalse(self.evaluate([self.purchase()], armor=100)[0]['crowdedOut'])
        self.assertFalse(self.evaluate([self.purchase(balance=1200)])[0]['crowdedOut'])

    def test_gift_or_prior_spend_excludes_first_self_purchase_contract(self):
        self.assertEqual(self.evaluate([self.purchase(detail='WEAPON:aug:recipient=1')]), [])
        prior = self.purchase(detail='KIT::recipient=6', delta=-400, balance=4200)
        self.assertEqual(self.evaluate([prior, self.purchase()]), [])

    def test_original_control_catalog_content_is_required(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            (root / 'map1-bo1').mkdir()
            (root / 'map1-bo1/manifest.json').write_text(json.dumps(
                {'contentSha256': {'data/weapons.json': 'original'}}))
            arms = [{'name': 'map1-bo1'}]
            self.assertEqual(set(verify_control_content(root, arms,
                {'data/weapons.json': 'original'})), {'map1-bo1'})
            with self.assertRaises(ValueError):
                verify_control_content(root, arms, {'data/weapons.json': 'changed'})

    def test_summary_preserves_empty_series_and_purchase_denominator(self):
        rows = [{'facts': [{'side': 'CT', 'crowdedOut': True, 'unarmored': True},
                           {'side': 'CT', 'crowdedOut': False, 'unarmored': True}]},
                {'facts': []}]
        result = summarize_tradeoffs(rows, bootstrap_samples=20)
        self.assertEqual(result['series'], 2)
        cell = result['sides']['CT']
        self.assertEqual((cell['crowdedOut'], cell['unarmored'],
                          cell['selfPaidFirstRiflePurchases']), (1, 2, 2))
        self.assertEqual(cell['fraction'], .5)
        self.assertEqual(cell['ci95'], [.5, .5])
        self.assertIsNone(result['sides']['T']['fraction'])
        self.assertIsNone(result['sides']['T']['ci95'])

    def test_wrong_weapon_price_or_missing_snapshot_fails_closed(self):
        with self.assertRaises(ValueError):
            self.evaluate([self.purchase(delta=-3200)])
        with self.assertRaises(ValueError):
            buy_tradeoffs([self.purchase()], {}, {6: 'bravo'}, self.weapons, 1000)


if __name__ == '__main__':
    unittest.main()
