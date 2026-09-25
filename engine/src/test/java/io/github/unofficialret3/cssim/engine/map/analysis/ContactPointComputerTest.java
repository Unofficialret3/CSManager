package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ContactPointComputerTest {

    @Test
    void visibleStagingPointsProduceAContactPointAtTheLaterArrival() {
        // 5x1 open corridor: T_SPAWN(0) ... A_SITE(4), CT_SPAWN not modeled - just
        // feed synthetic entries/fields directly to isolate this computer.
        Cell[][] cells = new Cell[1][5];
        for (int x = 0; x < 5; x++) cells[0][x] = new Cell(true, false, null, false);
        GridMap map = GridMapLoader.loadForTesting(new MapId("contact-test"), 32, 5, 1, cells);

        GridPosition tStaging = new GridPosition(1, 0);
        GridPosition ctStaging = new GridPosition(3, 0);
        SiteEntry tEntry = new SiteEntry(new ZoneId("A_SITE"), Side.T, new ZoneId("__derived:T0"),
                List.of(tStaging), tStaging, tStaging);
        SiteEntry ctEntry = new SiteEntry(new ZoneId("A_SITE"), Side.CT, new ZoneId("__derived:CT0"),
                List.of(ctStaging), ctStaging, ctStaging);

        double[][] tTicks = new double[1][5];
        tTicks[0] = new double[]{99, 1.0, 99, 99, 99};
        double[][] ctTicks = new double[1][5];
        ctTicks[0] = new double[]{99, 99, 99, 3.0, 99};
        TravelTimeField tField = new TravelTimeField(5, 1, tTicks);
        TravelTimeField ctField = new TravelTimeField(5, 1, ctTicks);

        List<ContactPoint> points = ContactPointComputer.compute(map, List.of(tEntry), List.of(ctEntry), tField, ctField);

        assertEquals(1, points.size());
        assertEquals(tStaging, points.get(0).tCell());
        assertEquals(ctStaging, points.get(0).ctCell());
        assertEquals(3, points.get(0).tick()); // max(1.0, 3.0) rounded down to whole ticks
    }

    @Test
    void blockedLineOfSightProducesNoContactPoint() {
        // Same corridor, but a wall at x=2 blocks the line between staging points.
        Cell[][] cells = new Cell[1][5];
        for (int x = 0; x < 5; x++) cells[0][x] = new Cell(true, false, null, false);
        cells[0][2] = new Cell(false, true, null, false);
        GridMap map = GridMapLoader.loadForTesting(new MapId("blocked-contact-test"), 32, 5, 1, cells);

        GridPosition tStaging = new GridPosition(1, 0);
        GridPosition ctStaging = new GridPosition(3, 0);
        SiteEntry tEntry = new SiteEntry(new ZoneId("A_SITE"), Side.T, new ZoneId("__derived:T0"),
                List.of(tStaging), tStaging, tStaging);
        SiteEntry ctEntry = new SiteEntry(new ZoneId("A_SITE"), Side.CT, new ZoneId("__derived:CT0"),
                List.of(ctStaging), ctStaging, ctStaging);
        TravelTimeField field = new TravelTimeField(5, 1, new double[][]{{0, 1, 2, 3, 4}});

        assertTrue(ContactPointComputer.compute(map, List.of(tEntry), List.of(ctEntry), field, field).isEmpty());
    }
}
