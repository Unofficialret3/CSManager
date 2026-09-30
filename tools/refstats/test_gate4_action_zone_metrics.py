"""Meaningful CT action-zone timing fixtures for the Gate 4 diagnostic."""
import unittest

from tools.refstats.gate4_action_zone_metrics import (
    reduce_round, planted_sites, reduce_spatial_rounds, summarize_series)


def ct(tick, player, x, zone, *, alive=True, action="Hold"):
    return {"kind": "player", "tick": tick, "player": player, "side": "CT",
            "alive": alive, "x": x, "y": 0, "bombX": 0, "bombY": 0,
            "action": action, "actionZone": zone}


class Gate4ActionZoneMetricsTest(unittest.TestCase):
    def test_offsite_hold_then_late_site_hold_is_not_timely(self):
        rows = [ct(10, 1, 20, "A_SITE"), ct(10, 2, 20, "A_SITE"),
                ct(109, 1, 15, "A_SITE"), ct(109, 2, 15, "A_SITE"),
                ct(130, 1, 10, "B_SITE"), ct(130, 2, 10, "B_SITE")]
        result = reduce_round({"cellSize": 1}, rows, "B_SITE", "BOMB_EXPLODED")
        self.assertEqual(result["ctAtPlant"], 2)
        self.assertTrue(result["allInitialCtHoldOtherZone"])
        self.assertFalse(result["siteHoldFirstTenSeconds"])
        self.assertTrue(result["siteHoldEver"])
        self.assertTrue(result["noSixExplosion"])

    def test_one_timely_site_hold_counts_even_with_another_offsite_ct(self):
        rows = [ct(10, 1, 20, "A_SITE"), ct(10, 2, 20, "B_SITE"),
                ct(50, 1, 18, "A_SITE"), ct(50, 2, 4, "B_SITE")]
        result = reduce_round({"cellSize": 1}, rows, "B_SITE", "BOMB_DEFUSED")
        self.assertTrue(result["allInitialCtHoldOtherZone"] is False)
        self.assertTrue(result["siteHoldFirstTenSeconds"])
        self.assertFalse(result["noSixExplosion"])

    def test_dead_ct_does_not_count_as_reaching_six_cells(self):
        rows = [ct(10, 1, 20, "A_SITE"), ct(10, 2, 20, "A_SITE"),
                ct(50, 1, 2, "A_SITE", alive=False),
                ct(50, 2, 12, "A_SITE")]
        result = reduce_round({"cellSize": 1}, rows, "B_SITE", "BOMB_EXPLODED")
        self.assertTrue(result["noSixExplosion"])

    def test_old_sidecar_without_action_zone_cannot_enter_zone_report(self):
        rows = [ct(10, 1, 20, "A_SITE"), ct(10, 2, 20, "A_SITE")]
        del rows[0]["actionZone"]
        with self.assertRaisesRegex(ValueError, "actionZone"):
            reduce_round({"cellSize": 1}, rows, "B_SITE", "BOMB_EXPLODED")

    def test_plant_sites_follow_round_boundaries_and_spatial_join(self):
        events = [
            {"type": "RoundLifecycle", "data": {"kind": "STARTED", "context": {"mapIndex": 3, "roundIndex": 0}}},
            {"type": "BombPlanted", "data": {"site": {"value": "B_SITE"}}},
            {"type": "RoundLifecycle", "data": {"kind": "COMPLETED"}},
            {"type": "RoundLifecycle", "data": {"kind": "STARTED", "context": {"mapIndex": 3, "roundIndex": 1}}},
            {"type": "RoundLifecycle", "data": {"kind": "COMPLETED"}},
        ]
        sites = planted_sites(events)
        self.assertEqual(sites, {(3, 0): "B_SITE"})
        spatial = [{"kind": "round", "mapIndex": 3, "roundIndex": 0, "cellSize": 1},
                   ct(10, 1, 20, "A_SITE"), ct(10, 2, 20, "A_SITE"),
                   {"kind": "round", "mapIndex": 3, "roundIndex": 1, "cellSize": 1}]
        result = reduce_spatial_rounds(spatial, sites, {(3, 0): "BOMB_EXPLODED", (3, 1): "CT_ELIMINATION"})
        self.assertEqual(len(result), 1)
        self.assertEqual(result[0]["roundIndex"], 0)
        self.assertTrue(result[0]["noSixExplosion"])

    def test_bootstrap_resamples_complete_series_not_the_ten_rounds(self):
        failed = {"ctAtPlant": 2, "outcomeReason": "BOMB_EXPLODED",
                  "noSixExplosion": True, "siteHoldFirstTenSeconds": False,
                  "allInitialCtHoldOtherZone": True}
        reached = {"ctAtPlant": 2, "outcomeReason": "BOMB_EXPLODED",
                   "noSixExplosion": False, "siteHoldFirstTenSeconds": True,
                   "allInitialCtHoldOtherZone": False}
        summary = summarize_series([{"series": "one", "rounds": [failed]},
                                    {"series": "two", "rounds": [reached] * 9}],
                                   bootstrap_samples=1000)
        self.assertEqual(summary["noSixRate"]["numerator"], 1)
        self.assertEqual(summary["noSixRate"]["denominator"], 10)
        self.assertEqual(summary["noSixRate"]["ci95"], [0.0, 1.0])


if __name__ == "__main__":
    unittest.main()
