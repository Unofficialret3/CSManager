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
}
