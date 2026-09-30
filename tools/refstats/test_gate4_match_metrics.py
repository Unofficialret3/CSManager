"""Hand-authored behavioral denominators for Gate 4 full-match evidence."""
import unittest

from .gate4_match_metrics import round_facts, aggregate_series

ROSTER = {p: "alpha" if p <= 5 else "bravo" for p in range(1, 11)}


def identity(value):
    return {"value": value}


def context(index, start, map_index=0):
    return dict(mapIndex=map_index, roundIndex=index, startTick=start,
                sides=dict(terrorists=identity("alpha"), counterTerrorists=identity("bravo")))


def event(event_type, tick, **data):
    return dict(type=event_type, data=dict(tickIndex=tick, **data))


def snapshot(index, armored=0, map_index=0):
    return dict(mapIndex=map_index, roundIndex=index,
                players=[dict(player=p, armor=100 if p <= armored else 0,
                              primary="ak47" if p <= armored else "",
                              primaryCategory="RIFLE" if p <= armored else "")
                         for p in range(1, 11)])


def aggregate_round(**overrides):
    row = dict(mapIndex=0, plantEligible=0, defused=0, ctWin=0,
               isOvertime=False, lossRecoveryEligible=0, loserRecovered=0,
               postBuyArmoredRiflePlayers=0, durationSeconds=30.0,
               tArmoredRiflePlayers=0, ctArmoredRiflePlayers=0,
               purchaseSpend=0, tPurchaseSpend=0, ctPurchaseSpend=0,
               purchaseEvents=0, flashThrows=0,
               enemyFlashExposureEvents=0, smokeThrows=0,
               openingObserved=0, openingSecondsTotal=0,
               survivors=10, deaths=0, tradedDeaths=0,
               playerRounds=10, enemyFirearmDamage=0)
    row.update(overrides)
    return row


class Gate4RoundFactsTest(unittest.TestCase):
    def test_loss_recovery_uses_team_identity_and_resets_at_new_map(self):
        contexts = [context(0, 0), context(1, 100), context(0, 200, map_index=1)]
        events = []
        for c, winner in zip(contexts, ("CT", "T", "CT")):
            start = c["startTick"]
            events.extend([event("RoundLifecycle", start, kind="STARTED", context=c),
                           event("RoundEnded", start + 20,
                                 outcome=dict(winner=winner, reason="ELIMINATION")),
                           event("RoundLifecycle", start + 20, kind="COMPLETED", context=c)])
        rows = round_facts(events, [snapshot(0), snapshot(1), snapshot(0, map_index=1)],
                           ROSTER, regulation_rounds_per_half=12)
        self.assertEqual([(r["lossRecoveryEligible"], r["loserRecovered"]) for r in rows],
                         [(0, 0), (1, 1), (0, 0)])

    def test_no_plant_is_ineligible_for_defuse_and_unobserved_effects_remain_missing(self):
        first = context(0, 0)
        events = [event("RoundLifecycle", 0, kind="STARTED", context=first),
                  event("EconomyAdjusted", 0, entry=dict(context=first, reason="PURCHASE",
                                                         appliedDelta=-300, team=identity("alpha"))),
                  event("UtilityThrown", 4, kind="FLASH", thrower=identity(1)),
                  event("RoundEnded", 20, outcome=dict(winner="CT", reason="ELIMINATION")),
                  event("RoundLifecycle", 20, kind="COMPLETED", context=first)]
        facts = round_facts(events, [snapshot(0)], ROSTER, regulation_rounds_per_half=12)
        self.assertEqual(len(facts), 1)
        row = facts[0]
        self.assertEqual(row["plantEligible"], 0)
        self.assertEqual(row["defused"], 0)
        self.assertEqual(row["purchaseSpend"], 300)
        self.assertEqual((row["tPurchaseSpend"], row["ctPurchaseSpend"]), (300, 0))
        self.assertEqual(row["postBuyArmoredRiflePlayers"], 0)
        self.assertEqual((row["tArmoredRiflePlayers"], row["ctArmoredRiflePlayers"]), (0, 0))
        self.assertEqual((row["openingObserved"], row["openingSecondsTotal"]), (0, 0))
        self.assertIsNone(row["effectiveSmokeOcclusion"])
        self.assertIsNone(row["distinctUsefulFlashThrows"])
        self.assertIsNone(row["survivorEquipment"])

    def test_plant_flash_overlap_and_ot_keep_exact_observations_without_inferred_throw_value(self):
        first, second = context(23, 100), context(24, 200)
        events = [event("RoundLifecycle", 100, kind="STARTED", context=first),
                  event("BombPlanted", 110, player=identity(1)),
                  event("UtilityThrown", 111, kind="FLASH", thrower=identity(1)),
                  event("UtilityThrown", 112, kind="FLASH", thrower=identity(1)),
                  event("PlayerBlinded", 113, thrower=identity(1), victim=identity(6),
                        fullBlindTicks=30, fadeTicks=10),
                  event("RoundEnded", 150, outcome=dict(winner="CT", reason="BOMB_DEFUSED")),
                  event("RoundLifecycle", 150, kind="COMPLETED", context=first),
                  event("RoundLifecycle", 200, kind="STARTED", context=second),
                  event("RoundEnded", 240, outcome=dict(winner="T", reason="ELIMINATION")),
                  event("RoundLifecycle", 240, kind="COMPLETED", context=second)]
        facts = round_facts(events, [snapshot(23, 10), snapshot(24, 2)], ROSTER, regulation_rounds_per_half=12)
        self.assertEqual([r["isOvertime"] for r in facts], [False, True])
        self.assertEqual((facts[0]["plantEligible"], facts[0]["defused"]), (1, 1))
        self.assertEqual(facts[0]["postBuyArmoredRiflePlayers"], 10)
        self.assertEqual(facts[0]["flashThrows"], 2)
        self.assertEqual(facts[0]["enemyFlashExposureEvents"], 1)
        self.assertIsNone(facts[0]["distinctUsefulFlashThrows"])
        self.assertEqual(facts[1]["scoreBefore"], {"alpha": 0, "bravo": 1})
        self.assertEqual(facts[1]["postBuyArmoredRiflePlayers"], 2)

    def test_missing_or_duplicate_loadout_fails_closed(self):
        first = context(0, 0)
        events = [event("RoundLifecycle", 0, kind="STARTED", context=first),
                  event("RoundEnded", 10, outcome=dict(winner="T", reason="ELIMINATION")),
                  event("RoundLifecycle", 10, kind="COMPLETED", context=first)]
        with self.assertRaisesRegex(ValueError, "loadout"):
            round_facts(events, [], ROSTER, regulation_rounds_per_half=12)
        with self.assertRaisesRegex(ValueError, "loadout"):
            round_facts(events, [snapshot(0), snapshot(0)], ROSTER, regulation_rounds_per_half=12)

    def test_side_gear_and_spend_follow_round_side_assignment(self):
        swapped = context(12, 300)
        swapped["sides"] = dict(terrorists=identity("bravo"),
                                counterTerrorists=identity("alpha"))
        events = [event("EconomyAdjusted", 300, entry=dict(context=swapped, reason="PURCHASE",
                  appliedDelta=-500, team=identity("alpha"))),
                  event("RoundLifecycle", 300, kind="STARTED", context=swapped),
                  event("RoundEnded", 320, outcome=dict(winner="CT", reason="ELIMINATION")),
                  event("RoundLifecycle", 320, kind="COMPLETED", context=swapped)]
        row = round_facts(events, [snapshot(12, 5)], ROSTER, 12)[0]
        self.assertEqual((row["tPurchaseSpend"], row["ctPurchaseSpend"]), (0, 500))
        self.assertEqual((row["tArmoredRiflePlayers"], row["ctArmoredRiflePlayers"]), (0, 5))

    def test_opening_time_uses_first_recorded_death(self):
        first = context(0, 100)
        events = [event("RoundLifecycle", 100, kind="STARTED", context=first),
                  event("Kill", 135, killer=identity(1), victim=identity(6)),
                  event("FireKill", 150, thrower=identity(2), victim=identity(7)),
                  event("RoundEnded", 160, outcome=dict(winner="T", reason="ELIMINATION")),
                  event("RoundLifecycle", 160, kind="COMPLETED", context=first)]
        row = round_facts(events, [snapshot(0)], ROSTER, 12)[0]
        self.assertEqual(row["openingObserved"], 1)
        self.assertEqual(row["openingSecondsTotal"], 3.5)


class Gate4AggregateTest(unittest.TestCase):
    def test_seeded_whole_series_interval_reference_for_reducer_optimization(self):
        rows = [dict(series="a", rounds=[aggregate_round(plantEligible=1, durationSeconds=20.1),
                                          aggregate_round(durationSeconds=44.2)]),
                dict(series="b", rounds=[aggregate_round(plantEligible=1, defused=1,
                                                          durationSeconds=60.3)]),
                dict(series="c", rounds=[aggregate_round(plantEligible=1, durationSeconds=33.4),
                                          aggregate_round(plantEligible=1, defused=1,
                                                          durationSeconds=25.5),
                                          aggregate_round(durationSeconds=27.6)])]
        report = aggregate_series(rows, bootstrap_samples=200, bootstrap_seed=73)["all"]
        self.assertEqual(report["defuseGivenPlant"], dict(numerator=2, denominator=4,
                         value=.5, ci95=[0.0, 1.0]))
        self.assertEqual(report["plantRate"], dict(numerator=4, denominator=6,
                         value=4 / 6, ci95=[.5, .8]))
        self.assertAlmostEqual(report["durationMeanSeconds"]["value"], 35.18333333333333)
        for actual, expected in zip(report["durationMeanSeconds"]["ci95"],
                                    [28.833333333333332, 60.29999999999999]):
            self.assertAlmostEqual(actual, expected)

    def test_map_interval_uses_only_series_that_played_that_map(self):
        rows = [dict(series="a", rounds=[aggregate_round(mapIndex=0, plantEligible=1,
                                                         defused=1, ctWin=1)]),
                dict(series="b", rounds=[aggregate_round(mapIndex=1, plantEligible=1)])]
        report = aggregate_series(rows, bootstrap_samples=100, bootstrap_seed=3)
        self.assertEqual(report["map-0"]["seriesUnits"], 1)
        self.assertEqual(report["map-1"]["seriesUnits"], 1)
        self.assertIsNone(report["map-1"]["defuseGivenPlant"]["ci95"])

    def test_defuse_rate_uses_only_planted_rounds_and_preserves_zero_denominator(self):
        rows = [dict(series="a", rounds=[aggregate_round(ctWin=1)]),
                dict(series="b", rounds=[aggregate_round(plantEligible=1, defused=1,
                                                         ctWin=1)])]
        report = aggregate_series(rows)
        self.assertEqual({key: report["all"]["defuseGivenPlant"][key]
                          for key in ("numerator", "denominator", "value")},
                         dict(numerator=1, denominator=1, value=1.0))
        self.assertEqual(report["seriesUnits"], 2)
        self.assertIsNone(aggregate_series(rows[:1])["all"]["defuseGivenPlant"]["value"])

    def test_uncertainty_resamples_whole_series_and_keeps_unobserved_denominators(self):
        rows = [dict(series="a", rounds=[aggregate_round(plantEligible=1)] * 10),
                dict(series="b", rounds=[aggregate_round(plantEligible=1, defused=1,
                                                         ctWin=1)])]
        report = aggregate_series(rows, bootstrap_samples=2000, bootstrap_seed=7)
        self.assertEqual(report["all"]["defuseGivenPlant"]["value"], 1 / 11)
        self.assertEqual(report["all"]["defuseGivenPlant"]["ci95"], [0.0, 1.0])
        self.assertEqual(report["unit"], "series")

    def test_lifecycle_and_gear_means_use_explicit_round_denominators(self):
        rows = [dict(series="a", rounds=[aggregate_round(durationSeconds=20.0,
                    postBuyArmoredRiflePlayers=10),
                    aggregate_round(durationSeconds=40.0, isOvertime=True,
                    lossRecoveryEligible=1, loserRecovered=1)])]
        report = aggregate_series(rows)["all"]
        self.assertEqual(report["durationMeanSeconds"]["value"], 30.0)
        self.assertEqual(report["fullBuyProxyRate"]["value"], .5)
        self.assertEqual(report["overtimeRoundRate"]["value"], .5)
        self.assertEqual(report["lossRecoveryRate"]["denominator"], 1)
        self.assertEqual(report["lossRecoveryRate"]["value"], 1.0)

    def test_gear_strata_and_both_side_win_rates_are_reported(self):
        rows = [dict(series="a", rounds=[aggregate_round(postBuyArmoredRiflePlayers=0,
                    ctWin=1), aggregate_round(postBuyArmoredRiflePlayers=10, ctWin=0)])]
        report = aggregate_series(rows)
        self.assertEqual(report["gear-0-1"]["ctWinRate"]["value"], 1.0)
        self.assertEqual(report["gear-10"]["tWinRate"]["value"], 1.0)
        self.assertEqual(report["all"]["tWinRate"]["numerator"], 1)

    def test_spending_and_exposure_events_are_counts_not_inferred_usefulness(self):
        rows = [dict(series="a", rounds=[aggregate_round(purchaseSpend=300,
                    purchaseEvents=1, flashThrows=2, enemyFlashExposureEvents=1,
                    smokeThrows=1)])]
        report = aggregate_series(rows)["all"]
        self.assertEqual(report["purchaseSpendMean"]["value"], 300)
        self.assertEqual(report["tPurchaseSpendMean"]["value"], 0)
        self.assertEqual(report["flashThrowsPerRound"]["value"], 2)
        self.assertEqual(report["enemyFlashExposureEventsPerRound"]["value"], 1)
        self.assertNotIn("distinctUsefulFlashThrows", report)

    def test_contact_trade_survival_and_damage_use_player_denominators(self):
        rows = [dict(series="a", rounds=[aggregate_round(openingObserved=1,
                    openingSecondsTotal=15.0, survivors=6, deaths=4,
                    tradedDeaths=1, enemyFirearmDamage=500)]),
                dict(series="b", rounds=[aggregate_round(openingObserved=0,
                    survivors=8, deaths=2, tradedDeaths=0, enemyFirearmDamage=100)])]
        report = aggregate_series(rows, bootstrap_samples=0)["all"]
        self.assertEqual(report["openingMeanSeconds"]["value"], 15.0)
        self.assertEqual(report["survivalRate"]["value"], 14 / 20)
        self.assertEqual(report["tradedDeathRate"]["value"], 1 / 6)
        self.assertEqual(report["enemyGunDamagePerPlayerRound"]["value"], 30)


if __name__ == "__main__":
    unittest.main()
