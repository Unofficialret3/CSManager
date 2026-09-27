package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.data.JsonParser;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import io.github.unofficialret3.cssim.engine.map.Cell;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Round-trip and strict-rejection coverage for {@link SpatialAtlasJson} (roadmap
 * §2.1-B): a supplied artifact must be exactly right or rejected, never silently
 * reconstructed/repaired.
 */
class SpatialAtlasJsonTest {

    private static GridMap sampleMap() {
        int width = 5;
        int height = 5;
        Cell[][] cells = new Cell[height][width];
        for (Cell[] row : cells) for (int x = 0; x < width; x++) row[x] = new Cell(false, true, null, false);
        for (int y = 1; y < 4; y++) for (int x = 1; x < 4; x++) cells[y][x] = new Cell(true, false, new ZoneId("A"), false);
        return GridMapLoader.loadForTesting(new MapId("codec-test"), 32, width, height, cells);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> mutableRoot(String json) {
        return new LinkedHashMap<>((Map<String, Object>) JsonParser.parse(json));
    }

    @Test
    void encodeThenDecodeRoundTripsToAnEquivalentAtlas() {
        GridMap map = sampleMap();
        SpatialAtlas original = SpatialAtlasComputer.compute(map);
        String json = SpatialAtlasJson.encode(original);
        SpatialAtlas decoded = SpatialAtlasJson.decode(json, map);

        assertEquals(original.identity(), decoded.identity());
        assertEquals(original.cellCount(), decoded.cellCount());
        for (int worldId = 0; worldId < map.width() * map.height(); worldId++) {
            if (!map.cellAt(worldId % map.width(), worldId / map.width()).walkable()) {
                continue;
            }
            assertEquals(original.geometry(worldId), decoded.geometry(worldId));
            assertEquals(original.approaches(worldId), decoded.approaches(worldId));
        }
    }

    @Test
    void rejectsMissingRequiredField() {
        GridMap map = sampleMap();
        Map<String, Object> root = mutableRoot(SpatialAtlasJson.encode(SpatialAtlasComputer.compute(map)));
        root.remove("component");
        String broken = JsonWriter.write(root);
        assertThrows(IllegalArgumentException.class, () -> SpatialAtlasJson.decode(broken, map));
    }

    @Test
    void rejectsUnknownSchemaVersion() {
        GridMap map = sampleMap();
        Map<String, Object> root = mutableRoot(SpatialAtlasJson.encode(SpatialAtlasComputer.compute(map)));
        root.put("schemaVersion", 999.0);
        String broken = JsonWriter.write(root);
        assertThrows(IllegalArgumentException.class, () -> SpatialAtlasJson.decode(broken, map));
    }

    @Test
    void rejectsWrongPayloadChecksum() {
        GridMap map = sampleMap();
        Map<String, Object> root = mutableRoot(SpatialAtlasJson.encode(SpatialAtlasComputer.compute(map)));
        root.put("payloadChecksum", "0000000000000000000000000000000000000000000000000000000000000000");
        String broken = JsonWriter.write(root);
        assertThrows(IllegalArgumentException.class, () -> SpatialAtlasJson.decode(broken, map));
    }

    @Test
    void rejectsStaleGeometryHash() {
        GridMap map = sampleMap();
        Map<String, Object> root = mutableRoot(SpatialAtlasJson.encode(SpatialAtlasComputer.compute(map)));
        root.put("geometryHash", "not-the-real-hash");
        String broken = JsonWriter.write(root);
        assertThrows(IllegalArgumentException.class, () -> SpatialAtlasJson.decode(broken, map));
    }

    @Test
    void rejectsOutOfRangeComponentReference() {
        GridMap map = sampleMap();
        Map<String, Object> root = mutableRoot(SpatialAtlasJson.encode(SpatialAtlasComputer.compute(map)));
        @SuppressWarnings("unchecked")
        var components = (java.util.List<Object>) root.get("component");
        components.set(0, 999999.0);
        recomputeChecksum(root); // isolates this field's own validation from the checksum guard
        String broken = JsonWriter.write(root);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> SpatialAtlasJson.decode(broken, map));
        assertTrue(e.getMessage().contains("component"), e.getMessage());
    }

    @Test
    void rejectsDuplicateCellId() {
        GridMap map = sampleMap();
        Map<String, Object> root = mutableRoot(SpatialAtlasJson.encode(SpatialAtlasComputer.compute(map)));
        @SuppressWarnings("unchecked")
        var cellIds = (java.util.List<Object>) root.get("cellIds");
        cellIds.set(1, cellIds.get(0));
        recomputeChecksum(root);
        String broken = JsonWriter.write(root);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> SpatialAtlasJson.decode(broken, map));
        assertTrue(e.getMessage().contains("duplicate"), e.getMessage());
    }

    @Test
    void rejectsNonfiniteClearance() {
        GridMap map = sampleMap();
        Map<String, Object> root = mutableRoot(SpatialAtlasJson.encode(SpatialAtlasComputer.compute(map)));
        @SuppressWarnings("unchecked")
        var clearance = (java.util.List<Object>) root.get("clearanceCells");
        clearance.set(0, -1.0);
        recomputeChecksum(root);
        String broken = JsonWriter.write(root);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> SpatialAtlasJson.decode(broken, map));
        assertTrue(e.getMessage().contains("clearanceCells"), e.getMessage());
    }

    // Payload-checksum mismatch itself is tested independently above
    // (rejectsWrongPayloadChecksum); these structural-corruption tests instead recompute a
    // matching checksum after mutating one field, so the specific structural validation
    // rule under test - not the checksum guard - is what actually fires and is asserted on.
    @SuppressWarnings("unchecked")
    private static void recomputeChecksum(Map<String, Object> root) {
        var cellIds = toIntList((java.util.List<Object>) root.get("cellIds"));
        var component = toIntList((java.util.List<Object>) root.get("component"));
        var flags = toIntList((java.util.List<Object>) root.get("flags"));
        var clearance = toDoubleList((java.util.List<Object>) root.get("clearanceCells"));
        var neighborCount = toIntList((java.util.List<Object>) root.get("neighborCount"));
        var escapeBranchCount = toIntList((java.util.List<Object>) root.get("escapeBranchCount"));
        var approaches = (java.util.List<Object>) root.get("approaches");
        root.put("payloadChecksum", SpatialAtlasJson.payloadChecksum(
                cellIds, component, flags, clearance, neighborCount, escapeBranchCount, approaches));
    }

    private static java.util.List<Integer> toIntList(java.util.List<Object> values) {
        return values.stream().map(v -> ((Number) v).intValue()).toList();
    }

    private static java.util.List<Double> toDoubleList(java.util.List<Object> values) {
        return values.stream().map(v -> ((Number) v).doubleValue()).toList();
    }
}
