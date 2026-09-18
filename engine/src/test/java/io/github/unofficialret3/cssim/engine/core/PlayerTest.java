package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.Mover;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerTest {

    private static GridMap testMap() {
        String json = """
                {
                  "mapId": "test",
                  "cellSize": 32,
                  "width": 1,
                  "height": 1,
                  "legend": { ".": { "walkable": true, "blocksSight": false } },
                  "cells": ["."],
                  "zoneLegend": { ".": null },
                  "zones": ["."]
                }
                """;
        return GridMapLoader.load(json);
    }

    private static Player player() {
        GridMap map = testMap();
        Mover mover = new Mover(map, map.cellCenter(new GridPosition(0, 0)), 100.0);
        return new Player(new PlayerId(1), Side.T, mover, Attributes.AVERAGE);
    }

    @Test
    void startsAliveAtFullHealth() {
        Player player = player();

        assertTrue(player.alive());
        assertEquals(Player.FULL_HEALTH, player.health());
    }

    @Test
    void takeDamageReducesHealthWithoutKillingIfSurvivable() {
        Player player = player();

        boolean died = player.takeDamage(30.0);

        assertFalse(died);
        assertTrue(player.alive());
        assertEquals(70.0, player.health());
    }

    @Test
    void takeDamageKillsAtExactlyZeroHealth() {
        Player player = player();

        boolean died = player.takeDamage(Player.FULL_HEALTH);

        assertTrue(died);
        assertFalse(player.alive());
        assertEquals(0.0, player.health());
    }

    @Test
    void takeDamageClampsHealthAtZeroEvenWhenOverkill() {
        Player player = player();

        player.takeDamage(Player.FULL_HEALTH + 50.0);

        assertEquals(0.0, player.health());
    }

    @Test
    void takeDamageOnAnAlreadyDeadPlayerThrows() {
        Player player = player();
        player.takeDamage(Player.FULL_HEALTH);

        assertThrows(IllegalStateException.class, () -> player.takeDamage(10.0));
    }

    @Test
    void takeDamageRejectsNonPositiveAmounts() {
        Player player = player();

        assertThrows(IllegalArgumentException.class, () -> player.takeDamage(0.0));
        assertThrows(IllegalArgumentException.class, () -> player.takeDamage(-5.0));
    }

    @Test
    void killSetsHealthToZeroRegardlessOfCurrentHealth() {
        Player player = player();
        player.takeDamage(10.0);

        player.kill();

        assertFalse(player.alive());
        assertEquals(0.0, player.health());
    }

    @Test
    void notFlashedByDefault() {
        Player player = player();

        assertFalse(player.isFullyBlind(0));
        assertEquals(0.0, player.flashPenalty(0));
    }

    @Test
    void applyFlashMakesFullyBlindForTheFullBlindWindow() {
        Player player = player();

        player.applyFlash(10, 5, 3);

        assertTrue(player.isFullyBlind(10));
        assertTrue(player.isFullyBlind(14));
        assertFalse(player.isFullyBlind(15), "full-blind window is [10, 15)");
    }

    @Test
    void flashPenaltyIsMaximalThroughoutTheFullBlindWindow() {
        Player player = player();

        player.applyFlash(10, 5, 3);

        assertEquals(1.0, player.flashPenalty(10));
        assertEquals(1.0, player.flashPenalty(14));
    }

    @Test
    void flashPenaltyDecaysLinearlyAcrossTheFadeWindowThenHitsZero() {
        Player player = player();

        player.applyFlash(10, 5, 3); // full-blind [10,15), fade [15,18)

        assertFalse(player.isFullyBlind(15), "fade window is sight-clear, only reaction is affected");
        assertEquals(1.0, player.flashPenalty(15), 1e-9);
        assertEquals(2.0 / 3.0, player.flashPenalty(16), 1e-9);
        assertEquals(1.0 / 3.0, player.flashPenalty(17), 1e-9);
        assertEquals(0.0, player.flashPenalty(18));
    }

    @Test
    void aWeakerLaterFlashNeverShortensAnExistingWindow() {
        Player player = player();
        player.applyFlash(0, 5, 3); // full-blind [0,5), fade [5,8)

        player.applyFlash(2, 1, 1); // would end sooner than the flash already in effect

        assertTrue(player.isFullyBlind(4), "the earlier, longer flash must still be in effect");
        assertEquals(1.0 / 3.0, player.flashPenalty(7), 1e-9, "the earlier flash's fade window must still be in effect");
    }

    @Test
    void aStrongerLaterFlashExtendsTheWindow() {
        Player player = player();
        player.applyFlash(0, 2, 1); // full-blind [0,2), fade [2,3)

        player.applyFlash(0, 10, 1); // stronger, thrown at the same instant

        assertTrue(player.isFullyBlind(9));
        assertFalse(player.isFullyBlind(10));
    }

    @Test
    void applyFlashRejectsNegativeInputs() {
        Player player = player();

        assertThrows(IllegalArgumentException.class, () -> player.applyFlash(-1, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> player.applyFlash(0, -1, 1));
        assertThrows(IllegalArgumentException.class, () -> player.applyFlash(0, 1, -1));
    }

    @Test
    void fireExposureStartsAtZero() {
        Player player = player();

        assertEquals(0, player.fireExposureTicks());
    }

    @Test
    void updateFireExposureIncrementsWhileInFire() {
        Player player = player();

        player.updateFireExposure(true);
        player.updateFireExposure(true);
        player.updateFireExposure(true);

        assertEquals(3, player.fireExposureTicks());
    }

    @Test
    void updateFireExposureResetsAsSoonAsTheyLeaveFire() {
        Player player = player();
        player.updateFireExposure(true);
        player.updateFireExposure(true);

        player.updateFireExposure(false);

        assertEquals(0, player.fireExposureTicks());
    }

    @Test
    void notDesignatedIglByDefaultViaTheFourArgConstructor() {
        assertFalse(player().isDesignatedIgl());
    }

    @Test
    void notDesignatedIglByDefaultViaTheFiveArgConstructor() {
        GridMap map = testMap();
        Mover mover = new Mover(map, map.cellCenter(new GridPosition(0, 0)), 100.0);
        Player player = new Player(new PlayerId(1), Side.T, mover, Attributes.AVERAGE, Disposition.NEUTRAL);

        assertFalse(player.isDesignatedIgl());
    }

    @Test
    void theSixArgConstructorCarriesAnExplicitDesignation() {
        GridMap map = testMap();
        Mover mover = new Mover(map, map.cellCenter(new GridPosition(0, 0)), 100.0);
        Player player = new Player(new PlayerId(1), Side.T, mover, Attributes.AVERAGE, Disposition.NEUTRAL, true);

        assertTrue(player.isDesignatedIgl());
    }
}
