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
        TravelTimeField siteDistanceField = TravelTimeComputer.compute(map, new ZoneId("A_SITE"));

        List<SiteEntry> entries = SiteEntryComputer.compute(map, new ZoneId("A_SITE"), Side.T, tField, siteDistanceField);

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
        TravelTimeField siteDistanceField = TravelTimeComputer.compute(map, new ZoneId("A_SITE"));

        List<SiteEntry> entries = SiteEntryComputer.compute(map, new ZoneId("A_SITE"), Side.T, tField, siteDistanceField);

        assertEquals(1, entries.size());
        assertEquals(3, entries.get(0).chokeWidth());
    }

    @Test
    void stagingPointIsTheLowestTravelTimeCellInTheEntry() {
        GridMap map = twoDisjointEntriesMap();
        TravelTimeField tField = TravelTimeComputer.compute(map, new ZoneId("T_SPAWN"));
        TravelTimeField siteDistanceField = TravelTimeComputer.compute(map, new ZoneId("A_SITE"));

        List<SiteEntry> entries = SiteEntryComputer.compute(map, new ZoneId("A_SITE"), Side.T, tField, siteDistanceField);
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
        TravelTimeField siteDistanceField = TravelTimeComputer.compute(map, new ZoneId("A_SITE"));

        List<SiteEntry> entries = SiteEntryComputer.compute(map, new ZoneId("A_SITE"), Side.CT, allUnreachable, siteDistanceField);

        assertTrue(entries.isEmpty());
    }

    @Test
    void holdPositionLandsPastTheVisibilityBoundaryPlusBufferWhenACoverCellBreaksLineOfSight() {
        // 1x12 corridor: A_SITE at x=0, a single-cell frontier at x=1, then an open
        // run x=2..4, a sight-blocking but still walkable cover cell at x=5, then
        // another open run x=6..11. The doorway search now measures distance from
        // THIS entry's own frontier (x=1), computed internally - not from the site
        // - so with the frontier at x=1 and orthogonal movement costing ~1 tick per
        // cell, cell x has local distance (x-1). siteDistanceField is still passed
        // (kept for API/signature stability - see SiteEntryComputer.compute's
        // Javadoc) but no longer drives this math. From any candidate x>5, the ray
        // back to the frontier at x=1 passes through the blocker at x=5 and is
        // occluded; from x<=5 it isn't (a cell's own occupant never blocks its own
        // sightline - see LineOfSight). So the last LOS-true candidate walking
        // outward is x=5 (local distance 4), the 5-tick doorway buffer targets 9
        // ticks, and x=10 (local distance 9) hits that exactly.
        Cell[][] cells = new Cell[1][12];
        cells[0][0] = new Cell(true, false, new ZoneId("A_SITE"), false);
        for (int x = 1; x < 12; x++) {
            cells[0][x] = new Cell(true, false, null, false);
        }
        cells[0][5] = new Cell(true, true, null, true);
        GridMap map = GridMapLoader.loadForTesting(new MapId("doorway-los-break-test"), 32, 12, 1, cells);

        double[][] ticks = new double[1][12];
        for (int x = 0; x < 12; x++) ticks[0][x] = x;
        TravelTimeField sideField = new TravelTimeField(12, 1, ticks);
        TravelTimeField siteDistanceField = new TravelTimeField(12, 1, ticks);

        List<SiteEntry> entries = SiteEntryComputer.compute(map, new ZoneId("A_SITE"), Side.T, sideField, siteDistanceField);

        assertEquals(1, entries.size());
        SiteEntry entry = entries.get(0);
        assertEquals(new GridPosition(1, 0), entry.stagingPoint());
        assertEquals(new GridPosition(10, 0), entry.holdPosition());
    }

    @Test
    void holdPositionFallsBackToStagingPointWhenTheWholeSearchBoundStaysVisible() {
        // 1x5 corridor: A_SITE at x=0, frontier at x=1, then a short, fully-open run
        // x=2..4 - nothing ever blocks line of sight. Measured from the frontier
        // (local distance x-1), the furthest candidate (x=4, local distance 3) is
        // still short of the 5-tick doorway buffer past its own visibility boundary
        // (itself, since it's the last visible candidate in the whole search
        // bound), so there's no candidate at or beyond the 8-tick target and the
        // entry falls back to its staging point.
        Cell[][] cells = new Cell[1][5];
        cells[0][0] = new Cell(true, false, new ZoneId("A_SITE"), false);
        for (int x = 1; x < 5; x++) {
            cells[0][x] = new Cell(true, false, null, false);
        }
        GridMap map = GridMapLoader.loadForTesting(new MapId("doorway-fallback-test"), 32, 5, 1, cells);

        double[][] ticks = new double[1][5];
        for (int x = 0; x < 5; x++) ticks[0][x] = x;
        TravelTimeField sideField = new TravelTimeField(5, 1, ticks);
        TravelTimeField siteDistanceField = new TravelTimeField(5, 1, ticks);

        List<SiteEntry> entries = SiteEntryComputer.compute(map, new ZoneId("A_SITE"), Side.T, sideField, siteDistanceField);

        assertEquals(1, entries.size());
        SiteEntry entry = entries.get(0);
        assertEquals(new GridPosition(1, 0), entry.stagingPoint());
        assertEquals(entry.stagingPoint(), entry.holdPosition());
    }

    @Test
    void holdPositionNeverLandsInTheOtherSitesZoneEvenWhenTheDoorwaySearchWouldOtherwiseReachIt() {
        // Regression test for a real bug found on Map4: a 1x16 corridor with
        // A_SITE at x=0 and B_SITE at x=15, joined by ONE continuous open
        // corridor (frontier at x=1, a sight-blocking cover cell at x=10, then
        // open cells x=11..14 right up to B_SITE's own doorstep). Measured from
        // A_SITE's entry's own frontier (local distance x-1): the LOS boundary is
        // x=10 (local distance 9), so the 5-tick buffer targets 14 ticks - which
        // is EXACTLY B_SITE's cell (x=15, local distance 14). Excluding both
        // sites from candidacy (not just the entry's own site) means x=15 is never
        // a candidate at all, so nothing reaches the 14-tick target and the entry
        // correctly falls back to its staging point - rather than the pre-fix
        // behavior of landing the hold position inside the OTHER site's zone.
        Cell[][] cells = new Cell[1][16];
        cells[0][0] = new Cell(true, false, new ZoneId("A_SITE"), false);
        for (int x = 1; x < 15; x++) {
            cells[0][x] = new Cell(true, false, null, false);
        }
        cells[0][10] = new Cell(true, true, null, true);
        cells[0][15] = new Cell(true, false, new ZoneId("B_SITE"), false);
        GridMap map = GridMapLoader.loadForTesting(new MapId("doorway-other-site-exclusion-test"), 32, 16, 1, cells);

        double[][] ticks = new double[1][16];
        for (int x = 0; x < 16; x++) ticks[0][x] = x;
        TravelTimeField sideField = new TravelTimeField(16, 1, ticks);
        TravelTimeField siteDistanceField = new TravelTimeField(16, 1, ticks);

        List<SiteEntry> entries = SiteEntryComputer.compute(map, new ZoneId("A_SITE"), Side.T, sideField, siteDistanceField);

        assertEquals(1, entries.size());
        SiteEntry entry = entries.get(0);
        assertEquals(new GridPosition(1, 0), entry.stagingPoint());
        assertEquals(entry.stagingPoint(), entry.holdPosition());
        assertNotEquals(new GridPosition(15, 0), entry.holdPosition());
    }

    @Test
    void holdPositionLandsInItsOwnCorridorNotNearAFarSiteWhenThereIsRoomToSpare() {
        // Same shape as the exclusion regression above, but with more open runway
        // between the LOS break and B_SITE (x=11..19 open, B_SITE now at x=20) so
        // the 14-tick target actually lands on a real, own-corridor cell (x=15,
        // local distance 14 - an exact match) well short of B_SITE, rather than
        // falling back. Confirms the fix doesn't just suppress the bug via
        // fallback - it finds a genuine nearby doorway when the corridor has one.
        Cell[][] cells = new Cell[1][21];
        cells[0][0] = new Cell(true, false, new ZoneId("A_SITE"), false);
        for (int x = 1; x < 20; x++) {
            cells[0][x] = new Cell(true, false, null, false);
        }
        cells[0][10] = new Cell(true, true, null, true);
        cells[0][20] = new Cell(true, false, new ZoneId("B_SITE"), false);
        GridMap map = GridMapLoader.loadForTesting(new MapId("doorway-own-corridor-test"), 32, 21, 1, cells);

        double[][] ticks = new double[1][21];
        for (int x = 0; x < 21; x++) ticks[0][x] = x;
        TravelTimeField sideField = new TravelTimeField(21, 1, ticks);
        TravelTimeField siteDistanceField = new TravelTimeField(21, 1, ticks);

        List<SiteEntry> entries = SiteEntryComputer.compute(map, new ZoneId("A_SITE"), Side.T, sideField, siteDistanceField);

        assertEquals(1, entries.size());
        SiteEntry entry = entries.get(0);
        assertEquals(new GridPosition(1, 0), entry.stagingPoint());
        assertEquals(new GridPosition(15, 0), entry.holdPosition());
    }
}
