"""Archive integrity, sampling and parser-free typed round reconstruction checks."""
import csv
import tempfile
import unittest
from pathlib import Path
from .archive_demos import ARCHIVE_VERSION, PARSER_VERSION, sample_ticks, sha256, verify_archive, write_json
from .archive_reader import decode, read_rows
try:
    import pandas as pd
except ImportError:
    pd = None


class ArchiveTest(unittest.TestCase):
    """Protect exact identities, event timing, and safe resumability."""

    def test_sampling_includes_irregular_events_and_predecessors(self):
        self.assertEqual([0, 7, 8, 10, 11, 16, 19, 20], sample_ticks([0, 8, 11, 20], 8))
        self.assertEqual([], sample_ticks([], 8))
        self.assertEqual([2, 3, 4, 5], sample_ticks([3, 5], 1))

    def test_exact_ids_and_unknowns(self):
        self.assertEqual('76561198012345678', decode('76561198012345678', 'uint64', 'steamid'))
        self.assertIsNone(decode('', 'float64', 'health'))
        self.assertIs(decode('False', 'bool', 'is_warmup_period'), False)
        self.assertEqual('False', decode('False', 'object', 'name'))
        self.assertEqual(12.5, decode('12.5', 'float32', 'X'))

    @unittest.skipIf(pd is None, 'CSV writer integration requires demo requirements')
    def test_csv_preserves_float32_observation_ids_and_compound_cells(self):
        from .archive_demos import write_frame
        frame = pd.DataFrame({'X': pd.Series([-913.8985595703125], dtype='float32'),
                              'steamid': pd.Series([76561198012345678], dtype='uint64'),
                              'inventory': [['ak47', 'flashbang']], 'name': ['False']})
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            info = write_frame(root / 'ticks.csv', frame)
            row = next(read_rows(root, 'ticks.csv', {'tables': {'ticks.csv': info}}))
            self.assertEqual(float(frame['X'].iloc[0]), row['X'])
            self.assertEqual('76561198012345678', row['steamid'])
            self.assertEqual('["ak47", "flashbang"]', row['inventory'])
            self.assertEqual('False', row['name'])
            with self.assertRaisesRegex(ValueError, 'Floating-point Steam IDs'):
                write_frame(root / 'bad.csv', pd.DataFrame({'steamid': [76561198012345678.0]}))

    def test_streaming_selection_retains_types(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            (root / 'ticks.csv').write_text('tick,steamid,health\n1,76561198012345678,100\n2,76561198012345678,\n')
            metadata = {'tables': {'ticks.csv': {'types': {'tick': 'int32', 'steamid': 'uint64', 'health': 'float64'}}}}
            rows = list(read_rows(root, 'ticks.csv', metadata, {2}))
            self.assertEqual([dict(tick=2, steamid='76561198012345678', health=None)], rows)

    def test_resume_rejects_changed_missing_partial_and_different_options(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            with self.assertRaisesRegex(ValueError, 'Incomplete'):
                verify_archive(root, 'a', {})
            table = root / 'events.csv'
            table.write_text('tick\n1\n')
            info = dict(schemaVersion=ARCHIVE_VERSION, demoSha256='a', options={}, parserVersion=PARSER_VERSION,
                        tables={'events.csv': {'sha256': sha256(table)}})
            write_json(root / 'archive.json', info)
            self.assertEqual(info, verify_archive(root, 'a', {}))
            with self.assertRaisesRegex(ValueError, 'configuration'):
                verify_archive(root, 'a', {'tickStep': 1})
            table.write_text('tick\n2\n')
            with self.assertRaisesRegex(ValueError, 'modified'):
                verify_archive(root, 'a', {})
            table.unlink()
            with self.assertRaisesRegex(ValueError, 'Missing'):
                verify_archive(root, 'a', {})
