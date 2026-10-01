"""Small hand-authored checks for C1's paired complete-series endpoints."""
import unittest

from gate4_pair_core import action_series_totals, paired_rate_delta, series_totals


class PairCoreTest(unittest.TestCase):
    """Keep denominator and complete-pair behavior explicit."""

    def test_no_six_uses_eligible_explosions_not_all_plants(self):
        facts = [
            self.fact(1, "BOMB_EXPLODED", 1),
            self.fact(2, "BOMB_DEFUSED", 1),
            self.fact(3, "BOMB_EXPLODED", 1),
        ]
        spatial = [
            self.spatial(1, "no_approach", False),
            self.spatial(2, "approached", True),
            self.spatial(3, "ineligible", False),
        ]
        result = series_totals(facts, spatial)
        self.assertEqual((1, 1), result["noSixRate"])
        self.assertEqual((1, 2), result["noSixExplosionPerEligiblePlant"])
        self.assertEqual((1, 2), result["withinSixGivenEligiblePlant"])

    def test_action_hold_delay_excludes_unobserved_delays(self):
        rows = [
            {"ctAtPlant": 2, "firstSiteHoldDelayTicks": 20,
             "noSixExplosion": True, "allInitialCtHoldOtherZone": True,
             "siteHoldFirstTenSeconds": True, "siteHoldEver": True},
            {"ctAtPlant": 3, "firstSiteHoldDelayTicks": None,
             "noSixExplosion": False, "allInitialCtHoldOtherZone": False,
             "siteHoldFirstTenSeconds": False, "siteHoldEver": False},
            {"ctAtPlant": 1, "firstSiteHoldDelayTicks": 0,
             "noSixExplosion": False, "allInitialCtHoldOtherZone": False,
             "siteHoldFirstTenSeconds": True, "siteHoldEver": True},
        ]
        result = action_series_totals(rows)
        self.assertEqual((2.0, 1), result["firstSiteHoldDelaySecondsObserved"])
        self.assertEqual((1, 2), result["siteHoldTenRate"])
        self.assertEqual((1, 1), result["siteHoldTenGivenNoSix"])

    def test_paired_bootstrap_keeps_complete_series_together(self):
        pairs = [((1, 2), (0, 2)), ((0, 3), (0, 3)), ((2, 4), (1, 4))]
        result = paired_rate_delta(pairs, bootstrap_samples=100)
        self.assertEqual((3, 9), (result["baseline"]["numerator"],
                                  result["baseline"]["denominator"]))
        self.assertEqual((1, 9), (result["treatment"]["numerator"],
                                  result["treatment"]["denominator"]))
        self.assertAlmostEqual(-2 / 9, result["delta"])
        self.assertEqual(100, result["bootstrapSamples"])
        self.assertLessEqual(result["ci95"][1], 0)

    @staticmethod
    def fact(index, outcome, planted):
        return {"mapIndex": 0, "roundIndex": index, "outcomeReason": outcome,
                "plantEligible": planted, "ctWin": outcome == "BOMB_DEFUSED",
                "defused": outcome == "BOMB_DEFUSED", "tradedDeaths": 0,
                "deaths": 1, "openingSecondsTotal": 1, "openingObserved": 1,
                "durationSeconds": 10}

    @staticmethod
    def spatial(index, classification, within_six):
        return {"mapIndex": 0, "roundIndex": index,
                "postPlantCt": {"classification": classification,
                                "anyCtWithinSixCellsPostPlant": within_six},
                "cachedPlanDetourSamples": 0}


if __name__ == "__main__":
    unittest.main()
