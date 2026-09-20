# Block I P8c: Replay Persistence Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Persist a round-aware `Engine`'s replay data (`RoundSetup` + seed + journal) to disk and reload it, entirely headless, proven via a live-run-vs-reloaded-replay event-hash comparison.

**Architecture:** A new generic JSON encoder (`engine.data.JsonWriter`, the missing write-side counterpart to the existing `JsonParser`), and a new `engine.replay` package (`ReplayWriter`/`ReplayLoader`) that references shared content (map/weapon/roles/ai-weights) by id/revision rather than re-embedding it, reusing every existing loader unchanged.

**Tech Stack:** Java 21, Gradle, JUnit 5.

**Spec:** `docs/superpowers/specs/2026-09-20-block-i-p8c-replay-persistence-design.md`

## Global Constraints

- `JsonWriter.write(...)` accepts exactly the shapes `JsonParser.parse(...)` produces — a round-trip through both is lossless.
- The replay format references map/weapon/role-catalog/ai-weights content by id/revision only — never re-embeds full content. Per-round data (players, role/gameplan assignments, journal) is fully embedded.
- `schemaVersion` gates format compatibility (loader rejects any value other than `1`); `roleCatalogRevision`/`aiWeightsRevision` mismatches against the caller-supplied live catalogs are rejected, not silently ignored.
- An unrecognized `Decision` `type` in a loaded journal entry is a hard error, never silently dropped.
- No existing file modified. No `HashMap`/`HashSet` in decision-relevant code; every public/package-private member gets Javadoc.

---

### Task 1: `engine.data.JsonWriter`

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/data/JsonWriter.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/data/JsonWriterTest.java`

**Interfaces:**
- Produces: `JsonWriter.write(Object value): String`. Tasks 2-3 use this to serialize the replay schema.

- [ ] **Step 1: Write the failing tests**

Create `engine/src/test/java/io/github/unofficialret3/cssim/engine/data/JsonWriterTest.java`:

```java
package io.github.unofficialret3.cssim.engine.data;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JsonWriterTest {

    @Test
    void writesAndReparsesAStringLosslessly() {
        String json = JsonWriter.write("hello \"world\"\n");
        assertEquals("hello \"world\"\n", JsonParser.parse(json));
    }

    @Test
    void writesAndReparsesNumbersLosslessly() {
        assertEquals(42.0, JsonParser.parse(JsonWriter.write(42.0)));
        assertEquals(42.0, JsonParser.parse(JsonWriter.write(42)));
        assertEquals(-3.5, JsonParser.parse(JsonWriter.write(-3.5)));
    }

    @Test
    void writesAndReparsesBooleansAndNullLosslessly() {
        assertEquals(true, JsonParser.parse(JsonWriter.write(true)));
        assertEquals(false, JsonParser.parse(JsonWriter.write(false)));
        assertEquals(null, JsonParser.parse(JsonWriter.write(null)));
    }

    @Test
    void writesAndReparsesANestedStructureLosslessly() {
        Map<String, Object> inner = new LinkedHashMap<>();
        inner.put("a", 1.0);
        inner.put("b", List.of("x", "y"));
        Map<String, Object> outer = new LinkedHashMap<>();
        outer.put("nested", inner);
        outer.put("flag", true);
        outer.put("nothing", null);

        String json = JsonWriter.write(outer);
        Object reparsed = JsonParser.parse(json);

        assertEquals(outer, reparsed);
    }

    @Test
    void writesAnEmptyMapAndEmptyListCorrectly() {
        assertEquals(Map.of(), JsonParser.parse(JsonWriter.write(Map.of())));
        assertEquals(List.of(), JsonParser.parse(JsonWriter.write(List.of())));
    }

    @Test
    void rejectsANonStringMapKey() {
        Map<Object, Object> badKey = new LinkedHashMap<>();
        badKey.put(42, "value");
        assertThrows(IllegalArgumentException.class, () -> JsonWriter.write(badKey));
    }

    @Test
    void rejectsNonFiniteDoubles() {
        assertThrows(IllegalArgumentException.class, () -> JsonWriter.write(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> JsonWriter.write(Double.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> JsonWriter.write(Double.NEGATIVE_INFINITY));
    }

    @Test
    void rejectsAnUnsupportedValueType() {
        assertThrows(IllegalArgumentException.class, () -> JsonWriter.write(new Object()));
    }
}
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew :engine:test --tests "*.data.JsonWriterTest"`
Expected: FAIL to compile — `JsonWriter` doesn't exist yet.

- [ ] **Step 3: Implement `JsonWriter`**

Create `engine/src/main/java/io/github/unofficialret3/cssim/engine/data/JsonWriter.java`:

```java
package io.github.unofficialret3.cssim.engine.data;

import java.util.List;
import java.util.Map;

/**
 * Dependency-free JSON encoding, the write-side counterpart to {@link JsonParser}
 * (roadmap I, P8c) — accepts exactly the value shapes {@link JsonParser#parse}
 * produces ({@link Map}, {@link List}, {@link String}, a {@link Number}, {@link
 * Boolean}, {@code null}), so a round-trip through both is lossless for anything
 * {@link JsonParser} can read back. {@link Map} keys are written in iteration
 * order — callers needing deterministic output (roadmap 1.1) pass a {@link
 * java.util.LinkedHashMap}, never a {@code HashMap}, the same rule every other
 * decision-relevant collection in this project already follows.
 */
public final class JsonWriter {

    private JsonWriter() {
    }

    /**
     * Encodes a value as JSON text.
     *
     * @param value a {@code Map<String, ?>}, {@code List<?>}, {@link String}, a
     *              {@link Number}, {@link Boolean}, or {@code null}; nested
     *              structures follow the same rules recursively
     * @return the encoded JSON text
     * @throws IllegalArgumentException if {@code value} (or anything nested inside
     *                                  it) is not one of the supported shapes, if a
     *                                  {@link Map} has a non-{@link String} key, or
     *                                  if a {@link Double}/{@link Float} is
     *                                  non-finite (JSON has no representation for
     *                                  NaN/Infinity)
     */
    public static String write(Object value) {
        StringBuilder out = new StringBuilder();
        writeValue(value, out);
        return out.toString();
    }

    private static void writeValue(Object value, StringBuilder out) {
        if (value == null) {
            out.append("null");
        } else if (value instanceof String text) {
            writeString(text, out);
        } else if (value instanceof Boolean bool) {
            out.append(bool);
        } else if (value instanceof Number number) {
            writeNumber(number, out);
        } else if (value instanceof Map<?, ?> map) {
            writeObject(map, out);
        } else if (value instanceof List<?> list) {
            writeArray(list, out);
        } else {
            throw new IllegalArgumentException("unsupported value type: " + value.getClass());
        }
    }

    private static void writeObject(Map<?, ?> map, StringBuilder out) {
        out.append('{');
        boolean first = true;
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (!(entry.getKey() instanceof String key)) {
                throw new IllegalArgumentException("map keys must be strings, got: "
                        + (entry.getKey() == null ? "null" : entry.getKey().getClass()));
            }
            if (!first) {
                out.append(',');
            }
            first = false;
            writeString(key, out);
            out.append(':');
            writeValue(entry.getValue(), out);
        }
        out.append('}');
    }

    private static void writeArray(List<?> list, StringBuilder out) {
        out.append('[');
        boolean first = true;
        for (Object element : list) {
            if (!first) {
                out.append(',');
            }
            first = false;
            writeValue(element, out);
        }
        out.append(']');
    }

    private static void writeString(String text, StringBuilder out) {
        out.append('"');
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        out.append('"');
    }

    private static void writeNumber(Number number, StringBuilder out) {
        double value = number.doubleValue();
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException("cannot encode a non-finite number: " + value);
        }
        if (value == Math.rint(value) && !Double.isInfinite(value) && Math.abs(value) < 1e15) {
            out.append((long) value);
        } else {
            out.append(value);
        }
    }
}
```

- [ ] **Step 4: Run the tests to verify they pass**

Run: `./gradlew :engine:test --tests "*.data.JsonWriterTest"`
Expected: PASS, all 8 tests.

- [ ] **Step 5: Run the full engine regression suite**

Run: `./gradlew :engine:test --rerun-tasks`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/data/JsonWriter.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/data/JsonWriterTest.java
git commit -m "$(cat <<'EOF'
Add JsonWriter, the missing write-side counterpart to JsonParser (Block I P8c)

Dependency-free, mirrors JsonParser's exact supported value shapes
so a round-trip through both is lossless. No production caller yet
- Tasks 2-3 of this plan are the first consumers.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

### Task 2: `engine.replay.ReplayWriter`

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/replay/ReplayWriter.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/replay/ReplayWriterTest.java`

**Interfaces:**
- Consumes: `JsonWriter.write(Object)` (Task 1).
- Produces: `ReplayWriter.write(RoundSetup, long, List<AcceptedInput>, String, String): String` and its `Path`-writing overload. Task 3's `ReplayLoaderTest` and Task 4's round-trip test both call this.

- [ ] **Step 1: Write the failing tests**

Create `engine/src/test/java/io/github/unofficialret3/cssim/engine/replay/ReplayWriterTest.java`:

```java
package io.github.unofficialret3.cssim.engine.replay;

import io.github.unofficialret3.cssim.engine.ai.Role;
import io.github.unofficialret3.cssim.engine.ai.RoleAssignment;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.core.AcceptedInput;
import io.github.unofficialret3.cssim.engine.core.Acknowledge;
import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.engine.core.Disposition;
import io.github.unofficialret3.cssim.engine.core.GameplanChoice;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.RoundSetup;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.data.JsonParser;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.Position;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReplayWriterTest {

    private static GridMap arena01() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static WeaponDefinition weapon() {
        return new WeaponDefinition("test_weapon", "Test Weapon", WeaponCategory.RIFLE,
                List.of(Side.T, Side.CT), 0, 30, 0.7, 0.97, 4.0, 600);
    }

    private static RoundSetup.PlayerSetup player(int id, Side side) {
        return new RoundSetup.PlayerSetup(new PlayerId(id), side, new Position(id * 10.0, 0),
                Attributes.AVERAGE, Disposition.NEUTRAL, false);
    }

    private static RoundSetup roundSetup(GridMap map) {
        List<RoundSetup.PlayerSetup> players = new ArrayList<>();
        for (int i = 1; i <= 5; i++) players.add(player(i, Side.T));
        for (int i = 6; i <= 10; i++) players.add(player(i, Side.CT));
        Map<PlayerId, RoleAssignment> roleAssignments = Map.of(
                new PlayerId(1), RoleAssignment.pinnedTo(new Role("Anchor", List.of()), new ZoneId("A_SITE")),
                new PlayerId(6), new RoleAssignment(new Role("Support", List.of()), Optional.empty()));
        Map<PlayerId, ZoneId> gameplanZoneObjectives = Map.of(new PlayerId(2), new ZoneId("MID"));
        return new RoundSetup(map, weapon(), players, roleAssignments,
                new io.github.unofficialret3.cssim.engine.ai.AiWeights("test-rev", Map.of()), gameplanZoneObjectives);
    }

    private static List<AcceptedInput> journal() {
        return List.of(
                new AcceptedInput(0, Side.T, new Acknowledge()),
                new AcceptedInput(0, Side.CT, new GameplanChoice(Map.of(new PlayerId(6), new ZoneId("MID")))));
    }

    @Test
    void writesValidJsonWithAllExpectedTopLevelFields() {
        GridMap map = arena01();
        String json = ReplayWriter.write(roundSetup(map), 42L, journal(), "roles-rev", "weights-rev");

        Object parsed = JsonParser.parse(json);
        assertTrue(parsed instanceof Map<?, ?>);
        Map<?, ?> root = (Map<?, ?>) parsed;
        assertEquals(1.0, root.get("schemaVersion"));
        assertEquals(42.0, root.get("seed"));
        assertEquals("arena_01", root.get("mapId"));
        assertEquals("test_weapon", root.get("weaponId"));
        assertEquals("roles-rev", root.get("roleCatalogRevision"));
        assertEquals("weights-rev", root.get("aiWeightsRevision"));
        assertTrue(root.get("players") instanceof List<?>);
        assertTrue(root.get("roleAssignments") instanceof List<?>);
        assertTrue(root.get("gameplanZoneObjectives") instanceof List<?>);
        assertTrue(root.get("journal") instanceof List<?>);
    }

    @Test
    void playersArrayHasTenEntriesInOriginalOrder() {
        GridMap map = arena01();
        String json = ReplayWriter.write(roundSetup(map), 1L, journal(), "r", "w");

        Map<?, ?> root = (Map<?, ?>) JsonParser.parse(json);
        List<?> players = (List<?>) root.get("players");
        assertEquals(10, players.size());
        assertEquals(1.0, ((Map<?, ?>) players.get(0)).get("id"));
        assertEquals("T", ((Map<?, ?>) players.get(0)).get("side"));
        assertEquals(10.0, ((Map<?, ?>) players.get(0)).get("spawnX"));
    }

    @Test
    void journalEntriesEncodeBothDecisionTypes() {
        GridMap map = arena01();
        String json = ReplayWriter.write(roundSetup(map), 1L, journal(), "r", "w");

        Map<?, ?> root = (Map<?, ?>) JsonParser.parse(json);
        List<?> journalArray = (List<?>) root.get("journal");
        assertEquals(2, journalArray.size());
        Map<?, ?> ackEntry = (Map<?, ?>) journalArray.get(0);
        assertEquals("Acknowledge", ((Map<?, ?>) ackEntry.get("decision")).get("type"));
        Map<?, ?> choiceEntry = (Map<?, ?>) journalArray.get(1);
        Map<?, ?> choiceDecision = (Map<?, ?>) choiceEntry.get("decision");
        assertEquals("GameplanChoice", choiceDecision.get("type"));
        assertTrue(choiceDecision.get("zoneObjectives") instanceof List<?>);
    }

    @Test
    void pathOverloadWritesTheSameContentToDisk(@TempDir Path dir) throws Exception {
        GridMap map = arena01();
        Path file = dir.resolve("replay.json");

        ReplayWriter.write(file, roundSetup(map), 7L, journal(), "r", "w");

        String written = Files.readString(file);
        String direct = ReplayWriter.write(roundSetup(map), 7L, journal(), "r", "w");
        assertEquals(direct, written);
    }
}
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew :engine:test --tests "*.replay.ReplayWriterTest"`
Expected: FAIL to compile — `ReplayWriter` doesn't exist yet.

- [ ] **Step 3: Implement `ReplayWriter`**

Create `engine/src/main/java/io/github/unofficialret3/cssim/engine/replay/ReplayWriter.java`:

```java
package io.github.unofficialret3.cssim.engine.replay;

import io.github.unofficialret3.cssim.engine.core.AcceptedInput;
import io.github.unofficialret3.cssim.engine.core.Acknowledge;
import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.engine.core.Decision;
import io.github.unofficialret3.cssim.engine.core.Disposition;
import io.github.unofficialret3.cssim.engine.core.GameplanChoice;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.RoundSetup;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import io.github.unofficialret3.cssim.engine.map.Position;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Encodes a round-aware engine's replay data — {@link RoundSetup}, seed, and journal
 * — as JSON (roadmap I, P8c): shared content (map, weapon, role catalog, ai weights)
 * is referenced by id/revision, never re-embedded ("a hash alone cannot reconstruct a
 * replay... retain the original files", {@code batch.Scenario#fingerprint}'s own
 * governing principle, applied here too). Genuinely per-round data — players, role
 * and gameplan assignments, the journal itself — is fully embedded.
 */
public final class ReplayWriter {

    private static final int SCHEMA_VERSION = 1;

    private ReplayWriter() {
    }

    /**
     * Encodes a replay as JSON text.
     *
     * @param roundSetup          this round's construction input
     * @param seed                the match seed
     * @param journal             the committed decisions, in commit order (typically
     *                            {@code engine.journal()})
     * @param roleCatalogRevision the live {@code RoleCatalog} this round was built
     *                            against, for staleness detection on reload
     * @param aiWeightsRevision   the live {@code AiWeights} this round was built
     *                            against, for staleness detection on reload
     * @return the encoded replay
     * @throws NullPointerException if any argument, or any element of {@code
     *                              journal}, is null
     */
    public static String write(RoundSetup roundSetup, long seed, List<AcceptedInput> journal,
            String roleCatalogRevision, String aiWeightsRevision) {
        Objects.requireNonNull(roundSetup, "roundSetup");
        Objects.requireNonNull(journal, "journal");
        Objects.requireNonNull(roleCatalogRevision, "roleCatalogRevision");
        Objects.requireNonNull(aiWeightsRevision, "aiWeightsRevision");

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("schemaVersion", SCHEMA_VERSION);
        root.put("seed", seed);
        root.put("mapId", roundSetup.map().mapId().value());
        root.put("weaponId", roundSetup.weapon().id());
        root.put("roleCatalogRevision", roleCatalogRevision);
        root.put("aiWeightsRevision", aiWeightsRevision);
        root.put("players", players(roundSetup));
        root.put("roleAssignments", roleAssignments(roundSetup));
        root.put("gameplanZoneObjectives", zoneObjectives(roundSetup.gameplanZoneObjectives()));
        root.put("journal", journal(journal));
        return JsonWriter.write(root);
    }

    /**
     * Writes {@link #write(RoundSetup, long, List, String, String)}'s output to a file.
     *
     * @throws UncheckedIOException if the file cannot be written
     */
    public static void write(Path file, RoundSetup roundSetup, long seed, List<AcceptedInput> journal,
            String roleCatalogRevision, String aiWeightsRevision) {
        Objects.requireNonNull(file, "file");
        String json = write(roundSetup, seed, journal, roleCatalogRevision, aiWeightsRevision);
        try {
            Files.writeString(file, json);
        } catch (IOException error) {
            throw new UncheckedIOException("failed to write replay file: " + file, error);
        }
    }

    private static List<Object> players(RoundSetup roundSetup) {
        List<Object> result = new ArrayList<>();
        for (RoundSetup.PlayerSetup player : roundSetup.players()) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("id", player.id().value());
            entry.put("side", player.side().name());
            entry.put("spawnX", player.spawn().x());
            entry.put("spawnY", player.spawn().y());
            entry.put("attributes", attributes(player.attributes()));
            entry.put("disposition", disposition(player.disposition()));
            entry.put("designatedIgl", player.isDesignatedIgl());
            result.add(entry);
        }
        return result;
    }

    private static Map<String, Object> attributes(Attributes attributes) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("aim", attributes.aim());
        result.put("rifling", attributes.rifling());
        result.put("awping", attributes.awping());
        result.put("reaction", attributes.reaction());
        result.put("gameSense", attributes.gameSense());
        result.put("consistency", attributes.consistency());
        result.put("communication", attributes.communication());
        result.put("discipline", attributes.discipline());
        result.put("leadership", attributes.leadership());
        return result;
    }

    private static Map<String, Object> disposition(Disposition disposition) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("aggression", disposition.aggression());
        result.put("independence", disposition.independence());
        result.put("utilityFocus", disposition.utilityFocus());
        return result;
    }

    private static List<Object> roleAssignments(RoundSetup roundSetup) {
        List<Object> result = new ArrayList<>();
        for (RoundSetup.PlayerSetup player : roundSetup.players()) {
            var assignment = roundSetup.roleAssignments().get(player.id());
            if (assignment == null) {
                continue;
            }
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("playerId", player.id().value());
            entry.put("role", assignment.role().name());
            assignment.zone().ifPresent(zone -> entry.put("zone", zone.value()));
            result.add(entry);
        }
        return result;
    }

    private static List<Object> zoneObjectives(Map<PlayerId, ZoneId> objectives) {
        List<Object> result = new ArrayList<>();
        for (Map.Entry<PlayerId, ZoneId> entry : objectives.entrySet()) {
            Map<String, Object> encoded = new LinkedHashMap<>();
            encoded.put("playerId", entry.getKey().value());
            encoded.put("zone", entry.getValue().value());
            result.add(encoded);
        }
        return result;
    }

    private static List<Object> journal(List<AcceptedInput> journal) {
        List<Object> result = new ArrayList<>();
        for (AcceptedInput input : journal) {
            Objects.requireNonNull(input, "journal entry");
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("roundIndex", input.roundIndex());
            entry.put("side", input.side().name());
            entry.put("decision", decision(input.decision()));
            result.add(entry);
        }
        return result;
    }

    private static Map<String, Object> decision(Decision decision) {
        Map<String, Object> encoded = new LinkedHashMap<>();
        if (decision instanceof Acknowledge) {
            encoded.put("type", "Acknowledge");
        } else if (decision instanceof GameplanChoice choice) {
            encoded.put("type", "GameplanChoice");
            encoded.put("zoneObjectives", zoneObjectives(choice.zoneObjectives()));
        } else {
            throw new IllegalArgumentException("unsupported Decision type: " + decision.getClass());
        }
        return encoded;
    }
}
```

- [ ] **Step 4: Run the tests to verify they pass**

Run: `./gradlew :engine:test --tests "*.replay.ReplayWriterTest"`
Expected: PASS, all 4 tests.

- [ ] **Step 5: Run the full engine regression suite**

Run: `./gradlew :engine:test --rerun-tasks`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/replay/ReplayWriter.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/replay/ReplayWriterTest.java
git commit -m "$(cat <<'EOF'
Add ReplayWriter: RoundSetup+seed+journal to JSON (Block I P8c)

References map/weapon/role-catalog/ai-weights by id/revision only,
never re-embeds their content. Fully embeds per-round data (players,
role/gameplan assignments, the journal itself).

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

### Task 3: `engine.replay.ReplayLoader`

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/replay/ReplayLoader.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/replay/ReplayLoaderTest.java`

**Interfaces:**
- Consumes: `ReplayWriter.write(...)` (Task 2) as the round-trip source in its own tests.
- Produces: `ReplayLoader.LoadedReplay(RoundSetup, long, List<AcceptedInput>)` and `ReplayLoader.load(String/Path, GridMap, WeaponCatalog, RoleCatalog, AiWeights): LoadedReplay`. Task 4 consumes this directly.

- [ ] **Step 1: Write the failing tests**

Create `engine/src/test/java/io/github/unofficialret3/cssim/engine/replay/ReplayLoaderTest.java`:

```java
package io.github.unofficialret3.cssim.engine.replay;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.ai.Role;
import io.github.unofficialret3.cssim.engine.ai.RoleAssignment;
import io.github.unofficialret3.cssim.engine.ai.RoleCatalog;
import io.github.unofficialret3.cssim.engine.combat.WeaponCatalog;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.core.AcceptedInput;
import io.github.unofficialret3.cssim.engine.core.Acknowledge;
import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.engine.core.Disposition;
import io.github.unofficialret3.cssim.engine.core.GameplanChoice;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.RoundSetup;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.Position;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReplayLoaderTest {

    private static GridMap arena01() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static WeaponDefinition weapon() {
        return new WeaponDefinition("test_weapon", "Test Weapon", WeaponCategory.RIFLE,
                List.of(Side.T, Side.CT), 0, 30, 0.7, 0.97, 4.0, 600);
    }

    private static WeaponCatalog weaponCatalog() {
        return new WeaponCatalog("wcat-rev", List.of(weapon()));
    }

    private static RoleCatalog roleCatalog() {
        return new RoleCatalog("roles-rev", Map.of(
                "Anchor", new Role("Anchor", List.of()),
                "Support", new Role("Support", List.of())));
    }

    private static AiWeights aiWeights() {
        return new AiWeights("weights-rev", Map.of());
    }

    private static RoundSetup.PlayerSetup player(int id, Side side) {
        return new RoundSetup.PlayerSetup(new PlayerId(id), side, new Position(id * 10.0, 0),
                Attributes.AVERAGE, Disposition.NEUTRAL, false);
    }

    private static RoundSetup roundSetup(GridMap map) {
        List<RoundSetup.PlayerSetup> players = new ArrayList<>();
        for (int i = 1; i <= 5; i++) players.add(player(i, Side.T));
        for (int i = 6; i <= 10; i++) players.add(player(i, Side.CT));
        Map<PlayerId, RoleAssignment> roleAssignments = Map.of(
                new PlayerId(1), RoleAssignment.pinnedTo(new Role("Anchor", List.of()), new ZoneId("A_SITE")),
                new PlayerId(6), new RoleAssignment(new Role("Support", List.of()), Optional.empty()));
        Map<PlayerId, ZoneId> gameplanZoneObjectives = Map.of(new PlayerId(2), new ZoneId("MID"));
        return new RoundSetup(map, weapon(), players, roleAssignments, aiWeights(), gameplanZoneObjectives);
    }

    private static List<AcceptedInput> journal() {
        return List.of(
                new AcceptedInput(0, Side.T, new Acknowledge()),
                new AcceptedInput(0, Side.CT, new GameplanChoice(Map.of(new PlayerId(6), new ZoneId("MID")))));
    }

    @Test
    void roundTripsRoundSetupSeedAndJournal() {
        GridMap map = arena01();
        RoundSetup original = roundSetup(map);
        String json = ReplayWriter.write(original, 42L, journal(), "roles-rev", "weights-rev");

        ReplayLoader.LoadedReplay loaded = ReplayLoader.load(json, map, weaponCatalog(), roleCatalog(), aiWeights());

        assertEquals(42L, loaded.seed());
        assertEquals(original.players().size(), loaded.roundSetup().players().size());
        assertEquals(original.gameplanZoneObjectives(), loaded.roundSetup().gameplanZoneObjectives());
        assertEquals(journal(), loaded.journal());
    }

    @Test
    void roleAssignmentsRoundTripCorrectly() {
        GridMap map = arena01();
        String json = ReplayWriter.write(roundSetup(map), 1L, journal(), "roles-rev", "weights-rev");

        ReplayLoader.LoadedReplay loaded = ReplayLoader.load(json, map, weaponCatalog(), roleCatalog(), aiWeights());

        RoleAssignment anchorAssignment = loaded.roundSetup().roleAssignments().get(new PlayerId(1));
        assertEquals("Anchor", anchorAssignment.role().name());
        assertEquals(Optional.of(new ZoneId("A_SITE")), anchorAssignment.zone());
        RoleAssignment supportAssignment = loaded.roundSetup().roleAssignments().get(new PlayerId(6));
        assertEquals("Support", supportAssignment.role().name());
        assertEquals(Optional.empty(), supportAssignment.zone());
    }

    @Test
    void rejectsAnUnsupportedSchemaVersion() {
        GridMap map = arena01();
        String json = ReplayWriter.write(roundSetup(map), 1L, journal(), "roles-rev", "weights-rev")
                .replaceFirst("\"schemaVersion\":1", "\"schemaVersion\":2");

        assertThrows(IllegalArgumentException.class,
                () -> ReplayLoader.load(json, map, weaponCatalog(), roleCatalog(), aiWeights()));
    }

    @Test
    void rejectsAMismatchedMapId() {
        GridMap map = arena01();
        String json = ReplayWriter.write(roundSetup(map), 1L, journal(), "roles-rev", "weights-rev")
                .replaceFirst("\"mapId\":\"arena_01\"", "\"mapId\":\"some_other_map\"");

        assertThrows(IllegalArgumentException.class,
                () -> ReplayLoader.load(json, map, weaponCatalog(), roleCatalog(), aiWeights()));
    }

    @Test
    void rejectsAnUnresolvableWeaponId() {
        GridMap map = arena01();
        String json = ReplayWriter.write(roundSetup(map), 1L, journal(), "roles-rev", "weights-rev")
                .replaceFirst("\"weaponId\":\"test_weapon\"", "\"weaponId\":\"no_such_weapon\"");

        assertThrows(IllegalArgumentException.class,
                () -> ReplayLoader.load(json, map, weaponCatalog(), roleCatalog(), aiWeights()));
    }

    @Test
    void rejectsAMismatchedRoleCatalogRevision() {
        GridMap map = arena01();
        String json = ReplayWriter.write(roundSetup(map), 1L, journal(), "wrong-roles-rev", "weights-rev");

        assertThrows(IllegalArgumentException.class,
                () -> ReplayLoader.load(json, map, weaponCatalog(), roleCatalog(), aiWeights()));
    }

    @Test
    void rejectsAMismatchedAiWeightsRevision() {
        GridMap map = arena01();
        String json = ReplayWriter.write(roundSetup(map), 1L, journal(), "roles-rev", "wrong-weights-rev");

        assertThrows(IllegalArgumentException.class,
                () -> ReplayLoader.load(json, map, weaponCatalog(), roleCatalog(), aiWeights()));
    }

    @Test
    void rejectsAnUnknownDecisionType() {
        GridMap map = arena01();
        String json = ReplayWriter.write(roundSetup(map), 1L, journal(), "roles-rev", "weights-rev")
                .replaceFirst("\"type\":\"Acknowledge\"", "\"type\":\"SomethingElse\"");

        assertThrows(IllegalArgumentException.class,
                () -> ReplayLoader.load(json, map, weaponCatalog(), roleCatalog(), aiWeights()));
    }

    @Test
    void rejectsAnUnresolvableRoleName() {
        GridMap map = arena01();
        RoleCatalog missingAnchor = new RoleCatalog("roles-rev", Map.of("Support", new Role("Support", List.of())));
        String json = ReplayWriter.write(roundSetup(map), 1L, journal(), "roles-rev", "weights-rev");

        assertThrows(IllegalArgumentException.class,
                () -> ReplayLoader.load(json, map, weaponCatalog(), missingAnchor, aiWeights()));
    }
}
```

**Note before implementing**: confirm `RoleCatalog`'s exact role-lookup method name
by reading `engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/RoleCatalog.java`
directly first (`require(String name): Role`, per this plan's own grounding — verify
it before writing `ReplayLoader`'s implementation).

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew :engine:test --tests "*.replay.ReplayLoaderTest"`
Expected: FAIL to compile — `ReplayLoader` doesn't exist yet.

- [ ] **Step 3: Implement `ReplayLoader`**

Create `engine/src/main/java/io/github/unofficialret3/cssim/engine/replay/ReplayLoader.java`:

```java
package io.github.unofficialret3.cssim.engine.replay;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.ai.RoleAssignment;
import io.github.unofficialret3.cssim.engine.ai.RoleCatalog;
import io.github.unofficialret3.cssim.engine.combat.WeaponCatalog;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.core.AcceptedInput;
import io.github.unofficialret3.cssim.engine.core.Acknowledge;
import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.engine.core.Decision;
import io.github.unofficialret3.cssim.engine.core.Disposition;
import io.github.unofficialret3.cssim.engine.core.GameplanChoice;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.RoundSetup;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.data.JsonParser;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.Position;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Decodes a {@link ReplayWriter}-produced replay, resolving referenced content
 * against caller-supplied, already-loaded catalogs (roadmap I, P8c) — mirroring
 * {@code GameplanLoader}'s own caller-supplies-the-map dependency-injection style.
 */
public final class ReplayLoader {

    private static final int SCHEMA_VERSION = 1;

    private ReplayLoader() {
    }

    /**
     * A reconstructed replay, ready to drive a fresh round-aware {@code Engine}.
     *
     * @param roundSetup the reconstructed round input
     * @param seed       the match seed
     * @param journal    the committed decisions, in commit order
     */
    public record LoadedReplay(RoundSetup roundSetup, long seed, List<AcceptedInput> journal) {

        /**
         * Validates a loaded replay.
         *
         * @throws NullPointerException if {@code roundSetup} or {@code journal}, or
         *                              any element of {@code journal}, is null
         */
        public LoadedReplay {
            Objects.requireNonNull(roundSetup, "roundSetup");
            Objects.requireNonNull(journal, "journal");
            journal = List.copyOf(journal);
        }
    }

    /**
     * Decodes and reconstructs a replay.
     *
     * @param json      the replay JSON text
     * @param map       the map this replay must be for
     * @param weapons   the weapon catalog to resolve {@code weaponId} against
     * @param roles     the role catalog to resolve each role name against, and
     *                  whose {@code revision} must match the replay's recorded
     *                  {@code roleCatalogRevision}
     * @param aiWeights the ai weights whose {@code revision} must match the
     *                  replay's recorded {@code aiWeightsRevision}
     * @return the reconstructed setup, seed, and journal
     * @throws NullPointerException     if any argument is null
     * @throws IllegalArgumentException for malformed JSON, an unsupported {@code
     *                                  schemaVersion}, a {@code mapId} not matching
     *                                  {@code map.mapId()}, an unresolvable {@code
     *                                  weaponId} or role name, a {@code
     *                                  roleCatalogRevision}/{@code aiWeightsRevision}
     *                                  mismatch, or an unrecognized {@code Decision}
     *                                  type
     */
    public static LoadedReplay load(String json, GridMap map, WeaponCatalog weapons,
            RoleCatalog roles, AiWeights aiWeights) {
        Objects.requireNonNull(json, "json");
        Objects.requireNonNull(map, "map");
        Objects.requireNonNull(weapons, "weapons");
        Objects.requireNonNull(roles, "roles");
        Objects.requireNonNull(aiWeights, "aiWeights");

        Map<?, ?> root = object(JsonParser.parse(json), "root");
        if (integer(root, "schemaVersion") != SCHEMA_VERSION) {
            throw new IllegalArgumentException("unsupported replay schemaVersion; expected " + SCHEMA_VERSION);
        }
        MapId mapId = new MapId(string(root, "mapId"));
        if (!mapId.equals(map.mapId())) {
            throw new IllegalArgumentException("replay mapId " + mapId + " does not match loaded map " + map.mapId());
        }
        WeaponDefinition weapon = weapons.require(string(root, "weaponId"));
        String roleCatalogRevision = string(root, "roleCatalogRevision");
        if (!roleCatalogRevision.equals(roles.revision())) {
            throw new IllegalArgumentException("replay roleCatalogRevision " + roleCatalogRevision
                    + " does not match the supplied RoleCatalog's revision " + roles.revision());
        }
        String aiWeightsRevision = string(root, "aiWeightsRevision");
        if (!aiWeightsRevision.equals(aiWeights.revision())) {
            throw new IllegalArgumentException("replay aiWeightsRevision " + aiWeightsRevision
                    + " does not match the supplied AiWeights' revision " + aiWeights.revision());
        }
        long seed = (long) number(root, "seed");

        List<RoundSetup.PlayerSetup> players = players(array(root.get("players"), "players"));
        Map<PlayerId, RoleAssignment> roleAssignments =
                roleAssignments(array(root.get("roleAssignments"), "roleAssignments"), roles);
        Map<PlayerId, ZoneId> gameplanZoneObjectives =
                zoneObjectives(array(root.get("gameplanZoneObjectives"), "gameplanZoneObjectives"));
        List<AcceptedInput> journal = journal(array(root.get("journal"), "journal"));

        RoundSetup roundSetup = new RoundSetup(map, weapon, players, roleAssignments, aiWeights, gameplanZoneObjectives);
        return new LoadedReplay(roundSetup, seed, journal);
    }

    /**
     * Reads the file, then delegates to {@link #load(String, GridMap, WeaponCatalog,
     * RoleCatalog, AiWeights)}.
     *
     * @throws UncheckedIOException if the file cannot be read
     */
    public static LoadedReplay load(Path file, GridMap map, WeaponCatalog weapons,
            RoleCatalog roles, AiWeights aiWeights) {
        Objects.requireNonNull(file, "file");
        String json;
        try {
            json = Files.readString(file);
        } catch (IOException error) {
            throw new UncheckedIOException("failed to read replay file: " + file, error);
        }
        return load(json, map, weapons, roles, aiWeights);
    }

    private static List<RoundSetup.PlayerSetup> players(List<?> playersArray) {
        List<RoundSetup.PlayerSetup> result = new ArrayList<>();
        for (Object value : playersArray) {
            Map<?, ?> playerObject = object(value, "players[]");
            PlayerId id = new PlayerId((int) number(playerObject, "id"));
            Side side = side(string(playerObject, "side"));
            Position spawn = new Position(number(playerObject, "spawnX"), number(playerObject, "spawnY"));
            Attributes attributes = attributes(object(playerObject.get("attributes"), "players[].attributes"));
            Disposition disposition = disposition(object(playerObject.get("disposition"), "players[].disposition"));
            boolean designatedIgl = bool(playerObject, "designatedIgl");
            result.add(new RoundSetup.PlayerSetup(id, side, spawn, attributes, disposition, designatedIgl));
        }
        return result;
    }

    private static Attributes attributes(Map<?, ?> attributesObject) {
        return new Attributes(
                number(attributesObject, "aim"), number(attributesObject, "rifling"),
                number(attributesObject, "awping"), number(attributesObject, "reaction"),
                number(attributesObject, "gameSense"), number(attributesObject, "consistency"),
                number(attributesObject, "communication"), number(attributesObject, "discipline"),
                number(attributesObject, "leadership"));
    }

    private static Disposition disposition(Map<?, ?> dispositionObject) {
        return new Disposition(
                number(dispositionObject, "aggression"), number(dispositionObject, "independence"),
                number(dispositionObject, "utilityFocus"));
    }

    private static Map<PlayerId, RoleAssignment> roleAssignments(List<?> array, RoleCatalog roles) {
        Map<PlayerId, RoleAssignment> result = new LinkedHashMap<>();
        for (Object value : array) {
            Map<?, ?> entry = object(value, "roleAssignments[]");
            PlayerId playerId = new PlayerId((int) number(entry, "playerId"));
            var role = roles.require(string(entry, "role"));
            Optional<ZoneId> zone = entry.containsKey("zone")
                    ? Optional.of(new ZoneId(string(entry, "zone")))
                    : Optional.empty();
            result.put(playerId, new RoleAssignment(role, zone));
        }
        return result;
    }

    private static Map<PlayerId, ZoneId> zoneObjectives(List<?> array) {
        Map<PlayerId, ZoneId> result = new LinkedHashMap<>();
        for (Object value : array) {
            Map<?, ?> entry = object(value, "zoneObjectives[]");
            result.put(new PlayerId((int) number(entry, "playerId")), new ZoneId(string(entry, "zone")));
        }
        return result;
    }

    private static List<AcceptedInput> journal(List<?> array) {
        List<AcceptedInput> result = new ArrayList<>();
        for (Object value : array) {
            Map<?, ?> entry = object(value, "journal[]");
            int roundIndex = (int) number(entry, "roundIndex");
            Side side = side(string(entry, "side"));
            Decision decision = decision(object(entry.get("decision"), "journal[].decision"));
            result.add(new AcceptedInput(roundIndex, side, decision));
        }
        return result;
    }

    private static Decision decision(Map<?, ?> decisionObject) {
        String type = string(decisionObject, "type");
        return switch (type) {
            case "Acknowledge" -> new Acknowledge();
            case "GameplanChoice" -> new GameplanChoice(
                    zoneObjectives(array(decisionObject.get("zoneObjectives"), "decision.zoneObjectives")));
            default -> throw new IllegalArgumentException("unknown Decision type: " + type);
        };
    }

    private static Side side(String value) {
        try {
            return Side.valueOf(value);
        } catch (IllegalArgumentException notFound) {
            throw new IllegalArgumentException("unknown side: " + value);
        }
    }

    private static Map<?, ?> object(Object value, String field) {
        if (!(value instanceof Map<?, ?> map)) {
            throw new IllegalArgumentException(field + " must be an object");
        }
        return map;
    }

    private static List<?> array(Object value, String field) {
        if (!(value instanceof List<?> list)) {
            throw new IllegalArgumentException(field + " must be an array");
        }
        return list;
    }

    private static String string(Map<?, ?> map, String field) {
        if (!(map.get(field) instanceof String text)) {
            throw new IllegalArgumentException(field + " must be a string");
        }
        return text;
    }

    private static double number(Map<?, ?> map, String field) {
        if (!(map.get(field) instanceof Double value) || !Double.isFinite(value)) {
            throw new IllegalArgumentException(field + " must be a finite number");
        }
        return value;
    }

    private static int integer(Map<?, ?> map, String field) {
        double value = number(map, field);
        if (value != Math.rint(value)) {
            throw new IllegalArgumentException(field + " must be an integer");
        }
        return (int) value;
    }

    private static boolean bool(Map<?, ?> map, String field) {
        if (!(map.get(field) instanceof Boolean value)) {
            throw new IllegalArgumentException(field + " must be a boolean");
        }
        return value;
    }
}
```

- [ ] **Step 4: Run the tests to verify they pass**

Run: `./gradlew :engine:test --tests "*.replay.ReplayLoaderTest"`
Expected: PASS, all 9 tests.

- [ ] **Step 5: Run the full engine regression suite**

Run: `./gradlew :engine:test --rerun-tasks`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/replay/ReplayLoader.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/replay/ReplayLoaderTest.java
git commit -m "$(cat <<'EOF'
Add ReplayLoader: JSON back to RoundSetup+seed+journal (Block I P8c)

Resolves referenced content (map/weapon/roles/ai-weights) against
caller-supplied, already-loaded catalogs. Rejects an unsupported
schemaVersion, a mismatched mapId, an unresolvable weaponId/role
name, a roleCatalogRevision/aiWeightsRevision mismatch, or an
unrecognized Decision type - never silently falls back.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

### Task 4: End-to-end replay round-trip test

**Files:**
- Test: create `engine/src/test/java/io/github/unofficialret3/cssim/engine/replay/ReplayRoundTripTest.java`

**Interfaces:**
- Consumes: `ReplayWriter`/`ReplayLoader` (Tasks 2-3), `Engine`/`GameplanChoice`/`Acknowledge` (existing, P8b), the real `data/` catalogs via `GridMapLoader`/`WeaponCatalogLoader`/`RoleCatalogLoader`/`AiWeightsLoader` (all existing).
- Produces: nothing for a later task — this is the plan's final proof.

- [ ] **Step 1: Write the failing test**

Create `engine/src/test/java/io/github/unofficialret3/cssim/engine/replay/ReplayRoundTripTest.java`:

```java
package io.github.unofficialret3.cssim.engine.replay;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.ai.AiWeightsLoader;
import io.github.unofficialret3.cssim.engine.ai.RoleCatalog;
import io.github.unofficialret3.cssim.engine.ai.RoleCatalogLoader;
import io.github.unofficialret3.cssim.engine.combat.WeaponCatalog;
import io.github.unofficialret3.cssim.engine.combat.WeaponCatalogLoader;
import io.github.unofficialret3.cssim.engine.core.AcceptedInput;
import io.github.unofficialret3.cssim.engine.core.Acknowledge;
import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.engine.core.Disposition;
import io.github.unofficialret3.cssim.engine.core.Engine;
import io.github.unofficialret3.cssim.engine.core.GameplanChoice;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.RoundSetup;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.Position;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReplayRoundTripTest {

    private static Path dataDir() {
        return Path.of(System.getProperty("cssim.dataDir"));
    }

    private static GridMap arena01() {
        return GridMapLoader.load(dataDir().resolve("maps/arena_01.json"));
    }

    private static WeaponCatalog weapons() {
        return WeaponCatalogLoader.load(dataDir().resolve("weapons.json"));
    }

    private static RoleCatalog roles() {
        return RoleCatalogLoader.load(dataDir().resolve("roles.json"));
    }

    private static AiWeights aiWeights() {
        return AiWeightsLoader.load(dataDir().resolve("ai_weights.json"));
    }

    private static RoundSetup.PlayerSetup player(int id, Side side, GridMap map, String spawnZone, int index) {
        var cells = map.walkableCellsInZone(new ZoneId(spawnZone));
        Position spawn = map.cellCenter(cells.get(index % cells.size()));
        return new RoundSetup.PlayerSetup(new PlayerId(id), side, spawn, Attributes.AVERAGE, Disposition.NEUTRAL, false);
    }

    private static RoundSetup roundSetup(GridMap map) {
        List<RoundSetup.PlayerSetup> players = new ArrayList<>();
        for (int i = 1; i <= 5; i++) players.add(player(i, Side.T, map, "T_SPAWN", i - 1));
        for (int i = 6; i <= 10; i++) players.add(player(i, Side.CT, map, "CT_SPAWN", i - 6));
        return new RoundSetup(map, weapons().weapons().get(0), players, Map.of(), aiWeights(), Map.of());
    }

    @Test
    void aPersistedAndReloadedReplayReproducesTheIdenticalEventHash(@TempDir Path dir) {
        GridMap map = arena01();
        RoundSetup setup = roundSetup(map);
        long seed = 12345L;

        // Live run through the real barrier, mixing both Decision types.
        Engine live = new Engine(setup, seed);
        live.submit(new io.github.unofficialret3.cssim.engine.core.Acknowledge());
        live.advanceToNextDecisionPoint();
        Map<PlayerId, ZoneId> ctChoice = Map.of(new PlayerId(6), new ZoneId("MID"));
        live.submit(Side.T, new Acknowledge());
        live.submit(Side.CT, new GameplanChoice(ctChoice));
        while (!live.isFinished()) {
            live.advanceOneTick();
        }
        String liveHash = live.state().eventStream().contentHash();
        List<AcceptedInput> liveJournal = live.journal();

        // Persist to a real file.
        Path replayFile = dir.resolve("replay.json");
        ReplayWriter.write(replayFile, setup, seed, liveJournal, roles().revision(), aiWeights().revision());

        // Reload against freshly, independently loaded catalogs (not the same in-memory
        // objects the live round used) - proving the round-trip goes through content
        // identifiers, not object identity.
        ReplayLoader.LoadedReplay loaded = ReplayLoader.load(replayFile, arena01(), weapons(), roles(), aiWeights());

        // Replay the loaded journal through a fresh Engine.
        Engine replay = new Engine(loaded.roundSetup(), loaded.seed());
        replay.submit(new io.github.unofficialret3.cssim.engine.core.Acknowledge());
        replay.advanceToNextDecisionPoint();
        for (AcceptedInput input : loaded.journal()) {
            replay.submit(input.side(), input.decision());
        }
        while (!replay.isFinished()) {
            replay.advanceOneTick();
        }
        String replayHash = replay.state().eventStream().contentHash();

        assertEquals(liveHash, replayHash);
    }
}
```

**A note on this test's data-file assumptions**: it assumes `data/weapons.json`
has at least one weapon entry (`weapons().weapons().get(0)`) and that
`data/ai_weights.json`/`data/roles.json` both exist and load successfully —
these are the same real data files every other `dataDir`-based test in this
project already depends on (confirmed present during this plan's own
grounding). If any of these assumptions turn out wrong when you run this,
that's a genuine finding to report, not something to route around silently.

- [ ] **Step 2: Run the test to verify it fails**

Run: `./gradlew :engine:test --tests "*.replay.ReplayRoundTripTest"`
Expected: PASS immediately if Tasks 1-3 are correctly implemented (this
task adds no new production code, only a test) — but run it anyway to
confirm the whole pipeline genuinely works end-to-end; a failure here
means something in Tasks 1-3, despite passing their own unit tests, doesn't
actually compose correctly at the integration level.

- [ ] **Step 3: Run the full project regression suite**

Run: `./gradlew build`
Expected: PASS across all modules.

- [ ] **Step 4: Commit**

```bash
git add engine/src/test/java/io/github/unofficialret3/cssim/engine/replay/ReplayRoundTripTest.java
git commit -m "$(cat <<'EOF'
Prove replay persistence end-to-end: live run vs. disk-reloaded replay (Block I P8c)

Writes a live round's RoundSetup+seed+journal to a real file, reloads
it against freshly and independently loaded map/weapon/role/ai-weights
catalogs (not the same in-memory objects), replays it through a fresh
Engine, and confirms the event hash matches the live run exactly -
the actual end-to-end proof this whole slice exists to deliver.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Self-Review Notes

- **Spec coverage:** §2 (`JsonWriter`) → Task 1. §3 (schema) → reflected in
  Task 2/3's exact field names, cross-checked identical on both sides. §4
  (`ReplayWriter`) → Task 2. §5 (`ReplayLoader`) → Task 3. §6 (testing
  plan, items 1-3) → Task 1's `JsonWriterTest`, Tasks 2-3's own test files,
  and Task 4's `ReplayRoundTripTest` respectively.
- **Placeholder scan:** no TBD/TODO; every task's production code given in
  full. Task 3 flags one item (confirming `RoleCatalog`'s exact
  role-lookup method name) as worth a final direct-source check before
  implementing — not a placeholder, a grounded-but-not-triple-checked
  detail flagged honestly, matching this project's established practice.
- **Type consistency:** the JSON field names (`mapId`, `weaponId`,
  `roleCatalogRevision`, `aiWeightsRevision`, `players`, `roleAssignments`,
  `gameplanZoneObjectives`, `journal`, plus each nested object's own field
  names) are identical between `ReplayWriter` (Task 2) and `ReplayLoader`
  (Task 3) — verified by writing both against the same schema (spec §3)
  rather than independently. `ReplayLoader.LoadedReplay`'s exact shape
  matches what Task 4's test destructures (`roundSetup()`/`seed()`/`journal()`).
