package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.ai.RoleCatalog;
import io.github.unofficialret3.cssim.engine.ai.RoleCatalogLoader;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class GameplanLoaderTest {

    private static GridMap arena01() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static RoleCatalog roles() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return RoleCatalogLoader.load(dataDir.resolve("roles.json"));
    }

    private static String validJson() {
        return """
                {
                  "schemaVersion": 1,
                  "id": "measured-default",
                  "revision": "p3-v1",
                  "mapId": "arena_01",
                  "side": "T",
                  "displayName": "Measured Default",
                  "tags": ["DEFAULT", "SLOW_TEMPO"],
                  "slots": [
                    {"role": "Anchor", "zoneObjective": "A_SITE"},
                    {"role": "Support", "zoneObjective": "A_SITE", "utilityObjective": {"kind": "SMOKE", "zone": "A_SITE"}},
                    {"zoneObjective": "MID"},
                    {"role": "Entry", "zoneObjective": "B_SITE"},
                    {"role": "Lurker", "zoneObjective": "B_SITE"}
                  ]
                }
                """;
    }

    @Test
    void loadsAValidPlan() {
        GameplanDefinition plan = GameplanLoader.load(validJson(), arena01(), roles()::contains);

        assertEquals("measured-default", plan.id());
        assertEquals(new MapId("arena_01"), plan.mapId());
        assertEquals(Side.T, plan.side());
        assertEquals(java.util.Set.of(TacticArchetype.DEFAULT, TacticArchetype.SLOW_TEMPO), plan.tags());
        assertEquals(5, plan.slots().size());
        assertEquals("", plan.slots().get(2).role());
        assertEquals(new ZoneId("MID"), plan.slots().get(2).zoneObjective());
        assertTrue(plan.slots().get(1).utilityObjective().isPresent());
        assertEquals(UtilityKind.SMOKE, plan.slots().get(1).utilityObjective().get().kind());
    }

    @Test
    void rejectsWrongSlotCount() {
        String json = """
                {
                  "schemaVersion": 1,
                  "id": "measured-default",
                  "revision": "p3-v1",
                  "mapId": "arena_01",
                  "side": "T",
                  "displayName": "Measured Default",
                  "tags": ["DEFAULT", "SLOW_TEMPO"],
                  "slots": [
                    {"role": "Anchor", "zoneObjective": "A_SITE"},
                    {"role": "Support", "zoneObjective": "A_SITE"},
                    {"zoneObjective": "MID"},
                    {"role": "Entry", "zoneObjective": "B_SITE"}
                  ]
                }
                """;
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> GameplanLoader.load(json, arena01(), roles()::contains));
        // Proves this reaches GameplanLoader's own five-slot check, not a JsonParser
        // syntax error (which would throw a different message, e.g. about the parser).
        assertEquals("slots must have exactly five entries, got 4", error.getMessage());
    }

    @Test
    void rejectsAMapIdThatDoesNotMatchTheLoadedMap() {
        String json = validJson().replace("\"arena_01\"", "\"control_01\"");
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> GameplanLoader.load(json, arena01(), roles()::contains));
        assertEquals("gameplan mapId MapId[value=control_01] does not match loaded map MapId[value=arena_01]",
                error.getMessage());
    }

    @Test
    void rejectsAnUnknownRole() {
        String json = validJson().replace("\"Anchor\"", "\"NotARole\"");
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> GameplanLoader.load(json, arena01(), roles()::contains));
        assertEquals("unknown role: NotARole", error.getMessage());
    }

    @Test
    void rejectsAZoneWithNoWalkableCells() {
        String json = validJson().replace("\"MID\"", "\"NOT_A_ZONE\"");
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> GameplanLoader.load(json, arena01(), roles()::contains));
        assertEquals("zoneObjective: zone has no walkable cells: ZoneId[value=NOT_A_ZONE]", error.getMessage());
    }

    /** A single-row map where {@code T_SPAWN} (cells 0-1) and {@code A_SITE}/{@code
     *  B_SITE} (cells 2-3) sit on one side of an unwalkable wall cell (index 4), and
     *  {@code ISOLATED} (cells 5-6) sits on the other side: walkable, but with no path
     *  back to {@code T_SPAWN}. Mirrors {@code RoundSimulatorTest.wallSeparatedMap()}'s
     *  JSON shape. */
    private static GridMap mapWithAnUnreachableZone() {
        String json = """
                {
                  "mapId": "isolated_test",
                  "cellSize": 32,
                  "width": 7,
                  "height": 1,
                  "legend": {
                    ".": { "walkable": true, "blocksSight": false },
                    "#": { "walkable": false, "blocksSight": true }
                  },
                  "cells": ["....#.."],
                  "zoneLegend": { "S": "T_SPAWN", "A": "A_SITE", "B": "B_SITE", "#": null, "I": "ISOLATED" },
                  "zones": ["SSAB#II"]
                }
                """;
        return GridMapLoader.load(json);
    }

    @Test
    void rejectsAZoneThatExistsButIsNotReachableFromSpawn() {
        GridMap map = mapWithAnUnreachableZone();
        RoleCatalog roles = roles();
        String json = """
                {
                  "schemaVersion": 1,
                  "id": "measured-default",
                  "revision": "p3-v1",
                  "mapId": "isolated_test",
                  "side": "T",
                  "displayName": "Measured Default",
                  "tags": ["DEFAULT", "SLOW_TEMPO"],
                  "slots": [
                    {"role": "Anchor", "zoneObjective": "A_SITE"},
                    {"role": "Support", "zoneObjective": "A_SITE"},
                    {"zoneObjective": "ISOLATED"},
                    {"role": "Entry", "zoneObjective": "B_SITE"},
                    {"role": "Lurker", "zoneObjective": "B_SITE"}
                  ]
                }
                """;
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> GameplanLoader.load(json, map, roles::contains));
        // Proves this reaches the reachability branch (not the empty-cells branch):
        // ISOLATED has walkable cells, so only the Pathfinder-based check can throw here.
        assertEquals("zoneObjective: zone ZoneId[value=ISOLATED] is not reachable from T spawn", error.getMessage());
    }

    @Test
    void rejectsMolotovUtilityObjectives() {
        String json = validJson().replace("\"kind\": \"SMOKE\"", "\"kind\": \"MOLOTOV\"");
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> GameplanLoader.load(json, arena01(), roles()::contains));
        assertEquals("Molotov utility objectives are not supported yet (no hazard-aware AI routing)",
                error.getMessage());
    }

    @Test
    void rejectsAnUnknownTag() {
        String json = validJson().replace("\"DEFAULT\"", "\"NOT_A_TAG\"");
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> GameplanLoader.load(json, arena01(), roles()::contains));
        assertEquals("unknown tag: NOT_A_TAG", error.getMessage());
    }

    @Test
    void rejectsUnknownTopLevelFields() {
        String json = validJson().replace("\"schemaVersion\": 1,", "\"schemaVersion\": 1, \"bogus\": true,");
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> GameplanLoader.load(json, arena01(), roles()::contains));
        assertEquals("unknown field: bogus", error.getMessage());
    }
}
