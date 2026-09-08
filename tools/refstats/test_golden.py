"""Live Java export -> independent Python reduction -> every reported numeric metric."""
import os
import subprocess
import tempfile
import unittest
from pathlib import Path
from .extract_sim import load, read_rows
from .metrics import compute

ROOT = Path(__file__).resolve().parents[2]


class GoldenTest(unittest.TestCase):
    """Requires :batch:installDist, deliberately fails rather than skipping missing exports."""

    def test_live_java_reports(self):
        libs = ROOT / "batch/build/install/batch/lib"
        self.assertTrue(libs.exists(), "Run ./gradlew :batch:installDist first")
        java = str(Path(os.environ["JAVA_HOME"]) / "bin/java") if "JAVA_HOME" in os.environ else "java"
        for side, weapon, seed in (("T", "ak_47", 42), ("CT", "awp", -1041)):
            with self.subTest(side=side, weapon=weapon), tempfile.TemporaryDirectory() as temp:
                directory = Path(temp)
                subprocess.run([java, "-cp", str(libs / "*"), "io.github.unofficialret3.cssim.batch.Main",
                                "--n", "64", "--seed", str(seed), "--a-side", side, "--weapon", weapon,
                                "--out", str(directory/"report.csv"), "--events-out", str(directory/"events")],
                               cwd=ROOT, check=True, capture_output=True, text=True)
                actual = compute(load(directory/"events"))
                _, teams = read_rows(directory/"report-summary.csv")
                _, players = read_rows(directory/"report-players.csv")
                for expected in teams:
                    calculated = next(t for t in actual["teams"] if t["team"] == expected["team"])
                    for key, value in {**calculated, **actual["duration"]}.items():
                        if key != "team":
                            self.assert_cell(expected[key], value, key)
                for expected in players:
                    calculated = next(p for p in actual["players"] if p["player_id"] == expected["player_id"])
                    for key, value in calculated.items():
                        if key in ("player_id", "team", "player_name"):
                            self.assertEqual(expected[key], value)
                        elif key != "adr_gun":
                            self.assert_cell(expected[key], value, key)

    def assert_cell(self, expected, actual, key):
        """Allow only CSV's eight-decimal rounding, not percentage-level drift."""
        if expected == "":
            self.assertIsNone(actual, key)
        else:
            self.assertAlmostEqual(float(expected), actual, delta=1e-7, msg=key)
