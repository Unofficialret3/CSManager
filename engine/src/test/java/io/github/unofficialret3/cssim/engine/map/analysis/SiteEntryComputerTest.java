package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SiteEntryComputerTest {

    /** 7x1 corridor: T_SPAWN(0) - open(1) - A_SITE(2,3) - open(4) - open(5) -
     *  T_SPAWN row continues... actually needs two DISTINCT corridors, built as a
     *  small T-shape grid below. */
    private static GridMap twoDisjointEntriesMap() {
        // 5x3 grid. Row 1 (middle) is a horizontal corridor with A_SITE at (2,1).
        // Row 0 has an opening into (2,1) from above at x=2; row 2 has an opening
        // into (2,1) from below at x=2. The middle row's x=1 and x=3 are walls, so
        // the only ways into the site are straight down from (2,0) and straight up
        // from (2,2) - two disjoint entries.
        Cell[][] cells = new Cell[3][5];
        for (Cell[] row : cells) {
            for (int x = 0; x < 5; x++) {
                row[x] = new Cell(false, true, null, false);
            }
        }
        cells[0][2] = new Cell(true, false, new ZoneId("T_SPAWN"), false);
        cells[1][2] = new Cell(true, false, new ZoneId("A_SITE"), false);
        cells[2][2] = new Cell(true, false, null, false);
        return GridMapLoader.loadForTesting(new MapId("two-entries-test"), 32, 5, 3, cells);
    }

    @Test
    void twoDisjointCorridorsProduceTwoEntries() {
        GridMap map = twoDisjointEntriesMap();
        TravelTimeField tField = TravelTimeComputer.compute(map, new ZoneId("T_SPAWN"));

        List<SiteEntry> entries = SiteEntryComputer.compute(map, new ZoneId("A_SITE"), Side.T, tField);

        assertEquals(2, entries.size());
        assertTrue(entries.stream().allMatch(e -> e.site().equals(new ZoneId("A_SITE"))));
        assertTrue(entries.stream().allMatch(e -> e.side() == Side.T));
        // One entry via (2,0), the other via (2,2) - each a single-cell frontier.
        assertTrue(entries.stream().anyMatch(e -> e.cells().equals(List.of(new GridPosition(2, 0)))));
        assertTrue(entries.stream().anyMatch(e -> e.cells().equals(List.of(new GridPosition(2, 2)))));
    }

    @Test
    void singleWideOpeningProducesOneEntry() {
        // 3x2 grid: row 0 is T_SPAWN across all 3 columns, row 1 is A_SITE across
        // all 3 columns - one wide, fully-connected frontier, not three entries.
        Cell[][] cells = new Cell[2][3];
        for (int x = 0; x < 3; x++) {
            cells[0][x] = new Cell(true, false, new ZoneId("T_SPAWN"), false);
            cells[1][x] = new Cell(true, false, new ZoneId("A_SITE"), false);
        }
        GridMap map = GridMapLoader.loadForTesting(new MapId("wide-opening-test"), 32, 3, 2, cells);
        TravelTimeField tField = TravelTimeComputer.compute(map, new ZoneId("T_SPAWN"));

        List<SiteEntry> entries = SiteEntryComputer.compute(map, new ZoneId("A_SITE"), Side.T, tField);

        assertEquals(1, entries.size());
        assertEquals(3, entries.get(0).chokeWidth());
    }

    @Test
    void stagingPointIsTheLowestTravelTimeCellInTheEntry() {
        GridMap map = twoDisjointEntriesMap();
        TravelTimeField tField = TravelTimeComputer.compute(map, new ZoneId("T_SPAWN"));

        List<SiteEntry> entries = SiteEntryComputer.compute(map, new ZoneId("A_SITE"), Side.T, tField);
        SiteEntry viaSpawnSide = entries.stream()
                .filter(e -> e.cells().contains(new GridPosition(2, 0))).findFirst().orElseThrow();

        // Only one candidate cell in this entry, so it must be the staging point.
        assertEquals(new GridPosition(2, 0), viaSpawnSide.stagingPoint());
    }

    @Test
    void aBackDoorUnreachableFromOneSideProducesNoEntryForThatSide() {
        GridMap map = twoDisjointEntriesMap();
        // CT_SPAWN doesn't exist on this map, so a CT travel-time field where every
        // frontier cell is unreachable simulates "this side can't get here."
        TravelTimeField allUnreachable = new TravelTimeField(5, 3, new double[3][5]);
        for (double[] row : allUnreachable.ticks()) java.util.Arrays.fill(row, Double.POSITIVE_INFINITY);

        List<SiteEntry> entries = SiteEntryComputer.compute(map, new ZoneId("A_SITE"), Side.CT, allUnreachable);

        assertTrue(entries.isEmpty());
    }
}
