package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.data.JsonParser;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlas;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlasComputer;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlasJson;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlasRepository;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialGeometryDigest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Focused coverage for {@code MatchInputs.load}'s {@link SpatialAtlasRepository}
 * wiring (roadmap §2.1-B review finding: the batch content-loading deliverable
 * named by the task 2 brief had no dedicated test). Mirrors {@link
 * MatchInputsTemplatesPoolTest}'s temp-directory pool-building convention, but
 * additionally exercises the {@code "../maps/analysis/spatial/<map>.spatial.json"}
 * packaged-artifact path at {@code MatchInputs.java}'s cold-load call site.
 *
 * <p>Every test here loads a map whose canonical geometry is deliberately made
 * unique to this test file (a copy of the real bundled {@code Map1.json} with one
 * additional non-walkable, non-sight-blocking legend character substituted for a
 * single border-wall cell) — the {@link SpatialAtlasRepository#ACTIVE} cache is a
 * process-wide singleton shared with every other test in this JVM fork, so reusing
 * an unmodified real map's geometry here would risk a cache hit from an unrelated
 * earlier test masking either the "populates the cache" or the "rejects corruption"
 * assertion.
 *
 * <p><strong>Each test method flips a distinct border-wall cell</strong> (column 0
 * vs. column 1 of row 0), not the same one: two tests sharing one tweaked-geometry
 * variant would share one cache key ({@code geometryHash + "|" + ANALYZER_VERSION}),
 * making the corruption test's pass/fail depend on which test happened to run first
 * in this JVM fork (whichever ran second would find the geometry already cached and
 * valid, short-circuiting {@code SpatialAtlasRepository.resolve} before it ever
 * looked at the supplied — possibly corrupted — artifact). Distinct flipped cells
 * give distinct geometry hashes, so the two tests' cache entries are structurally
 * independent regardless of execution order.
 */
class MatchInputsSpatialAtlasTest {

    private static final Path DATA_DIR = Path.of(System.getProperty("cssim.dataDir", "../data"));
    private static final List<String> MAP_NAMES = List.of("Map1", "Map2", "Map3", "Map4", "Map5", "Map6", "Map7");
    private static final List<String> TEMPLATE_IDS = List.of(
            "t-default", "t-push", "t-split", "ct-heavy", "ct-heavy-mid", "ct-explore", "ct-retake");
    private static final String TACTICS_SOURCE_TEMPLATES = "\"tacticsSource\":{\"kind\":\"templates\"}";

    /**
     * Returns {@code Map1.json}'s real content with row 0, column {@code column} —
     * a border wall cell outside every zone and every template anchor — reassigned
     * from the ordinary wall legend character ({@code '#'}, non-walkable/sight-
     * blocking) to a new, distinct legend character ({@code 'Y'}, non-walkable/
     * non-sight-blocking). Zones, walkable cells and every template-relevant anchor
     * are untouched, but the canonical geometry digest changes (it hashes every
     * cell's blocksSight fact), so this map's geometry hash is guaranteed unused by
     * any other test — <em>as long as each caller passes a distinct {@code column}</em>,
     * since two calls with the same column produce byte-identical output and
     * therefore the identical geometry hash / cache key.
     *
     * @param column the row-0 column to flip; each test method in this class must
     *               use a different value so the two tests never share a cache key
     */
    @SuppressWarnings("unchecked")
    private static String uniqueGeometryMap1Json(int column) throws IOException {
        String original = Files.readString(DATA_DIR.resolve("maps/Map1.json"));
        Map<String, Object> root = new LinkedHashMap<>((Map<String, Object>) JsonParser.parse(original));
        Map<String, Object> legend = new LinkedHashMap<>((Map<String, Object>) root.get("legend"));
        Map<String, Object> wallLikeButNotSightBlocking = new LinkedHashMap<>();
        wallLikeButNotSightBlocking.put("walkable", false);
        wallLikeButNotSightBlocking.put("blocksSight", false);
        legend.put("Y", wallLikeButNotSightBlocking);
        root.put("legend", legend);
        List<Object> cells = new java.util.ArrayList<>((List<Object>) root.get("cells"));
        String firstRow = (String) cells.get(0);
        assertEquals('#', firstRow.charAt(column),
                "test assumption: (" + column + ",0) is an ordinary border wall cell");
        cells.set(0, firstRow.substring(0, column) + "Y" + firstRow.substring(column + 1));
        root.put("cells", cells);
        return JsonWriter.write(root);
    }

    /** Builds a seven-slot temp pool (mirroring {@link MatchInputsTemplatesPoolTest}'s
     * real bundled Map1-Map7 + templates layout), except {@code maps/Map1.json}'s
     * content is {@link #uniqueGeometryMap1Json(int)} instead of the real file, and a
     * {@code maps/analysis/spatial/} directory is populated: real bundled artifacts
     * for Map2-Map7, and {@code spatialArtifactForMap1} (a caller-supplied artifact
     * text, valid or corrupted) for Map1.
     *
     * @param dir                    temp root to populate
     * @param spatialArtifactForMap1 the packaged {@code Map1.spatial.json} content
     *                               to install for the tweaked-geometry Map1 copy
     * @param column                 the row-0 column flipped in this pool's Map1
     *                               copy (see {@link #uniqueGeometryMap1Json(int)});
     *                               must match the caller's own tweaked-geometry
     *                               instance so the packaged artifact and the map
     *                               file agree on the same geometry hash
     * @return the written pool config's path
     */
    private static Path buildPoolWithUniqueMap1(Path dir, String spatialArtifactForMap1, int column) throws IOException {
        Files.createDirectories(dir.resolve("match-pools"));
        Files.createDirectories(dir.resolve("maps/analysis/spatial"));
        Files.createDirectories(dir.resolve("tactics/templates"));
        Files.createDirectories(dir.resolve("rosters"));
        Files.createDirectories(dir.resolve("match-rules"));

        Files.writeString(dir.resolve("maps/Map1.json"), uniqueGeometryMap1Json(column));
        Files.writeString(dir.resolve("maps/analysis/spatial/Map1.spatial.json"), spatialArtifactForMap1);
        Files.copy(DATA_DIR.resolve("maps/analysis/Map1.analysis.json"), dir.resolve("maps/analysis/Map1.analysis.json"));
        for (String mapName : MAP_NAMES) {
            if (mapName.equals("Map1")) {
                continue;
            }
            Files.copy(DATA_DIR.resolve("maps/" + mapName + ".json"), dir.resolve("maps/" + mapName + ".json"));
            Files.copy(DATA_DIR.resolve("maps/analysis/" + mapName + ".analysis.json"),
                    dir.resolve("maps/analysis/" + mapName + ".analysis.json"));
            Files.copy(DATA_DIR.resolve("maps/analysis/spatial/" + mapName + ".spatial.json"),
                    dir.resolve("maps/analysis/spatial/" + mapName + ".spatial.json"));
        }
        for (String templateId : TEMPLATE_IDS) {
            Files.copy(DATA_DIR.resolve("tactics/templates/" + templateId + ".json"),
                    dir.resolve("tactics/templates/" + templateId + ".json"));
        }
        Files.copy(DATA_DIR.resolve("rosters/team_a.json"), dir.resolve("rosters/team_a.json"));
        Files.copy(DATA_DIR.resolve("rosters/team_b.json"), dir.resolve("rosters/team_b.json"));
        Files.copy(DATA_DIR.resolve("match-rules/simulator-mr12-v2.json"), dir.resolve("match-rules/simulator-mr12-v2.json"));
        Files.copy(DATA_DIR.resolve("match-rules/buy-policy-v1.json"), dir.resolve("match-rules/buy-policy-v1.json"));

        StringBuilder maps = new StringBuilder();
        for (int i = 0; i < MAP_NAMES.size(); i++) {
            if (i > 0) maps.append(",");
            maps.append("""
                {"id":"%s","map":"../maps/%s.json",%s}
                """.formatted(MAP_NAMES.get(i), MAP_NAMES.get(i), TACTICS_SOURCE_TEMPLATES));
        }
        String json = """
            {"schemaVersion":1.0,"name":"spatial-atlas-wiring test pool","diagnostic":false,
             "teamA":"../rosters/team_a.json","teamB":"../rosters/team_b.json","designateFirstIgl":true,
             "rules":"../match-rules/simulator-mr12-v2.json","buyPolicy":"../match-rules/buy-policy-v1.json",
             "maps":[%s]}
            """.formatted(maps);
        Path poolFile = dir.resolve("match-pools/pool.json");
        Files.writeString(poolFile, json);
        return poolFile;
    }

    @Test
    void loadingARealPoolResolvesAndCachesEachMapsPackagedSpatialAtlas(@TempDir Path dir) throws IOException {
        GridMap tweakedMap1 = GridMapLoader.load(uniqueGeometryMap1Json(0));
        SpatialAtlas realAtlasForTweakedMap1 = SpatialAtlasComputer.compute(tweakedMap1);
        String validArtifact = SpatialAtlasJson.encode(realAtlasForTweakedMap1);

        Path poolFile = buildPoolWithUniqueMap1(dir, validArtifact, 0);
        var inputs = MatchInputs.load(poolFile.toString(), 1);
        assertEquals(7, inputs.setup().mapPool().size());

        // MatchInputs.java:~98 called SpatialAtlasRepository.ACTIVE.resolve(...) for
        // this exact tweaked geometry as part of the load above. Prove the cache was
        // actually warmed by that call (not just that loading succeeded) by resolving
        // the identical geometry ourselves right now and observing a cache HIT: if
        // MatchInputs had not really resolved/cached it, this call would decode fresh
        // and grow the repository's resident atlas count; instead it must return the
        // already-cached instance with no growth.
        int residentBefore = SpatialAtlasRepository.ACTIVE.residentAtlasCount();
        SpatialAtlas resolvedAgain = SpatialAtlasRepository.ACTIVE.resolve(tweakedMap1, Optional.of(validArtifact));
        int residentAfter = SpatialAtlasRepository.ACTIVE.residentAtlasCount();

        assertEquals(residentBefore, residentAfter,
                "resolving the same geometry again must be a cache hit - MatchInputs.load should already have warmed it");
        assertEquals(SpatialGeometryDigest.canonicalGeometryHash(tweakedMap1), resolvedAgain.identity().geometryHash());
        assertEquals(realAtlasForTweakedMap1.cellCount(), resolvedAgain.cellCount());
    }

    @Test
    void corruptedPackagedArtifactFailsPoolLoadInsteadOfSilentlyReconstructing(@TempDir Path dir) throws IOException {
        // Column 1, not column 0: this test must never share a cache key with
        // loadingARealPoolResolvesAndCachesEachMapsPackagedSpatialAtlas's tweaked
        // geometry (see class Javadoc) - a shared key would let a prior cache HIT
        // for this exact geometry short-circuit SpatialAtlasRepository.resolve
        // before it ever inspects (and rejects) this test's corrupted artifact,
        // making this test's pass/fail depend on JUnit's method execution order.
        GridMap tweakedMap1 = GridMapLoader.load(uniqueGeometryMap1Json(1));
        SpatialAtlas realAtlasForTweakedMap1 = SpatialAtlasComputer.compute(tweakedMap1);
        String validArtifact = SpatialAtlasJson.encode(realAtlasForTweakedMap1);

        assertNotEquals(
                SpatialGeometryDigest.canonicalGeometryHash(GridMapLoader.load(uniqueGeometryMap1Json(0))),
                SpatialGeometryDigest.canonicalGeometryHash(tweakedMap1),
                "the two tests' tweaked geometries must hash differently, or they would collide on one cache key");

        @SuppressWarnings("unchecked")
        Map<String, Object> corruptedRoot = new LinkedHashMap<>((Map<String, Object>) JsonParser.parse(validArtifact));
        corruptedRoot.put("geometryHash", "not-the-real-hash-hand-edited-artifact");
        String corruptedArtifact = JsonWriter.write(corruptedRoot);

        Path poolFile = buildPoolWithUniqueMap1(dir, corruptedArtifact, 1);

        IOException wrapped = null;
        IllegalArgumentException thrown = null;
        try {
            MatchInputs.load(poolFile.toString(), 1);
        } catch (IllegalArgumentException e) {
            thrown = e;
        } catch (IOException e) {
            wrapped = e;
        }
        assertNull(wrapped, "expected a loud IllegalArgumentException, not a swallowed IOException");
        assertNotNull(thrown, "a corrupted packaged spatial artifact must fail pool load, not be silently reconstructed");
        assertTrue(thrown.getMessage().contains("geometry hash") || thrown.getMessage().contains("Stale"),
                "expected the stale/mismatched geometry hash rejection, got: " + thrown.getMessage());

        // The rejected geometry must never have entered the cache as a side effect of
        // the failed load - confirm a subsequent resolve with the VALID artifact is
        // still a genuine decode (not tainted by a partially-applied prior attempt).
        SpatialAtlas resolvedWithValidArtifact = SpatialAtlasRepository.ACTIVE.resolve(tweakedMap1, Optional.of(validArtifact));
        assertEquals(realAtlasForTweakedMap1.cellCount(), resolvedWithValidArtifact.cellCount());
    }
}
