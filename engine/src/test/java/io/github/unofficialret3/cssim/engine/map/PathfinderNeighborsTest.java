package io.github.unofficialret3.cssim.engine.map;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PathfinderNeighborsTest {

    @Test
    void neighborsExcludeACornerCutThroughTwoWalls() {
        // 3x3, walkable everywhere except (1,0) and (0,1) - the diagonal from
        // (0,0) to (1,1) would cut between those two walls.
        Cell[][] cells = new Cell[3][3];
        for (int y = 0; y < 3; y++) for (int x = 0; x < 3; x++) cells[y][x] = new Cell(true, false, null, false);
        cells[0][1] = new Cell(false, true, null, false);
        cells[1][0] = new Cell(false, true, null, false);
        GridMap map = GridMapLoader.loadForTesting(new MapId("corner-cut-test"), 32, 3, 3, cells);

        var neighbors = Pathfinder.walkableNeighbors(map, new GridPosition(0, 0));
        assertTrue(neighbors.stream().noneMatch(n -> n.position().equals(new GridPosition(1, 1))));
    }

    @Test
    void neighborsIncludeOrthogonalAndOpenDiagonalWithExpectedCosts() {
        Cell[][] cells = new Cell[3][3];
        for (int y = 0; y < 3; y++) for (int x = 0; x < 3; x++) cells[y][x] = new Cell(true, false, null, false);
        GridMap map = GridMapLoader.loadForTesting(new MapId("open-neighbors-test"), 32, 3, 3, cells);

        var neighbors = Pathfinder.walkableNeighbors(map, new GridPosition(1, 1));
        assertEquals(8, neighbors.size());
        var east = neighbors.stream().filter(n -> n.position().equals(new GridPosition(2, 1))).findFirst().orElseThrow();
        assertEquals(1.0, east.stepCost(), 0.0001);
        var southeast = neighbors.stream().filter(n -> n.position().equals(new GridPosition(2, 2))).findFirst().orElseThrow();
        assertEquals(Math.sqrt(2.0), southeast.stepCost(), 0.0001);
    }
}
