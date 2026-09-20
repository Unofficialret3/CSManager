# Block I P8c: Replay persistence — design

## 0. Scope

Third of four ordered sub-slices decomposing IGL-prework.md §10: P8a
catalog discovery (done) → P8b typed decision content + barrier wiring
(done) → **P8c: persist a completed round's replay to disk and reload
it** → P8d the actual viewer pause/decision UI.

Today, "replay" only exists in-memory: `Engine.journal()` returns the
exact `List<AcceptedInput>` committed through the barrier, and one
existing test (`RoundTickOwnershipTest.liveRunAndJournalReplayProduceTheSameEventHash`)
already proves that resubmitting a journal against a *freshly constructed,
in-memory* `Engine` (same `RoundSetup` object, same seed) reproduces an
identical `EventStream.contentHash()`. Nothing persists any of this to
disk. Grounding confirmed two real gaps this slice must fill from
scratch, unlike P8a/P8b (which only ever consumed existing readers):

- **No JSON writer exists anywhere reusable.** `engine.data.JsonParser`
  only reads. The only two writers in the whole repo
  (`tools.mapeditor.MapDocumentIo`, `batch.EventExport`) are bespoke,
  hand-rolled `StringBuilder` encoders tied to their own one-off schemas —
  neither reusable.
- **`RoundSetup` has no JSON round-trip.** Every construction of it today
  is pure Java. Its sub-pieces (map, weapon, roles, ai weights) already
  have JSON *loaders* (`GridMapLoader`, `WeaponCatalogLoader`,
  `RoleCatalogLoader`, `AiWeightsLoader`) this slice reuses directly — but
  assembling those into a persisted "replay setup" is new.

**Out of scope for this slice** (deferred to P8d or beyond):

- Any UI. Entirely headless, proven via tests.
- IGL-prework §10's "enough identity to reject stale UI callbacks after
  restart" and §3.2's "decision-point ID... in the response contract."
  Grounding confirmed these are about a *live* UI rejecting a callback
  that arrives after the decision point has already moved on — a concern
  that only becomes actionable once a UI with callbacks exists (P8d). A
  headless replay-persistence slice has no callbacks to reject. What §3.2
  *does* require and this slice *does* implement: "record a compatible
  engine/rules version and reject unavailable or mismatched content" — via
  `schemaVersion` + per-catalog revision checks (§3below).
- Re-embedding full map/weapon/role/ai-weights *content* in the replay
  file. `batch.Scenario.fingerprint()`'s own Javadoc already states the
  governing principle this slice follows: "a hash alone cannot reconstruct
  a replay... retain the original files and code revision as well." The
  replay file references content by id/revision; the loader's caller
  supplies the actual, independently-loaded catalogs (mirroring
  `GameplanLoader`'s own `GridMap`/`Predicate<String> roleExists`
  dependency-injection style exactly).

## 1. Key grounding facts

- **`AcceptedInput(int roundIndex, Side side, Decision decision)`**
  (`engine.core`) is exactly what the journal already carries — no new
  identity fields needed for this slice's own scope (see §0's deferral).
- **`RoundSetup(GridMap map, WeaponDefinition weapon, List<PlayerSetup>
  players, Map<PlayerId, RoleAssignment> roleAssignments, AiWeights
  aiWeights, Map<PlayerId, ZoneId> gameplanZoneObjectives)`** — everything
  a replay must reconstruct. `PlayerSetup(PlayerId id, Side side, Position
  spawn, Attributes attributes, Disposition disposition, boolean
  isDesignatedIgl)` carries genuinely per-round data (not shared-catalog
  content) — this must be fully embedded in the replay file, not
  referenced.
- **`RoleAssignment(Role role, Optional<ZoneId> zone)`** wraps a full
  `Role` (name + rules) — far too much to re-embed. `RoleCatalog.require(String):
  Role` (`engine.ai.RoleCatalog`, already exists) is the exact resolver a
  loader needs; the replay file only needs the role's **name**, plus the
  catalog's own `revision` field for staleness detection.
- **`AiWeights(String revision, Map<String, Map<String, Double>>
  weightsByAction)`** — same pattern: reference by `revision`, reject a
  mismatch against the caller-supplied live `AiWeights`, never re-embed
  the full weight table.
- **`WeaponCatalog(String revision, List<WeaponDefinition> weapons)` +
  `WeaponCatalog.require(String id): WeaponDefinition`** — same pattern,
  referenced by `WeaponDefinition.id()`.
- **The established local versioning convention**, confirmed across
  `GameplanLoader`/`RoleCatalogLoader`/`AiWeightsLoader`/`WeaponCatalogLoader`:
  an integer `schemaVersion` gates format compatibility (loader throws on
  any value other than the one it supports); a separate, independent
  `revision` string is content identity. This slice's replay format
  follows the identical convention, not a new one.
- **Package boundary**: `engine.core` already legitimately imports
  `engine.ai` and `engine.combat` (confirmed directly —
  `StandardRound.java` imports `engine.ai.TacticalAi` and
  `engine.combat.WeaponDefinition`); the only forbidden edge anywhere in
  `engine` is `engine.core` → `engine.tactics`. This slice's new package,
  `engine.replay`, needs `engine.core`/`engine.map`/`engine.ai`/
  `engine.combat`/`engine.data` — none of that crosses the forbidden
  boundary, so it can live as its own top-level package (mirroring
  `engine.igl`'s own precedent from P5) without any dependency-direction
  risk.
- **The exact reusable verification technique**:
  `RoundTickOwnershipTest.liveRunAndJournalReplayProduceTheSameEventHash`
  (`engine/src/test/java/.../core/RoundTickOwnershipTest.java:89-112`) —
  runs a live round to completion, captures `contentHash()` +
  `engine.journal()`, builds a **fresh** `Engine` from the same in-memory
  `RoundSetup`+seed, replays each `AcceptedInput` via `replay.submit(side,
  decision)`, and asserts hash equality. This slice's own round-trip test
  extends exactly this pattern, inserting a real disk write+read between
  "live run" and "replay" instead of reusing the in-memory objects
  directly.

## 2. `engine.data.JsonWriter` — the missing generic encoder

```java
package io.github.unofficialret3.cssim.engine.data;

/**
 * Dependency-free JSON encoding, the write-side counterpart to {@link JsonParser}
 * (roadmap I, P8c) — accepts exactly the value shapes {@link JsonParser#parse}
 * produces ({@link java.util.Map}, {@link java.util.List}, {@link String}, {@link
 * Double}/{@link Integer}/{@link Long}, {@link Boolean}, {@code null}), so a
 * round-trip through both is lossless for anything {@link JsonParser} can read back.
 * {@link java.util.Map} keys are written in iteration order — callers needing
 * deterministic output (roadmap 1.1) pass a {@link java.util.LinkedHashMap}, never a
 * {@code HashMap}, the same rule every other decision-relevant collection in this
 * project already follows.
 */
public final class JsonWriter {
    private JsonWriter() { }

    /**
     * Encodes a value as JSON text.
     *
     * @param value a {@link java.util.Map}\<String, ?\>, {@link java.util.List}\<?\>,
     *              {@link String}, {@link Number}, {@link Boolean}, or {@code null};
     *              nested structures follow the same rules recursively
     * @return the encoded JSON text
     * @throws IllegalArgumentException if {@code value} (or anything nested inside
     *                                  it) is not one of the supported shapes, if a
     *                                  {@link java.util.Map} has a non-{@link
     *                                  String} key, or if a {@link Double} is
     *                                  non-finite (JSON has no representation for
     *                                  NaN/Infinity)
     */
    public static String write(Object value) { ... }
}
```

Implementation: a single recursive `StringBuilder`-based encoder (objects,
arrays, strings with the standard JSON escapes, numbers, booleans, `null`)
— the mechanical mirror of `JsonParser`'s own recursive-descent reader,
matching its exact supported-value-shape contract so anything
`JsonParser.parse` produces can be handed straight back to `JsonWriter.write`
and re-parsed losslessly.

## 3. Replay file schema (`schemaVersion: 1`)

```json
{
  "schemaVersion": 1,
  "seed": 42,
  "mapId": "arena_01",
  "weaponId": "test_weapon",
  "roleCatalogRevision": "f6-v1",
  "aiWeightsRevision": "f2-v1",
  "players": [
    {"id": 1, "side": "T", "spawnX": 32.0, "spawnY": 32.0,
     "attributes": {"aim": 50, "rifling": 50, "awping": 50, "reaction": 50,
                    "gameSense": 50, "consistency": 50, "communication": 50,
                    "discipline": 50, "leadership": 50},
     "disposition": {"aggression": 0.0, "independence": 0.0, "utilityFocus": 0.0},
     "designatedIgl": false}
  ],
  "roleAssignments": [
    {"playerId": 1, "role": "Anchor", "zone": "A_SITE"}
  ],
  "gameplanZoneObjectives": [
    {"playerId": 1, "zone": "MID"}
  ],
  "journal": [
    {"roundIndex": 0, "side": "T", "decision": {"type": "Acknowledge"}},
    {"roundIndex": 0, "side": "CT", "decision": {"type": "GameplanChoice",
     "zoneObjectives": [{"playerId": 6, "zone": "MID"}]}}
  ]
}
```

`roleAssignments`/`gameplanZoneObjectives` entries omit players who have no
entry (matches both types' own established "need not cover every player"
contract — no null-padding). A `GameplanChoice`'s `zoneObjectives` array
may likewise be empty or partial, per P8b's own established full-replace
semantics — the loader doesn't second-guess it, only reconstructs exactly
what was recorded.

## 4. `engine.replay.ReplayWriter`

```java
public final class ReplayWriter {
    private ReplayWriter() { }

    /** Encodes a completed (or in-progress) round-aware engine's replay data as
     *  JSON text — the map/weapon/role-catalog/ai-weights are referenced by
     *  id/revision, never re-embedded (roadmap I, P8c/§0: "retain the original
     *  files"). */
    public static String write(RoundSetup roundSetup, long seed, List<AcceptedInput> journal,
            String roleCatalogRevision, String aiWeightsRevision) { ... }

    /** Writes {@link #write(RoundSetup, long, List, String, String)}'s output to a file. */
    public static void write(Path file, RoundSetup roundSetup, long seed,
            List<AcceptedInput> journal, String roleCatalogRevision, String aiWeightsRevision) { ... }
}
```

`roleCatalogRevision`/`aiWeightsRevision` are caller-supplied (from the
live `RoleCatalog`/`AiWeights` the round was actually built with) rather
than re-derived, mirroring how `Scenario.fingerprint()` already takes its
inputs as given data rather than reaching into a shared catalog itself.

## 5. `engine.replay.ReplayLoader`

```java
public final class ReplayLoader {
    private ReplayLoader() { }

    /** A reconstructed replay, ready to drive a fresh round-aware {@link Engine}:
     *  {@code new Engine(loaded.roundSetup(), loaded.seed())}, then replay {@code
     *  loaded.journal()} via {@code submit(side, decision)} in order. */
    public record LoadedReplay(RoundSetup roundSetup, long seed, List<AcceptedInput> journal) { ... }

    /**
     * Decodes and reconstructs a replay, resolving referenced content against the
     * caller-supplied, already-loaded catalogs.
     *
     * @param json    the replay JSON text
     * @param map     the map this replay must be for — validated by id, not
     *                reloaded internally, matching {@link GameplanLoader}'s own
     *                caller-supplies-the-map convention
     * @param weapons the weapon catalog to resolve {@code weaponId} against
     * @param roles   the role catalog to resolve each role name against, and whose
     *                {@code revision} must match the replay's recorded {@code
     *                roleCatalogRevision}
     * @param aiWeights the ai weights whose {@code revision} must match the
     *                  replay's recorded {@code aiWeightsRevision}
     * @return the reconstructed setup, seed, and journal
     * @throws NullPointerException     if any argument is null
     * @throws IllegalArgumentException for malformed JSON, an unsupported {@code
     *                                  schemaVersion}, a {@code mapId} not matching
     *                                  {@code map.mapId()}, an unresolvable {@code
     *                                  weaponId}/role name, or a {@code
     *                                  roleCatalogRevision}/{@code aiWeightsRevision}
     *                                  mismatch against the supplied catalogs
     *                                  ("reject unavailable or mismatched content",
     *                                  roadmap I §3.2)
     */
    public static LoadedReplay load(String json, GridMap map, WeaponCatalog weapons,
            RoleCatalog roles, AiWeights aiWeights) { ... }

    /** Reads the file, then delegates to {@link #load(String, GridMap, WeaponCatalog,
     *  RoleCatalog, AiWeights)}. */
    public static LoadedReplay load(Path file, GridMap map, WeaponCatalog weapons,
            RoleCatalog roles, AiWeights aiWeights) { ... }
}
```

Decision decoding: `{"type": "Acknowledge"}` → `new Acknowledge()`;
`{"type": "GameplanChoice", "zoneObjectives": [...]}` → `new
GameplanChoice(Map<PlayerId, ZoneId>)`. An unknown `type` value is a hard
error — `Decision`'s sealed `permits` clause is exhaustive by design, and a
loader silently ignoring a decision type it doesn't recognize would
silently corrupt the replayed round, exactly the kind of failure this
project's loaders (`GameplanLoader` et al.) never permit.

## 6. Testing plan

1. **`JsonWriterTest`**: every supported shape (nested map/list/string/
   number/boolean/null) round-trips losslessly through `JsonWriter.write`
   then `JsonParser.parse`; rejects a non-`String` map key; rejects
   `Double.NaN`/`Double.POSITIVE_INFINITY`.
2. **`ReplayWriterTest`/`ReplayLoaderTest`**: a hand-built `RoundSetup` +
   journal (mixing `Acknowledge` and `GameplanChoice`, partial and full
   coverage) round-trips through `write` then `load`, producing a
   `LoadedReplay` whose `roundSetup`/`seed`/`journal` are content-equal to
   the originals. Mismatched `mapId`, unresolvable `weaponId`/role name,
   and mismatched `roleCatalogRevision`/`aiWeightsRevision` each throw
   `IllegalArgumentException`, not a silent fallback.
3. **`ReplayRoundTripTest`** (the real end-to-end proof, extending
   `RoundTickOwnershipTest`'s established technique): run a round-aware
   `Engine` to completion with a mix of `Acknowledge`/`GameplanChoice`
   decisions, capture its `EventStream.contentHash()`; write its
   `RoundSetup`+seed+journal to a real temp file via `ReplayWriter`; load
   it back via `ReplayLoader` (against freshly, independently loaded
   `GridMap`/`WeaponCatalog`/`RoleCatalog`/`AiWeights` — not the same
   in-memory objects the live round used, proving the round-trip
   genuinely goes through content identifiers, not object identity);
   build a fresh `Engine` from the loaded `RoundSetup`+seed, replay the
   loaded journal through `submit(side, decision)`; assert the two event
   hashes match exactly.

## 7. Self-review

- **Placeholder scan**: no TBD/TODO; every type's shape and the exact
  schema given in full.
- **Internal consistency**: the schema (§3) names exactly the fields
  `ReplayWriter`/`ReplayLoader` (§4-5) read and write; no field appears in
  one without the other.
- **Scope check**: two new packages/files worth of genuinely new
  infrastructure (`JsonWriter`; `ReplayWriter`/`ReplayLoader`/
  `LoadedReplay`), reusing every existing loader (`GridMapLoader`,
  `WeaponCatalogLoader`, `RoleCatalogLoader`, `AiWeightsLoader`) and the
  existing hash-comparison test technique unchanged. No existing file
  modified. No UI, no `batch`/`viewer` file touched.
- **Ambiguity check**: the "reference by id/revision, don't re-embed
  content" principle is applied uniformly to map/weapon/roles/ai-weights;
  only genuinely per-round data (players, role/gameplan assignments, the
  journal itself) is embedded — no inconsistency between which categories
  get which treatment.
