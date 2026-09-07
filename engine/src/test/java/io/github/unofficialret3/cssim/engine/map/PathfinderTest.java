package io.github.unofficialret3.cssim.engine.map;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PathfinderTest {

    private static GridMap openMap(String... rows) {
        int height = rows.length;
        int width = rows[0].length();
        StringBuilder cells = new StringBuilder("[");
        for (int i = 0; i < rows.length; i++) {
            cells.append('"').append(rows[i]).append('"');
            if (i < rows.length - 1) {
                cells.append(',');
            }
        }
        cells.append(']');

        String json = """
                {
                  "mapId": "test",
                  "cellSize": 32,
                  "width": %d,
                  "height": %d,
                  "legend": {
                    ".": { "walkable": true,  "blocksSight": false },
                    "#": { "walkable": false, "blocksSight": true }
                  },
                  "cells": %s,
                  "zoneLegend": { ".": null, "#": null },
                  "zones": %s
                }
                """.formatted(width, height, cells, cells.toString().replace('.', '.').replace('#', '.'));
        return GridMapLoader.load(json);
    }

    // Every consecutive pair is a valid single step (adjacent, destination walkable,
    // and - for diagonals - not cutting through two orthogonal walls); first/last match.
    private static void assertValidPath(GridMap map, GridPosition start, GridPosition goal, List<GridPosition> path) {
        assertEquals(start, path.get(0));
        assertEquals(goal, path.get(path.size() - 1));

        for (int i = 0; i < path.size() - 1; i++) {
            GridPosition from = path.get(i);
            GridPosition to = path.get(i + 1);
            int dx = to.x() - from.x();
            int dy = to.y() - from.y();

            assertTrue(Math.abs(dx) <= 1 && Math.abs(dy) <= 1 && (dx != 0 || dy != 0),
                    "step " + from + " -> " + to + " is not a valid single move");
            assertTrue(map.cellAt(to.x(), to.y()).walkable(), to + " is not walkable");

            if (dx != 0 && dy != 0) {
                boolean horizontalOpen = map.cellAt(from.x() + dx, from.y()).walkable();
                boolean verticalOpen = map.cellAt(from.x(), from.y() + dy).walkable();
                assertTrue(horizontalOpen && verticalOpen,
                        "diagonal step " + from + " -> " + to + " cuts through a wall corner");
            }
        }
    }

    @Test
    void straightDiagonalPathInOpenGrid() {
        GridMap map = openMap("...", "...", "...");

        Optional<List<GridPosition>> path = Pathfinder.findPath(map, new GridPosition(0, 0), new GridPosition(2, 2));

        assertTrue(path.isPresent());
        assertEquals(List.of(new GridPosition(0, 0), new GridPosition(1, 1), new GridPosition(2, 2)), path.get());
    }

    @Test
    void startEqualsGoalReturnsSingleCellPath() {
        GridMap map = openMap("...", "...", "...");
        GridPosition point = new GridPosition(1, 1);

        Optional<List<GridPosition>> path = Pathfinder.findPath(map, point, point);

        assertEquals(Optional.of(List.of(point)), path);
    }

    @Test
    void unwalkableStartReturnsEmpty() {
        GridMap map = openMap("#..", "...", "...");

        assertTrue(Pathfinder.findPath(map, new GridPosition(0, 0), new GridPosition(2, 2)).isEmpty());
    }

    @Test
    void unwalkableGoalReturnsEmpty() {
        GridMap map = openMap("...", "...", "..#");

        assertTrue(Pathfinder.findPath(map, new GridPosition(0, 0), new GridPosition(2, 2)).isEmpty());
    }

    @Test
    void noPathWhenGoalIsFullyWalledOff() {
        GridMap map = openMap(
                "....",
                ".##.",
                ".#.#",
                ".###"
        );
        // (2,2) is walkable but every neighbor around it is a wall or map edge.

        assertTrue(Pathfinder.findPath(map, new GridPosition(0, 0), new GridPosition(2, 2)).isEmpty());
    }

    @Test
    void cornerCuttingPreventsDiagonalThroughTwoWalls() {
        // #.
        // .#
        // Moving (1,0) -> (0,1) diagonally would cut through both wall corners; with no
        // room to detour in a 2x2 grid, that makes the goal unreachable.
        GridMap map = openMap("#.", ".#");

        assertTrue(Pathfinder.findPath(map, new GridPosition(1, 0), new GridPosition(0, 1)).isEmpty());
    }

    @Test
    void pathDetoursAroundCornerCutWall() {
        GridMap map = openMap("...", ".#.", "...");
        GridPosition start = new GridPosition(0, 0);
        GridPosition goal = new GridPosition(2, 2);

        Optional<List<GridPosition>> path = Pathfinder.findPath(map, start, goal);

        assertTrue(path.isPresent());
        assertFalse(path.get().contains(new GridPosition(1, 1)), "path must not step on the wall");
        assertValidPath(map, start, goal, path.get());
    }

    @Test
    void arena01HasAWalkablePathFromTSpawnToASite() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        GridMap map = GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));

        GridPosition tSpawn = new GridPosition(3, 9);
        GridPosition aSite = new GridPosition(28, 3);

        Optional<List<GridPosition>> path = Pathfinder.findPath(map, tSpawn, aSite);

        assertTrue(path.isPresent());
        assertValidPath(map, tSpawn, aSite, path.get());
        // Must not cross the wall dividing RAMP from MID (roadmap B2's hand-authored map).
        assertFalse(path.get().contains(new GridPosition(15, 6)));
    }
}
