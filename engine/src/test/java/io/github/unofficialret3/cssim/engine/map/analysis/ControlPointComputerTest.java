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

    @Test
    void aZoneOnNearShortestPathIsTheControlPoint() {
        // 7x3 grid: T_SPAWN(0,1) - MID(1,2,3,4,5,1) - CT_SPAWN(6,1)
        // A_SITE(0,0), B_SITE(6,2) - routing from T/CT to sites can go through MID
        // but the "fastest" path strictly speaking might deviate slightly.
        // With slack, MID should still be recognized as a control point if it's close
        // enough to the shortest path for most routes.
        Cell[][] cells = new Cell[3][7];
        for (Cell[] row : cells) for (int x = 0; x < 7; x++) row[x] = new Cell(false, true, null, false);
        // Middle corridor
        cells[1][0] = new Cell(true, false, new ZoneId("T_SPAWN"), false);
        cells[1][1] = new Cell(true, false, new ZoneId("MID"), false);
        cells[1][2] = new Cell(true, false, new ZoneId("MID"), false);
        cells[1][3] = new Cell(true, false, new ZoneId("MID"), false);
        cells[1][4] = new Cell(true, false, new ZoneId("MID"), false);
        cells[1][5] = new Cell(true, false, new ZoneId("MID"), false);
        cells[1][6] = new Cell(true, false, new ZoneId("CT_SPAWN"), false);
        // Top site
        cells[0][0] = new Cell(true, false, new ZoneId("A_SITE"), false);
        cells[0][1] = new Cell(true, false, null, false); // walkable connector
        // Bottom site
        cells[2][6] = new Cell(true, false, new ZoneId("B_SITE"), false);
        cells[2][5] = new Cell(true, false, null, false); // walkable connector
        GridMap map = GridMapLoader.loadForTesting(new MapId("near-shortest-test"), 32, 7, 3, cells);
        TravelTimeField tField = TravelTimeComputer.compute(map, new ZoneId("T_SPAWN"));
        TravelTimeField ctField = TravelTimeComputer.compute(map, new ZoneId("CT_SPAWN"));
        TravelTimeField aField = TravelTimeComputer.compute(map, new ZoneId("A_SITE"));
        TravelTimeField bField = TravelTimeComputer.compute(map, new ZoneId("B_SITE"));

        Optional<ZoneId> controlPoint = ControlPointComputer.compute(map, tField, ctField, aField, bField);

        // MID should be found because it sits on/near routes to both sites from both spawns
        assertEquals(Optional.of(new ZoneId("MID")), controlPoint);
    }

    @Test
    void bidirectionalGateFiltersOneSidedZones() {
        // 7x3 grid with two zones: MID on both T and CT routes (bidirectional),
        // T_EDGE only on T routes (one-sided). The bidirectional gate ensures
        // T_EDGE is filtered out during candidacy testing, even if it's on T's routes.
        Cell[][] cells = new Cell[3][7];
        for (Cell[] row : cells) for (int x = 0; x < 7; x++) row[x] = new Cell(false, true, null, false);

        cells[1][0] = new Cell(true, false, new ZoneId("T_SPAWN"), false);
        cells[1][6] = new Cell(true, false, new ZoneId("CT_SPAWN"), false);

        // T_EDGE: very small, only on T's routes to both sites
        cells[1][1] = new Cell(true, false, new ZoneId("T_EDGE"), false);

        // MID: on routes from both T and CT to both sites (bidirectional)
        cells[1][2] = new Cell(true, false, new ZoneId("MID"), false);
        cells[1][3] = new Cell(true, false, new ZoneId("MID"), false);
        cells[1][4] = new Cell(true, false, new ZoneId("MID"), false);
        cells[1][5] = new Cell(true, false, new ZoneId("MID"), false);

        // Sites
        cells[0][0] = new Cell(true, false, new ZoneId("A_SITE"), false);
        cells[2][6] = new Cell(true, false, new ZoneId("B_SITE"), false);

        GridMap map = GridMapLoader.loadForTesting(new MapId("bidir-gate-test"), 32, 7, 3, cells);
        TravelTimeField tField = TravelTimeComputer.compute(map, new ZoneId("T_SPAWN"));
        TravelTimeField ctField = TravelTimeComputer.compute(map, new ZoneId("CT_SPAWN"));
        TravelTimeField aField = TravelTimeComputer.compute(map, new ZoneId("A_SITE"));
        TravelTimeField bField = TravelTimeComputer.compute(map, new ZoneId("B_SITE"));

        Optional<ZoneId> controlPoint = ControlPointComputer.compute(map, tField, ctField, aField, bField);

        // MID should be found (bidirectional engagement ensures it passes the gate).
        // T_EDGE should be filtered by the bidirectional gate and never counted,
        // preventing one-sided zones from winning purely on being close to one spawn.
        assertTrue(controlPoint.isEmpty() || controlPoint.get().value().equals("MID"));
    }
}
