"""H5 counters distinguish real event order, enemy damage and exposure from uptime."""
import csv
from pathlib import Path
import tempfile
import unittest
from .test_metrics import fixture, event
from .utility_diagnostics import timings, utility


class UtilityDiagnosticsTest(unittest.TestCase):
    def test_trade_delay_counts_each_death_and_includes_boundary(self):
        data = fixture()
        data['damages'] = [event(0, 1, 2, time='.1', amount_health='1', is_utility='false'),
                           event(1, 1, 6, time='.5', amount_health='1', is_utility='true')]
        data['kills'] = [event(2, 1, 6), event(3, 1, 7, time='2'), event(4, 8, 1, time='6')]
        result = timings(data)
        self.assertEqual(.5, result['first_enemy_damage_seconds']['mean'])
        self.assertEqual(1, result['opening_seconds']['mean'])
        self.assertEqual(4.5, result['traded_death_delay_seconds']['mean'])
        self.assertEqual(2/3, result['trade_rates']['5'])
        self.assertEqual(0, result['trade_rates']['3'])
        self.assertIsNone(timings(fixture())['trade_rates']['5'])

    def test_friendly_self_and_enemy_exposures_and_inventory_validation(self):
        data = fixture()
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            rows = [dict(round_id='0', event_index=str(i), t_s='1', event='BLINDED', kind='FLASH',
                         thrower_id='1', victim_id=str(victim), full_blind_ticks='20', fade_ticks='10')
                    for i, victim in enumerate([1, 2, 6, 6])]
            def write():
                with (root/'utility.csv').open('w') as stream:
                    writer = csv.DictWriter(stream, fieldnames=rows[0].keys())
                    writer.writeheader(); writer.writerows(rows)
            write()
            result = utility(root, data)
            self.assertEqual({'self_exposures': 1, 'friendly_exposures': 1, 'enemy_exposures': 2}, result['counts'])
            self.assertEqual(2, result['full_blind_seconds_per_exposure']['mean'])
            for row in rows:
                row.update(event='THROWN', kind='SMOKE')
            write()
            with self.assertRaisesRegex(ValueError, 'inventory'):
                utility(root, data)
