package io.github.unofficialret3.cssim.engine.map;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GridMapLoaderTest {

    private static final String TINY_MAP = """
            {
              "mapId": "tiny",
              "cellSize": 32,
              "width": 3,
              "height": 2,
              "legend": {
                ".": { "walkable": true,  "blocksSight": false },
                "#": { "walkable": false, "blocksSight": true },
                "o": { "walkable": true,  "blocksSight": true, "cover": true }
              },
              "cells": [
                "#.o",
                "#.."
              ],
              "zoneLegend": {
                ".": null,
                "Z": "TEST_ZONE"
              },
              "zones": [
                ".ZZ",
                ".ZZ"
              ]
            }
            """;

    @Test
    void parsesBasicFields() {
        GridMap map = GridMapLoader.load(TINY_MAP);

        assertEquals(new MapId("tiny"), map.mapId());
        assertEquals(32, map.cellSize());
        assertEquals(3, map.width());
        assertEquals(2, map.height());
    }

    @Test
    void wallCellIsNotWalkableBlocksSightAndHasNoZone() {
        GridMap map = GridMapLoader.load(TINY_MAP);

        Cell wall = map.cellAt(0, 0);
        assertFalse(wall.walkable());
        assertTrue(wall.blocksSight());
        assertFalse(wall.cover());
        assertNull(wall.zoneId());
    }

    @Test
    void coverCellIsWalkableAndBlocksSight() {
        GridMap map = GridMapLoader.load(TINY_MAP);

        Cell cover = map.cellAt(2, 0);
        assertTrue(cover.walkable());
        assertTrue(cover.blocksSight());
        assertTrue(cover.cover());
        assertEquals(new ZoneId("TEST_ZONE"), cover.zoneId());
    }

    @Test
    void openFloorCellIsWalkableAndDoesNotBlockSight() {
        GridMap map = GridMapLoader.load(TINY_MAP);

        Cell floor = map.cellAt(1, 0);
        assertTrue(floor.walkable());
        assertFalse(floor.blocksSight());
        assertFalse(floor.cover());
        assertEquals(new ZoneId("TEST_ZONE"), floor.zoneId());
    }

    @Test
    void cellAtOutOfBoundsThrows() {
        GridMap map = GridMapLoader.load(TINY_MAP);

        assertThrows(IndexOutOfBoundsException.class, () -> map.cellAt(3, 0));
        assertThrows(IndexOutOfBoundsException.class, () -> map.cellAt(0, 2));
        assertThrows(IndexOutOfBoundsException.class, () -> map.cellAt(-1, 0));
    }

    @Test
    void wrongRowCountThrows() {
        String badJson = TINY_MAP.replace("\"height\": 2", "\"height\": 3");

        IllegalArgumentException exception =
                assertThrows(IllegalArgumentException.class, () -> GridMapLoader.load(badJson));
        assertTrue(exception.getMessage().contains("cells"));
    }

    @Test
    void wrongRowLengthThrows() {
        String badJson = TINY_MAP.replace("\"#..\"", "\"#.\"");

        assertThrows(IllegalArgumentException.class, () -> GridMapLoader.load(badJson));
    }

    @Test
    void unknownLegendCharacterThrows() {
        String badJson = TINY_MAP.replace("\"#.o\"", "\"#.?\"");

        assertThrows(IllegalArgumentException.class, () -> GridMapLoader.load(badJson));
    }

    @Test
    void loadsTheRealArenaZeroOneFromDataDirectory() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        GridMap map = GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));

        assertEquals(new MapId("arena_01"), map.mapId());
        assertEquals(33, map.width());
        assertEquals(19, map.height());
        assertEquals(32, map.cellSize());

        // Border is a wall with no zone.
        assertFalse(map.cellAt(0, 0).walkable());
        assertNull(map.cellAt(0, 0).zoneId());

        // T_SPAWN, the west room.
        assertEquals(new ZoneId("T_SPAWN"), map.cellAt(3, 9).zoneId());

        // One of the hand-placed cover cells, inside T_SPAWN.
        assertTrue(map.cellAt(3, 9).cover());

        // A_SITE, B_SITE and CT_SPAWN all exist and are walkable.
        assertEquals(new ZoneId("A_SITE"), map.cellAt(28, 3).zoneId());
        assertEquals(new ZoneId("B_SITE"), map.cellAt(28, 15).zoneId());
        assertEquals(new ZoneId("CT_SPAWN"), map.cellAt(28, 9).zoneId());
        assertTrue(map.cellAt(28, 3).walkable());

        // The wall separating RAMP from MID in the middle corridor.
        assertFalse(map.cellAt(15, 6).walkable());
        assertNull(map.cellAt(15, 6).zoneId());
    }
}
