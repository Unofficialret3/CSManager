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
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class SpatialAtlasRepositoryTest {

    private static GridMap sampleMap(String mapId) {
        int width = 5;
        int height = 5;
        Cell[][] cells = new Cell[height][width];
        for (Cell[] row : cells) for (int x = 0; x < width; x++) row[x] = new Cell(false, true, null, false);
        for (int y = 1; y < 4; y++) for (int x = 1; x < 4; x++) cells[y][x] = new Cell(true, false, new ZoneId("A"), false);
        return GridMapLoader.loadForTesting(new MapId(mapId), 32, width, height, cells);
    }

    /** Package-visible constructor, used directly since this test lives in the same
     *  package - {@link SpatialAtlasRepository}'s custom-cap constructor exists
     *  specifically so tests can exercise eviction without needing 32 MiB of content. */
    private static SpatialAtlasRepository repositoryWithCap(long maxBytes) {
        return new SpatialAtlasRepository(maxBytes);
    }

    @Test
    void missingCustomMapArtifactReconstructsIdenticallyAndDeterministically() {
        GridMap map = sampleMap("custom-map");
        SpatialAtlasRepository repo = repositoryWithCap(SpatialAtlasRepository.DEFAULT_MAX_RETAINED_BYTES);
        SpatialAtlas fromRepo = repo.resolve(map, Optional.empty());
        SpatialAtlas direct = SpatialAtlasComputer.compute(map);

        assertEquals(direct.identity(), fromRepo.identity());
        assertEquals(direct.cellCount(), fromRepo.cellCount());
        for (int worldId = 0; worldId < map.width() * map.height(); worldId++) {
            if (!map.cellAt(worldId % map.width(), worldId / map.width()).walkable()) {
                continue;
            }
            assertEquals(direct.geometry(worldId), fromRepo.geometry(worldId));
        }
    }

    @Test
    void validSuppliedArtifactIsUsedRatherThanRecomputed() {
        GridMap map = sampleMap("supplied-map");
        SpatialAtlasRepository repo = repositoryWithCap(SpatialAtlasRepository.DEFAULT_MAX_RETAINED_BYTES);
        String supplied = SpatialAtlasJson.encode(SpatialAtlasComputer.compute(map));
        SpatialAtlas resolved = repo.resolve(map, Optional.of(supplied));
        assertEquals(SpatialAtlasComputer.compute(map).cellCount(), resolved.cellCount());
        assertEquals(SpatialAtlasComputer.compute(map).identity(), resolved.identity());
    }

    @Test
    void invalidSuppliedArtifactIsRejectedNotSilentlyRecomputed() {
        GridMap map = sampleMap("invalid-supplied-map");
        SpatialAtlasRepository repo = repositoryWithCap(SpatialAtlasRepository.DEFAULT_MAX_RETAINED_BYTES);
        @SuppressWarnings("unchecked")
        Map<String, Object> root = new LinkedHashMap<>(
                (Map<String, Object>) JsonParser.parse(SpatialAtlasJson.encode(SpatialAtlasComputer.compute(map))));
        root.put("geometryHash", "deliberately-wrong-hash");
        String corrupted = JsonWriter.write(root);

        assertThrows(IllegalArgumentException.class, () -> repo.resolve(map, Optional.of(corrupted)));
    }

    @Test
    void resolveIsCachedByGeometryIdentityRegardlessOfMapIdAlias() {
        SpatialAtlasRepository repo = repositoryWithCap(SpatialAtlasRepository.DEFAULT_MAX_RETAINED_BYTES);
        GridMap authored = sampleMap("untitled");
        GridMap aliased = sampleMap("Map3"); // identical cells, different pool alias

        SpatialAtlas first = repo.resolve(authored, Optional.empty());
        SpatialAtlas second = repo.resolve(aliased, Optional.empty());
        assertSame(first, second); // cache hit by canonical geometry, not object identity
        assertEquals(1, repo.residentAtlasCount());
    }

    @Test
    void retainedBytesCapEvictsLeastRecentlyUsedAtlas() {
        // Cap sized to hold roughly one small atlas, forcing eviction on a second distinct map.
        GridMap first = sampleMap("evict-a");
        long capForOne = SpatialAtlasComputer.compute(first).retainedBytesUpperBound() + 64;
        SpatialAtlasRepository repo = repositoryWithCap(capForOne);

        repo.resolve(first, Optional.empty());
        assertEquals(1, repo.residentAtlasCount());

        // A second map with different geometry (different cell layout) forces a distinct
        // cache entry, which must evict the first once the cap is exceeded.
        Cell[][] cells = new Cell[5][5];
        for (Cell[] row : cells) for (int x = 0; x < 5; x++) row[x] = new Cell(false, true, null, false);
        for (int y = 1; y < 4; y++) for (int x = 1; x < 4; x++) cells[y][x] = new Cell(true, false, new ZoneId("B"), false);
        cells[1][1] = new Cell(false, true, null, false); // differs from `first`'s geometry
        GridMap second = GridMapLoader.loadForTesting(new MapId("evict-b"), 32, 5, 5, cells);
        repo.resolve(second, Optional.empty());

        assertTrue(repo.residentAtlasCount() <= 1);
        assertTrue(repo.retainedBytes() <= capForOne);
    }
}
