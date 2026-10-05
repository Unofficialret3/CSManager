"""Prevent seed renumbering and loss of raw evidence when packaging batches."""
import json
from pathlib import Path
import tempfile
import unittest
from batch_units import package_series, recover_raw_batches


class PackagingTest(unittest.TestCase):
    def recovery_fixture(self, root):
        batch = root / 'batches' / 'interrupted'
        batch.mkdir(parents=True)
        protocol = dict(schemaVersion=1, firstSeed=100, count=2, bestOf=1,
                        forceMap='Map1', style='BASELINE', pool='pool')
        (batch / 'protocol.json').write_text(json.dumps(protocol))
        for ordinal in (1, 2):
            series = batch / f'series-{ordinal:04d}'
            series.mkdir()
            (series / 'signature.json').write_text(json.dumps(dict(seed=99+ordinal)))
            for name in ('events.jsonl.gz', 'replay.json', 'java-statistics.json', 'round-loadouts.json'):
                (series / name).write_bytes(b'retained evidence')
        arm = dict(name='BASELINE-Map1', style='BASELINE', bestOf=1,
                   firstSeed=100, count=2, forceMap='Map1')
        return batch, arm

    def verify_fixture(self, unit, arm, index, pool):
        # A real file-based identity check; canonical reconciliation is covered by pilots.
        signature = json.loads((unit / 'series-0001/signature.json').read_text())
        if signature['seed'] != arm['firstSeed'] + index:
            raise ValueError('Wrong recovered seed')
        return dict(signature=signature)

    def test_resume_recovers_exports_left_before_packaging_or_after_failure_drain(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            batch, arm = self.recovery_fixture(root)
            recover_raw_batches(root, [arm], 'pool', self.verify_fixture)
            self.assertTrue((root / arm['name'] / 'verified-0001.json').exists())
            self.assertTrue((root / arm['name'] / 'verified-0002.json').exists())
            recover_raw_batches(root, [arm], 'pool', self.verify_fixture)
            self.assertTrue((batch / 'series-0002/events.jsonl.gz').exists())

    def test_resume_rejects_partial_raw_batch_without_rerunning_missing_seed(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            batch, arm = self.recovery_fixture(root)
            (batch / 'series-0002/signature.json').unlink()
            with self.assertRaises(ValueError):
                recover_raw_batches(root, [arm], 'pool', self.verify_fixture)
            self.assertFalse((root / arm['name'] / 'unit-0002').exists())

    def test_resume_rejects_conflicting_duplicate_origins(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            batch, arm = self.recovery_fixture(root)
            recover_raw_batches(root, [arm], 'pool', self.verify_fixture)
            import shutil
            shutil.copytree(batch, root / 'batches' / 'duplicate')
            with self.assertRaises(ValueError):
                recover_raw_batches(root, [arm], 'pool', self.verify_fixture)

    def fixture(self, root):
        batch = root / 'batch'
        series = batch / 'series-0002'
        series.mkdir(parents=True)
        (batch / 'protocol.json').write_text(json.dumps(dict(count=2, firstSeed=100, style='BASELINE')))
        (series / 'signature.json').write_text(json.dumps(dict(seed=101)))
        for name in ('events.jsonl.gz', 'replay.json', 'java-statistics.json', 'round-loadouts.json'):
            (series / name).write_bytes(b'original raw bytes\n')
        return batch

    def test_second_series_preserves_original_seed_and_bytes(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            batch = self.fixture(root)
            target = root / 'unit-0007'
            package_series(batch, 2, target)
            self.assertEqual(json.loads((target / 'protocol.json').read_text()),
                             dict(count=1, firstSeed=101, style='BASELINE'))
            self.assertEqual((target / 'series-0001/events.jsonl.gz').read_bytes(), b'original raw bytes\n')
            self.assertTrue((batch / 'series-0002/events.jsonl.gz').exists())
            with self.assertRaises(FileExistsError):
                package_series(batch, 2, target)

    def test_mismatched_seed_or_partial_series_creates_no_unit(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            batch = self.fixture(root)
            target = root / 'unit'
            (batch / 'series-0002/signature.json').write_text('{"seed":102}')
            with self.assertRaises(ValueError):
                package_series(batch, 2, target)
            self.assertFalse(target.exists())
            (batch / 'series-0002/signature.json').write_text('{"seed":101}')
            (batch / 'series-0002/replay.json').unlink()
            with self.assertRaises(ValueError):
                package_series(batch, 2, target)
            self.assertFalse(target.exists())

    def test_out_of_range_index_cannot_alias_a_valid_seed(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            batch = self.fixture(root)
            for index in (0, -1, 3, True):
                with self.assertRaises(ValueError):
                    package_series(batch, index, root / 'unit')
