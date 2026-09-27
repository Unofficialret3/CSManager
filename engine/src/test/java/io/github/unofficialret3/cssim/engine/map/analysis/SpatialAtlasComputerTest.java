package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.Cell;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Degenerate-grid and connectivity/LOS coverage for {@link SpatialAtlasComputer},
 * written before the production code that satisfies it (roadmap §2.1-B TDD evidence).
 */
class SpatialAtlasComputerTest {

    private static final ZoneId ZONE_A = new ZoneId("A");

    private static GridMap wallGrid(int width, int height) {
        Cell[][] cells = new Cell[height][width];
        for (Cell[] row : cells) {
            for (int x = 0; x < width; x++) {
                row[x] = new Cell(false, true, null, false);
            }
        }
        return GridMapLoader.loadForTesting(new MapId("test"), 32, width, height, cells);
    }

    private static void setWalkable(Cell[][] cells, int x, int y, ZoneId zone) {
        cells[y][x] = new Cell(true, false, zone, false);
    }

    // --- Disconnected islands ---------------------------------------------------

    @Test
    void twoDisconnectedIslandsGetDistinctComponentsWithMinIdRoots() {
        // 5x1: walkable at x=0,1 (island A) and x=3,4 (island B); x=2 is a wall.
        Cell[][] cells = new Cell[1][5];
        for (int x = 0; x < 5; x++) cells[0][x] = new Cell(false, true, null, false);
        setWalkable(cells, 0, 0, null);
        setWalkable(cells, 1, 0, null);
        setWalkable(cells, 3, 0, null);
        setWalkable(cells, 4, 0, null);
        GridMap map = GridMapLoader.loadForTesting(new MapId("islands"), 32, 5, 1, cells);

        SpatialAtlas atlas = SpatialAtlasComputer.compute(map);

        assertEquals(4, atlas.cellCount());
        int id0 = atlas.cellId(new GridPosition(0, 0));
        int id1 = atlas.cellId(new GridPosition(1, 0));
        int id3 = atlas.cellId(new GridPosition(3, 0));
        int id4 = atlas.cellId(new GridPosition(4, 0));
        assertTrue(atlas.reachable(id0, id1));
        assertTrue(atlas.reachable(id3, id4));
        assertFalse(atlas.reachable(id0, id3));
        assertEquals(id0, atlas.component(id0));
        assertEquals(id0, atlas.component(id1));
        assertEquals(id3, atlas.component(id3));
        assertEquals(id3, atlas.component(id4));
    }

    @Test
    void wallCellHasNoCellIdAndOutOfBoundsHasNoCellId() {
        GridMap map = wallGrid(3, 3);
        SpatialAtlas atlas = SpatialAtlasComputer.compute(map);
        assertEquals(0, atlas.cellCount());
        assertEquals(-1, atlas.cellId(new GridPosition(1, 1)));
        assertEquals(-1, atlas.cellId(new GridPosition(-1, 0)));
        assertEquals(-1, atlas.cellId(new GridPosition(3, 0)));
    }

    // --- Fully enclosed dead-end / isolated cell --------------------------------

    @Test
    void fullyEnclosedSingleCellIsIsolatedWithZeroNeighborsAndZeroEscapeBranches() {
        Cell[][] cells = new Cell[3][3];
        for (Cell[] row : cells) for (int x = 0; x < 3; x++) row[x] = new Cell(false, true, null, false);
        setWalkable(cells, 1, 1, null); // single walkable cell surrounded by walls
        GridMap map = GridMapLoader.loadForTesting(new MapId("enclosed"), 32, 3, 3, cells);

        SpatialAtlas atlas = SpatialAtlasComputer.compute(map);
        int id = atlas.cellId(new GridPosition(1, 1));
        CellGeometry geometry = atlas.geometry(id);

        assertEquals(0, geometry.neighborCount());
        assertEquals(0, geometry.escapeBranchCount());
        assertTrue(geometry.hasFlag(CellGeometry.FLAG_ISOLATED));
        assertEquals(id, atlas.component(id));
    }

    // --- Unzoned walkable cell ----------------------------------------------------

    @Test
    void unzonedWalkableCellIsCoveredButNotFlaggedZoned() {
        Cell[][] cells = new Cell[3][3];
        for (Cell[] row : cells) for (int x = 0; x < 3; x++) row[x] = new Cell(false, true, null, false);
        cells[1][1] = new Cell(true, false, null, false); // walkable, no zone
        GridMap map = GridMapLoader.loadForTesting(new MapId("unzoned"), 32, 3, 3, cells);

        SpatialAtlas atlas = SpatialAtlasComputer.compute(map);
        int id = atlas.cellId(new GridPosition(1, 1));
        assertTrue(id >= 0);
        assertFalse(atlas.geometry(id).hasFlag(CellGeometry.FLAG_ZONED));
    }

    // --- Sight-blocking walkable cell / cover flag independence ------------------

    @Test
    void sightBlockingWalkableCellIsCoveredWithSightBlockingFlagSet() {
        Cell[][] cells = new Cell[3][3];
        for (Cell[] row : cells) for (int x = 0; x < 3; x++) row[x] = new Cell(false, true, null, false);
        cells[1][1] = new Cell(true, true, ZONE_A, false); // walkable AND sight-blocking, not "cover"
        cells[1][0] = new Cell(true, false, ZONE_A, false);
        cells[0][1] = new Cell(true, false, ZONE_A, false);
        GridMap map = GridMapLoader.loadForTesting(new MapId("blocker"), 32, 3, 3, cells);

        SpatialAtlas atlas = SpatialAtlasComputer.compute(map);
        int id = atlas.cellId(new GridPosition(1, 1));
        CellGeometry g = atlas.geometry(id);
        assertTrue(g.hasFlag(CellGeometry.FLAG_SIGHT_BLOCKING));
        assertFalse(g.hasFlag(CellGeometry.FLAG_COVER));
    }

    @Test
    void coverCellSetsBothSightBlockingAndCoverFlags() {
        Cell[][] cells = new Cell[3][3];
        for (Cell[] row : cells) for (int x = 0; x < 3; x++) row[x] = new Cell(false, true, null, false);
        cells[1][1] = new Cell(true, true, ZONE_A, true);
        GridMap map = GridMapLoader.loadForTesting(new MapId("cover"), 32, 3, 3, cells);

        SpatialAtlas atlas = SpatialAtlasComputer.compute(map);
        int id = atlas.cellId(new GridPosition(1, 1));
        CellGeometry g = atlas.geometry(id);
        assertTrue(g.hasFlag(CellGeometry.FLAG_SIGHT_BLOCKING));
        assertTrue(g.hasFlag(CellGeometry.FLAG_COVER));
    }

    // --- Clearance ----------------------------------------------------------------

    @Test
    void clearanceIsZeroAdjacentToWallsAndIncreasesTowardOpenCenter() {
        // 5x5 open room surrounded by the default wall border.
        Cell[][] cells = new Cell[5][5];
        for (Cell[] row : cells) for (int x = 0; x < 5; x++) row[x] = new Cell(false, true, null, false);
        for (int y = 1; y < 4; y++) for (int x = 1; x < 4; x++) cells[y][x] = new Cell(true, false, ZONE_A, false);
        GridMap map = GridMapLoader.loadForTesting(new MapId("room"), 32, 5, 5, cells);

        SpatialAtlas atlas = SpatialAtlasComputer.compute(map);
        double cornerClearance = atlas.geometry(atlas.cellId(new GridPosition(1, 1))).clearanceCells();
        double centerClearance = atlas.geometry(atlas.cellId(new GridPosition(2, 2))).clearanceCells();
        assertEquals(1.0, cornerClearance);
        assertEquals(2.0, centerClearance);
        assertTrue(centerClearance > cornerClearance);
    }

    // --- Escape branch: room/dead-end/corridor/junction distinguishing -----------

    private static GridMap corridorFixture() {
        int width = 27;
        int height = 9;
        Cell[][] cells = new Cell[height][width];
        for (Cell[] row : cells) for (int x = 0; x < width; x++) row[x] = new Cell(false, true, null, false);
        // Long horizontal corridor at y=4, x in [1, 25].
        for (int x = 1; x <= 25; x++) cells[4][x] = new Cell(true, false, ZONE_A, false);
        // Dead-end alcove above the corridor at x=12: (12,2) walkable, connected only
        // via (12,3) down into the corridor row - (12,3) must also be walkable.
        cells[3][12] = new Cell(true, false, ZONE_A, false);
        cells[2][12] = new Cell(true, false, ZONE_A, false);
        // Junction at x=19: vertical arms of 3 cells each, up and down.
        cells[3][19] = new Cell(true, false, ZONE_A, false);
        cells[2][19] = new Cell(true, false, ZONE_A, false);
        cells[1][19] = new Cell(true, false, ZONE_A, false);
        cells[5][19] = new Cell(true, false, ZONE_A, false);
        cells[6][19] = new Cell(true, false, ZONE_A, false);
        cells[7][19] = new Cell(true, false, ZONE_A, false);
        return GridMapLoader.loadForTesting(new MapId("corridor-fixture"), 32, width, height, cells);
    }

    @Test
    void plainCorridorCellHasExactlyTwoEscapeBranches() {
        SpatialAtlas atlas = SpatialAtlasComputer.compute(corridorFixture());
        int id = atlas.cellId(new GridPosition(6, 4)); // far from both alcove and junction
        assertEquals(2, atlas.geometry(id).escapeBranchCount());
    }

    @Test
    void deadEndAlcoveCellHasExactlyOneEscapeBranch() {
        SpatialAtlas atlas = SpatialAtlasComputer.compute(corridorFixture());
        int id = atlas.cellId(new GridPosition(12, 2)); // tip of the alcove
        CellGeometry g = atlas.geometry(id);
        assertEquals(1, g.neighborCount()); // only (12,3) below
        assertEquals(1, g.escapeBranchCount());
    }

    @Test
    void junctionCellHasFourEscapeBranches() {
        SpatialAtlas atlas = SpatialAtlasComputer.compute(corridorFixture());
        int id = atlas.cellId(new GridPosition(19, 4)); // the junction's corridor cell
        assertEquals(4, atlas.geometry(id).escapeBranchCount());
    }

    // --- Approach anchors are authoritative-LOS validated -------------------------

    @Test
    void approachAnchorsAreActuallyVisibleFromTheObserverCell() {
        GridMap map = corridorFixture();
        SpatialAtlas atlas = SpatialAtlasComputer.compute(map);
        int observerId = atlas.cellId(new GridPosition(6, 4));
        var blockers = java.util.List.<io.github.unofficialret3.cssim.engine.map.SightBlocker>of(
                new io.github.unofficialret3.cssim.engine.map.StaticSightBlocker(map));
        for (Approach approach : atlas.approaches(observerId)) {
            GridPosition anchor = atlas.cell(approach.anchorId());
            assertTrue(io.github.unofficialret3.cssim.engine.map.LineOfSight.isVisible(
                            new GridPosition(6, 4), anchor, blockers),
                    "approach anchor " + anchor + " must be authoritatively visible");
        }
        assertFalse(atlas.approaches(observerId).isEmpty());
    }

    @Test
    void approachesAreBoundedToTheFixedSectorCount() {
        GridMap map = corridorFixture();
        SpatialAtlas atlas = SpatialAtlasComputer.compute(map);
        int id = atlas.cellId(new GridPosition(6, 4));
        assertTrue(atlas.approaches(id).size() <= SpatialAtlasComputer.APPROACH_SECTORS);
    }

    @Test
    void geometryHashIsStableAcrossPoolAliasRemapOfIdenticalCells() {
        int width = 3;
        int height = 3;
        Cell[][] cellsA = new Cell[height][width];
        Cell[][] cellsB = new Cell[height][width];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                Cell cell = new Cell(x != 1 || y != 1 ? false : true, true, x == 1 && y == 1 ? ZONE_A : null, false);
                cellsA[y][x] = cell;
                cellsB[y][x] = cell;
            }
        }
        GridMap authored = GridMapLoader.loadForTesting(new MapId("untitled"), 32, width, height, cellsA);
        GridMap poolAlias = GridMapLoader.loadForTesting(new MapId("Map3"), 32, width, height, cellsB);

        String hashAuthored = SpatialAtlasComputer.compute(authored).identity().geometryHash();
        String hashAliased = SpatialAtlasComputer.compute(poolAlias).identity().geometryHash();
        assertEquals(hashAuthored, hashAliased);
    }
}
