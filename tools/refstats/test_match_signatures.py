"""The cross-OS comparator must fail closed on missing or mismatched evidence."""
import json
from pathlib import Path
import tempfile
import unittest
from .compare_match_signatures import compare_artifacts, OS_NAMES


class MatchSignaturesTest(unittest.TestCase):
    def test_requires_all_three_os_and_identical_signatures(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            rows = [dict(seed=seed, eventHash="same") for seed in range(1101101000, 1101101003)]
            for os_name in OS_NAMES:
                target = root / ("j-series-" + os_name)
                target.mkdir()
                (target / "signatures.json").write_text(json.dumps(rows), encoding="utf-8")
                (target / "verification.json").write_text(json.dumps(dict(aborts=0, oneTickReplayIdentical=True,
                            serialParallelIdentical=True, series=3)), encoding="utf-8")
            self.assertEqual(compare_artifacts(root), rows)
            target = root / "j-series-windows-latest/signatures.json"
            bad = [dict(row) for row in rows]
            bad[0]["eventHash"] = "different"
            target.write_text(json.dumps(bad), encoding="utf-8")
            with self.assertRaises(AssertionError):
                compare_artifacts(root)
            target.unlink()
            with self.assertRaises(FileNotFoundError):
                compare_artifacts(root)
