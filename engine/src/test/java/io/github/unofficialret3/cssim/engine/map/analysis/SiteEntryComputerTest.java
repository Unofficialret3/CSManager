package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SiteEntryComputerTest {

    private static final ZoneId A_SITE = new ZoneId("A_SITE");
    private static final ZoneId T_SPAWN = new ZoneId("T_SPAWN");
    private static final ZoneId CT_SPAWN = new ZoneId("CT_SPAWN");

    /** Single call site for {@link SiteEntryComputer#compute}, so a signature change
     *  touches one line of this test class. */
    private static List<SiteEntry> compute(GridMap map, ZoneId site, Side side, TravelTimeField sideField) {
        return SiteEntryComputer.compute(map, site, side, sideField);
    }

    /**
     * Builds a test map from ASCII rows: {@code #} wall, {@code .} open, {@code x}
     * walkable sight-blocking cover, {@code A}/{@code B} A_SITE/B_SITE, {@code T}/
     * {@code C} T_SPAWN/CT_SPAWN.
     */
    private static GridMap ascii(String id, String... rows) {
        int height = rows.length;
        int width = rows[0].length();
        Cell[][] cells = new Cell[height][width];
        for (int y = 0; y < height; y++) {
            assertEquals(width, rows[y].length(), "ragged row " + y);
            for (int x = 0; x < width; x++) {
                cells[y][x] = switch (rows[y].charAt(x)) {
                    case '#' -> new Cell(false, true, null, false);
                    case '.' -> new Cell(true, false, null, false);
                    case 'x' -> new Cell(true, true, null, true);
                    case 'A' -> new Cell(true, false, A_SITE, false);
                    case 'B' -> new Cell(true, false, new ZoneId("B_SITE"), false);
                    case 'T' -> new Cell(true, false, T_SPAWN, false);
                    case 'C' -> new Cell(true, false, CT_SPAWN, false);
                    default -> throw new IllegalArgumentException("bad char at " + x + "," + y);
                };
            }
        }
        return GridMapLoader.loadForTesting(new MapId(id), 32, width, height, cells);
    }

    /** 5x3 grid. Row 1 (middle) has A_SITE at (2,1); the only ways in are straight
     *  down from (2,0) and straight up from (2,2) - two disjoint entries. */
    private static GridMap twoDisjointEntriesMap() {
        return ascii("two-entries-test",
                "##T##",
                "##A##",
                "##.##");
    }

    @Test
    void twoDisjointCorridorsProduceTwoEntries() {
        GridMap map = twoDisjointEntriesMap();
        TravelTimeField tField = TravelTimeComputer.compute(map, T_SPAWN);

        List<SiteEntry> entries = compute(map, A_SITE, Side.T, tField);

        assertEquals(2, entries.size());
        assertTrue(entries.stream().allMatch(e -> e.site().equals(A_SITE)));
        assertTrue(entries.stream().allMatch(e -> e.side() == Side.T));
        assertTrue(entries.stream().anyMatch(e -> e.cells().equals(List.of(new GridPosition(2, 0)))));
        assertTrue(entries.stream().anyMatch(e -> e.cells().equals(List.of(new GridPosition(2, 2)))));
    }

    @Test
    void singleWideOpeningProducesOneEntry() {
        GridMap map = ascii("wide-opening-test",
                "TTT",
                "AAA");
        TravelTimeField tField = TravelTimeComputer.compute(map, T_SPAWN);

        List<SiteEntry> entries = compute(map, A_SITE, Side.T, tField);

        assertEquals(1, entries.size());
        assertEquals(3, entries.get(0).chokeWidth());
    }

    @Test
    void stagingPointIsTheLowestTravelTimeCellInTheEntry() {
        GridMap map = twoDisjointEntriesMap();
        TravelTimeField tField = TravelTimeComputer.compute(map, T_SPAWN);

        List<SiteEntry> entries = compute(map, A_SITE, Side.T, tField);
        SiteEntry viaSpawnSide = entries.stream()
                .filter(e -> e.cells().contains(new GridPosition(2, 0))).findFirst().orElseThrow();

        assertEquals(new GridPosition(2, 0), viaSpawnSide.stagingPoint());
    }

    @Test
    void aBackDoorUnreachableFromOneSideProducesNoEntryForThatSide() {
        GridMap map = twoDisjointEntriesMap();
        TravelTimeField allUnreachable = new TravelTimeField(5, 3, new double[3][5]);
        for (double[] row : allUnreachable.ticks()) java.util.Arrays.fill(row, Double.POSITIVE_INFINITY);

        List<SiteEntry> entries = compute(map, A_SITE, Side.CT, allUnreachable);

        assertTrue(entries.isEmpty());
    }

    @Test
    void holdPositionIsFiveTicksPastTheLastCellOnTheBackwardPathThatStillSeesTheStagingPoint() {
        // A_SITE at x=0, staging point x=1, cover at x=5, T_SPAWN at x=13. The
        // backward path from x=1 toward spawn is x=2..13. Cells x<=5 still see x=1
        // (the cover cell never blocks its own sightline); x>=6 are occluded by it.
        // Boundary = x=5; 5 orthogonal steps further = x=10.
        GridMap map = ascii("doorway-los-break-test", "A....x.......T");
        TravelTimeField tField = TravelTimeComputer.compute(map, T_SPAWN);

        List<SiteEntry> entries = compute(map, A_SITE, Side.T, tField);

        assertEquals(1, entries.size());
        assertEquals(new GridPosition(1, 0), entries.get(0).stagingPoint());
        assertEquals(new GridPosition(10, 0), entries.get(0).holdPosition());
    }

    @Test
    void holdPositionIsTheLastPathCellWhenTheBufferRunsPastTheEndOfThePath() {
        // Same as above but T_SPAWN at x=8: the path (x=2..8) loses sight after
        // x=5, but only 3 ticks of path remain past the boundary - the hold is the
        // path's last cell, not a fallback to the staging point.
        GridMap map = ascii("doorway-short-buffer-test", "A....x..T");
        TravelTimeField tField = TravelTimeComputer.compute(map, T_SPAWN);

        List<SiteEntry> entries = compute(map, A_SITE, Side.T, tField);

        assertEquals(new GridPosition(8, 0), entries.get(0).holdPosition());
    }

    @Test
    void holdPositionFallsBackToStagingPointWhenTheWholeBackwardPathStaysVisible() {
        // A short, fully open connector straight to spawn: every backward-path cell
        // sees the staging point, so there is no doorway - fall back.
        GridMap map = ascii("doorway-fallback-test", "A....T");
        TravelTimeField tField = TravelTimeComputer.compute(map, T_SPAWN);

        List<SiteEntry> entries = compute(map, A_SITE, Side.T, tField);

        assertEquals(1, entries.size());
        assertEquals(new GridPosition(1, 0), entries.get(0).stagingPoint());
        assertEquals(entries.get(0).stagingPoint(), entries.get(0).holdPosition());
    }

    @Test
    void backwardPathStopsBeforeEnteringEitherSiteZone() {
        // The only route from staging (x=1) back to T_SPAWN (x=17) runs through
        // B_SITE (x=15). The walk stops at x=14; the boundary is the cover at x=10
        // and the +5 buffer would reach x=15 - B_SITE - so the hold is the last
        // non-site path cell, x=14.
        GridMap map = ascii("doorway-other-site-test", "A.........x....B.T");
        TravelTimeField tField = TravelTimeComputer.compute(map, T_SPAWN);

        List<SiteEntry> entries = compute(map, A_SITE, Side.T, tField);

        assertEquals(1, entries.size());
        assertEquals(new GridPosition(14, 0), entries.get(0).holdPosition());
    }

    /**
     * T's raw shortest path to the right-hand entry (7,1) cuts through A_SITE via
     * the left door at (3,1); a longer route exists around the site (down x=10,
     * along row 4, up x=2). The backtrace must take the route around rather than
     * stopping at the site and falling back to the staging point.
     */
    @Test
    void backwardPathRoutesAroundTheSiteInsteadOfFallingBackWhenTheShortcutCrossesIt() {
        GridMap map = ascii("doorway-route-around-site-test",
                "#############",
                "##..AAA....##",
                "##.#######.##",
                "##.#######.##",
                "#T.........##",
                "#############");
        TravelTimeField tField = TravelTimeComputer.compute(map, T_SPAWN);
        List<GridPosition> siteCells = map.walkableCellsInZone(A_SITE);
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));

        SiteEntry right = compute(map, A_SITE, Side.T, tField).stream()
                .filter(e -> e.cells().equals(List.of(new GridPosition(7, 1)))).findFirst().orElseThrow();

        assertNotEquals(right.stagingPoint(), right.holdPosition(), "must not fall back");
        assertEquals(4, right.holdPosition().y(), "hold must be on the route around, row 4: " + right.holdPosition());
        assertTrue(siteCells.stream().noneMatch(c -> LineOfSight.isVisible(right.holdPosition(), c, blockers)));
        assertEquals(new GridPosition(8, 4), right.holdPosition());
    }

    /**
     * The visibility boundary is measured against the whole site, not just the
     * staging point: a path cell that has lost sight of the staging point but can
     * still see another site cell is still "in view", so the hold must be past it.
     *
     * <p>Staging is (4,3). The cover at (5,3) hides it from every path cell past
     * (5,3), so a staging-only check puts the boundary at (5,3) (cost 1) and the
     * hold 5 ticks on at (8,5). But the path cells in row 3 (x=6..8) still see the
     * site's upper rows over the open rows 1-2; only (8,4), where the corridor
     * turns down, loses the whole site. Boundary (8,3) (cost 4) + 5 = (8,8).
     */
    @Test
    void holdPositionIsOutOfSightOfEverySiteCellNotJustTheStagingPoint() {
        GridMap map = ascii("doorway-site-wide-los-test",
                "##########",
                "#AAA.....#",
                "#AAA.....#",
                "#AAA.x...#",
                "########.#",
                "########.#",
                "########.#",
                "########.#",
                "########.#",
                "########.#",
                "########.#",
                "########T#");
        TravelTimeField tField = TravelTimeComputer.compute(map, T_SPAWN);
        List<GridPosition> siteCells = map.walkableCellsInZone(A_SITE);
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));

        List<SiteEntry> entries = compute(map, A_SITE, Side.T, tField);

        assertEquals(1, entries.size());
        SiteEntry entry = entries.get(0);
        assertNotEquals(entry.stagingPoint(), entry.holdPosition());
        assertTrue(siteCells.stream().noneMatch(c -> LineOfSight.isVisible(entry.holdPosition(), c, blockers)),
                "hold " + entry.holdPosition() + " still sees the site");
        assertEquals(new GridPosition(4, 3), entry.stagingPoint());
        assertEquals(new GridPosition(8, 8), entry.holdPosition());
    }

    /**
     * Two entries into the same site, close together: E1 enters from below at
     * (4,7), with its own corridor running straight down to T_SPAWN (x=4, y=8..19)
     * and a cover cell at (4,10) that breaks sight; E2 enters from the left at
     * (3,5), with its own dead-end corridor running up column x=2. A short cross
     * passage (row 8, then column x=2 rows 5-7) links E2's corridor to E1's.
     *
     * <p>The old radius searches (distance from the site, or distance from E1's own
     * frontier) flood-fill every direction and pick the candidate nearest a target
     * distance, breaking ties toward smaller y - so E1's hold lands up E2's corridor
     * (column x=2, small y) at the same distance as E1's real doorway. The backward
     * trace follows E1's own shortest path to spawn and never leaves column x=4.
     */
    @Test
    void holdPositionStaysOnItsOwnCorridorWhenASiblingEntryIsNearby() {
        GridMap map = ascii("doorway-branching-test",
                "##########",
                "##.#######",
                "##.#######",
                "##.#######",
                "##.#######",
                "##..A#####",
                "##.#A#####",
                "##.#.#####",
                "##...#####",
                "####.#####",
                "####x#####",
                "####.#####",
                "####.#####",
                "####.#####",
                "####.#####",
                "####.#####",
                "####.#####",
                "####.#####",
                "####.#####",
                "####T#####");
        TravelTimeField tField = TravelTimeComputer.compute(map, T_SPAWN);

        List<SiteEntry> entries = compute(map, A_SITE, Side.T, tField);

        assertEquals(2, entries.size());
        SiteEntry e1 = entries.stream()
                .filter(e -> e.cells().equals(List.of(new GridPosition(4, 7)))).findFirst().orElseThrow();
        SiteEntry e2 = entries.stream()
                .filter(e -> e.cells().equals(List.of(new GridPosition(3, 5)))).findFirst().orElseThrow();
        // Boundary is the cover at (4,10); +5 ticks straight down = (4,15).
        assertEquals(new GridPosition(4, 15), e1.holdPosition());
        assertEquals(4, e1.holdPosition().x(), "E1's hold must stay on E1's own corridor (x=4)");
        // E2's only route to spawn that avoids the site runs through the cross
        // passage and then down E1's corridor, so E2 legitimately shares E1's trunk
        // doorway. (Its raw shortest path would cut through the site instead.)
        assertEquals(new GridPosition(4, 15), e2.holdPosition());
    }

    /**
     * One opening shared by both sides: a stem (x=8, y=2..4) below A_SITE meets a
     * horizontal corridor (y=5) that leads left to T_SPAWN and right to CT_SPAWN.
     * Both sides reach the same frontier cell (8,2), but each side's own backward
     * path turns toward its own spawn at the junction, so their doorways diverge -
     * T's to the left, CT's to the right. The old radius search gave both sides the
     * identical hold, since side only gated reachability, not direction.
     */
    @Test
    void tAndCtEntriesAtASharedOpeningGetDifferentHoldPositions() {
        GridMap map = ascii("doorway-shared-opening-test",
                "#################",
                "########A########",
                "########.########",
                "########.########",
                "########.########",
                "#T.............C#",
                "#################");
        TravelTimeField tField = TravelTimeComputer.compute(map, T_SPAWN);
        TravelTimeField ctField = TravelTimeComputer.compute(map, CT_SPAWN);

        SiteEntry t = compute(map, A_SITE, Side.T, tField).get(0);
        SiteEntry ct = compute(map, A_SITE, Side.CT, ctField).get(0);

        assertEquals(t.stagingPoint(), ct.stagingPoint());
        assertNotEquals(t.holdPosition(), ct.holdPosition());
        assertTrue(t.holdPosition().x() < 8, "T's hold should be on T's side: " + t.holdPosition());
        assertTrue(ct.holdPosition().x() > 8, "CT's hold should be on CT's side: " + ct.holdPosition());
    }
}
