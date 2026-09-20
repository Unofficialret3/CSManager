# Block I P8a: Gameplan catalog discovery — design

## 0. Scope

The first of four ordered sub-slices decomposing IGL-prework.md §10 ("I8 —
Viewer override and replay"), per user decision: P8a catalog discovery →
P8b typed Decision/Controller wired through the existing P2 barrier →
P8c replay persistence → P8d the actual viewer pause/decision UI. Each
sub-slice gets its own spec/plan/SDD cycle and is independently reviewable.

P8a builds the one piece nothing today provides: given a map and a side,
enumerate every `GameplanDefinition` available for it. §10 calls these
"compatible tactic cards" — before any UI or decision content can exist,
something has to answer "which cards are there to show." Today
`GameplanLoader` only loads one named file at a time; there is no directory
scan, no map/side index, and (confirmed via repo-wide grep during
grounding) zero production or test code anywhere that enumerates more than
one `GameplanDefinition` at once.

**Out of scope for this slice** (deferred to later P8 sub-slices):

- Wiring the catalog into `Scenario`, `TeamPlanEvaluator`, or any
  production caller. This slice produces a proven, tested, but not-yet-
  reachable mechanism — the same pattern P6 and P7 both shipped.
- Any change to `GameplanLoader`, `GameplanDefinition`, or any other
  existing `engine.tactics` type. This is a purely additive new class.
- Reorganizing `data/tactics/`'s existing flat layout. The two existing
  files (`measured-default-t.json`, `mid-push-t.json`, both `arena_01`/T)
  stay exactly where they are, untouched — `batch/src/test/.../
  ScenarioGameplanRecommendationTest.java` already resolves one of them by
  exact filename, and reorganizing into per-map subdirectories would break
  that path for no benefit this slice needs.

## 1. Key grounding facts (verified directly against source before writing
this spec)

- `GameplanLoader.load(Path path, GridMap map, Predicate<String> roleExists)`
  and its `load(String json, ...)` overload
  (`engine/src/main/java/.../engine/tactics/GameplanLoader.java`) fully
  validate one file at a time: schema version, exact `mapId` match against
  the supplied `map`, `side`, tags, exactly five slots, zone
  existence/reachability from that side's spawn, role existence via the
  supplied predicate, utility-kind support. A mismatched `mapId` throws
  `IllegalArgumentException` with the same exception type as every other
  validation failure — there is no way to distinguish "this file is for a
  different map" from "this file is broken" by catching the exception
  alone. This is why P8a does its own lightweight pre-check (§2) rather
  than relying on `GameplanLoader`'s own exception to filter by map.

- `GameplanDefinition` (`engine/src/main/java/.../engine/tactics/
  GameplanDefinition.java`) is an immutable record: `(String id, String
  revision, MapId mapId, Side side, String displayName, Set<TacticArchetype>
  tags, List<GameplanSlot> slots)`. Its own compact constructor already
  validates non-blank `id`/`revision`/`displayName`, exactly five slots, and
  the mutually-exclusive `SLOW_TEMPO`/`FAST_TEMPO` tag pair — nothing new
  needed here.

- `RoleCatalogLoader.load(Path)`/`load(String)`
  (`engine/src/main/java/.../engine/ai/RoleCatalogLoader.java`) produces a
  `RoleCatalog` whose role-existence check is what `GameplanLoader`'s
  `roleExists` predicate is built from in every existing caller — this
  slice's tests construct the predicate the same way existing
  `GameplanLoader`/`GameplanBehaviorComparisonTest`-style tests already do.

- `JsonParser.parse(String text): Object`
  (`engine/src/main/java/.../engine/data/JsonParser.java`) is the shared,
  dependency-free, public JSON decoder both `GameplanLoader` and
  `RoleCatalogLoader` already use. It returns a `Map<?,?>` (insertion-order
  preserving) for a JSON object. This slice reuses it directly rather than
  duplicating any parsing logic — the new pre-check (§2) is a thin,
  independent read of exactly two fields (`mapId`, `side`) from the already-
  parsed root map, written fresh in `GameplanCatalog` rather than by
  modifying or exposing any of `GameplanLoader`'s existing private helpers.

- **Determinism-critical fact discovered during P8 grounding**:
  `engine.igl.TeamPlanEvaluator.recommend(..., List<GameplanDefinition>
  candidates, ..., Rng rng)` consumes exactly one RNG draw per candidate,
  *in list order* — noise is added per-candidate while iterating the list
  the caller supplies. `TeamPlanEvaluator` is not wired to this catalog yet
  (that's P8b), but the catalog this slice builds is the type that will
  eventually feed that list. Per CLAUDE.md's determinism contract ("same
  seed ⇒ byte-identical result, on Windows and on Mac"), directory-listing
  order (`Files.list`/`DirectoryStream`) is explicitly **not** a guaranteed-
  stable order across platforms or filesystems. The catalog's returned list
  must therefore be explicitly, deterministically sorted — never raw
  filesystem enumeration order — so this slice's own contract already holds
  the guarantee P8b will depend on, rather than deferring a determinism bug
  to be discovered later.

## 2. `GameplanCatalog`

New file: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/GameplanCatalog.java`.

```java
public final class GameplanCatalog {
    private GameplanCatalog() { }

    public static List<GameplanDefinition> load(
            Path directory, GridMap map, Side side, Predicate<String> roleExists) {
        // 1. List *.json files directly inside `directory` (non-recursive).
        // 2. For each, read the file, parse with JsonParser.parse, and peek
        //    its "mapId"/"side" fields (tolerating a missing/malformed field
        //    by treating that file as non-matching, not as an error — a
        //    directory may legitimately contain non-gameplan JSON someday,
        //    though today it never does; full malformed-content errors are
        //    only raised for files that DO match map+side and are handed to
        //    GameplanLoader for real validation).
        // 3. Files whose mapId doesn't equal map.mapId(), or whose side
        //    doesn't equal the requested side, are silently skipped — this
        //    is the normal, expected case for most files in a shared
        //    directory, not an error condition.
        // 4. Files that match are loaded via GameplanLoader.load(path, map,
        //    roleExists) for full validation. A genuine validation failure
        //    here (bad role, unreachable zone, malformed JSON in a file
        //    that DID claim to be for this map/side) propagates as
        //    IllegalArgumentException, uncaught — a broken file for the
        //    catalog actually being requested is a real authoring error,
        //    not something to skip silently.
        // 5. Returns the matching definitions sorted by `id` (String's
        //    natural ordering) — deterministic regardless of filesystem
        //    enumeration order, satisfying the determinism requirement in
        //    §1.
    }
}
```

Full implementation (given to the implementer verbatim in the plan):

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

Note on the peek/validate split: `matchesMapAndSide` deliberately never
throws for a malformed or non-matching file — every failure path there
returns `false` (not a match), so a directory containing stray or
unrelated JSON is safe to scan. The only place this class throws is (a)
`Files.newDirectoryStream`/`Files.readString` I/O failures, which are
infrastructure problems, not authoring errors, and (b) `GameplanLoader.load`
itself, for a file that already passed the map/side peek and therefore
claims to belong to this exact catalog request.

## 3. Test fixture: one CT-side `arena_01` gameplan

Both existing `data/tactics/*.json` files are T-side. Catalog side-
filtering needs a genuine CT-side fixture to test against; rather than
using only synthetic in-memory JSON strings (which would prove the peek
logic but not exercise a real file on disk), this slice adds one small,
realistic CT-side gameplan.

New file: `data/tactics/ct-default-hold.json`:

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

Zone names (`A_SITE`, `B_SITE`, `MID`) and role names (`Anchor`, `Support`,
`Lurker`) mirror the existing two T-side fixtures exactly, so it validates
against the same `arena_01` map and the same real role catalog
(`data/roles.json`) those fixtures already use in existing tests.

This file is additive only — nothing existing reads `data/tactics/`
directory-wide today (confirmed via grep during grounding), so adding a
third file cannot affect any existing test's behavior.

## 4. Testing plan

1. **Map/side matching**: given a temp directory containing the CT fixture
   above plus copies of both existing T-side fixtures, `load(dir, arena01,
   Side.T, roleExists)` returns exactly the two T-side definitions (by
   `id`); `load(dir, arena01, Side.CT, roleExists)` returns exactly the one
   CT-side definition.
2. **Sorted, deterministic order**: given three fixtures whose filenames
   sort differently than their `id` fields, the returned list is sorted by
   `id`, not by filename or directory-listing order.
3. **Empty directory / no matches**: an empty temp directory, or one
   containing only non-matching files (wrong map, wrong side), returns an
   empty list without throwing.
4. **Non-matching file types tolerated**: a temp directory containing a
   `.json` file that isn't a JSON object at all (e.g. a bare JSON array or
   string), or one missing `mapId`/`side` entirely, is silently skipped —
   not an error.
5. **Malformed-but-matching file still throws**: a temp directory
   containing a file whose `mapId`/`side` match the request but whose
   `slots` are invalid (e.g. an unknown role) throws `IllegalArgumentException`
   when that file is encountered — proving the peek/validate split doesn't
   accidentally swallow real authoring errors.
6. **Wrong-map file skipped, not errored**: a file with a different, valid
   `mapId` (e.g. a hand-authored fixture claiming `"mapId": "other_map"`) is
   silently skipped even though it would otherwise be a well-formed
   gameplan — proving map mismatch alone never throws.
7. **Real data integration**: `load(Path.of(dataDir, "tactics"), arena01,
   Side.T, roleExists)` against the actual `data/tactics/` directory
   returns exactly `measured-default-t` and `mid-push-t` (by `id`, sorted);
   `load(..., Side.CT, ...)` returns exactly `ct-default-hold`.

## 5. Self-review

- **Placeholder scan**: no TBD/TODO; the implementation given above is
  complete and concrete.
- **Internal consistency**: `matchesMapAndSide`'s every failure path
  returns `false`, never throws — verified by re-reading the method twice
  during spec-writing; the only throw sites are I/O failures and the
  delegated `GameplanLoader.load` call.
- **Scope check**: exactly one new file (`GameplanCatalog.java`), one new
  test file, one new data fixture. No existing file is modified. Single,
  bounded mechanism.
- **Ambiguity check**: the map/side/malformed-file matrix (matches Testing
  plan items 3-6) covers every combination the peek logic branches on —
  nothing is left for an implementer to guess about which failures are
  errors versus silent skips.
