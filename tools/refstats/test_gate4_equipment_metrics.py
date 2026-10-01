"""Hand-authored survivor-equipment denominator and side-join checks."""
import unittest

from tools.refstats.gate4_equipment_metrics import aggregate_equipment, reduce_round


class EquipmentMetricsTest(unittest.TestCase):
    """Physical survivors, rather than all purchased loadouts, own carried gear."""

    def test_dead_player_gear_is_excluded_and_categories_join_post_buy(self):
        start, end = fixture()
        result = reduce_round(end, start)
        self.assertEqual(2, result['postBuyArmoredRiflePlayers'])
        self.assertEqual({'survivors': 1, 'armored': 1, 'rifleSniper': 1,
                          'kits': 1, 'armorUnits': 40, 'smokes': 1, 'flashes': 0},
                         result['sides']['CT'])
        self.assertEqual(0, result['sides']['T']['survivors'])
        self.assertEqual(0, result['sides']['T']['smokes'])

    def test_zero_survivors_are_unavailable_not_zero_equipment_rate(self):
        start, end = fixture()
        result = aggregate_equipment([{'rounds': [reduce_round(end, start)]}], bootstrap_samples=20)
        self.assertEqual(0, result['all']['T']['armoredGivenSurvival']['denominator'])
        self.assertIsNone(result['all']['T']['armoredGivenSurvival']['value'])
        self.assertEqual(1, result['all']['CT']['armoredGivenSurvival']['denominator'])
        self.assertEqual(1.0, result['all']['CT']['armoredGivenSurvival']['value'])
        self.assertIsNone(result['all']['CT']['armoredGivenSurvival']['ci95'])

    def test_primary_change_rejects_an_unproved_category_join(self):
        start, end = fixture()
        end[0]['primary'] = 'different_weapon'
        with self.assertRaisesRegex(ValueError, 'primary'):
            reduce_round(end, start)


def fixture():
    """One CT survivor carries real gear; the other nine players are dead."""
    start, end = [], []
    for player in range(1, 11):
        side = 'CT' if player <= 5 else 'T'
        primary = 'ak_47' if player in (1, 6) else ''
        start.append({'player': player, 'armor': 100 if player in (1, 6) else 0,
                      'primary': primary,
                      'primaryCategory': 'RIFLE' if primary else ''})
        end.append({'schemaVersion': 1, 'mapIndex': 0, 'roundIndex': 0,
                    'endTick': 100, 'player': player, 'side': side,
                    'alive': player == 1, 'primary': primary, 'secondary': 'glock',
                    'armor': 40 if player == 1 else 100 if player == 6 else 0,
                    'helmet': player == 1, 'kit': player == 1,
                    'smokes': 1 if player in (1, 6) else 0, 'flashes': 0})
    return {'mapIndex': 0, 'roundIndex': 0, 'players': start}, end


if __name__ == '__main__':
    unittest.main()
