package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RoundSetupTest {

    private static GridMap openMap() {
        String json = """
                {
                  "mapId": "test",
                  "cellSize": 32,
                  "width": 10,
                  "height": 1,
                  "legend": { ".": { "walkable": true, "blocksSight": false } },
                  "cells": [".........."],
                  "zoneLegend": { ".": null },
                  "zones": [".........."]
                }
                """;
        return GridMapLoader.load(json);
    }

    private static WeaponDefinition weapon() {
        return new WeaponDefinition(
                "test_weapon", "Test Weapon", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0,
                30, 0.7, 0.97, 4.0, 600);
    }

    private static List<RoundSetup.PlayerSetup> tenPlayers(GridMap map) {
        List<RoundSetup.PlayerSetup> players = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            players.add(new RoundSetup.PlayerSetup(new PlayerId(i + 1), Side.T,
                    map.cellCenter(new GridPosition(i, 0)), Attributes.AVERAGE, Disposition.NEUTRAL));
        }
        for (int i = 0; i < 5; i++) {
            players.add(new RoundSetup.PlayerSetup(new PlayerId(i + 6), Side.CT,
                    map.cellCenter(new GridPosition(i + 5, 0)), Attributes.AVERAGE, Disposition.NEUTRAL));
        }
        return players;
    }

    private static AiWeights weights() {
        return new AiWeights("test-round-setup", Map.of());
    }

    @Test
    void acceptsExactlyFiveTAndFiveCt() {
        GridMap map = openMap();
        RoundSetup setup = new RoundSetup(map, weapon(), tenPlayers(map), Map.of(), weights());
        assertEquals(10, setup.players().size());
    }

    @Test
    void rejectsAnythingOtherThanFiveTAndFiveCt() {
        GridMap map = openMap();
        List<RoundSetup.PlayerSetup> nine = tenPlayers(map).subList(0, 9);
        assertThrows(IllegalArgumentException.class,
                () -> new RoundSetup(map, weapon(), nine, Map.of(), weights()));
    }

    @Test
    void rejectsNullConstructorArguments() {
        GridMap map = openMap();
        List<RoundSetup.PlayerSetup> players = tenPlayers(map);
        assertThrows(NullPointerException.class, () -> new RoundSetup(null, weapon(), players, Map.of(), weights()));
        assertThrows(NullPointerException.class, () -> new RoundSetup(map, null, players, Map.of(), weights()));
        assertThrows(NullPointerException.class, () -> new RoundSetup(map, weapon(), null, Map.of(), weights()));
        assertThrows(NullPointerException.class, () -> new RoundSetup(map, weapon(), players, null, weights()));
        assertThrows(NullPointerException.class, () -> new RoundSetup(map, weapon(), players, Map.of(), null));
    }

    @Test
    void copiesPlayersAndRoleAssignmentsDefensivelyAndImmutably() {
        GridMap map = openMap();
        List<RoundSetup.PlayerSetup> mutablePlayers = new ArrayList<>(tenPlayers(map));
        Map<PlayerId, io.github.unofficialret3.cssim.engine.ai.RoleAssignment> mutableRoles = new LinkedHashMap<>();

        RoundSetup setup = new RoundSetup(map, weapon(), mutablePlayers, mutableRoles, weights());
        mutablePlayers.clear();
        mutableRoles.put(new PlayerId(1), null);

        assertEquals(10, setup.players().size());
        assertTrue(setup.roleAssignments().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> setup.players().add(null));
    }

    @Test
    void playerSetupRejectsNullFields() {
        GridMap map = openMap();
        var spawn = map.cellCenter(new GridPosition(0, 0));
        assertThrows(NullPointerException.class,
                () -> new RoundSetup.PlayerSetup(null, Side.T, spawn, Attributes.AVERAGE, Disposition.NEUTRAL));
        assertThrows(NullPointerException.class,
                () -> new RoundSetup.PlayerSetup(new PlayerId(1), null, spawn, Attributes.AVERAGE, Disposition.NEUTRAL));
        assertThrows(NullPointerException.class,
                () -> new RoundSetup.PlayerSetup(new PlayerId(1), Side.T, null, Attributes.AVERAGE, Disposition.NEUTRAL));
        assertThrows(NullPointerException.class,
                () -> new RoundSetup.PlayerSetup(new PlayerId(1), Side.T, spawn, null, Disposition.NEUTRAL));
        assertThrows(NullPointerException.class,
                () -> new RoundSetup.PlayerSetup(new PlayerId(1), Side.T, spawn, Attributes.AVERAGE, null));
    }

    @Test
    void playerSetupFiveArgConstructorDefaultsToNotDesignatedIgl() {
        GridMap map = openMap();
        var spawn = map.cellCenter(new GridPosition(0, 0));
        var setup = new RoundSetup.PlayerSetup(new PlayerId(1), Side.T, spawn, Attributes.AVERAGE, Disposition.NEUTRAL);

        assertFalse(setup.isDesignatedIgl());
    }

    @Test
    void playerSetupSixArgConstructorCarriesAnExplicitDesignation() {
        GridMap map = openMap();
        var spawn = map.cellCenter(new GridPosition(0, 0));
        var setup = new RoundSetup.PlayerSetup(
                new PlayerId(1), Side.T, spawn, Attributes.AVERAGE, Disposition.NEUTRAL, true);

        assertTrue(setup.isDesignatedIgl());
    }
}
