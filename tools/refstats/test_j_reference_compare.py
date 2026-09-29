"""Contract tests for fail-closed J/reference comparison projections."""
import unittest
import json
import tempfile
from pathlib import Path

from .j_reference_compare import capability_flags, project_round, comparison_rows, eligible_round, unsupported_metrics, filter_by_loadout, measure_for_comparison


class JReferenceCompareTest(unittest.TestCase):
    def test_no_full_buy_rounds_remain_missing_instead_of_zero(self):
        reference = dict(metrics={"adr_gun": 67.0}, ci95={"adr_gun": [60, 74]})
        values = measure_for_comparison([])
        self.assertIsNone(values["adr_gun"])
        row = next(row for row in comparison_rows(values, reference, capability_flags(True))
                   if row["metric"] == "adr_gun")
        self.assertIsNone(row["simulation"])
        self.assertEqual("N/A (missing input)", row["verdict"])

    def test_post_buy_gear_filters_to_all_ten_armored_rifle_or_sniper(self):
        good = [dict(player=i, armor=100, primary="ak_47", primaryCategory="RIFLE") for i in range(10)]
        poor = [dict(row) for row in good]
        poor[9] = dict(player=9, armor=0, primary="ak_47", primaryCategory="RIFLE")
        with tempfile.TemporaryDirectory() as temporary:
            path = Path(temporary) / "round-loadouts.json"
            path.write_text(json.dumps(dict(schemaVersion=1, rounds=[
                dict(mapIndex=0, roundIndex=1, players=good),
                dict(mapIndex=0, roundIndex=2, players=poor)])))
            rounds = [dict(map_index=0, round_index=1), dict(map_index=0, round_index=2)]
            self.assertEqual(rounds[:1], filter_by_loadout(rounds, path))
            poor[9] = dict(player=8, armor=100, primary="awp", primaryCategory="SNIPER")
            path.write_text(json.dumps(dict(schemaVersion=1, rounds=[
                dict(mapIndex=0, roundIndex=1, players=good),
                dict(mapIndex=0, roundIndex=2, players=poor)])))
            with self.assertRaisesRegex(ValueError, "player identity"):
                filter_by_loadout(rounds, path)

    def test_j_round_projects_existing_reducer_facts(self):
        context = dict(startTick=100, roundIndex=2, mapIndex=0)
        players = [dict(id={"value": 1}, team={"value": "a"}, enemyKills=1, assists=0,
                        survived=False, tradedDeath=True, enemyFirearmDamage=42.0),
                   dict(id={"value": 2}, team={"value": "b"}, enemyKills=0, assists=0,
                        survived=True, tradedDeath=False, enemyFirearmDamage=0.0)]
        reduced = dict(context=context, outcome=dict(winner="CT", reason="ELIMINATION"), players=players)
        events = [dict(type="Kill", data=dict(tickIndex=150, killer={"value": 1}, victim={"value": 2})),
                  dict(type="BombPlanted", data=dict(tickIndex=170))]
        actual = project_round(reduced, events, 200)
        self.assertEqual(5.0, actual["opening_time"])
        self.assertEqual(10.0, actual["duration_s"])
        self.assertTrue(actual["planted"])
        self.assertEqual(42.0, actual["players"][0]["gun_damage"])
        self.assertTrue(actual["players"][0]["kast"])

    def test_friendly_kill_cannot_set_opening_time(self):
        context = dict(startTick=100, roundIndex=2, mapIndex=0)
        players = [dict(id={"value": 1}, team={"value": "a"}, enemyKills=0, assists=0,
                        survived=True, tradedDeath=False, enemyFirearmDamage=0.0),
                   dict(id={"value": 2}, team={"value": "a"}, enemyKills=0, assists=0,
                        survived=False, tradedDeath=False, enemyFirearmDamage=0.0)]
        reduced = dict(context=context, outcome=dict(winner="CT"), players=players)
        events = [dict(type="Kill", data=dict(tickIndex=150, killer={"value": 1}, victim={"value": 2}))]
        self.assertIsNone(project_round(reduced, events, 200)["opening_time"])

    def test_capabilities_do_not_infer_round_loadout_from_economy(self):
        flags = capability_flags()
        self.assertTrue(flags["economy_ledger"])
        self.assertTrue(flags["round_lifecycle"])
        self.assertFalse(flags["round_start_armor"])
        self.assertFalse(flags["round_start_primary"])
        self.assertFalse(flags["physical_shots"])
        self.assertFalse(flags["discrete_hitgroups"])

    def test_unmatched_geometry_and_loadout_keep_verdict_na(self):
        reference = dict(metrics={"kast": .7, "adr_gun": 67.0},
                         ci95={"kast": [.6, .8], "adr_gun": [60, 74]})
        rows = comparison_rows({"kast": .7, "adr_gun": 67.0}, reference, capability_flags())
        selected = [r for r in rows if r["metric"] in ("kast", "adr_gun")]
        self.assertEqual(["N/A (cohort unmatched)"] * 2, [r["verdict"] for r in selected])
        self.assertEqual(["T1", "T3"], [r["tier"] for r in selected])

    def test_regulation_non_pistol_filter_matches_reference_boundary(self):
        self.assertFalse(eligible_round(0, 12))
        self.assertTrue(eligible_round(1, 12))
        self.assertTrue(eligible_round(11, 12))
        self.assertFalse(eligible_round(12, 12))
        self.assertTrue(eligible_round(13, 12))
        self.assertFalse(eligible_round(24, 12))

    def test_unsupported_physical_observations_are_explicit_na(self):
        values = unsupported_metrics()
        for key in ("physical_shot_count", "discrete_head_hit_share", "walking_conditioned_accuracy"):
            self.assertIsNone(values[key]["simulation"])
            self.assertEqual("N/A (unsupported)", values[key]["verdict"])


if __name__ == "__main__":
    unittest.main()
