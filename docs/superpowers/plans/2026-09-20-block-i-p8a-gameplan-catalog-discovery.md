# Block I P8a: Gameplan Catalog Discovery Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add `GameplanCatalog.load(...)`, enumerating every `GameplanDefinition` in a directory that matches a requested map/side, in deterministic `id`-sorted order.

**Architecture:** A single new, purely additive class in `engine.tactics`, reusing the existing `JsonParser`/`GameplanLoader` machinery. No existing file changes except adding one CT-side test-fixture JSON file to `data/tactics/`.

**Tech Stack:** Java 21, Gradle, JUnit 5.

**Spec:** `docs/superpowers/specs/2026-09-20-block-i-p8a-gameplan-catalog-discovery-design.md`

## Global Constraints

- `GameplanCatalog.load(...)` returns results sorted by `id` — never raw filesystem/directory-listing order (platform-dependent, violates CLAUDE.md's determinism contract).
- A file whose `mapId`/`side` don't match the request is silently skipped, never an error.
- A file whose `mapId`/`side` DO match the request but fails full `GameplanLoader` validation throws `IllegalArgumentException`, uncaught.
- No modification to `GameplanLoader.java`, `GameplanDefinition.java`, or any other existing `engine.tactics`/`engine.data` file.
- No `HashMap`/`HashSet` in decision-relevant code; every public/package-private member gets Javadoc.

---

### Task 1: `GameplanCatalog` + test fixture + tests

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/GameplanCatalog.java`
- Create: `data/tactics/ct-default-hold.json`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/GameplanCatalogTest.java`

**Interfaces:**
- Produces: `GameplanCatalog.load(Path directory, GridMap map, Side side, Predicate<String> roleExists): List<GameplanDefinition>` — the sole public entry point this slice adds. No later task in this plan consumes it (this is a single-task plan); future P8 sub-slices will.

- [ ] **Step 1: Add the CT-side test fixture**

Create `data/tactics/ct-default-hold.json`:

```json
{
  "schemaVersion": 1,
  "id": "ct-default-hold",
  "revision": "p8a-v1",
  "mapId": "arena_01",
  "side": "CT",
  "displayName": "Default Hold",
  "tags": ["DEFAULT", "SLOW_TEMPO"],
  "slots": [
    {"role": "Anchor", "zoneObjective": "A_SITE"},
    {"role": "Support", "zoneObjective": "A_SITE"},
    {"zoneObjective": "MID"},
    {"role": "Anchor", "zoneObjective": "B_SITE"},
    {"role": "Lurker", "zoneObjective": "B_SITE"}
  ]
}
```

- [ ] **Step 2: Write the failing tests**

Create `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/GameplanCatalogTest.java`:

```java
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
        assertEquals(List.of("ct-default-hold"), ctResults.stream().map(GameplanDefinition::id).toList());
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
```

- [ ] **Step 3: Run the tests to verify they fail**

Run: `./gradlew :engine:test --tests "*.tactics.GameplanCatalogTest"`
Expected: FAIL to compile — `GameplanCatalog` doesn't exist yet.

- [ ] **Step 4: Implement `GameplanCatalog`**

Create `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/GameplanCatalog.java`:

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.data.JsonParser;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.MapId;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Enumerates every {@link GameplanDefinition} available for one map/side out of a
 * directory of gameplan JSON files (roadmap I, P8a) — the "compatible tactic cards"
 * §10 needs a source for. A directory may hold gameplans for several maps and both
 * sides; files that don't match the requested map/side are silently skipped (the
 * normal case), while a file that matches but fails full validation is a genuine
 * authoring error and propagates loudly, exactly like {@link GameplanLoader} does for
 * one file. Returned in stable, {@code id}-sorted order — filesystem directory-listing
 * order is not guaranteed stable across platforms (roadmap 1.1's determinism contract),
 * and {@code engine.igl.TeamPlanEvaluator} consumes one RNG draw per candidate in list
 * order once wired to this catalog (a later slice), so this class's own contract must
 * not leak platform-dependent ordering into that draw sequence.
 */
public final class GameplanCatalog {

    private GameplanCatalog() {
    }

    /**
     * Loads every gameplan in {@code directory} that matches {@code map}/{@code side}.
     *
     * @param directory  a directory of gameplan JSON files, scanned non-recursively
     * @param map        the map to match against, and to validate each matching file
     *                   against (same role {@link GameplanLoader} already plays)
     * @param side       the side to match against
     * @param roleExists tests whether a slot's role name is a known role
     * @return every matching, fully-validated definition, sorted by {@code id}
     * @throws NullPointerException     if any argument is null
     * @throws UncheckedIOException     if {@code directory} cannot be listed or a
     *                                  matching file cannot be read
     * @throws IllegalArgumentException if a file whose top-level {@code mapId}/{@code
     *                                  side} match the request fails full validation
     */
    public static List<GameplanDefinition> load(
            Path directory, GridMap map, Side side, Predicate<String> roleExists) {
        Objects.requireNonNull(directory, "directory");
        Objects.requireNonNull(map, "map");
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(roleExists, "roleExists");

        List<GameplanDefinition> results = new ArrayList<>();
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(directory, "*.json")) {
            for (Path entry : entries) {
                if (!matchesMapAndSide(entry, map.mapId(), side)) {
                    continue;
                }
                results.add(GameplanLoader.load(entry, map, roleExists));
            }
        } catch (IOException error) {
            throw new UncheckedIOException("failed to list gameplan directory: " + directory, error);
        }
        results.sort(Comparator.comparing(GameplanDefinition::id));
        return results;
    }

    /** Internal peek: reads only {@code mapId}/{@code side} to decide whether a file is
     *  even a candidate for full validation, without duplicating {@link GameplanLoader}'s
     *  own complete validation logic. A file that isn't a well-formed JSON object, or is
     *  missing/mistyped either field, is treated as non-matching rather than as an
     *  error — full malformed-content errors are reserved for files that DO claim to be
     *  for this exact map/side (see {@link #load}'s own Javadoc). */
    private static boolean matchesMapAndSide(Path file, MapId mapId, Side side) {
        String json;
        try {
            json = Files.readString(file);
        } catch (IOException error) {
            throw new UncheckedIOException("failed to read gameplan file: " + file, error);
        }
        Object parsed;
        try {
            parsed = JsonParser.parse(json);
        } catch (IllegalArgumentException malformed) {
            return false;
        }
        if (!(parsed instanceof Map<?, ?> root)) {
            return false;
        }
        Object mapIdValue = root.get("mapId");
        Object sideValue = root.get("side");
        if (!(mapIdValue instanceof String mapIdText) || !(sideValue instanceof String sideText)) {
            return false;
        }
        if (!mapId.equals(new MapId(mapIdText))) {
            return false;
        }
        try {
            return side == Side.valueOf(sideText);
        } catch (IllegalArgumentException unknownSide) {
            return false;
        }
    }
}
```

- [ ] **Step 5: Run the tests to verify they pass**

Run: `./gradlew :engine:test --tests "*.tactics.GameplanCatalogTest"`
Expected: PASS, all 10 tests.

- [ ] **Step 6: Run the full engine regression suite**

Run: `./gradlew :engine:test --rerun-tasks`
Expected: PASS. Confirm the count grows by exactly 10 from whatever the
current baseline is (read the actual baseline from your own run first;
don't assume a number).

- [ ] **Step 7: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/GameplanCatalog.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/GameplanCatalogTest.java \
        data/tactics/ct-default-hold.json
git commit -m "$(cat <<'EOF'
Add GameplanCatalog: deterministic map/side gameplan discovery (Block I P8a)

Enumerates every GameplanDefinition in a directory matching a
requested map/side, sorted by id (never raw directory-listing
order, which is not guaranteed stable across platforms) - the
"compatible tactic cards" source roadmap I P8's viewer decision
UI will eventually need. Purely additive; no production caller
wired yet.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Self-Review Notes

- **Spec coverage:** spec §2 (the class itself) → this plan's Task 1 Step 4.
  §3 (CT fixture) → Step 1. §4 (testing plan, items 1-7) → Step 2's test
  file (`filtersByMapAndSide` covers item 1; `resultsAreSortedByIdNot...`
  covers item 2; `emptyDirectoryReturnsEmptyList`/
  `directoryWithOnlyNonMatchingFilesReturnsEmptyList` cover item 3;
  `nonObjectAndFieldlessJsonFilesAreSkippedNotErrored` covers item 4;
  `malformedButMatchingFileThrows` covers item 5; `wrongMapFileIsSkipped
  NotErrored` covers item 6; `realDataDirectoryReturnsExpectedFixtures`
  covers item 7). Two extra tests beyond the spec's own list
  (`nonexistentDirectoryThrowsUncheckedIOException`, `rejectsNullArguments`)
  cover ordinary Java-API-contract edges the spec's Testing plan didn't
  enumerate but this project's existing loader tests always cover (see
  `RoundSetupTest`'s own null-rejection pattern).
- **Placeholder scan:** no TBD/TODO; every step has complete, concrete
  code, including the full final implementation given twice (once in the
  spec, verbatim again in this plan) to avoid any transcription drift.
- **Type consistency:** `GameplanCatalog.load`'s signature is identical
  everywhere it's referenced (the test file's 10 call sites all match the
  implementation's exact parameter order/types). `RoleCatalog::contains`
  (the actual role-existence accessor) was independently confirmed against
  live source (`RoleCatalog.java:52`) before finalizing this plan, replacing
  an initial draft's incorrect guess (`hasRole`).
