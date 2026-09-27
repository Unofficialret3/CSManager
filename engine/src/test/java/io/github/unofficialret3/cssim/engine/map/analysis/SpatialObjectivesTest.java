package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.Cell;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SpatialObjectivesTest {

    private static final ZoneId SPAWN = new ZoneId("SPAWN");
    private static final ZoneId SITE = new ZoneId("SITE");
    private static final ZoneId HOLD = new ZoneId("HOLD"); // derived zone, not authored

    /** 1x9 corridor: SPAWN at x=0, unzoned middle, SITE at x=8. */
    private static GridMap corridorMap() {
        Cell[][] cells = new Cell[1][9];
        for (int x = 0; x < 9; x++) {
            ZoneId zone = x == 0 ? SPAWN : x == 8 ? SITE : null;
            cells[0][x] = new Cell(true, false, zone, false);
        }
        return GridMapLoader.loadForTesting(new MapId("objectives-test"), 32, 9, 1, cells);
    }

    @Test
    void effectiveZonesIncludeBothAuthoredAndDerivedZones() {
        GridMap map = corridorMap();
        GridMap withDerived = map.withDerivedZones(Map.of(HOLD, List.of(new GridPosition(4, 0))));
        SpatialAtlas atlas = SpatialAtlasComputer.compute(withDerived);
        SpatialObjectives objectives = SpatialObjectives.compute(withDerived, atlas);

        assertTrue(objectives.zones().contains(SPAWN));
        assertTrue(objectives.zones().contains(SITE));
        assertTrue(objectives.zones().contains(HOLD));
        assertEquals(List.copyOf(objectives.zones()).stream().sorted((a, b) -> a.value().compareTo(b.value())).toList(),
                objectives.zones()); // lexical order
    }

    @Test
    void distanceCellsMatchesStraightCorridorDistance() {
        GridMap map = corridorMap();
        SpatialAtlas atlas = SpatialAtlasComputer.compute(map);
        SpatialObjectives objectives = SpatialObjectives.compute(map, atlas);

        int spawnCellId = atlas.cellId(new GridPosition(0, 0));
        int siteCellId = atlas.cellId(new GridPosition(8, 0));
        assertEquals(0.0, objectives.distanceCells(SPAWN, spawnCellId));
        assertEquals(8.0, objectives.distanceCells(SPAWN, siteCellId), 1e-9);
        assertEquals(8.0, objectives.distanceCells(SITE, spawnCellId), 1e-9);
    }

    @Test
    void distanceCellsIsInfiniteAcrossDisconnectedComponents() {
        Cell[][] cells = new Cell[1][5];
        for (int x = 0; x < 5; x++) cells[0][x] = new Cell(false, true, null, false);
        cells[0][0] = new Cell(true, false, SPAWN, false);
        cells[0][4] = new Cell(true, false, SITE, false); // x=2 wall separates the two
        GridMap map = GridMapLoader.loadForTesting(new MapId("disconnected"), 32, 5, 1, cells);
        SpatialAtlas atlas = SpatialAtlasComputer.compute(map);
        SpatialObjectives objectives = SpatialObjectives.compute(map, atlas);

        int siteCellId = atlas.cellId(new GridPosition(4, 0));
        assertEquals(Double.POSITIVE_INFINITY, objectives.distanceCells(SPAWN, siteCellId));
    }

    @Test
    void firstReachableGivesAStableComponentAwareFallback() {
        GridMap map = corridorMap();
        SpatialAtlas atlas = SpatialAtlasComputer.compute(map);
        SpatialObjectives objectives = SpatialObjectives.compute(map, atlas);

        int observerComponent = atlas.component(atlas.cellId(new GridPosition(4, 0)));
        int fallback = objectives.firstReachable(SITE, observerComponent);
        assertEquals(atlas.cellId(new GridPosition(8, 0)), fallback); // SITE's only member
    }

    @Test
    void firstReachableReturnsMinusOneWhenObjectiveUnreachableFromComponent() {
        Cell[][] cells = new Cell[1][5];
        for (int x = 0; x < 5; x++) cells[0][x] = new Cell(false, true, null, false);
        cells[0][0] = new Cell(true, false, SPAWN, false);
        cells[0][4] = new Cell(true, false, SITE, false);
        GridMap map = GridMapLoader.loadForTesting(new MapId("disconnected2"), 32, 5, 1, cells);
        SpatialAtlas atlas = SpatialAtlasComputer.compute(map);
        SpatialObjectives objectives = SpatialObjectives.compute(map, atlas);

        int spawnComponent = atlas.component(atlas.cellId(new GridPosition(0, 0)));
        assertEquals(-1, objectives.firstReachable(SITE, spawnComponent));
    }

    @Test
    void unknownZoneThrows() {
        GridMap map = corridorMap();
        SpatialAtlas atlas = SpatialAtlasComputer.compute(map);
        SpatialObjectives objectives = SpatialObjectives.compute(map, atlas);
        assertThrows(IllegalArgumentException.class, () -> objectives.distanceCells(new ZoneId("NOPE"), 0));
    }

    @Test
    void contentHashChangesWhenDerivedZoneCoordinateChanges() {
        GridMap map = corridorMap();
        SpatialAtlas atlas = SpatialAtlasComputer.compute(map);
        GridMap withHoldAt4 = map.withDerivedZones(Map.of(HOLD, List.of(new GridPosition(4, 0))));
        GridMap withHoldAt5 = map.withDerivedZones(Map.of(HOLD, List.of(new GridPosition(5, 0))));

        String hashAt4 = SpatialObjectives.compute(withHoldAt4, atlas).contentHash();
        String hashAt5 = SpatialObjectives.compute(withHoldAt5, atlas).contentHash();
        assertNotEquals(hashAt4, hashAt5);
    }
}
