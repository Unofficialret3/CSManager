package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RotationPathComputerTest {

    @Test
    void rotationPathConnectsTheTwoSitesWithoutEnteringEither() {
        // 5x1 corridor: A_SITE(0) - open(1,2,3) - B_SITE(4).
        Cell[][] cells = new Cell[1][5];
        cells[0][0] = new Cell(true, false, new ZoneId("A_SITE"), false);
        cells[0][1] = new Cell(true, false, null, false);
        cells[0][2] = new Cell(true, false, null, false);
        cells[0][3] = new Cell(true, false, null, false);
        cells[0][4] = new Cell(true, false, new ZoneId("B_SITE"), false);
        GridMap map = GridMapLoader.loadForTesting(new MapId("rotation-test"), 32, 5, 1, cells);
        TravelTimeField ctField = TravelTimeComputer.compute(map, new ZoneId("A_SITE")); // stand-in source
        List<SiteEntry> aEntries = SiteEntryComputer.compute(map, new ZoneId("A_SITE"), Side.CT, ctField,
                TravelTimeComputer.compute(map, new ZoneId("A_SITE")));
        List<SiteEntry> bEntries = SiteEntryComputer.compute(map, new ZoneId("B_SITE"), Side.CT,
                TravelTimeComputer.compute(map, new ZoneId("B_SITE")),
                TravelTimeComputer.compute(map, new ZoneId("B_SITE")));

        List<GridPosition> path = RotationPathComputer.compute(map, new ZoneId("A_SITE"), new ZoneId("B_SITE"),
                aEntries, bEntries);

        assertFalse(path.isEmpty());
        assertEquals(new GridPosition(1, 0), path.get(0));
        assertEquals(new GridPosition(3, 0), path.get(path.size() - 1));
        assertTrue(path.stream().noneMatch(p -> p.equals(new GridPosition(0, 0)) || p.equals(new GridPosition(4, 0))));
    }

    @Test
    void noCtEntriesOnEitherSiteYieldsAnEmptyPath() {
        Cell[][] cells = new Cell[1][1];
        cells[0][0] = new Cell(true, false, new ZoneId("A_SITE"), false);
        GridMap map = GridMapLoader.loadForTesting(new MapId("empty-rotation-test"), 32, 1, 1, cells);
        List<GridPosition> path = RotationPathComputer.compute(map, new ZoneId("A_SITE"), new ZoneId("B_SITE"),
                List.of(), List.of());
        assertTrue(path.isEmpty());
    }
}
