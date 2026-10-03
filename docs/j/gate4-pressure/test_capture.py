"""Protect a diagnostic capture from concurrent ownership and missing pilot proof."""
from pathlib import Path
import tempfile
import unittest
from capture import owner_lock, validate_pilot

class CaptureSafetyTest(unittest.TestCase):
    def test_second_owner_fails_without_removing_the_existing_lock(self):
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory)
            with owner_lock(root):
                with self.assertRaises(FileExistsError):
                    with owner_lock(root):pass
                self.assertTrue((root/'owner.lock').exists())
            self.assertFalse((root/'owner.lock').exists())
    def test_failed_owner_releases_only_its_own_lock(self):
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory)
            with self.assertRaises(RuntimeError):
                with owner_lock(root):raise RuntimeError('fixture')
            self.assertFalse((root/'owner.lock').exists())
    def test_pilot_requires_all_six_declared_contexts_and_correct_mode(self):
        units=[dict(mode='LOW',arm=dict(name=c+'-'+m,skill='CONSISTENCY' if c=='consistency90' else 'COMPOSURE',
                   value=50 if c=='baseline' else 90,scope='TEAM',bestOf=1 if m=='Map1' else 3,forceMap='Map1' if m=='Map1' else '-',
                   firstSeed=4204100000 if m=='Map1' else 4204200000,count=1),executions=[{'signature':{'aborted':False}}]*2)
               for c in ('baseline','composure90','consistency90') for m in ('Map1','BO3')]
        report=dict(pilot=True,excludedFromEstimation=True,units=units)
        validate_pilot('LOW',report)
        for altered in [dict(report,pilot=False),dict(report,units=units[:-1]),dict(report,units=units+[units[0]])]:
            with self.assertRaises(ValueError):validate_pilot('LOW',altered)
        with self.assertRaises(ValueError):validate_pilot('HIGH',report)

    def test_pilot_rejects_modified_attribute_map_seed_or_budget(self):
        import copy
        units=[dict(mode='LOW',arm=dict(name=c+'-'+m,skill='CONSISTENCY' if c=='consistency90' else 'COMPOSURE',
                   value=50 if c=='baseline' else 90,scope='TEAM',bestOf=1 if m=='Map1' else 3,forceMap='Map1' if m=='Map1' else '-',
                   firstSeed=4204100000 if m=='Map1' else 4204200000,count=1),executions=[{'signature':{'aborted':False}}]*2)
               for c in ('baseline','composure90','consistency90') for m in ('Map1','BO3')]
        for key,value in [('skill','AIM'),('value',90),('forceMap','Map2'),('firstSeed',4204300000),('count',500),('scope','IGL')]:
            changed=copy.deepcopy(units);changed[0]['arm'][key]=value
            with self.assertRaises(ValueError):validate_pilot('LOW',dict(pilot=True,excludedFromEstimation=True,units=changed))
