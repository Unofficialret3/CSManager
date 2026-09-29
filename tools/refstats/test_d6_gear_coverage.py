"""Tests for round-level J/professional equipment overlap evidence."""

import csv
import hashlib
import json
import tempfile
import unittest
from pathlib import Path

from tools.refstats.d6_gear_coverage import reference_histogram, simulation_histogram


class D6GearCoverageTest(unittest.TestCase):
    """Catch pistol leakage, guessed gear and changed reference state files."""

    def test_regulation_filter_and_exact_reference_freeze_gear(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            loadouts = root / "round-loadouts.json"
            snapshots = []
            for index, count in ((0, 10), (1, 2), (12, 10), (13, 3), (24, 10)):
                snapshots.append({"mapIndex": 0, "roundIndex": index,
                                  "players": [{"player": n, "armor": 100 if n <= count else 0,
                                               "primaryCategory": "RIFLE"} for n in range(1, 11)]})
            loadouts.write_text(json.dumps({"schemaVersion": 1, "rounds": snapshots}))
            self.assertEqual(simulation_histogram(loadouts), {2: 1, 3: 1})

            neutral = root / "neutral" / "abc"
            neutral.mkdir(parents=True)
            self.write_csv(neutral / "rounds.csv", ["round_id", "round_number"],
                           [("abc:100", 2)])
            self.write_csv(neutral / "players.csv", ["round_id", "player_id"],
                           [("abc:100", str(n)) for n in range(1, 11)])
            archive = root / "archive" / "abc"
            archive.mkdir(parents=True)
            ticks = archive / "player_ticks.csv"
            self.write_csv(ticks, ["tick", "steamid", "armor_value", "inventory"],
                           [(100, str(n), 100 if n <= 2 else 0, '["AK-47"]')
                            for n in range(1, 11)])
            (archive / "archive.json").write_text(json.dumps({
                "demoSha256": "abc", "tables": {"player_ticks.csv": {
                    "sha256": hashlib.sha256(ticks.read_bytes()).hexdigest()}}}))
            (neutral / "source.json").write_text(json.dumps({"demoSha256": "abc"}))

            result = reference_histogram(root / "neutral", root / "archive")
            self.assertEqual(result["counts"], {2: 1})
            self.assertEqual(result["missingStates"], 0)

            ticks.write_text(ticks.read_text() + "\n")
            with self.assertRaisesRegex(ValueError, "checksum"):
                reference_histogram(root / "neutral", root / "archive")

    @staticmethod
    def write_csv(path, columns, rows):
        with path.open("w", newline="") as stream:
            writer = csv.writer(stream)
            writer.writerow(columns)
            writer.writerows(rows)


if __name__ == "__main__":
    unittest.main()
