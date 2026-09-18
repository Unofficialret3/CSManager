package io.github.unofficialret3.cssim.engine.combat;

import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.engine.core.Rng;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.Position;
import io.github.unofficialret3.cssim.engine.map.SightBlocker;
import io.github.unofficialret3.cssim.engine.map.StaticSightBlocker;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TradeTest {

    private static final double DELTA = 1e-9;

    // --- postFightKillerExpectation --------------------------------------------------

    @Test
    void postFightKillerExpectationAtZeroGameSenseIsExactlyTheFloor() {
        Combatant killer = combatant(new Attributes(50, 50, 50, 50, 0, 50, 50), Combatant.FULL_HEALTH);

        assertEquals(0.1, Trade.postFightKillerExpectation(killer), DELTA);
    }

    @Test
    void postFightKillerExpectationAtMaxGameSenseIsFloorPlusBonus() {
        Combatant killer = combatant(new Attributes(50, 50, 50, 50, 100, 50, 50), Combatant.FULL_HEALTH);

        assertEquals(0.75, Trade.postFightKillerExpectation(killer), DELTA); // 0.1 + 0.65
    }

    @Test
    void postFightKillerExpectationNeverReachesTheTradersFullOne() {
        Combatant killer = combatant(new Attributes(100, 100, 100, 100, 100, 100, 50), Combatant.FULL_HEALTH);

        assertTrue(Trade.postFightKillerExpectation(killer) < Trade.TRADER_EXPECTATION);
    }

    private static GridMap wideOpenMap() {
        String json = """
                {
                  "mapId": "test",
                  "cellSize": 32,
                  "width": 50,
                  "height": 1,
                  "legend": { ".": { "walkable": true, "blocksSight": false } },
                  "cells": ["%s"],
                  "zoneLegend": { ".": null },
                  "zones": ["%s"]
                }
                """.formatted(".".repeat(50), ".".repeat(50));
        return GridMapLoader.load(json);
    }

    private static GridMap wallBetweenMap() {
        String json = """
                {
                  "mapId": "test",
                  "cellSize": 32,
                  "width": 10,
                  "height": 1,
                  "legend": {
                    ".": { "walkable": true, "blocksSight": false },
                    "#": { "walkable": false, "blocksSight": true }
                  },
                  "cells": ["....#....."],
                  "zoneLegend": { ".": null, "#": null },
                  "zones": [".........."]
                }
                """;
        return GridMapLoader.load(json);
    }

    private static WeaponDefinition weapon(double baseDamage, double roundsPerMinute) {
        return new WeaponDefinition(
                "test_weapon", "Test Weapon", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0,
                baseDamage, 0.7, 0.97, 4.0, roundsPerMinute);
    }

    // --- isEligible -----------------------------------------------------------------

    @Test
    void nearbyWithClearLosIsEligible() {
        GridMap map = wideOpenMap();
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));

        assertTrue(Trade.isEligible(map, new Position(16, 16), new Position(400, 16), blockers));
    }

    @Test
    void tooFarIsIneligibleRegardlessOfLos() {
        GridMap map = wideOpenMap();
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));

        assertFalse(Trade.isEligible(map, new Position(16, 16), new Position(1300, 16), blockers));
    }

    @Test
    void blockedLosIsIneligibleEvenWithinRange() {
        GridMap map = wallBetweenMap();
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));

        assertFalse(Trade.isEligible(map, new Position(16, 16), new Position(304, 16), blockers));
    }

    // --- resolveChain -----------------------------------------------------------------

    @Test
    void emptyTraderListLeavesTheKillerUntouched() {
        Combatant killer = combatant(Attributes.AVERAGE, 40.0);

        TradeChainResult result = Trade.resolveChain(killer, List.of(), new Rng(1L));

        assertTrue(result.engagements().isEmpty());
        assertFalse(result.killerTraded());
        assertEquals(40.0, result.finalKillerHealth());
    }

    @Test
    void aStrongerKillerSurvivesMoreOftenThanAnEvenlyMatchedOne() {
        // Relative, not absolute: Trade forces the trader's expectation to 1.0
        // regardless of raw skill (the "perfect info" buff), so even a weak trader
        // reacts fast enough to often land at least a partial hit - "usually survives"
        // isn't a safe absolute claim while these curve constants are uncalibrated
        // (see DuelModel's class doc). What must hold regardless of calibration is that
        // more killer skill measurably helps - the same relative-comparison approach
        // used throughout DuelModelTest.
        Attributes strong = new Attributes(100, 100, 100, 100, 100, 100, 50);
        Attributes average = Attributes.AVERAGE;
        Combatant strongKiller = new Combatant(
                strong, weapon(30, 600), 300, MovementState.STANDING, 0.5, false, Combatant.FULL_HEALTH);
        Combatant averageKiller = new Combatant(
                average, weapon(30, 600), 300, MovementState.STANDING, 0.5, false, Combatant.FULL_HEALTH);
        Combatant trader = new Combatant(
                average, weapon(30, 600), 300, MovementState.STANDING, 0.5, false, Combatant.FULL_HEALTH);

        int strongSurvived = 0;
        int averageSurvived = 0;
        int trials = 2000;
        Rng rngStrong = new Rng(1L);
        Rng rngAverage = new Rng(2L);
        for (int i = 0; i < trials; i++) {
            TradeChainResult strongResult = Trade.resolveChain(strongKiller, List.of(trader), rngStrong);
            if (!strongResult.killerTraded()) {
                strongSurvived++;
                assertTrue(strongResult.finalKillerHealth() > 0 && strongResult.finalKillerHealth() <= Combatant.FULL_HEALTH);
            }
            if (!Trade.resolveChain(averageKiller, List.of(trader), rngAverage).killerTraded()) {
                averageSurvived++;
            }
        }

        assertTrue(strongSurvived > averageSurvived,
                "expected more killer skill to help survive a trade (strong=" + strongSurvived
                        + ", average=" + averageSurvived + ")");
    }

    @Test
    void overwhelminglyStrongerTraderKillsTheKiller() {
        Attributes strong = new Attributes(100, 100, 100, 100, 100, 100, 50);
        Attributes weak = new Attributes(0, 0, 0, 0, 0, 0, 50);
        Combatant killer = new Combatant(
                weak, weapon(30, 600), 300, MovementState.STANDING, 0.5, false, Combatant.FULL_HEALTH);
        Combatant trader = new Combatant(
                strong, weapon(30, 600), 300, MovementState.STANDING, 0.5, false, Combatant.FULL_HEALTH);

        TradeChainResult result = Trade.resolveChain(killer, List.of(trader), new Rng(1L));

        assertTrue(result.killerTraded());
        assertEquals(1, result.engagements().size());
    }

    @Test
    void chainingAgainstTwoTradersKillsTheKillerMoreOftenThanASingleTraderWould() {
        // Evenly matched killer vs. trader, so a single engagement is close to 50/50 -
        // but a wounded killer facing a second identical trader should die measurably
        // more often than that, proving health carries over between engagements.
        Combatant killer = combatant(Attributes.AVERAGE, Combatant.FULL_HEALTH);
        Combatant trader = combatant(Attributes.AVERAGE, Combatant.FULL_HEALTH);

        int singleTraderDeaths = 0;
        int twoTraderDeaths = 0;
        int trials = 2000;
        Rng rngSingle = new Rng(1L);
        Rng rngChain = new Rng(2L);
        for (int i = 0; i < trials; i++) {
            if (Trade.resolveChain(killer, List.of(trader), rngSingle).killerTraded()) {
                singleTraderDeaths++;
            }
            if (Trade.resolveChain(killer, List.of(trader, trader), rngChain).killerTraded()) {
                twoTraderDeaths++;
            }
        }

        assertTrue(twoTraderDeaths > singleTraderDeaths,
                "expected a two-trader chain to kill the killer more often (single=" + singleTraderDeaths
                        + ", chain=" + twoTraderDeaths + ")");
    }

    private static Combatant combatant(Attributes attributes, double health) {
        return new Combatant(
                attributes, weapon(30, 600), 300, MovementState.STANDING, 0.5, false, health);
    }

    // --- flashPenalty survives Trade's internal rebuilds -----------------------------

    @Test
    void withExpectationPreservesFlashPenalty() {
        Combatant flashed = new Combatant(
                Attributes.AVERAGE, weapon(30, 600), 300, MovementState.STANDING, 0.5, false,
                Combatant.FULL_HEALTH, 0.6, false);

        Combatant rebuilt = Trade.withExpectation(flashed, 0.9);

        assertEquals(0.6, rebuilt.flashPenalty(), DELTA);
        assertEquals(0.9, rebuilt.expectation(), DELTA);
    }

    @Test
    void withHealthPreservesFlashPenalty() {
        Combatant flashed = new Combatant(
                Attributes.AVERAGE, weapon(30, 600), 300, MovementState.STANDING, 0.5, false,
                Combatant.FULL_HEALTH, 0.6, false);

        Combatant rebuilt = Trade.withHealth(flashed, 40.0);

        assertEquals(0.6, rebuilt.flashPenalty(), DELTA);
        assertEquals(40.0, rebuilt.health(), DELTA);
    }
}
