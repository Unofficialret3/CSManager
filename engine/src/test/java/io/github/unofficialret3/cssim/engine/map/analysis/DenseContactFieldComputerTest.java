package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.Cell;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.MapId;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class DenseContactFieldComputerTest {

    /**
     * A 6x6 fully open, fully walkable room with uniform (but distinct) T/CT arrival
     * times everywhere. With {@code SAMPLE_STRIDE == 3}, the only candidate cells in a
     * 0..5 range are x/y in {0, 3} — exactly (0,0), (3,0), (0,3), (3,3) — so every one
     * of the 16 pairs drawn from that same 4-cell set is both reachable and visible
     * (no obstruction anywhere in an open room), letting the whole 4x4 pairing and its
     * exact sort order be asserted precisely.
     */
    @Test
    void onlyEveryThirdCellIsUsedAsACandidateAndOutputIsSortedDeterministically() {
        Cell[][] cells = new Cell[6][6];
        for (Cell[] row : cells) {
            for (int x = 0; x < 6; x++) {
                row[x] = new Cell(true, false, null, false);
            }
        }
        GridMap map = GridMapLoader.loadForTesting(new MapId("dense-sample-test"), 32, 6, 6, cells);

        double[][] tTicks = new double[6][6];
        double[][] ctTicks = new double[6][6];
        for (double[] row : tTicks) {
            java.util.Arrays.fill(row, 1.0);
        }
        for (double[] row : ctTicks) {
            java.util.Arrays.fill(row, 2.0);
        }
        TravelTimeField tField = new TravelTimeField(6, 6, tTicks);
        TravelTimeField ctField = new TravelTimeField(6, 6, ctTicks);

        List<ContactPoint> points = DenseContactFieldComputer.compute(map, tField, ctField);

        // Only x,y in {0,3} ever appear, on either side.
        List<GridPosition> allowed = List.of(new GridPosition(0, 0), new GridPosition(3, 0),
                new GridPosition(0, 3), new GridPosition(3, 3));
        for (ContactPoint p : points) {
            assertEquals(true, allowed.contains(p.tCell()), "unexpected T candidate: " + p.tCell());
            assertEquals(true, allowed.contains(p.ctCell()), "unexpected CT candidate: " + p.ctCell());
        }

        // Every one of the 4x4 = 16 pairs is visible and reachable, all at tick
        // floor(max(1.0, 2.0)) == 2, so the tie-break is purely (tCell.y, tCell.x,
        // ctCell.y, ctCell.x) ascending.
        assertEquals(16, points.size());
        List<GridPosition> expectedOrder = List.of(
                new GridPosition(0, 0), new GridPosition(3, 0), new GridPosition(0, 3), new GridPosition(3, 3));
        int i = 0;
        for (GridPosition tCell : expectedOrder) {
            for (GridPosition ctCell : expectedOrder) {
                ContactPoint p = points.get(i++);
                assertEquals(tCell, p.tCell());
                assertEquals(ctCell, p.ctCell());
                assertEquals(2, p.tick());
            }
        }
    }

    /**
     * Degenerate self-pair: a candidate paired with itself is trivially visible and
     * must appear ("both sides could physically meet at this exact point"), not be
     * filtered out as a bug.
     */
    @Test
    void aCandidatePairedWithItselfProducesAContactPoint() {
        Cell[][] cells = new Cell[3][3];
        for (Cell[] row : cells) {
            for (int x = 0; x < 3; x++) {
                row[x] = new Cell(true, false, null, false);
            }
        }
        GridMap map = GridMapLoader.loadForTesting(new MapId("dense-self-test"), 32, 3, 3, cells);
        TravelTimeField field = new TravelTimeField(3, 3, new double[][]{{1, 1, 1}, {1, 1, 1}, {1, 1, 1}});

        List<ContactPoint> points = DenseContactFieldComputer.compute(map, field, field);

        assertEquals(1, points.size());
        assertEquals(new GridPosition(0, 0), points.get(0).tCell());
        assertEquals(new GridPosition(0, 0), points.get(0).ctCell());
    }

    /**
     * A 7x1 corridor with candidates at x=0,3,6 (y=0 satisfies y%3==0 trivially) and a
     * sight-blocking wall at x=2 (itself not a candidate, since 2 % 3 != 0). The wall
     * sits on every straight line that passes through it, so any pair whose line of
     * sight crosses x=2 must be excluded: (0,0)-(3,0), (0,0)-(6,0) and their reverses.
     * The remaining 5 of the 9 candidate pairs — the three self-pairs plus (3,0)-(6,0)
     * and its reverse — are unobstructed and must be present.
     */
    @Test
    void aLineOfSightBlockedPairIsExcluded() {
        Cell[][] cells = new Cell[1][7];
        for (int x = 0; x < 7; x++) {
            cells[0][x] = new Cell(true, false, null, false);
        }
        cells[0][2] = new Cell(false, true, null, false);
        GridMap map = GridMapLoader.loadForTesting(new MapId("dense-blocked-test"), 32, 7, 1, cells);
        TravelTimeField field = new TravelTimeField(7, 1, new double[][]{{0, 1, 2, 3, 4, 5, 6}});

        List<ContactPoint> points = DenseContactFieldComputer.compute(map, field, field);

        assertEquals(5, points.size());
        assertFalse(points.stream().anyMatch(p ->
                p.tCell().equals(new GridPosition(0, 0)) && p.ctCell().equals(new GridPosition(3, 0))));
        assertFalse(points.stream().anyMatch(p ->
                p.tCell().equals(new GridPosition(0, 0)) && p.ctCell().equals(new GridPosition(6, 0))));
        assertFalse(points.stream().anyMatch(p ->
                p.tCell().equals(new GridPosition(3, 0)) && p.ctCell().equals(new GridPosition(0, 0))));
        assertFalse(points.stream().anyMatch(p ->
                p.tCell().equals(new GridPosition(6, 0)) && p.ctCell().equals(new GridPosition(0, 0))));
    }
}
