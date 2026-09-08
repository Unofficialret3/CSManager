package io.github.unofficialret3.cssim.engine.perception;

import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.engine.core.Player;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.Mover;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SoundPropagationTest {

    private static GridMap openMap(int width) {
        String json = """
                {
                  "mapId": "test",
                  "cellSize": 32,
                  "width": %d,
                  "height": 1,
                  "legend": { ".": { "walkable": true, "blocksSight": false } },
                  "cells": ["%s"],
                  "zoneLegend": { ".": null },
                  "zones": ["%s"]
                }
                """.formatted(width, ".".repeat(width), ".".repeat(width));
        return GridMapLoader.load(json);
    }

    /** Two open rooms of 4 cells each, separated by one wall cell in the middle. */
    private static GridMap wallSeparatedMap() {
        String json = """
                {
                  "mapId": "test",
                  "cellSize": 32,
                  "width": 9,
                  "height": 1,
                  "legend": {
                    ".": { "walkable": true, "blocksSight": false },
                    "#": { "walkable": false, "blocksSight": true }
                  },
                  "cells": ["....#...."],
                  "zoneLegend": { ".": null, "#": null },
                  "zones": ["........."]
                }
                """;
        return GridMapLoader.load(json);
    }

    private static Player listenerAt(GridMap map, int id, GridPosition at) {
        Mover mover = new Mover(map, map.cellCenter(at), 100.0);
        return new Player(new PlayerId(id), Side.CT, mover, Attributes.AVERAGE);
    }

    @Test
    void hearsAListenerWithinTheRadius() {
        GridMap map = openMap(10);
        Player near = listenerAt(map, 1, new GridPosition(3, 0));

        List<Player> audible = SoundPropagation.audibleFrom(map, map.cellCenter(new GridPosition(0, 0)), 5, List.of(near));

        assertTrue(audible.contains(near));
    }

    @Test
    void doesNotHearAListenerBeyondTheRadius() {
        GridMap map = openMap(10);
        Player far = listenerAt(map, 1, new GridPosition(9, 0));

        List<Player> audible = SoundPropagation.audibleFrom(map, map.cellCenter(new GridPosition(0, 0)), 3, List.of(far));

        assertFalse(audible.contains(far));
    }

    @Test
    void aWallBlocksSoundEvenWithinEuclideanRadius() {
        GridMap map = wallSeparatedMap();
        // Straight-line distance from cell 0 to cell 8 is 8 cells, well within a
        // radius of 20 - but the only route is through cell 4, which is a wall. This is
        // the concrete case the whole BFS-over-walkable-cells design exists to get
        // right: no straight line through a wall, unlike a Euclidean-distance radius.
        Player onTheOtherSide = listenerAt(map, 1, new GridPosition(8, 0));

        List<Player> audible = SoundPropagation.audibleFrom(map, map.cellCenter(new GridPosition(0, 0)), 20, List.of(onTheOtherSide));

        assertTrue(audible.isEmpty());
    }

    @Test
    void stillHearsAroundAnOpenPath() {
        GridMap map = wallSeparatedMap();
        Player sameSide = listenerAt(map, 1, new GridPosition(3, 0));

        List<Player> audible = SoundPropagation.audibleFrom(map, map.cellCenter(new GridPosition(0, 0)), 20, List.of(sameSide));

        assertTrue(audible.contains(sameSide));
    }

    @Test
    void preservesListenerOrderAndFiltersIndependently() {
        GridMap map = openMap(10);
        Player near = listenerAt(map, 1, new GridPosition(1, 0));
        Player far = listenerAt(map, 2, new GridPosition(9, 0));

        List<Player> audible = SoundPropagation.audibleFrom(map, map.cellCenter(new GridPosition(0, 0)), 3, List.of(near, far));

        assertEquals(List.of(near), audible);
    }

    /**
     * A radius far larger than the map itself (e.g. {@code Integer.MAX_VALUE} for a
     * bomb plant, heard everywhere) must clamp to the map's own extent internally
     * instead of overflowing or trying to allocate a radius-sized working grid.
     */
    @Test
    void anEnormousRadiusStillReachesTheWholeMapWithoutOverflowing() {
        GridMap map = openMap(10);
        Player farCorner = listenerAt(map, 1, new GridPosition(9, 0));

        List<Player> audible = SoundPropagation.audibleFrom(
                map, map.cellCenter(new GridPosition(0, 0)), Integer.MAX_VALUE, List.of(farCorner));

        assertTrue(audible.contains(farCorner));
    }

    /** The flood's working box is clamped per-edge - a source in a corner must not throw. */
    @Test
    void aSourceAtTheMapEdgeWithALargeRadiusDoesNotThrow() {
        GridMap map = openMap(10);
        Player elsewhere = listenerAt(map, 1, new GridPosition(5, 0));

        List<Player> audible = SoundPropagation.audibleFrom(
                map, map.cellCenter(new GridPosition(9, 0)), 100, List.of(elsewhere));

        assertTrue(audible.contains(elsewhere));
    }
}
