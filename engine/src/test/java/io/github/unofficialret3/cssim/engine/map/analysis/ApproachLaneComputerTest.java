package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ApproachLaneComputerTest {

    @Test
    void twoOpeningsProduceTwoLanesWeightedByTArrival() {
        // 3x3 room, open on all sides except corners walled - a stationary player
        // at the center cell has (at least) the 4 orthogonal cells as openings.
        Cell[][] cells = new Cell[3][3];
        for (int y = 0; y < 3; y++) for (int x = 0; x < 3; x++) cells[y][x] = new Cell(true, false, null, false);
        GridMap map = GridMapLoader.loadForTesting(new MapId("lanes-test"), 32, 3, 3, cells);
        GridPosition center = new GridPosition(1, 1);

        double[][] ticks = new double[3][3];
        for (double[] row : ticks) java.util.Arrays.fill(row, 5.0);
        ticks[0][1] = 1.0; // the cell directly north of center is much closer to T spawn
        TravelTimeField tField = new TravelTimeField(3, 3, ticks);

        List<ApproachLane> lanes = ApproachLaneComputer.compute(map, center, tField);

        assertFalse(lanes.isEmpty());
        assertTrue(lanes.stream().allMatch(l -> l.towardPosition().equals(center)));
        var north = lanes.stream().filter(l -> l.opening().equals(new GridPosition(1, 0))).findFirst().orElseThrow();
        assertEquals(1.0, north.earliestTArrivalTicks(), 0.0001);
    }

    @Test
    void anUnreachableOpeningIsExcluded() {
        Cell[][] cells = new Cell[1][3];
        for (int x = 0; x < 3; x++) cells[0][x] = new Cell(true, false, null, false);
        GridMap map = GridMapLoader.loadForTesting(new MapId("unreachable-lane-test"), 32, 3, 1, cells);
        TravelTimeField tField = new TravelTimeField(3, 1,
                new double[][]{{Double.POSITIVE_INFINITY, 0.0, Double.POSITIVE_INFINITY}});

        List<ApproachLane> lanes = ApproachLaneComputer.compute(map, new GridPosition(1, 0), tField);

        assertTrue(lanes.stream().noneMatch(l -> l.opening().equals(new GridPosition(0, 0))));
        assertTrue(lanes.stream().noneMatch(l -> l.opening().equals(new GridPosition(2, 0))));
    }
}
