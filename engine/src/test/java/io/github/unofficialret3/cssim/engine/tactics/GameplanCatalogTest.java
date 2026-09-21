package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.ai.RoleCatalogLoader;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameplanCatalogTest {

    private static Path dataDir() {
        return Path.of(System.getProperty("cssim.dataDir"));
    }

    private static GridMap arena01() {
        return GridMapLoader.load(dataDir().resolve("maps/arena_01.json"));
    }

    private static Predicate<String> roleExists() {
        var catalog = RoleCatalogLoader.load(dataDir().resolve("roles.json"));
        return catalog::contains;
    }

    private static final String T_FIXTURE_A = """
            {
              "schemaVersion": 1,
              "id": "zzz-measured",
              "revision": "test-v1",
              "mapId": "arena_01",
              "side": "T",
              "displayName": "T Fixture A",
              "tags": ["DEFAULT"],
              "slots": [
                {"role": "Anchor", "zoneObjective": "A_SITE"},
                {"role": "Support", "zoneObjective": "A_SITE"},
                {"zoneObjective": "MID"},
                {"role": "Entry", "zoneObjective": "B_SITE"},
                {"role": "Lurker", "zoneObjective": "B_SITE"}
              ]
            }
            """;

    private static final String T_FIXTURE_B = """
            {
              "schemaVersion": 1,
              "id": "aaa-push",
              "revision": "test-v1",
              "mapId": "arena_01",
              "side": "T",
              "displayName": "T Fixture B",
              "tags": ["RUSH"],
              "slots": [
                {"role": "Entry", "zoneObjective": "MID"},
                {"role": "Support", "zoneObjective": "MID"},
                {"zoneObjective": "MID"},
                {"role": "Anchor", "zoneObjective": "MID"},
                {"role": "Lurker", "zoneObjective": "A_SITE"}
              ]
            }
            """;

    private static final String CT_FIXTURE = """
            {
              "schemaVersion": 1,
              "id": "mmm-hold",
              "revision": "test-v1",
              "mapId": "arena_01",
              "side": "CT",
              "displayName": "CT Fixture",
              "tags": ["DEFAULT"],
              "slots": [
                {"role": "Anchor", "zoneObjective": "A_SITE"},
                {"role": "Support", "zoneObjective": "A_SITE"},
                {"zoneObjective": "MID"},
                {"role": "Anchor", "zoneObjective": "B_SITE"},
                {"role": "Lurker", "zoneObjective": "B_SITE"}
              ]
            }
            """;

    private static final String WRONG_MAP_FIXTURE = """
            {
              "schemaVersion": 1,
              "id": "should-never-appear",
              "revision": "test-v1",
              "mapId": "some_other_map",
              "side": "T",
              "displayName": "Wrong Map",
              "tags": [],
              "slots": [
                {"role": "Anchor", "zoneObjective": "A_SITE"},
                {"role": "Support", "zoneObjective": "A_SITE"},
                {"zoneObjective": "MID"},
                {"role": "Entry", "zoneObjective": "B_SITE"},
                {"role": "Lurker", "zoneObjective": "B_SITE"}
              ]
            }
            """;

    private static final String MALFORMED_MATCHING_FIXTURE = """
            {
              "schemaVersion": 1,
              "id": "broken",
              "revision": "test-v1",
              "mapId": "arena_01",
              "side": "T",
              "displayName": "Broken",
              "tags": [],
              "slots": [
                {"role": "NotARealRole", "zoneObjective": "A_SITE"},
                {"role": "Support", "zoneObjective": "A_SITE"},
                {"zoneObjective": "MID"},
                {"role": "Entry", "zoneObjective": "B_SITE"},
                {"role": "Lurker", "zoneObjective": "B_SITE"}
              ]
            }
            """;

    private static Path writeFile(Path dir, String filename, String content) throws IOException {
        Path file = dir.resolve(filename);
        Files.writeString(file, content);
        return file;
    }

    @Test
    void filtersByMapAndSide(@TempDir Path dir) throws IOException {
        writeFile(dir, "t-a.json", T_FIXTURE_A);
        writeFile(dir, "t-b.json", T_FIXTURE_B);
        writeFile(dir, "ct-a.json", CT_FIXTURE);
        GridMap map = arena01();

        List<GameplanDefinition> tResults = GameplanCatalog.load(dir, map, Side.T, roleExists());
        List<GameplanDefinition> ctResults = GameplanCatalog.load(dir, map, Side.CT, roleExists());

        assertEquals(List.of("aaa-push", "zzz-measured"), tResults.stream().map(GameplanDefinition::id).toList());
        assertEquals(List.of("mmm-hold"), ctResults.stream().map(GameplanDefinition::id).toList());
    }

    @Test
    void resultsAreSortedByIdNotByFilenameOrDirectoryOrder(@TempDir Path dir) throws IOException {
        // Filenames sort in the OPPOSITE order to the ids, so a pass here can only be
        // explained by an explicit id-sort, not accidental filename-order alignment.
        writeFile(dir, "1-zzz-measured.json", T_FIXTURE_A);
        writeFile(dir, "2-aaa-push.json", T_FIXTURE_B);
        GridMap map = arena01();

        List<GameplanDefinition> results = GameplanCatalog.load(dir, map, Side.T, roleExists());

        assertEquals(List.of("aaa-push", "zzz-measured"), results.stream().map(GameplanDefinition::id).toList());
    }

    @Test
    void emptyDirectoryReturnsEmptyList(@TempDir Path dir) {
        GridMap map = arena01();

        List<GameplanDefinition> results = GameplanCatalog.load(dir, map, Side.T, roleExists());

        assertTrue(results.isEmpty());
    }

    @Test
    void directoryWithOnlyNonMatchingFilesReturnsEmptyList(@TempDir Path dir) throws IOException {
        writeFile(dir, "wrong-map.json", WRONG_MAP_FIXTURE);
        writeFile(dir, "ct-a.json", CT_FIXTURE);
        GridMap map = arena01();

        List<GameplanDefinition> results = GameplanCatalog.load(dir, map, Side.T, roleExists());

        assertTrue(results.isEmpty());
    }

    @Test
    void nonObjectAndFieldlessJsonFilesAreSkippedNotErrored(@TempDir Path dir) throws IOException {
        writeFile(dir, "array.json", "[1, 2, 3]");
        writeFile(dir, "string.json", "\"just a string\"");
        writeFile(dir, "no-mapid.json", "{\"side\": \"T\"}");
        writeFile(dir, "no-side.json", "{\"mapId\": \"arena_01\"}");
        GridMap map = arena01();

        List<GameplanDefinition> results = GameplanCatalog.load(dir, map, Side.T, roleExists());

        assertTrue(results.isEmpty());
    }

    @Test
    void wrongMapFileIsSkippedNotErrored(@TempDir Path dir) throws IOException {
        writeFile(dir, "wrong-map.json", WRONG_MAP_FIXTURE);
        GridMap map = arena01();

        List<GameplanDefinition> results = GameplanCatalog.load(dir, map, Side.T, roleExists());

        assertTrue(results.isEmpty());
    }

    @Test
    void malformedButMatchingFileThrows(@TempDir Path dir) throws IOException {
        writeFile(dir, "broken.json", MALFORMED_MATCHING_FIXTURE);
        GridMap map = arena01();

        assertThrows(IllegalArgumentException.class,
                () -> GameplanCatalog.load(dir, map, Side.T, roleExists()));
    }

    @Test
    void realDataDirectoryReturnsExpectedFixtures() {
        GridMap map = arena01();

        List<GameplanDefinition> tResults = GameplanCatalog.load(dataDir().resolve("tactics"), map, Side.T, roleExists());
        List<GameplanDefinition> ctResults = GameplanCatalog.load(dataDir().resolve("tactics"), map, Side.CT, roleExists());

        assertEquals(List.of("measured-default-t", "mid-push-t"),
                tResults.stream().map(GameplanDefinition::id).toList());
        // ct-stack-a (roadmap I, P10) is a real committed fixture with a genuine
        // A_SITE-leaning candidateSiteLean, added so TeamPlanEvaluator's tendency-
        // driven scoring (P9c) has at least one non-degenerate real candidate to
        // score - ct-default-hold's 2 A_SITE/2 B_SITE split scores 0.0 regardless
        // of any tendency.
        assertEquals(List.of("ct-default-hold", "ct-stack-a"), ctResults.stream().map(GameplanDefinition::id).toList());
    }

    @Test
    void nonexistentDirectoryThrowsUncheckedIOException() {
        GridMap map = arena01();
        Path missing = Path.of("this/directory/does/not/exist/at/all");

        assertThrows(UncheckedIOException.class,
                () -> GameplanCatalog.load(missing, map, Side.T, roleExists()));
    }

    @Test
    void rejectsNullArguments(@TempDir Path dir) {
        GridMap map = arena01();
        Predicate<String> roles = roleExists();

        assertThrows(NullPointerException.class, () -> GameplanCatalog.load(null, map, Side.T, roles));
        assertThrows(NullPointerException.class, () -> GameplanCatalog.load(dir, null, Side.T, roles));
        assertThrows(NullPointerException.class, () -> GameplanCatalog.load(dir, map, null, roles));
        assertThrows(NullPointerException.class, () -> GameplanCatalog.load(dir, map, Side.T, null));
    }
}
