"""Pre-outcome control manifest and completeness checks."""
import json
from pathlib import Path
import tempfile
import unittest

from .gate4_control import (validate_manifest, required_series, same_frozen_inputs,
                            summarize_pressure, summarize_retakes, retake_rate_interval,
                            summarize_spatial)


class Gate4ControlTest(unittest.TestCase):
    def manifest(self):
        return {"schemaVersion": 1, "pool": "data/match-pools/active-v1.json",
                "arms": [
                    {"name": "map1", "bestOf": 1, "forceMap": "Map1", "firstSeed": 1000, "count": 2},
                    {"name": "bo3", "bestOf": 3, "forceMap": "", "firstSeed": 2000, "count": 2}]}

    def test_rejects_overlap_duplicate_name_and_invalid_map(self):
        manifest = self.manifest()
        validate_manifest(manifest)
        manifest["arms"][1]["firstSeed"] = 1001
        with self.assertRaisesRegex(ValueError, "Overlapping"):
            validate_manifest(manifest)
        manifest["arms"][1]["firstSeed"] = 2000
        manifest["arms"][1]["name"] = "map1"
        with self.assertRaisesRegex(ValueError, "Duplicate"):
            validate_manifest(manifest)
        manifest["arms"][1]["name"] = "bo3"
        manifest["arms"][0]["forceMap"] = "Mirage"
        with self.assertRaisesRegex(ValueError, "Invalid forced map"):
            validate_manifest(manifest)

    def test_missing_series_fails_closed(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            arm = root / "map1" / "cohort"
            (arm / "series-0001").mkdir(parents=True)
            (arm / "series-0001" / "events.jsonl.gz").write_bytes(b"fixture")
            with self.assertRaisesRegex(FileNotFoundError, "series-0002"):
                required_series(root, self.manifest())

    def test_cross_arm_content_mismatch_fails(self):
        first = {"jars": {"engine.jar": "a"}, "contentSha256": {"data/map.json": "b"},
                 "sourceSha256": {"engine/Engine.java": "c"}}
        second = json.loads(json.dumps(first))
        same_frozen_inputs([first, second])
        second["contentSha256"]["data/map.json"] = "changed"
        with self.assertRaisesRegex(ValueError, "different frozen"):
            same_frozen_inputs([first, second])

    def test_exact_pressure_cells_keep_map_point_and_overtime_separate(self):
        rows = [(dict(isOvertime=False, ctWin=1, plantEligible=1, defused=1),
                 dict(pressureContext=dict(overtime=False, eitherMapPoint=True, importance=.52))),
                (dict(isOvertime=True, ctWin=0, plantEligible=1, defused=0),
                 dict(pressureContext=dict(overtime=True, eitherMapPoint=False, importance=.29)))]
        cells = summarize_pressure(rows)
        self.assertEqual(cells["regulation-map-point"]["rounds"], 1)
        self.assertEqual(cells["regulation-map-point"]["defuses"], 1)
        self.assertEqual(cells["overtime-other"]["plants"], 1)
        self.assertEqual(cells["overtime-other"]["importanceMean"], .29)
        self.assertEqual(cells["regulation-other"]["rounds"], 0)
        self.assertIsNone(cells["regulation-other"]["importanceMean"])
        with self.assertRaisesRegex(ValueError, "Overtime mismatch"):
            summarize_pressure([(dict(isOvertime=False, ctWin=0, plantEligible=0, defused=0),
                                 dict(pressureContext=dict(overtime=True, eitherMapPoint=False,
                                                           importance=.2)))])

    def test_exploded_retake_breakdown_distinguishes_late_arrival_and_death(self):
        def pair(reason, label, within, dead, alive):
            return (dict(outcomeReason=reason), dict(postPlantCt=dict(
                classification=label, anyCtWithinSixCellsPostPlant=within,
                allCtAtPlantDeadByLastTick=dead, ctAliveAtLastObservedTick=alive)))
        summary = summarize_retakes([
            pair("BOMB_EXPLODED", "no_approach", True, False, 2),
            pair("BOMB_EXPLODED", "approached", False, True, 0),
            pair("BOMB_EXPLODED", "approached", False, False, 1),
            pair("BOMB_DEFUSED", "approached", True, False, 1),
            pair("BOMB_EXPLODED", "ineligible", False, False, 0)])
        self.assertEqual(summary["explodedWithTwoCtAtPlant"], 3)
        self.assertEqual(summary["explodedNoCtWithinSixCells"], 2)
        self.assertEqual(summary["explodedEarlyNoApproachLateWithinSix"], 1)
        self.assertEqual(summary["explodedNoSixAllPlantCtDead"], 1)
        self.assertEqual(summary["explodedNoSixCtStillAlive"], 1)

    def test_retake_interval_resamples_complete_series_not_rounds(self):
        totals = [dict(explodedWithTwoCtAtPlant=10, explodedNoCtWithinSixCells=10),
                  dict(explodedWithTwoCtAtPlant=1, explodedNoCtWithinSixCells=0)]
        result = retake_rate_interval(totals, bootstrap_samples=2000, bootstrap_seed=7)
        self.assertEqual(result["seriesUnits"], 2)
        self.assertEqual(result["numerator"], 10)
        self.assertEqual(result["denominator"], 11)
        self.assertEqual(result["value"], 10 / 11)
        self.assertEqual(result["ci95"], [0.0, 1.0])

    def test_spatial_summary_stratifies_maps_with_series_units(self):
        def pair(map_index, within, samples, detour):
            return (dict(outcomeReason="BOMB_EXPLODED"),
                    dict(mapIndex=map_index, cachedPlanDetourSamples=samples,
                         cachedPlanDetourMean=detour,
                         postPlantCt=dict(classification="approached",
                                          anyCtWithinSixCellsPostPlant=within,
                                          allCtAtPlantDeadByLastTick=not within,
                                          ctAliveAtLastObservedTick=int(within))))
        series = [[pair(0, False, 2, 1.2), pair(1, True, 1, 1.5)],
                  [pair(0, True, 3, 1.1)]]
        summary = summarize_spatial(series)
        self.assertEqual(summary["all"]["explodedNoSixRate"]["seriesUnits"], 2)
        self.assertEqual(summary["map-0"]["explodedNoCtWithinSixCells"], 1)
        self.assertAlmostEqual(summary["map-0"]["cachedPlanDetourMean"], 1.14)
        self.assertEqual(summary["map-0"]["cachedPlanDetour"]["seriesUnits"], 2)
        self.assertAlmostEqual(summary["map-0"]["cachedPlanDetour"]["ci95"][0], 1.1)
        self.assertAlmostEqual(summary["map-0"]["cachedPlanDetour"]["ci95"][1], 1.2)
        self.assertEqual(summary["map-1"]["explodedNoSixRate"]["seriesUnits"], 1)
        self.assertIsNone(summary["map-1"]["explodedNoSixRate"]["ci95"])


if __name__ == "__main__":
    unittest.main()
