package io.github.unofficialret3.cssim.engine.map;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression coverage for the bundled {@code control_01} map (roadmap J6): unlike
 * {@code arena_01} (the small engine-debugging fixture, B2), this map exists purely to
 * detect team-label/spawn artifacts — a winrate gap on it can only come from code, never
 * from geometry, which only holds if the map is genuinely, exactly point-symmetric.
 * Every check here re-verifies that against the real loaded {@link GridMap}, independent
 * of whatever generated the JSON.
 */
class ControlMapTest {

    /** Zone name each zone mirrors to under the map's 180-degree point symmetry. */
    private static final Map<String, String> MIRROR_ZONE = Map.of(
            "T_SPAWN", "CT_SPAWN",
            "CT_SPAWN", "T_SPAWN",
            "A_SITE", "B_SITE",
            "B_SITE", "A_SITE",
            "UPPER_LINK", "LOWER_LINK",
            "LOWER_LINK", "UPPER_LINK",
            "LEFT_LINK", "RIGHT_LINK",
            "RIGHT_LINK", "LEFT_LINK",
            "MID", "MID");

    private static GridMap load() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/control_01.json"));
    }

    @Test
    void loadsWithExpectedDimensions() {
        GridMap map = load();

        assertEquals(new MapId("control_01"), map.mapId());
        assertEquals(31, map.width());
        assertEquals(31, map.height());
        assertEquals(32, map.cellSize());
    }

    /**
     * The whole point of a control map: every cell's walkability/sight-blocking/cover
     * matches its 180-degree mirror exactly, and every zone mirrors to its labeled
     * partner (T_SPAWN&lt;-&gt;CT_SPAWN, A_SITE&lt;-&gt;B_SITE, links to their opposite
     * link, MID to itself) rather than a copy of itself.
     */
    @Test
    void isExactlyPointSymmetric() {
        GridMap map = load();
        int width = map.width();
        int height = map.height();

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                final int cx = x;
                final int cy = y;
                Cell cell = map.cellAt(x, y);
                Cell mirror = map.cellAt(width - 1 - x, height - 1 - y);

                assertEquals(cell.walkable(), mirror.walkable(),
                        () -> "walkable mismatch at (" + cx + "," + cy + ")");
                assertEquals(cell.blocksSight(), mirror.blocksSight(),
                        () -> "blocksSight mismatch at (" + cx + "," + cy + ")");
                assertEquals(cell.cover(), mirror.cover(),
                        () -> "cover mismatch at (" + cx + "," + cy + ")");

                if (cell.zoneId() == null) {
                    assertNull(mirror.zoneId(), () -> "zone mismatch at (" + cx + "," + cy + ")");
                } else {
                    String expectedMirrorZone = MIRROR_ZONE.get(cell.zoneId().value());
                    assertEquals(new ZoneId(expectedMirrorZone), mirror.zoneId(),
                            () -> "(" + cx + "," + cy + ") is " + cell.zoneId().value()
                                    + ", its mirror should be " + expectedMirrorZone);
                }
            }
        }
    }

    @Test
    void spawnsHaveEnoughRoomAndSitesAreWalkable() {
        GridMap map = load();

        assertTrue(walkableCellsInZone(map, "T_SPAWN") >= 5, "T_SPAWN needs at least 5 walkable cells");
        assertTrue(walkableCellsInZone(map, "CT_SPAWN") >= 5, "CT_SPAWN needs at least 5 walkable cells");
        assertTrue(walkableCellsInZone(map, "A_SITE") > 0, "A_SITE must have walkable cells");
        assertTrue(walkableCellsInZone(map, "B_SITE") > 0, "B_SITE must have walkable cells");

        // Symmetric by construction, so both spawns/sites should match exactly.
        assertEquals(walkableCellsInZone(map, "T_SPAWN"), walkableCellsInZone(map, "CT_SPAWN"));
        assertEquals(walkableCellsInZone(map, "A_SITE"), walkableCellsInZone(map, "B_SITE"));
    }

    @Test
    void everyRoomIsReachableFromTSpawn() {
        GridMap map = load();
        GridPosition tSpawn = findCell(map, "T_SPAWN");
        for (String zone : new String[] {"CT_SPAWN", "A_SITE", "B_SITE", "MID", "UPPER_LINK", "LOWER_LINK", "LEFT_LINK", "RIGHT_LINK"}) {
            GridPosition target = findCell(map, zone);
            Optional<?> path = Pathfinder.findPath(map, tSpawn, target);
            assertTrue(path.isPresent(), () -> "no path from T_SPAWN to " + zone);
        }
    }

    private static int walkableCellsInZone(GridMap map, String zone) {
        int count = 0;
        for (int y = 0; y < map.height(); y++) {
            for (int x = 0; x < map.width(); x++) {
                Cell cell = map.cellAt(x, y);
                if (cell.walkable() && new ZoneId(zone).equals(cell.zoneId())) {
                    count++;
                }
            }
        }
        return count;
    }

    private static GridPosition findCell(GridMap map, String zone) {
        for (int y = 0; y < map.height(); y++) {
            for (int x = 0; x < map.width(); x++) {
                Cell cell = map.cellAt(x, y);
                if (cell.walkable() && new ZoneId(zone).equals(cell.zoneId())) {
                    return new GridPosition(x, y);
                }
            }
        }
        throw new AssertionError("no walkable cell found in zone " + zone);
    }
}
