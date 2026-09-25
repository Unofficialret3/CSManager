package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class ControlPointComputerTest {

    /** 5x1 corridor: T_SPAWN(0) - MID(1,2,3) - CT_SPAWN(4). A_SITE and B_SITE are
     *  both off a branch from MID in a 5x3 grid so every T/CT-to-site route must
     *  cross MID. */
    private static GridMap corridorWithMidHub() {
        Cell[][] cells = new Cell[3][5];
        for (Cell[] row : cells) for (int x = 0; x < 5; x++) row[x] = new Cell(false, true, null, false);
        cells[1][0] = new Cell(true, false, new ZoneId("T_SPAWN"), false);
        cells[1][1] = new Cell(true, false, new ZoneId("MID"), false);
        cells[1][2] = new Cell(true, false, new ZoneId("MID"), false);
        cells[1][3] = new Cell(true, false, new ZoneId("MID"), false);
        cells[1][4] = new Cell(true, false, new ZoneId("CT_SPAWN"), false);
        cells[0][2] = new Cell(true, false, new ZoneId("A_SITE"), false);
        cells[2][2] = new Cell(true, false, new ZoneId("B_SITE"), false);
        return GridMapLoader.loadForTesting(new MapId("mid-hub-test"), 32, 5, 3, cells);
    }

    @Test
    void aHubOnEveryRouteIsTheControlPoint() {
        GridMap map = corridorWithMidHub();
        TravelTimeField tField = TravelTimeComputer.compute(map, new ZoneId("T_SPAWN"));
        TravelTimeField ctField = TravelTimeComputer.compute(map, new ZoneId("CT_SPAWN"));
        TravelTimeField aField = TravelTimeComputer.compute(map, new ZoneId("A_SITE"));
        TravelTimeField bField = TravelTimeComputer.compute(map, new ZoneId("B_SITE"));

        Optional<ZoneId> controlPoint = ControlPointComputer.compute(map, tField, ctField, aField, bField);

        assertEquals(Optional.of(new ZoneId("MID")), controlPoint);
    }

    @Test
    void noZoneOnEnoughRoutesMeansNoControlPoint() {
        // Two fully separate corridors, T-to-A and CT-to-B, sharing no zone at all -
        // no candidate zone lies on more than one of the four canonical routes.
        Cell[][] cells = new Cell[3][3];
        for (Cell[] row : cells) for (int x = 0; x < 3; x++) row[x] = new Cell(false, true, null, false);
        cells[0][0] = new Cell(true, false, new ZoneId("T_SPAWN"), false);
        cells[0][1] = new Cell(true, false, new ZoneId("A_SHORT"), false);
        cells[0][2] = new Cell(true, false, new ZoneId("A_SITE"), false);
        cells[2][0] = new Cell(true, false, new ZoneId("CT_SPAWN"), false);
        cells[2][1] = new Cell(true, false, new ZoneId("B_SHORT"), false);
        cells[2][2] = new Cell(true, false, new ZoneId("B_SITE"), false);
        GridMap map = GridMapLoader.loadForTesting(new MapId("no-hub-test"), 32, 3, 3, cells);
        TravelTimeField tField = TravelTimeComputer.compute(map, new ZoneId("T_SPAWN"));
        TravelTimeField ctField = TravelTimeComputer.compute(map, new ZoneId("CT_SPAWN"));
        TravelTimeField aField = TravelTimeComputer.compute(map, new ZoneId("A_SITE"));
        TravelTimeField bField = TravelTimeComputer.compute(map, new ZoneId("B_SITE"));

        assertEquals(Optional.empty(), ControlPointComputer.compute(map, tField, ctField, aField, bField));
    }
}
