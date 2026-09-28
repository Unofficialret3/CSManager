package io.github.unofficialret3.cssim.engine.map;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LineOfSightTest {

    @Test
    void clearLineIsVisible() {
        GridMap map = TestMaps.openMap("...", "...", "...");
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));

        assertTrue(LineOfSight.isVisible(new GridPosition(0, 0), new GridPosition(2, 2), blockers));
    }

    @Test
    void wallDirectlyOnTheLineBlocksVisibility() {
        GridMap map = TestMaps.openMap("...", ".#.", "...");
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));

        assertFalse(LineOfSight.isVisible(new GridPosition(0, 1), new GridPosition(2, 1), blockers));
    }

    @Test
    void cornerCuttingBlocksDiagonalSightThroughTwoWalls() {
        // #.
        // .#
        // Same geometry as Pathfinder's corner-cutting test: a diagonal line from (1,0)
        // to (0,1) passes exactly between two walls that meet at a shared corner.
        GridMap map = TestMaps.openMap("#.", ".#");
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));

        assertFalse(LineOfSight.isVisible(new GridPosition(1, 0), new GridPosition(0, 1), blockers));
    }

    @Test
    void endpointsDoNotBlockTheirOwnVisibilityEvenWhenTheyAreCover() {
        String json = """
                {
                  "mapId": "test",
                  "cellSize": 32,
                  "width": 3,
                  "height": 1,
                  "legend": {
                    ".": { "walkable": true, "blocksSight": false },
                    "o": { "walkable": true, "blocksSight": true, "cover": true }
                  },
                  "cells": ["o.o"],
                  "zoneLegend": { ".": null },
                  "zones": ["..."]
                }
                """;
        GridMap map = GridMapLoader.load(json);
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));

        assertTrue(LineOfSight.isVisible(new GridPosition(0, 0), new GridPosition(2, 0), blockers));
    }

    @Test
    void staticSightBlockerDelegatesToCellBlocksSight() {
        GridMap map = TestMaps.openMap(".#");
        StaticSightBlocker blocker = new StaticSightBlocker(map);

        assertFalse(blocker.isBlocked(new GridPosition(0, 0)));
        assertTrue(blocker.isBlocked(new GridPosition(1, 0)));
    }

    @Test
    void dynamicOccluderBlocksVisibilityEvenWithNoStaticGeometryInTheWay() {
        GridMap map = TestMaps.openMap("...", "...", "...");
        SightBlocker fakeSmoke = cell -> cell.equals(new GridPosition(1, 1));
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map), fakeSmoke);

        assertFalse(LineOfSight.isVisible(new GridPosition(0, 0), new GridPosition(2, 2), blockers));
        // Without the dynamic occluder in the list, the same line is clear - proves the
        // block came from the smoke, not from anything static.
        assertTrue(LineOfSight.isVisible(
                new GridPosition(0, 0), new GridPosition(2, 2), List.of(new StaticSightBlocker(map))));
    }

    @Test
    void bresenhamLineIsExactForHorizontalVerticalAndDiagonalCases() {
        assertEquals(
                List.of(new GridPosition(0, 0), new GridPosition(1, 0), new GridPosition(2, 0)),
                LineOfSight.bresenhamLine(new GridPosition(0, 0), new GridPosition(2, 0)));

        assertEquals(
                List.of(new GridPosition(0, 0), new GridPosition(0, 1), new GridPosition(0, 2)),
                LineOfSight.bresenhamLine(new GridPosition(0, 0), new GridPosition(0, 2)));

        assertEquals(
                List.of(new GridPosition(0, 0), new GridPosition(1, 1), new GridPosition(2, 2)),
                LineOfSight.bresenhamLine(new GridPosition(0, 0), new GridPosition(2, 2)));
    }

    @Test
    void bresenhamLineStartsAndEndsAtExactlyFromAndTo() {
        GridPosition from = new GridPosition(0, 0);
        GridPosition to = new GridPosition(4, 2);

        List<GridPosition> line = LineOfSight.bresenhamLine(from, to);

        assertEquals(from, line.get(0));
        assertEquals(to, line.get(line.size() - 1));
    }

    @Test
    void arena01BlocksLineOfSightAcrossTheRampMidWallDivider() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        GridMap map = GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));

        // (15,4) is RAMP, (15,8) is MID, straight vertical line crosses the y=6 wall row.
        assertFalse(LineOfSight.isVisible(new GridPosition(15, 4), new GridPosition(15, 8), blockers));
    }

    @Test
    void arena01HasClearLineOfSightWithinAnOpenLane() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        GridMap map = GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));

        // Both in RAMP, row y=2 (avoids the hand-placed cover cell at (15,3)).
        assertTrue(LineOfSight.isVisible(new GridPosition(10, 2), new GridPosition(20, 2), blockers));
    }

    @Test
    void incrementalRaycastMatchesTheMaterializedLineIncludingBlockerCallOrder() {
        // isVisible walks the line incrementally (no per-query list); it must visit exactly
        // the cells bresenhamLine returns and consult blockers in exactly the same order,
        // with the same short-circuits, as the original list-based walk below.
        Random random = new Random(20260928L);
        for (int pattern = 0; pattern < 6; pattern++) {
            String[] rows = new String[9];
            for (int y = 0; y < rows.length; y++) {
                StringBuilder row = new StringBuilder();
                for (int x = 0; x < 11; x++) row.append(random.nextInt(100) < 18 ? '#' : '.');
                rows[y] = row.toString();
            }
            GridMap map = TestMaps.openMap(rows);
            GridPosition smokeCenter = new GridPosition(random.nextInt(11), random.nextInt(9));
            for (int fy = 0; fy < 9; fy++) for (int fx = 0; fx < 11; fx++)
                for (int ty = 0; ty < 9; ty++) for (int tx = 0; tx < 11; tx++) {
                    GridPosition from = new GridPosition(fx, fy), to = new GridPosition(tx, ty);
                    List<GridPosition> actualCalls = new ArrayList<>(), expectedCalls = new ArrayList<>();
                    boolean actual = LineOfSight.isVisible(from, to, recording(map, smokeCenter, actualCalls));
                    boolean expected = listBasedReference(from, to, recording(map, smokeCenter, expectedCalls));
                    assertEquals(expected, actual, from + " -> " + to);
                    assertEquals(expectedCalls, actualCalls, "blocker call order " + from + " -> " + to);
                }
        }
    }

    /** Static geometry plus a small round "smoke", both logging every queried cell. */
    private static List<SightBlocker> recording(GridMap map, GridPosition smoke, List<GridPosition> calls) {
        SightBlocker walls = new StaticSightBlocker(map);
        return List.of(cell -> { calls.add(cell); return walls.isBlocked(cell); },
                cell -> { calls.add(cell); return Math.abs(cell.x() - smoke.x()) + Math.abs(cell.y() - smoke.y()) <= 1; });
    }

    /** The original list-based implementation, kept verbatim as the equivalence oracle. */
    private static boolean listBasedReference(GridPosition from, GridPosition to, List<SightBlocker> blockers) {
        List<GridPosition> line = LineOfSight.bresenhamLine(from, to);
        for (int i = 1; i < line.size(); i++) {
            GridPosition previous = line.get(i - 1);
            GridPosition cell = line.get(i);
            if (!cell.equals(to) && blockedByAny(cell, blockers)) return false;
            int dx = cell.x() - previous.x();
            int dy = cell.y() - previous.y();
            if (dx != 0 && dy != 0) {
                GridPosition flank1 = new GridPosition(previous.x() + dx, previous.y());
                GridPosition flank2 = new GridPosition(previous.x(), previous.y() + dy);
                if (blockedByAny(flank1, blockers) || blockedByAny(flank2, blockers)) return false;
            }
        }
        return true;
    }

    private static boolean blockedByAny(GridPosition cell, List<SightBlocker> blockers) {
        for (SightBlocker blocker : blockers) if (blocker.isBlocked(cell)) return true;
        return false;
    }
}
