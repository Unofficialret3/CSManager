"""Retain complete style budgets and prevent unmatched experiment inventories."""
import copy
import json
from pathlib import Path
import unittest
from style_capture import build_inventory,validate_inventory

class StyleInventoryTest(unittest.TestCase):
    def test_all_eleven_styles_retain_all_maps_and_complete_budgets(self):
        plan=build_inventory();validate_inventory(plan)
        self.assertEqual(88,len(plan['arms']));self.assertEqual(40700,sum(a['count'] for a in plan['arms']))
        groups={}
        for arm in plan['arms']:groups.setdefault(arm['style'],[]).append(arm)
        self.assertEqual(11,len(groups))
        expected=None
        for arms in groups.values():
            self.assertEqual(3700,sum(a['count'] for a in arms))
            self.assertEqual(set(f'Map{i}' for i in range(1,8)),set(a['forceMap'] for a in arms if a['bestOf']==1))
            vector=[(a['forceMap'],a['firstSeed'],a['count'],a['bestOf']) for a in arms]
            if expected is None:expected=vector
            self.assertEqual(expected,vector)
        self.assertEqual(plan,json.loads(Path(__file__).with_name('campaign.json').read_text()))
    def test_missing_duplicate_changed_input_seed_or_budget_fails(self):
        for key,value in [('count',200),('firstSeed',4204100000),('style','UNKNOWN'),('bestOf',3),('forceMap','Map7')]:
            plan=copy.deepcopy(build_inventory());plan['arms'][0][key]=value
            with self.assertRaises(ValueError):validate_inventory(plan)
        plan=build_inventory();plan['arms'].pop()
        with self.assertRaises(ValueError):validate_inventory(plan)

class OwnershipTest(unittest.TestCase):
    def test_second_owner_cannot_release_first_owners_lock(self):
        import tempfile
        from style_capture import owner_lock
        with tempfile.TemporaryDirectory() as directory:
            output=Path(directory)
            with owner_lock(output):
                original=(output/'owner.lock').read_text()
                with self.assertRaises(FileExistsError):
                    with owner_lock(output):pass
                self.assertEqual(original,(output/'owner.lock').read_text())
            self.assertFalse((output/'owner.lock').exists())
    def test_failure_releases_lock_without_deleting_evidence(self):
        import tempfile
        from style_capture import owner_lock
        with tempfile.TemporaryDirectory() as directory:
            output=Path(directory)
            with self.assertRaises(RuntimeError):
                with owner_lock(output):
                    (output/'evidence').write_text('retain')
                    raise RuntimeError('failed verification')
            self.assertFalse((output/'owner.lock').exists())
            self.assertEqual('retain',(output/'evidence').read_text())

class CompleteRecordTest(unittest.TestCase):
    def test_object_order_is_neutral_but_changed_data_or_array_order_is_rejected(self):
        import gzip
        import tempfile
        from style_capture import normalized_event_hash
        with tempfile.TemporaryDirectory() as directory:
            paths=[Path(directory)/str(i) for i in range(4)]
            records=['{"a":1,"b":[2,3]}\n','{"b":[2,3],"a":1}\n',
                     '{"a":2,"b":[2,3]}\n','{"a":1,"b":[3,2]}\n']
            for path,record in zip(paths,records):
                with gzip.open(path,'wt') as stream:stream.write(record)
            self.assertEqual(normalized_event_hash(paths[0]),normalized_event_hash(paths[1]))
            for path in paths[2:]:self.assertNotEqual(normalized_event_hash(paths[0]),normalized_event_hash(path))
