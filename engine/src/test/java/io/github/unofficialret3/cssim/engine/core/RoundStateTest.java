package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.Mover;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Test map: 3x1, cell (0,0)/(2,0) are "SPAWN", cell (1,0) is the bomb site "A_SITE".
 */
class RoundStateTest {

    private static final ZoneId A_SITE = new ZoneId("A_SITE");

    private static GridMap testMap() {
        String json = """
                {
                  "mapId": "test",
                  "cellSize": 32,
                  "width": 3,
                  "height": 1,
                  "legend": { ".": { "walkable": true, "blocksSight": false } },
                  "cells": ["..."],
                  "zoneLegend": { ".": "SPAWN", "A": "A_SITE" },
                  "zones": [".A."]
                }
                """;
        return GridMapLoader.load(json);
    }

    private static Player playerAt(GridMap map, int id, Side side, GridPosition cell) {
        return new Player(new PlayerId(id), side, new Mover(map, map.cellCenter(cell), 100.0), Attributes.AVERAGE);
    }

    @Test
    void timeExpiresWithNoBombPlantedCtWins() {
        GridMap map = testMap();
        Player t = playerAt(map, 1, Side.T, new GridPosition(0, 0));
        Player ct = playerAt(map, 2, Side.CT, new GridPosition(2, 0));
        RoundRules rules = new RoundRules(10, 2, 2, 5, List.of(A_SITE));
        RoundState round = new RoundState(rules, map, List.of(t, ct), t.id());

        for (int i = 0; i < 10; i++) {
            round.advanceOneTick();
        }

        assertTrue(round.isOver());
        assertEquals(new RoundOutcome(Side.CT, RoundEndReason.TIME_EXPIRED), round.outcome());
    }

    @Test
    void allTDeadBeforePlantCtWinsByElimination() {
        GridMap map = testMap();
        Player t = playerAt(map, 1, Side.T, new GridPosition(0, 0));
        Player ct = playerAt(map, 2, Side.CT, new GridPosition(2, 0));
        RoundRules rules = new RoundRules(100, 2, 2, 5, List.of(A_SITE));
        RoundState round = new RoundState(rules, map, List.of(t, ct), t.id());

        round.reportDeath(t.id());
        round.advanceOneTick();

        assertTrue(round.isOver());
        assertEquals(new RoundOutcome(Side.CT, RoundEndReason.ELIMINATION), round.outcome());
    }

    @Test
    void allCtDeadBeforePlantTWinsByElimination() {
        GridMap map = testMap();
        Player t = playerAt(map, 1, Side.T, new GridPosition(0, 0));
        Player ct = playerAt(map, 2, Side.CT, new GridPosition(2, 0));
        RoundRules rules = new RoundRules(100, 2, 2, 5, List.of(A_SITE));
        RoundState round = new RoundState(rules, map, List.of(t, ct), t.id());

        round.reportDeath(ct.id());
        round.advanceOneTick();

        assertTrue(round.isOver());
        assertEquals(new RoundOutcome(Side.T, RoundEndReason.ELIMINATION), round.outcome());
    }

    @Test
    void bombExplodesWhenFuseRunsOutTWins() {
        GridMap map = testMap();
        Player planter = playerAt(map, 1, Side.T, new GridPosition(1, 0));
        Player ct = playerAt(map, 2, Side.CT, new GridPosition(0, 0));
        RoundRules rules = new RoundRules(100, 2, 2, 3, List.of(A_SITE));
        RoundState round = new RoundState(rules, map, List.of(planter, ct), planter.id());

        round.startPlant(planter.id());
        round.advanceOneTick();
        round.advanceOneTick(); // -> Planted(fuse=3)
        assertTrue(round.bomb().state() instanceof Planted);

        round.advanceOneTick();
        round.advanceOneTick();
        round.advanceOneTick(); // fuse 3 -> 0

        assertTrue(round.isOver());
        assertEquals(new RoundOutcome(Side.T, RoundEndReason.BOMB_EXPLODED), round.outcome());
    }

    @Test
    void bombDefusedByCtWinsForCt() {
        GridMap map = testMap();
        Player planter = playerAt(map, 1, Side.T, new GridPosition(1, 0));
        Player defuser = playerAt(map, 2, Side.CT, new GridPosition(1, 0));
        RoundRules rules = new RoundRules(100, 1, 2, 10, List.of(A_SITE));
        RoundState round = new RoundState(rules, map, List.of(planter, defuser), planter.id());

        round.startPlant(planter.id());
        round.advanceOneTick(); // -> Planted(fuse=10)

        round.startDefuse(defuser.id());
        round.advanceOneTick();
        round.advanceOneTick(); // defuse 2 -> 0

        assertTrue(round.isOver());
        assertEquals(new RoundOutcome(Side.CT, RoundEndReason.BOMB_DEFUSED), round.outcome());
    }

    @Test
    void plantFailsWhenNotOnBombSite() {
        GridMap map = testMap();
        Player t = playerAt(map, 1, Side.T, new GridPosition(0, 0)); // SPAWN, not A_SITE
        RoundRules rules = new RoundRules(100, 2, 2, 5, List.of(A_SITE));
        RoundState round = new RoundState(rules, map, List.of(t), t.id());

        assertThrows(IllegalStateException.class, () -> round.startPlant(t.id()));
    }

    @Test
    void plantFailsForCtSide() {
        GridMap map = testMap();
        Player ct = playerAt(map, 1, Side.CT, new GridPosition(1, 0));
        RoundRules rules = new RoundRules(100, 2, 2, 5, List.of(A_SITE));
        RoundState round = new RoundState(rules, map, List.of(ct), new PlayerId(99));

        assertThrows(IllegalStateException.class, () -> round.startPlant(ct.id()));
    }

    @Test
    void defuseFailsForTSide() {
        GridMap map = testMap();
        Player t = playerAt(map, 1, Side.T, new GridPosition(1, 0));
        RoundRules rules = new RoundRules(100, 1, 2, 10, List.of(A_SITE));
        RoundState round = new RoundState(rules, map, List.of(t), t.id());
        round.startPlant(t.id());
        round.advanceOneTick();

        assertThrows(IllegalStateException.class, () -> round.startDefuse(t.id()));
    }

    @Test
    void defuseFailsWhenNotAtTheBomb() {
        GridMap map = testMap();
        Player planter = playerAt(map, 1, Side.T, new GridPosition(1, 0));
        Player farAwayCt = playerAt(map, 2, Side.CT, new GridPosition(0, 0));
        RoundRules rules = new RoundRules(100, 1, 2, 10, List.of(A_SITE));
        RoundState round = new RoundState(rules, map, List.of(planter, farAwayCt), planter.id());
        round.startPlant(planter.id());
        round.advanceOneTick();

        assertThrows(IllegalStateException.class, () -> round.startDefuse(farAwayCt.id()));
    }

    @Test
    void deadPlayerCannotPlant() {
        GridMap map = testMap();
        Player t = playerAt(map, 1, Side.T, new GridPosition(1, 0));
        RoundRules rules = new RoundRules(100, 2, 2, 5, List.of(A_SITE));
        RoundState round = new RoundState(rules, map, List.of(t), t.id());
        round.reportDeath(t.id());

        assertThrows(IllegalStateException.class, () -> round.startPlant(t.id()));
    }

    @Test
    void reportDeathDropsBombWhenCarrierDies() {
        GridMap map = testMap();
        Player t = playerAt(map, 1, Side.T, new GridPosition(0, 0));
        RoundRules rules = new RoundRules(100, 2, 2, 5, List.of(A_SITE));
        RoundState round = new RoundState(rules, map, List.of(t), t.id());

        round.reportDeath(t.id());

        assertEquals(new Dropped(t.mover().position()), round.bomb().state());
    }

    @Test
    void reportDeathCancelsPlantAndDropsBombWhenPlanterDies() {
        GridMap map = testMap();
        Player t = playerAt(map, 1, Side.T, new GridPosition(1, 0));
        RoundRules rules = new RoundRules(100, 5, 2, 5, List.of(A_SITE));
        RoundState round = new RoundState(rules, map, List.of(t), t.id());
        round.startPlant(t.id());

        round.reportDeath(t.id());

        assertEquals(new Dropped(t.mover().position()), round.bomb().state());
    }

    @Test
    void reportDeathCancelsDefuseWithoutDroppingThePlantedBombWhenDefuserDies() {
        GridMap map = testMap();
        Player planter = playerAt(map, 1, Side.T, new GridPosition(1, 0));
        Player defuser = playerAt(map, 2, Side.CT, new GridPosition(1, 0));
        RoundRules rules = new RoundRules(100, 1, 5, 10, List.of(A_SITE));
        RoundState round = new RoundState(rules, map, List.of(planter, defuser), planter.id());
        round.startPlant(planter.id());
        round.advanceOneTick(); // -> Planted(fuse=10)
        round.startDefuse(defuser.id());

        round.reportDeath(defuser.id());

        assertEquals(new Planted(new GridPosition(1, 0), A_SITE, 10), round.bomb().state());
    }

    @Test
    void applyDamageReducesHealthWithoutKillingIfSurvivable() {
        GridMap map = testMap();
        Player t = playerAt(map, 1, Side.T, new GridPosition(0, 0));
        RoundRules rules = new RoundRules(100, 2, 2, 5, List.of(A_SITE));
        RoundState round = new RoundState(rules, map, List.of(t), t.id());

        round.applyDamage(t.id(), 40.0);

        assertTrue(t.alive());
        assertEquals(60.0, t.health());
    }

    @Test
    void applyDamageKillsAndDropsTheBombAtZeroHealthJustLikeReportDeath() {
        GridMap map = testMap();
        Player t = playerAt(map, 1, Side.T, new GridPosition(0, 0));
        RoundRules rules = new RoundRules(100, 2, 2, 5, List.of(A_SITE));
        RoundState round = new RoundState(rules, map, List.of(t), t.id());

        round.applyDamage(t.id(), Player.FULL_HEALTH);

        assertFalse(t.alive());
        assertEquals(new Dropped(t.mover().position()), round.bomb().state());
    }
}
