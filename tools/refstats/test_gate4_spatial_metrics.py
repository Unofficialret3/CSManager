"""Small, hand-authored post-plant spatial classification fixtures."""
import gzip
import json
from pathlib import Path
import tempfile
import unittest

from .gate4_spatial_metrics import classify_postplant, measure_spatial


class Gate4SpatialMetricsTest(unittest.TestCase):
    def rows(self, distances, deaths=()):
        rows = [{"kind": "round", "schemaVersion": 1, "mapIndex": 0,
                 "roundIndex": 1, "cellSize": 10, "tScore": 12, "ctScore": 11,
                 "tStageWins": 12, "ctStageWins": 11, "winTarget": 13,
                 "overtime": False, "importance": .53}]
        for tick, pair in enumerate(distances):
            for player, distance in enumerate(pair, 1):
                rows.append({"kind": "player", "schemaVersion": 1, "mapIndex": 0,
                             "roundIndex": 1, "tick": round(tick * 100 / max(1, len(distances) - 1)), "player": player,
                             "side": "CT", "alive": not (player, tick) in deaths,
                             "x": distance * 10, "y": 0, "bombX": 0, "bombY": 0,
                             "directCells": None, "riskAwareCells": None,
                             "routeQueries": 0})
        return rows

    def test_clear_approach(self):
        result = classify_postplant(self.rows([(10, 12), (7, 9)]))
        self.assertEqual("approached", result["classification"])
        self.assertFalse(result["anyCtWithinSixCellsPostPlant"])

    def test_six_cell_retaking_distance(self):
        result = classify_postplant(self.rows([(10, 12), (5, 11)]))
        self.assertTrue(result["anyCtWithinSixCellsPostPlant"])

    def test_wrong_site_retained(self):
        self.assertEqual("no_approach", classify_postplant(self.rows([(10, 12), (10, 12)]))["classification"])

    def test_death_en_route_is_distinct_from_no_approach(self):
        result = classify_postplant(self.rows([(10, 12), (9, 11), (9, 11)], {(1, 2), (2, 2)}))
        self.assertEqual("died_en_route", result["classification"])
        self.assertTrue(result["allCtAtPlantDeadByLastTick"])
        self.assertEqual(result["ctAliveAtLastObservedTick"], 0)

    def test_early_delay_can_be_followed_by_late_arrival(self):
        rows = self.rows([(10, 12), (10, 12)])
        rows.extend([{**row, "tick": 200, "x": 50} for row in rows
                     if row["kind"] == "player" and row["tick"] == 100])
        result = classify_postplant(rows)
        self.assertEqual(result["classification"], "no_approach")
        self.assertTrue(result["anyCtWithinSixCellsPostPlant"])
        self.assertEqual(result["maxDistanceReductionPostPlantCells"], 7)

    def test_near_bomb_at_plant_is_already_close(self):
        self.assertEqual("already_close", classify_postplant(self.rows([(1, 12), (1, 12)]))["classification"])

    def test_unplanted_is_ineligible(self):
        rows = self.rows([(10, 12)])
        for row in rows:
            if row["kind"] == "player":
                row["bombX"] = row["bombY"] = None
        self.assertEqual("ineligible", classify_postplant(rows)["classification"])

    def test_short_window_is_unobserved(self):
        rows = self.rows([(10, 12), (10, 12)])
        for row in rows:
            if row["kind"] == "player" and row["tick"] == 100:
                row["tick"] = 50
        self.assertEqual("unobserved_window", classify_postplant(rows)["classification"])

    def test_cached_route_plan_is_counted_once_across_ticks(self):
        rows = self.rows([(10, 12), (10, 12)])
        for row in rows:
            if row["kind"] == "player":
                row.update(routePlanTick=0, routeKind="risk-aware", directCells=10,
                           riskAwareCells=12, destinationX=1, destinationY=2)
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "spatial.jsonl.gz"
            with gzip.open(path, "wt", encoding="utf-8") as stream:
                for row in rows:
                    stream.write(json.dumps(row) + "\n")
            result = measure_spatial(path)
        self.assertEqual(2, result[0]["cachedPlanDetourSamples"])
        self.assertAlmostEqual(1.2, result[0]["cachedPlanDetourMean"])
        self.assertEqual(result[0]["pressureContext"],
                         dict(tScore=12, ctScore=11, tStageWins=12, ctStageWins=11,
                              winTarget=13, overtime=False, importance=.53,
                              eitherMapPoint=True))


if __name__ == "__main__":
    unittest.main()
