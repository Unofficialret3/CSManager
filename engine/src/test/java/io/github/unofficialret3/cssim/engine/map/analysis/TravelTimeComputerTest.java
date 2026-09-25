package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.Cell;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TravelTimeComputerTest {

    @Test
    void spawnCellsHaveZeroTravelTimeAndDistanceGrowsAwayFromSpawn() {
        // 1x5 corridor, all walkable, T_SPAWN at x=0.
        Cell[][] cells = new Cell[1][5];
        for (int x = 0; x < 5; x++) {
            cells[0][x] = new Cell(true, false, x == 0 ? new ZoneId("T_SPAWN") : null, false);
        }
        GridMap map = GridMapLoader.loadForTesting(new MapId("corridor-test"), 32, 5, 1, cells);

        TravelTimeField field = TravelTimeComputer.compute(map, new ZoneId("T_SPAWN"));

        assertEquals(0.0, field.at(new GridPosition(0, 0)), 0.0001);
        assertEquals(4.0, field.at(new GridPosition(4, 0)), 0.0001); // 4 orthogonal steps
    }

    @Test
    void unreachableCellIsInfinite() {
        // Two 1x1 rooms separated by a wall - nothing connects them.
        Cell[][] cells = new Cell[1][3];
        cells[0][0] = new Cell(true, false, new ZoneId("T_SPAWN"), false);
        cells[0][1] = new Cell(false, true, null, false);
        cells[0][2] = new Cell(true, false, null, false);
        GridMap map = GridMapLoader.loadForTesting(new MapId("blocked-test"), 32, 3, 1, cells);

        TravelTimeField field = TravelTimeComputer.compute(map, new ZoneId("T_SPAWN"));

        assertEquals(Double.POSITIVE_INFINITY, field.at(new GridPosition(2, 0)));
    }

    @Test
    void emptySpawnZoneThrows() {
        Cell[][] cells = new Cell[1][1];
        cells[0][0] = new Cell(true, false, null, false);
        GridMap map = GridMapLoader.loadForTesting(new MapId("no-spawn-test"), 32, 1, 1, cells);

        assertThrows(IllegalArgumentException.class, () -> TravelTimeComputer.compute(map, new ZoneId("T_SPAWN")));
    }
}
