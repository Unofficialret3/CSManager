"""Protect the full declared sweep budget and deterministic seed pairing."""
import unittest
from campaign import build_campaign


class CampaignTest(unittest.TestCase):
    def test_complete_budget_and_pairing(self):
        plan = build_campaign()
        self.assertEqual(len(plan['arms']), 792)
        self.assertEqual(sum(a['count'] for a in plan['arms']), 366300)
        for axis in plan['axes']:
            cells = [a for a in plan['arms'] if a['axis'] == axis]
            self.assertEqual(len(cells), 72)
            for map_ in [f'Map{i}' for i in range(1, 8)] + ['-']:
                group = [a for a in cells if a['forceMap'] == map_]
                self.assertEqual([a['value'] for a in group], list(range(50, 91, 5)))
                self.assertEqual(len({a['firstSeed'] for a in group}), 1)
                self.assertEqual({a['count'] for a in group}, {200 if map_ == '-' else 500})

    def test_axis_blocks_do_not_overlap(self):
        plan = build_campaign()
        seen = set()
        for arm in plan['arms']:
            if arm['value'] != 50:
                continue
            seeds = set(range(arm['firstSeed'], arm['firstSeed'] + arm['count']))
            self.assertFalse(seen & seeds)
            self.assertFalse(seeds & set(range(4204300000, 4204301000)))
            seen |= seeds
        leadership = [a for a in plan['arms'] if a['axis'] == 'Leadership-IGL']
        self.assertTrue(all(a['scope'] == 'IGL' and a['skill'] == 'LEADERSHIP' for a in leadership))


class RuntimeTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        import importlib.util
        from pathlib import Path
        spec = importlib.util.spec_from_file_location('sweep_runner', Path(__file__).with_name('run-campaign.py'))
        cls.runner = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(cls.runner)

    def test_compatibility_identity_rejects_drift(self):
        import copy
        pilot = dict(runtimeSha256={'path/engine.jar': 'e', 'path/batch.jar': 'b'},
                     sourceSha256={'docs/j/gate4-sweeps/Gate4SweepBatch.java': 's'},
                     contentSha256={'map': 'm'}, javaVersion='java\n')
        self.runner.reviewed_identity(pilot, {'engine.jar': 'e', 'batch.jar': 'b'}, 's', {'map': 'm'}, 'java')
        for key in ('runtimeSha256', 'sourceSha256', 'contentSha256', 'javaVersion'):
            changed = copy.deepcopy(pilot)
            if isinstance(changed[key], dict):
                changed[key][next(iter(changed[key]))] = 'drift'
            else:
                changed[key] = 'drift'
            with self.assertRaises(ValueError):
                self.runner.reviewed_identity(changed, {'engine.jar': 'e', 'batch.jar': 'b'}, 's', {'map': 'm'}, 'java')

    def test_malformed_equipment_rejected(self):
        import copy
        good = dict(schemaVersion=1, rounds=[dict(players=[dict(armor=100, primary='rifle', primaryCategory='RIFLE')])])
        self.runner.validate_equipment(good)
        for field, value in [('armor', -1), ('armor', 101), ('armor', True), ('primaryCategory', 'UNKNOWN'), ('primary', '')]:
            bad = copy.deepcopy(good)
            bad['rounds'][0]['players'][0][field] = value
            with self.assertRaises(ValueError):
                self.runner.validate_equipment(bad)
