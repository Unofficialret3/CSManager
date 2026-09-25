package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ControlPointComputerTest {

    private static final Cell WALL = new Cell(false, true, null, false);

    private static Cell zone(String name) {
        return new Cell(true, false, new ZoneId(name), false);
    }

    private static Cell unnamed() {
        return new Cell(true, false, null, false);
    }

    private static Cell[][] walls(int width, int height) {
        Cell[][] cells = new Cell[height][width];
        for (Cell[] row : cells) for (int x = 0; x < width; x++) row[x] = WALL;
        return cells;
    }

    /** The four travel-time fields {@link MapAnalyzer#analyze} feeds the computer. */
    private record Fields(TravelTimeField t, TravelTimeField ct, TravelTimeField a, TravelTimeField b) {
        static Fields of(GridMap map) {
            return new Fields(TravelTimeComputer.compute(map, new ZoneId("T_SPAWN")),
                    TravelTimeComputer.compute(map, new ZoneId("CT_SPAWN")),
                    TravelTimeComputer.compute(map, new ZoneId("A_SITE")),
                    TravelTimeComputer.compute(map, new ZoneId("B_SITE")));
        }

        Optional<ZoneId> controlPoint(GridMap map) {
            return ControlPointComputer.compute(map, t, ct, a, b);
        }

        Set<GridPosition> candidates(GridMap map) {
            return ControlPointComputer.candidateCells(map, t, ct, a, b);
        }
    }

    /** Asserts every walkable cell of {@code zoneName} individually clears all four
     *  route pairs - i.e. the zone genuinely qualifies, not just some of it. */
    private static void assertWholeZoneQualifies(GridMap map, Set<GridPosition> candidates, String zoneName) {
        var cells = map.walkableCellsInZone(new ZoneId(zoneName));
        assertFalse(cells.isEmpty(), zoneName + " has no cells");
        for (GridPosition cell : cells) {
            assertTrue(candidates.contains(cell), zoneName + " cell " + cell + " does not pass all four routes");
        }
    }

    /** 5x3: T_SPAWN(0,1) - MID(1..3,1) - CT_SPAWN(4,1), A_SITE(2,0) and B_SITE(2,2)
     *  hang off MID, so every T/CT-to-site route must cross MID. */
    private static GridMap corridorWithMidHub() {
        Cell[][] cells = walls(5, 3);
        cells[1][0] = zone("T_SPAWN");
        cells[1][1] = zone("MID");
        cells[1][2] = zone("MID");
        cells[1][3] = zone("MID");
        cells[1][4] = zone("CT_SPAWN");
        cells[0][2] = zone("A_SITE");
        cells[2][2] = zone("B_SITE");
        return GridMapLoader.loadForTesting(new MapId("mid-hub-test"), 32, 5, 3, cells);
    }

    @Test
    void aHubOnEveryRouteIsTheControlPoint() {
        GridMap map = corridorWithMidHub();

        assertEquals(Optional.of(new ZoneId("MID")), Fields.of(map).controlPoint(map));
    }

    @Test
    void aRouteThatDoesNotExistCannotBeSatisfiedSoThereIsNoControlPoint() {
        // Two fully separate corridors, T-to-A and CT-to-B: T-to-B and CT-to-A are
        // unreachable, so no cell can clear all four route pairs.
        Cell[][] cells = walls(3, 3);
        cells[0][0] = zone("T_SPAWN");
        cells[0][1] = zone("A_SHORT");
        cells[0][2] = zone("A_SITE");
        cells[2][0] = zone("CT_SPAWN");
        cells[2][1] = zone("B_SHORT");
        cells[2][2] = zone("B_SITE");
        GridMap map = GridMapLoader.loadForTesting(new MapId("no-hub-test"), 32, 3, 3, cells);

        assertEquals(Optional.empty(), Fields.of(map).controlPoint(map));
    }

    @Test
    void aZoneOnNearShortestPathIsTheControlPoint() {
        // 7x3: T_SPAWN(0,1) - MID(1..5,1) - CT_SPAWN(6,1), A_SITE(0,0) directly next
        // to T_SPAWN, B_SITE(6,2) directly next to CT_SPAWN. MID is on NO exact
        // T-to-A or CT-to-B shortest path (those are one step long) - it only
        // qualifies because it is within ROUTE_SLACK_TICKS of all four.
        Cell[][] cells = walls(7, 3);
        cells[1][0] = zone("T_SPAWN");
        for (int x = 1; x <= 5; x++) cells[1][x] = zone("MID");
        cells[1][6] = zone("CT_SPAWN");
        cells[0][0] = zone("A_SITE");
        cells[0][1] = unnamed();
        cells[2][6] = zone("B_SITE");
        cells[2][5] = unnamed();
        GridMap map = GridMapLoader.loadForTesting(new MapId("near-shortest-test"), 32, 7, 3, cells);
        Fields fields = Fields.of(map);

        assertWholeZoneQualifies(map, fields.candidates(map), "MID");
        assertEquals(Optional.of(new ZoneId("MID")), fields.controlPoint(map));
    }

    /**
     * The failure mode rounds 1-3 kept admitting: a zone on both of T's routes and
     * one of CT's, but far off CT's route to the other site. One row, B_SITE on the
     * left, A_SITE on the right with CT_SPAWN right next to it:
     *
     * <pre>
     *   row 0:  B_SITE . . . . FORK FORK FORK . . . (91 cells) . . . A_SITE CT_SPAWN
     *   row 1:                   T_SPAWN (under the middle FORK cell)
     * </pre>
     *
     * FORK is on T-to-A, T-to-B and CT-to-B (CT must walk back through FORK to reach
     * B), but CT-to-A is a single step, and any detour via FORK is ~180 cells - far
     * beyond {@link ControlPointComputer#ROUTE_SLACK_TICKS}. The corridor between
     * FORK and A_SITE is longer than twice the slack, so no cell on it is within
     * slack of both FORK-side and A-side routes either. A counted 3-of-4 scheme
     * picks FORK here; the four-way conjunction must not.
     */
    @Test
    void aZoneOnThreeOfFourRoutesIsNotAControlPoint() {
        int forkX = 30;
        int corridorToA = 91;
        int aX = forkX + 1 + corridorToA + 1;
        int width = aX + 2;
        Cell[][] cells = walls(width, 2);
        cells[0][0] = zone("B_SITE");
        for (int x = 1; x < forkX - 1; x++) cells[0][x] = unnamed();
        cells[0][forkX - 1] = zone("FORK");
        cells[0][forkX] = zone("FORK");
        cells[0][forkX + 1] = zone("FORK");
        for (int x = forkX + 2; x < aX; x++) cells[0][x] = unnamed();
        cells[0][aX] = zone("A_SITE");
        cells[0][aX + 1] = zone("CT_SPAWN");
        cells[1][forkX] = zone("T_SPAWN");
        GridMap map = GridMapLoader.loadForTesting(new MapId("three-of-four-test"), 32, width, 2, cells);
        Fields fields = Fields.of(map);

        // Sanity-check the geometry really is the three-of-four case: CT-to-A's
        // shortest route is one step, and FORK sits far outside its slack.
        GridPosition fork = new GridPosition(forkX, 0);
        GridPosition aSite = new GridPosition(aX, 0);
        assertEquals(1.0, fields.ct().at(aSite), 1e-9);
        assertTrue(fields.ct().at(fork) + fields.a().at(fork) > 1.0 + ControlPointComputer.ROUTE_SLACK_TICKS);

        assertEquals(Set.of(), fields.candidates(map));
        assertEquals(Optional.empty(), fields.controlPoint(map));
    }

    /**
     * Two differently-named zones in one cluster, both wholly inside it (qualifying
     * fraction 1.0 each): the fraction tie falls back to raw cell count, so the
     * majority wins even though the minority zone is discovered first.
     *
     * <pre>
     *   row 0:  #  #  #  #  A  #  #
     *   row 1:  T  Q  Q  P  P  P  CT      (Q = EARLY_MINORITY, P = LATE_MAJORITY)
     *   row 2:  #  #  #  #  B  #  #
     * </pre>
     */
    @Test
    void withinOneClusterAnEqualFractionFallsBackToMoreCellsEvenIfDiscoveredLater() {
        Cell[][] cells = walls(7, 3);
        cells[1][0] = zone("T_SPAWN");
        cells[1][1] = zone("EARLY_MINORITY");
        cells[1][2] = zone("EARLY_MINORITY");
        cells[1][3] = zone("LATE_MAJORITY");
        cells[1][4] = zone("LATE_MAJORITY");
        cells[1][5] = zone("LATE_MAJORITY");
        cells[1][6] = zone("CT_SPAWN");
        cells[0][4] = zone("A_SITE");
        cells[2][4] = zone("B_SITE");
        GridMap map = GridMapLoader.loadForTesting(new MapId("majority-test"), 32, 7, 3, cells);
        Fields fields = Fields.of(map);

        Set<GridPosition> candidates = fields.candidates(map);
        assertWholeZoneQualifies(map, candidates, "EARLY_MINORITY");
        assertWholeZoneQualifies(map, candidates, "LATE_MAJORITY");
        assertEquals(5, candidates.size(), "all five zone cells form one cluster");

        assertEquals(Optional.of(new ZoneId("LATE_MAJORITY")), fields.controlPoint(map));
    }

    /**
     * Two differently-named zones in one cluster with equal qualifying fraction
     * (1.0) AND equal cell counts: the lexically smaller name wins. ALPHA is
     * deliberately discovered second, so this cannot pass by discovery order.
     *
     * <pre>
     *   row 0:  #  #  #  A  #  #
     *   row 1:  T  Z  Z  L  L  CT      (Z = ZULU, discovered first; L = ALPHA)
     *   row 2:  #  #  #  B  #  #
     * </pre>
     */
    @Test
    void withinOneClusterAFullTieGoesToTheLexicallySmallerZoneName() {
        Cell[][] cells = walls(6, 3);
        cells[1][0] = zone("T_SPAWN");
        cells[1][1] = zone("ZULU");
        cells[1][2] = zone("ZULU");
        cells[1][3] = zone("ALPHA");
        cells[1][4] = zone("ALPHA");
        cells[1][5] = zone("CT_SPAWN");
        cells[0][3] = zone("A_SITE");
        cells[2][3] = zone("B_SITE");
        GridMap map = GridMapLoader.loadForTesting(new MapId("tie-test"), 32, 6, 3, cells);
        Fields fields = Fields.of(map);

        Set<GridPosition> candidates = fields.candidates(map);
        assertWholeZoneQualifies(map, candidates, "ZULU");
        assertWholeZoneQualifies(map, candidates, "ALPHA");
        assertEquals(4, candidates.size(), "all four zone cells form one cluster");

        assertEquals(Optional.of(new ZoneId("ALPHA")), fields.controlPoint(map));
    }

    /**
     * The Map4 shape: a small zone that is wholly the hub versus a large zone whose
     * edge spills into the same cluster with MORE raw cells. Attribution goes by
     * qualifying fraction, so the small zone wins.
     *
     * <pre>
     *   row 0:  T  S  S  G  G  G  CT
     *   row 1:  #  A  #  B  #  G  G  G  ... (60-cell dead-end G corridor)
     * </pre>
     *
     * S = SMALL_HUB (2 cells, both in the cluster: fraction 1.0). G = BIG_SPILL (63
     * cells): its row-0 cells and the shallow end of the dead-end corridor are within
     * slack of every route and join the cluster; the deep end is not.
     */
    @Test
    void withinOneClusterTheHigherQualifyingFractionBeatsMoreRawCells() {
        int corridor = 60;
        int width = 5 + corridor;
        Cell[][] cells = walls(width, 2);
        cells[0][0] = zone("T_SPAWN");
        cells[0][1] = zone("SMALL_HUB");
        cells[0][2] = zone("SMALL_HUB");
        cells[0][3] = zone("BIG_SPILL");
        cells[0][4] = zone("BIG_SPILL");
        cells[0][5] = zone("BIG_SPILL");
        cells[0][6] = zone("CT_SPAWN");
        cells[1][1] = zone("A_SITE");
        cells[1][3] = zone("B_SITE");
        for (int x = 5; x < 5 + corridor; x++) cells[1][x] = zone("BIG_SPILL");
        GridMap map = GridMapLoader.loadForTesting(new MapId("fraction-test"), 32, width, 2, cells);
        Fields fields = Fields.of(map);

        Set<GridPosition> candidates = fields.candidates(map);
        assertWholeZoneQualifies(map, candidates, "SMALL_HUB");
        var bigCells = map.walkableCellsInZone(new ZoneId("BIG_SPILL"));
        long bigQualifying = bigCells.stream().filter(candidates::contains).count();
        assertEquals(63, bigCells.size());
        assertTrue(bigQualifying > 2, "BIG_SPILL must out-count SMALL_HUB on raw cells, was " + bigQualifying);
        assertTrue(bigQualifying < bigCells.size(), "the deep end of BIG_SPILL must not qualify");
        // Every candidate connects through row 0, so there is exactly one cluster.
        assertEquals(2 + bigQualifying, candidates.size());

        assertEquals(Optional.of(new ZoneId("SMALL_HUB")), fields.controlPoint(map));
    }

    /**
     * Two differently-named zones, both fully qualifying, split into separate
     * clusters by A_SITE (a given zone, never a candidate): the larger cluster
     * wins even though the smaller one is discovered first.
     *
     * <pre>
     *   row 1:  T  S  S  A  G  G  G  CT     (S = SMALL_FIRST, G = BIG_SECOND)
     *   row 2:  #  #  #  #  #  B  #  #
     * </pre>
     */
    @Test
    void acrossClustersTheLargerClusterWinsEvenIfDiscoveredLater() {
        Cell[][] cells = walls(8, 2);
        cells[0][0] = zone("T_SPAWN");
        cells[0][1] = zone("SMALL_FIRST");
        cells[0][2] = zone("SMALL_FIRST");
        cells[0][3] = zone("A_SITE");
        cells[0][4] = zone("BIG_SECOND");
        cells[0][5] = zone("BIG_SECOND");
        cells[0][6] = zone("BIG_SECOND");
        cells[0][7] = zone("CT_SPAWN");
        cells[1][5] = zone("B_SITE");
        GridMap map = GridMapLoader.loadForTesting(new MapId("cluster-size-test"), 32, 8, 2, cells);
        Fields fields = Fields.of(map);

        Set<GridPosition> candidates = fields.candidates(map);
        assertWholeZoneQualifies(map, candidates, "SMALL_FIRST");
        assertWholeZoneQualifies(map, candidates, "BIG_SECOND");

        assertEquals(Optional.of(new ZoneId("BIG_SECOND")), fields.controlPoint(map));
    }

    /**
     * Same as above but with equal-sized clusters: the first-discovered cluster
     * (row-major scan) wins. Names chosen so alphabetical order would pick the
     * other one.
     *
     * <pre>
     *   row 1:  T  Z  Z  A  L  L  CT     (Z = ZULU, discovered first; L = ALPHA)
     *   row 2:  #  #  #  #  B  #  #
     * </pre>
     */
    @Test
    void acrossClustersAnExactSizeTieGoesToTheFirstDiscoveredCluster() {
        Cell[][] cells = walls(7, 2);
        cells[0][0] = zone("T_SPAWN");
        cells[0][1] = zone("ZULU");
        cells[0][2] = zone("ZULU");
        cells[0][3] = zone("A_SITE");
        cells[0][4] = zone("ALPHA");
        cells[0][5] = zone("ALPHA");
        cells[0][6] = zone("CT_SPAWN");
        cells[1][4] = zone("B_SITE");
        GridMap map = GridMapLoader.loadForTesting(new MapId("cluster-tie-test"), 32, 7, 2, cells);
        Fields fields = Fields.of(map);

        Set<GridPosition> candidates = fields.candidates(map);
        assertWholeZoneQualifies(map, candidates, "ZULU");
        assertWholeZoneQualifies(map, candidates, "ALPHA");

        assertEquals(Optional.of(new ZoneId("ZULU")), fields.controlPoint(map));
    }
}
