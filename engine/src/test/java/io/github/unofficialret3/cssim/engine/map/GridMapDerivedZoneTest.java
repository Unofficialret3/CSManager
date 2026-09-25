package io.github.unofficialret3.cssim.engine.map;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class GridMapDerivedZoneTest {

    private static GridMap fourByFourAllWalkable() {
        Cell[][] cells = new Cell[4][4];
        for (int y = 0; y < 4; y++) {
            for (int x = 0; x < 4; x++) {
                cells[y][x] = new Cell(true, false, null, false);
            }
        }
        return GridMapLoader.loadForTesting(new MapId("derived-zone-test"), 32, 4, 4, cells);
    }

    @Test
    void derivedZoneResolvesWalkableCellsWithoutTouchingAuthoredCells() {
        GridMap base = fourByFourAllWalkable();
        GridPosition a = new GridPosition(0, 0);
        GridPosition b = new GridPosition(1, 0);
        ZoneId derived = new ZoneId("__derived:TEST_ENTRY");
        GridMap withDerived = base.withDerivedZones(Map.of(derived, List.of(a, b)));

        assertEquals(List.of(a, b), withDerived.walkableCellsInZone(derived));
        // The base map is untouched - the same lookup on it finds nothing.
        assertTrue(base.walkableCellsInZone(derived).isEmpty());
        // Authored-zone-style lookups on the derived map still work unchanged.
        assertTrue(withDerived.walkableCellsInZone(new ZoneId("A_SITE")).isEmpty());
    }

    @Test
    void zoneCenterWorksForADerivedZone() {
        GridMap base = fourByFourAllWalkable();
        ZoneId derived = new ZoneId("__derived:TEST_ENTRY");
        GridMap withDerived = base.withDerivedZones(
                Map.of(derived, List.of(new GridPosition(0, 0), new GridPosition(1, 0))));
        Position center = withDerived.zoneCenter(derived);
        assertEquals(32.0, center.x(), 0.001); // midpoint of two adjacent 32-unit cells
        assertEquals(16.0, center.y(), 0.001);
    }

    @Test
    void derivedZoneIdCollidingWithAnAuthoredZoneIsRejected() {
        Cell[][] cells = new Cell[1][1];
        cells[0][0] = new Cell(true, false, new ZoneId("A_SITE"), false);
        GridMap base = GridMapLoader.loadForTesting(new MapId("collision-test"), 32, 1, 1, cells);
        assertThrows(IllegalArgumentException.class, () ->
                base.withDerivedZones(Map.of(new ZoneId("A_SITE"), List.of(new GridPosition(0, 0)))));
    }
}
