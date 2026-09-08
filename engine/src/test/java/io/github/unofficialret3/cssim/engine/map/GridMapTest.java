package io.github.unofficialret3.cssim.engine.map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GridMapTest {

    private static GridMap map() {
        return GridMapLoader.load("""
                {
                  "mapId": "test",
                  "cellSize": 32,
                  "width": 4,
                  "height": 1,
                  "legend": {
                    ".": { "walkable": true, "blocksSight": false },
                    "#": { "walkable": false, "blocksSight": true }
                  },
                  "cells": [".##."],
                  "zoneLegend": { ".": null, "A": "A_SITE" },
                  "zones": ["AAAA"]
                }
                """);
    }

    @Test
    void walkableCellsInZoneExcludesUnwalkableCellsInThatZone() {
        GridMap map = map();

        var cells = map.walkableCellsInZone(new ZoneId("A_SITE"));

        // A_SITE covers all 4 cells, but cells 1-2 are walls - only 0 and 3 are walkable.
        assertEquals(2, cells.size());
        assertTrue(cells.contains(new GridPosition(0, 0)));
        assertTrue(cells.contains(new GridPosition(3, 0)));
    }

    @Test
    void walkableCellsInZoneIsEmptyForAZoneNotOnTheMap() {
        GridMap map = map();

        assertTrue(map.walkableCellsInZone(new ZoneId("B_SITE")).isEmpty());
    }

    @Test
    void rejectsNullZoneId() {
        assertThrows(NullPointerException.class, () -> map().walkableCellsInZone(null));
    }
}
