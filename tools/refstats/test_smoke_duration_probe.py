"""Tests for auditable smoke detonation-to-expiry pairing."""

import csv
import hashlib
import json
import tempfile
import unittest
from pathlib import Path

from tools.refstats.smoke_duration_probe import analyze


class SmokeDurationProbeTest(unittest.TestCase):
    """Catch lost, invented, or silently modified smoke event pairs."""

    def test_pairs_reused_entity_and_reports_unmatched_events(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            demo = root / "demo"
            events = demo / "events"
            events.mkdir(parents=True)
            starts = events / "smokegrenade_detonate.csv"
            ends = events / "smokegrenade_expired.csv"
            self.write_rows(starts, [("7", 100, "1", "0", "0"),
                                     ("7", 130, "2", "0", "0"),
                                     ("8", 120, "3", "0", "0")])
            self.write_rows(ends, [("7", 164, "1", "0", "0"),
                                   ("9", 180, "4", "0", "0"),
                                   ("7", 194, "2", "0", "0")])
            (demo / "archive.json").write_text(json.dumps({
                "options": {"tickRate": 64.0},
                "tables": {
                    "events/smokegrenade_detonate.csv": {"sha256": self.digest(starts)},
                    "events/smokegrenade_expired.csv": {"sha256": self.digest(ends)},
                },
            }))

            result = analyze(root)

            self.assertEqual(result["matchedTicks"], {64: 2})
            self.assertEqual(result["unmatchedDetonations"], 1)
            self.assertEqual(result["unmatchedExpiries"], 1)
            self.assertEqual(result["demoCount"], 1)

            ends.write_text(ends.read_text() + "\n")
            with self.assertRaisesRegex(ValueError, "checksum"):
                analyze(root)

    @staticmethod
    def write_rows(path, rows):
        with path.open("w", newline="") as stream:
            writer = csv.writer(stream)
            writer.writerow(("entityid", "tick", "x", "y", "z"))
            writer.writerows(rows)

    @staticmethod
    def digest(path):
        return hashlib.sha256(path.read_bytes()).hexdigest()


if __name__ == "__main__":
    unittest.main()
