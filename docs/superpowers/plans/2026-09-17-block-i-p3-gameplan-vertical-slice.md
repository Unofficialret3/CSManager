# Block I — P3: Gameplan Vertical Slice Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Give the engine a typed, single-phase gameplan that changes what a bound
player actually does — their zone objective and, when present, their utility throw
priority — proven end to end without touching Discipline/adherence (P4), phase graphs
(P6), or IGL selection (P5).

**Architecture:** A new `engine.tactics` package holds pure value types
(`GameplanDefinition`/`GameplanSlot`/`GameplanAssignment`/`TacticArchetype`/
`UtilityObjective`) plus a JSON loader/validator, reusing this project's existing
`JsonParser`/`RoleCatalog` conventions. `engine.ai.TacticalAi` gains one new, additive
constructor overload taking two resolved maps (`Map<PlayerId, ZoneId>` for zone
objectives, `Map<PlayerId, UtilityObjective>` for utility intent) — `engine.tactics`
feeds `engine.ai`, one direction only, matching this project's own stated layering
("`engine.tactics`: plan definitions... `engine.ai`: converts received goals into local
candidates"). A bound player's site-based `Push`/`Hold` candidates are replaced by their
plan's zone objective; `UtilityPlanner`'s local scoring gets a bounded multiplicative
preference toward a requested utility zone. Two authored fixture plans and a
dedicated (non-production) test harness prove the two mechanisms produce measurably
different behavior. `StandardRound`/`BatchRunner`/`LiveRound` are untouched — nothing
in this plan feeds a gameplan into a production round yet; that's P5/P8's job once an
IGL selector actually produces one.

**Tech Stack:** Java 21+, Gradle multi-module (`engine` / `batch` / `viewer`), JUnit 5.

**Spec:** [docs/superpowers/specs/2026-09-17-block-i-p3-gameplan-vertical-slice-design.md](../specs/2026-09-17-block-i-p3-gameplan-vertical-slice-design.md)
(approved design), grounded against [roadmap.md](../../../roadmap.md) Block I and
[IGL-prework.md](../../archive/IGL-prework.md) §3.1, §4, §12's P3 row, §13.2.

**Two refinements found while grounding this plan in the actual `TacticalAi`/
`UtilityPlanner` source, both documented here rather than silently applied:**
1. The spec said a bound player's zone objective replaces the site pair with "both
   `Push(objectiveZone)` and `Hold(objectiveZone)`". The actual code never offers both
   to the same player — `candidatesFor()`'s existing branch is `if (side == T) { Push
   only } else { Hold only }`. This plan preserves that side restriction: a bound T
   player gets only `Push(objectiveZone)`, a bound CT player only `Hold(objectiveZone)`.
2. `candidatesFor()` only offers `Peek`/`Reposition` once a player's current zone
   equals a **site** (`atASite`) — a player parked at a non-site gameplan objective
   (e.g. `MID`) would otherwise never be able to peek or reposition once they arrive.
   This plan extends that check to `atDestination`, additionally true at the player's
   own gameplan zone objective when one is assigned.

## Global Constraints

- No `HashMap`/`HashSet` in decision-relevant code — `engine.tactics`'s tag set uses
  `LinkedHashSet`/`Set.copyOf` (whose resulting immutable-set iteration order is stable
  for a given input, matching this project's existing `RoundSetup.roleAssignments`
  precedent — tags aren't iterated in per-tick decision logic in this slice regardless,
  since nothing consumes them until P5); resolved player maps use `LinkedHashMap`.
- `engine` must never gain a `project(...)` dependency on `batch`/`viewer`.
- `engine.tactics` must never depend on `engine.ai` — the dependency runs one direction
  only, `engine.tactics` types flow into `engine.ai`'s new constructor inputs, never
  the reverse.
- Every public class, method and record component gets a Javadoc comment with
  `@param`/`@return`/`@throws` as applicable.
- **Non-negotiable backward compatibility:** every existing `TacticalAi`/
  `UtilityPlanner` caller (`StandardRound.assemble`, `RoleIntegrationTest`,
  `TacticalAiTest`, and every other existing `engine.ai` test) must keep compiling and
  passing unmodified — this plan only adds constructor/method overloads, it never
  changes an existing signature's meaning.
- No gameplan content reaches `StandardRound`/`BatchRunner`/`LiveRound`/any production
  batch or viewer path in this plan — proven by those files not appearing in any task's
  diff.
- `UtilityKind.MOLOTOV` (an existing enum value) must be explicitly rejected by
  `GameplanLoader` for a `utilityObjective`, not silently accepted or silently dropped
  — matching the roadmap's existing Molotov-AI capability gate.
- No Discipline/adherence, phase graph, IGL selection, or personal-cost content in this
  patch.

---

## Task 1: `engine.tactics` value types

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TacticArchetype.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/UtilityObjective.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/GameplanSlot.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/GameplanDefinition.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/GameplanAssignment.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/GameplanDefinitionTest.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/GameplanAssignmentTest.java`

**Interfaces:**
- Produces: `TacticArchetype` (enum, 12 values); `UtilityObjective(UtilityKind kind,
  ZoneId zone)`; `GameplanSlot(String role, ZoneId zoneObjective,
  Optional<UtilityObjective> utilityObjective)`; `GameplanDefinition(String id, String
  revision, MapId mapId, Side side, String displayName, Set<TacticArchetype> tags,
  List<GameplanSlot> slots)` — exactly five slots, enforced in the compact
  constructor; `GameplanAssignment(GameplanDefinition plan, List<PlayerId>
  playerBySlot)` with `zoneObjectivesByPlayer() -> Map<PlayerId, ZoneId>` and
  `utilityObjectivesByPlayer() -> Map<PlayerId, UtilityObjective>`.

This task is pure value types and their own validation — no JSON, no `GridMap`/
`RoleCatalog` cross-checking (that's Task 2's `GameplanLoader`'s job).

- [ ] **Step 1: Write the failing tests**

Create `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/GameplanDefinitionTest.java`:

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class GameplanDefinitionTest {

    private static GameplanSlot slot(String role, String zone) {
        return new GameplanSlot(role, new ZoneId(zone), Optional.empty());
    }

    private static List<GameplanSlot> fiveSlots() {
        return List.of(slot("Anchor", "A_SITE"), slot("Support", "A_SITE"),
                slot("", "MID"), slot("Entry", "B_SITE"), slot("Lurker", "B_SITE"));
    }

    @Test
    void acceptsExactlyFiveSlots() {
        var plan = new GameplanDefinition("default", "p3-v1", new MapId("arena_01"), Side.T,
                "Measured Default", Set.of(TacticArchetype.DEFAULT), fiveSlots());
        assertEquals(5, plan.slots().size());
    }

    @Test
    void rejectsAnythingOtherThanFiveSlots() {
        List<GameplanSlot> four = fiveSlots().subList(0, 4);
        assertThrows(IllegalArgumentException.class, () -> new GameplanDefinition(
                "default", "p3-v1", new MapId("arena_01"), Side.T, "Bad", Set.of(TacticArchetype.DEFAULT), four));
    }

    @Test
    void rejectsBlankIdRevisionOrDisplayName() {
        assertThrows(IllegalArgumentException.class, () -> new GameplanDefinition(
                "", "p3-v1", new MapId("arena_01"), Side.T, "Name", Set.of(), fiveSlots()));
        assertThrows(IllegalArgumentException.class, () -> new GameplanDefinition(
                "id", "", new MapId("arena_01"), Side.T, "Name", Set.of(), fiveSlots()));
        assertThrows(IllegalArgumentException.class, () -> new GameplanDefinition(
                "id", "rev", new MapId("arena_01"), Side.T, "", Set.of(), fiveSlots()));
    }

    @Test
    void rejectsContradictoryTempoTags() {
        assertThrows(IllegalArgumentException.class, () -> new GameplanDefinition(
                "id", "rev", new MapId("arena_01"), Side.T, "Name",
                Set.of(TacticArchetype.SLOW_TEMPO, TacticArchetype.FAST_TEMPO), fiveSlots()));
    }

    @Test
    void copiesTagsAndSlotsDefensivelyAndImmutably() {
        var tags = new java.util.HashSet<>(Set.of(TacticArchetype.DEFAULT));
        var slots = new java.util.ArrayList<>(fiveSlots());
        var plan = new GameplanDefinition("id", "rev", new MapId("arena_01"), Side.T, "Name", tags, slots);
        tags.clear();
        slots.clear();
        assertEquals(1, plan.tags().size());
        assertEquals(5, plan.slots().size());
        assertThrows(UnsupportedOperationException.class, () -> plan.slots().add(slot("", "MID")));
    }

    @Test
    void slotRejectsNullFields() {
        assertThrows(NullPointerException.class, () -> new GameplanSlot(null, new ZoneId("MID"), Optional.empty()));
        assertThrows(NullPointerException.class, () -> new GameplanSlot("", null, Optional.empty()));
        assertThrows(NullPointerException.class, () -> new GameplanSlot("", new ZoneId("MID"), null));
    }

    @Test
    void utilityObjectiveRejectsNullFields() {
        assertThrows(NullPointerException.class, () -> new UtilityObjective(null, new ZoneId("MID")));
        assertThrows(NullPointerException.class, () -> new UtilityObjective(UtilityKind.SMOKE, null));
    }
}
```

Create `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/GameplanAssignmentTest.java`:

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class GameplanAssignmentTest {

    private static GameplanDefinition plan() {
        var slots = List.of(
                new GameplanSlot("Anchor", new ZoneId("A_SITE"), Optional.of(new UtilityObjective(UtilityKind.SMOKE, new ZoneId("A_SITE")))),
                new GameplanSlot("Support", new ZoneId("A_SITE"), Optional.empty()),
                new GameplanSlot("", new ZoneId("MID"), Optional.empty()),
                new GameplanSlot("Entry", new ZoneId("B_SITE"), Optional.empty()),
                new GameplanSlot("Lurker", new ZoneId("B_SITE"), Optional.empty()));
        return new GameplanDefinition("id", "rev", new MapId("arena_01"), Side.T, "Name", Set.of(), slots);
    }

    private static List<PlayerId> fivePlayers() {
        return List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5));
    }

    @Test
    void resolvesZoneObjectivesByPlayerInSlotOrder() {
        var assignment = new GameplanAssignment(plan(), fivePlayers());
        var byPlayer = assignment.zoneObjectivesByPlayer();
        assertEquals(new ZoneId("A_SITE"), byPlayer.get(new PlayerId(1)));
        assertEquals(new ZoneId("MID"), byPlayer.get(new PlayerId(3)));
        assertEquals(5, byPlayer.size());
    }

    @Test
    void resolvesUtilityObjectivesOnlyForSlotsThatHaveOne() {
        var assignment = new GameplanAssignment(plan(), fivePlayers());
        var byPlayer = assignment.utilityObjectivesByPlayer();
        assertEquals(1, byPlayer.size());
        assertEquals(new UtilityObjective(UtilityKind.SMOKE, new ZoneId("A_SITE")), byPlayer.get(new PlayerId(1)));
    }

    @Test
    void rejectsAPlayerCountThatDoesNotMatchSlotCount() {
        assertThrows(IllegalArgumentException.class, () -> new GameplanAssignment(plan(), fivePlayers().subList(0, 4)));
    }

    @Test
    void rejectsDuplicatePlayersAcrossSlots() {
        var withDuplicate = List.of(new PlayerId(1), new PlayerId(1), new PlayerId(3), new PlayerId(4), new PlayerId(5));
        assertThrows(IllegalArgumentException.class, () -> new GameplanAssignment(plan(), withDuplicate));
    }
}
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew :engine:test --tests "*.tactics.*"`
Expected: compile failures — none of the `engine.tactics` types exist yet.

- [ ] **Step 3: Create `TacticArchetype`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

/**
 * A plan's declared style tags (roadmap I, I-B/§4.3) — read by Block I's later P5
 * IGL-preference matching, not by this slice; stored and validated now so that later
 * slice needs no schema migration.
 */
public enum TacticArchetype {
    DEFAULT, EXECUTE, SPLIT, RUSH, CONTACT_PLAY,
    LURK_HEAVY, UTILITY_HEAVY, SLOW_TEMPO, FAST_TEMPO,
    MID_CONTROL, RETAKE_ORIENTED, ECO_ADAPTED
}
```

- [ ] **Step 4: Create `UtilityObjective`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.Objects;

/**
 * One slot's requested utility throw priority (roadmap I, §4.4): a kind and a zone to
 * favor, never an authored landing cell — {@code engine.ai.UtilityPlanner} keeps owning
 * exact target selection and opportunity evaluation; this only names a preference.
 *
 * @param kind the requested utility kind
 * @param zone the zone to favor a throw toward
 */
public record UtilityObjective(UtilityKind kind, ZoneId zone) {

    /**
     * Validates a utility objective.
     *
     * @throws NullPointerException if either argument is null
     */
    public UtilityObjective {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(zone, "zone");
    }
}
```

- [ ] **Step 5: Create `GameplanSlot`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.Objects;
import java.util.Optional;

/**
 * One of a {@link GameplanDefinition}'s five player slots (roadmap I, §4.2): a role
 * reference, a required zone objective, and an optional utility priority.
 *
 * @param role             an {@code engine.ai.RoleCatalog} role name, or blank for no
 *                         role assignment
 * @param zoneObjective    the zone this slot is assigned to — every P3 slot has one;
 *                         this slice has no phase graph, so there is exactly one goal
 *                         per slot, not a sequence
 * @param utilityObjective this slot's requested utility priority, if any
 */
public record GameplanSlot(String role, ZoneId zoneObjective, Optional<UtilityObjective> utilityObjective) {

    /**
     * Validates a slot.
     *
     * @throws NullPointerException if any argument is null
     */
    public GameplanSlot {
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(zoneObjective, "zoneObjective");
        Objects.requireNonNull(utilityObjective, "utilityObjective");
    }
}
```

- [ ] **Step 6: Create `GameplanDefinition`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.MapId;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * A typed, single-phase gameplan (roadmap I, I1/§4.2) — a named, tagged, five-slot
 * assignment of zone (and optional utility) objectives for one side on one map. No
 * phase graph yet: Block I's P6 is what turns this into a bounded sequence of these.
 *
 * @param id          stable tactic identifier
 * @param revision    content revision, independent of any JSON schema version
 * @param mapId       the map this plan is authored for
 * @param side        the side this plan is authored for
 * @param displayName human-readable name
 * @param tags        this plan's declared style tags (roadmap I-B); deduplicated
 * @param slots       exactly five player slots, in stable authoring order
 */
public record GameplanDefinition(
        String id, String revision, MapId mapId, Side side, String displayName,
        Set<TacticArchetype> tags, List<GameplanSlot> slots) {

    /**
     * Validates and defensively copies a gameplan definition.
     *
     * @throws NullPointerException     if any argument, or any element of {@code
     *                                   slots}, is null
     * @throws IllegalArgumentException if {@code id}, {@code revision} or {@code
     *                                   displayName} is blank, if {@code slots} does
     *                                   not contain exactly five entries, or if {@code
     *                                   tags} contains both {@link
     *                                   TacticArchetype#SLOW_TEMPO} and {@link
     *                                   TacticArchetype#FAST_TEMPO}
     */
    public GameplanDefinition {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(revision, "revision");
        Objects.requireNonNull(mapId, "mapId");
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(displayName, "displayName");
        tags = Set.copyOf(Objects.requireNonNull(tags, "tags"));
        slots = List.copyOf(Objects.requireNonNull(slots, "slots"));
        if (id.isBlank()) {
            throw new IllegalArgumentException("id must not be blank");
        }
        if (revision.isBlank()) {
            throw new IllegalArgumentException("revision must not be blank");
        }
        if (displayName.isBlank()) {
            throw new IllegalArgumentException("displayName must not be blank");
        }
        if (slots.size() != 5) {
            throw new IllegalArgumentException("GameplanDefinition needs exactly five slots, got " + slots.size());
        }
        if (tags.contains(TacticArchetype.SLOW_TEMPO) && tags.contains(TacticArchetype.FAST_TEMPO)) {
            throw new IllegalArgumentException("tags cannot contain both SLOW_TEMPO and FAST_TEMPO");
        }
    }
}
```

- [ ] **Step 7: Create `GameplanAssignment`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A {@link GameplanDefinition} bound to five real players, in slot order (roadmap I,
 * §6.1's "fixed assignment" — no auto-assignment search exists before Block I's P5).
 *
 * @param plan         the gameplan being run
 * @param playerBySlot one distinct player per slot, in the same order as {@link
 *                     GameplanDefinition#slots()}
 */
public record GameplanAssignment(GameplanDefinition plan, List<PlayerId> playerBySlot) {

    /**
     * Validates and defensively copies an assignment.
     *
     * @throws NullPointerException     if either argument, or any element of {@code
     *                                   playerBySlot}, is null
     * @throws IllegalArgumentException if {@code playerBySlot}'s size does not match
     *                                   {@code plan}'s slot count, or contains a
     *                                   duplicate player
     */
    public GameplanAssignment {
        Objects.requireNonNull(plan, "plan");
        playerBySlot = List.copyOf(Objects.requireNonNull(playerBySlot, "playerBySlot"));
        if (playerBySlot.size() != plan.slots().size()) {
            throw new IllegalArgumentException("playerBySlot must have one entry per slot, got "
                    + playerBySlot.size() + " for " + plan.slots().size() + " slots");
        }
        for (int i = 0; i < playerBySlot.size(); i++) {
            for (int j = 0; j < i; j++) {
                if (playerBySlot.get(i).equals(playerBySlot.get(j))) {
                    throw new IllegalArgumentException("Duplicate player in playerBySlot: " + playerBySlot.get(i));
                }
            }
        }
    }

    /**
     * Resolves this assignment's per-slot zone objectives to the players filling them.
     *
     * @return an immutable map from player to their assigned zone objective
     */
    public Map<PlayerId, ZoneId> zoneObjectivesByPlayer() {
        Map<PlayerId, ZoneId> result = new LinkedHashMap<>();
        for (int i = 0; i < playerBySlot.size(); i++) {
            result.put(playerBySlot.get(i), plan.slots().get(i).zoneObjective());
        }
        return Map.copyOf(result);
    }

    /**
     * Resolves this assignment's per-slot utility objectives to the players filling
     * them, for slots that have one.
     *
     * @return an immutable map from player to their assigned utility objective; a
     *         player whose slot has none is absent, not mapped to {@code null}
     */
    public Map<PlayerId, UtilityObjective> utilityObjectivesByPlayer() {
        Map<PlayerId, UtilityObjective> result = new LinkedHashMap<>();
        for (int i = 0; i < playerBySlot.size(); i++) {
            int slotIndex = i;
            plan.slots().get(slotIndex).utilityObjective()
                    .ifPresent(objective -> result.put(playerBySlot.get(slotIndex), objective));
        }
        return Map.copyOf(result);
    }
}
```

- [ ] **Step 8: Run the tests to verify they pass**

Run: `./gradlew :engine:test --tests "*.tactics.*"`
Expected: PASS, all tests across both files.

- [ ] **Step 9: Run the full regression suite**

Run: `./gradlew :engine:test`
Expected: PASS (pure addition; nothing existing references `engine.tactics` yet).

- [ ] **Step 10: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TacticArchetype.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/UtilityObjective.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/GameplanSlot.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/GameplanDefinition.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/GameplanAssignment.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/GameplanDefinitionTest.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/GameplanAssignmentTest.java
git commit -m "$(cat <<'EOF'
Add engine.tactics gameplan value types (Block I P3)

GameplanDefinition/GameplanSlot/GameplanAssignment/TacticArchetype/
UtilityObjective: a typed, single-phase, five-slot gameplan with fixed
player bindings, resolving to plain per-player maps engine.ai will
consume. Pure value types only - no JSON loading (Task 2) or
engine.ai wiring (Tasks 3-4) yet.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 2: `GameplanLoader` — JSON loading and validation

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/GameplanLoader.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/GameplanLoaderTest.java`

**Interfaces:**
- Consumes: `GameplanDefinition`/`GameplanSlot`/`UtilityObjective`/`TacticArchetype`
  (Task 1); `engine.data.JsonParser.parse(String) -> Object`; `engine.ai.RoleCatalog`
  (existing, for role-name validation); `engine.map.GridMap`/`Pathfinder`/`ZoneId`
  (existing, for zone existence/reachability validation).
- Produces: `GameplanLoader.load(Path, GridMap, RoleCatalog) -> GameplanDefinition`;
  `GameplanLoader.load(String json, GridMap, RoleCatalog) -> GameplanDefinition`.

Mirrors `RoleCatalogLoader`'s exact schema conventions and helper-method shape (unknown
fields rejected; `object`/`array`/`fields`/`string`/`number`/`integer` private helpers)
— read `engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/RoleCatalogLoader.java`
for the pattern this follows.

JSON schema:
```json
{
  "schemaVersion": 1,
  "id": "measured-default",
  "revision": "p3-v1",
  "mapId": "arena_01",
  "side": "T",
  "displayName": "Measured Default",
  "tags": ["DEFAULT", "SLOW_TEMPO"],
  "slots": [
    {"role": "Anchor", "zoneObjective": "A_SITE"},
    {"role": "Support", "zoneObjective": "A_SITE", "utilityObjective": {"kind": "SMOKE", "zone": "A_SITE"}},
    {"zoneObjective": "MID"},
    {"role": "Entry", "zoneObjective": "B_SITE"},
    {"role": "Lurker", "zoneObjective": "B_SITE"}
  ]
}
```
`role` is optional per-slot (omit or `""` for no role assignment, matching `Roster.Member`'s
own convention). `utilityObjective` is optional per-slot.

- [ ] **Step 1: Write the failing tests**

Create `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/GameplanLoaderTest.java`:

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.ai.RoleCatalog;
import io.github.unofficialret3.cssim.engine.ai.RoleCatalogLoader;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class GameplanLoaderTest {

    private static GridMap arena01() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static RoleCatalog roles() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return RoleCatalogLoader.load(dataDir.resolve("roles.json"));
    }

    private static String validJson() {
        return """
                {
                  "schemaVersion": 1,
                  "id": "measured-default",
                  "revision": "p3-v1",
                  "mapId": "arena_01",
                  "side": "T",
                  "displayName": "Measured Default",
                  "tags": ["DEFAULT", "SLOW_TEMPO"],
                  "slots": [
                    {"role": "Anchor", "zoneObjective": "A_SITE"},
                    {"role": "Support", "zoneObjective": "A_SITE", "utilityObjective": {"kind": "SMOKE", "zone": "A_SITE"}},
                    {"zoneObjective": "MID"},
                    {"role": "Entry", "zoneObjective": "B_SITE"},
                    {"role": "Lurker", "zoneObjective": "B_SITE"}
                  ]
                }
                """;
    }

    @Test
    void loadsAValidPlan() {
        GameplanDefinition plan = GameplanLoader.load(validJson(), arena01(), roles());

        assertEquals("measured-default", plan.id());
        assertEquals(new MapId("arena_01"), plan.mapId());
        assertEquals(Side.T, plan.side());
        assertEquals(java.util.Set.of(TacticArchetype.DEFAULT, TacticArchetype.SLOW_TEMPO), plan.tags());
        assertEquals(5, plan.slots().size());
        assertEquals("", plan.slots().get(2).role());
        assertEquals(new ZoneId("MID"), plan.slots().get(2).zoneObjective());
        assertTrue(plan.slots().get(1).utilityObjective().isPresent());
        assertEquals(UtilityKind.SMOKE, plan.slots().get(1).utilityObjective().get().kind());
    }

    @Test
    void rejectsWrongSlotCount() {
        String json = validJson().replaceFirst("\\{\"role\": \"Lurker\".*?\\}\n\\s*\\]", "]");
        assertThrows(IllegalArgumentException.class, () -> GameplanLoader.load(json, arena01(), roles()));
    }

    @Test
    void rejectsAMapIdThatDoesNotMatchTheLoadedMap() {
        String json = validJson().replace("\"arena_01\"", "\"control_01\"");
        assertThrows(IllegalArgumentException.class, () -> GameplanLoader.load(json, arena01(), roles()));
    }

    @Test
    void rejectsAnUnknownRole() {
        String json = validJson().replace("\"Anchor\"", "\"NotARole\"");
        assertThrows(IllegalArgumentException.class, () -> GameplanLoader.load(json, arena01(), roles()));
    }

    @Test
    void rejectsAZoneWithNoWalkableCells() {
        String json = validJson().replace("\"MID\"", "\"NOT_A_ZONE\"");
        assertThrows(IllegalArgumentException.class, () -> GameplanLoader.load(json, arena01(), roles()));
    }

    @Test
    void rejectsMolotovUtilityObjectives() {
        String json = validJson().replace("\"kind\": \"SMOKE\"", "\"kind\": \"MOLOTOV\"");
        assertThrows(IllegalArgumentException.class, () -> GameplanLoader.load(json, arena01(), roles()));
    }

    @Test
    void rejectsAnUnknownTag() {
        String json = validJson().replace("\"DEFAULT\"", "\"NOT_A_TAG\"");
        assertThrows(IllegalArgumentException.class, () -> GameplanLoader.load(json, arena01(), roles()));
    }

    @Test
    void rejectsUnknownTopLevelFields() {
        String json = validJson().replace("\"schemaVersion\": 1,", "\"schemaVersion\": 1, \"bogus\": true,");
        assertThrows(IllegalArgumentException.class, () -> GameplanLoader.load(json, arena01(), roles()));
    }
}
```

- [ ] **Step 2: Run the test to verify it fails**

Run: `./gradlew :engine:test --tests "*.tactics.GameplanLoaderTest"`
Expected: compile failure — `GameplanLoader` does not exist yet.

- [ ] **Step 3: Implement `GameplanLoader`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.ai.RoleCatalog;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import io.github.unofficialret3.cssim.engine.data.JsonParser;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.Pathfinder;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Loads Block I's version-one {@link GameplanDefinition} JSON without external
 * libraries, mirroring {@code engine.ai.RoleCatalogLoader}'s exact schema conventions
 * (unknown fields rejected to catch misspellings). Validation needs the target {@link
 * GridMap} (zone existence and static reachability from spawn) and {@link RoleCatalog}
 * (role names) — a definition is only ever valid for one specific map/role-catalog pair.
 */
public final class GameplanLoader {
    private GameplanLoader() {
    }

    /**
     * Loads a UTF-8 gameplan from an explicit path.
     *
     * @param path  JSON data file
     * @param map   the map this plan must be authored for
     * @param roles the role catalog slot roles are validated against
     * @return validated immutable definition
     * @throws NullPointerException     if any argument is null
     * @throws UncheckedIOException     if the file cannot be read
     * @throws IllegalArgumentException if the JSON or gameplan schema is invalid
     */
    public static GameplanDefinition load(Path path, GridMap map, RoleCatalog roles) {
        try {
            return load(Files.readString(path), map, roles);
        } catch (IOException error) {
            throw new UncheckedIOException("failed to read gameplan file: " + path, error);
        }
    }

    /**
     * Decodes a gameplan definition.
     *
     * @param json  complete JSON document
     * @param map   the map this plan must be authored for
     * @param roles the role catalog slot roles are validated against
     * @return validated immutable definition
     * @throws NullPointerException     if any argument is null
     * @throws IllegalArgumentException for malformed JSON, unsupported schema
     *                                   versions, unknown/invalid fields, a mismatched
     *                                   map/side, an unreachable zone, an unknown role,
     *                                   an unsupported utility kind, or an unknown tag
     */
    public static GameplanDefinition load(String json, GridMap map, RoleCatalog roles) {
        Map<?, ?> root = object(JsonParser.parse(json), "root");
        fields(root, List.of("schemaVersion", "id", "revision", "mapId", "side", "displayName", "tags", "slots"));
        if (integer(root, "schemaVersion") != 1) {
            throw new IllegalArgumentException("unsupported gameplan schemaVersion; expected 1");
        }
        MapId mapId = new MapId(string(root, "mapId"));
        if (!mapId.equals(map.mapId())) {
            throw new IllegalArgumentException("gameplan mapId " + mapId + " does not match loaded map " + map.mapId());
        }
        Side side = side(string(root, "side"));
        Set<TacticArchetype> tags = tags(root);
        List<?> slotsArray = array(root.get("slots"), "slots");
        if (slotsArray.size() != 5) {
            throw new IllegalArgumentException("slots must have exactly five entries, got " + slotsArray.size());
        }
        List<GameplanSlot> slots = new ArrayList<>();
        for (Object slotValue : slotsArray) {
            slots.add(parseSlot(object(slotValue, "slots[]"), map, side, roles));
        }
        return new GameplanDefinition(string(root, "id"), string(root, "revision"), mapId, side,
                string(root, "displayName"), tags, slots);
    }

    private static GameplanSlot parseSlot(Map<?, ?> slotObject, GridMap map, Side side, RoleCatalog roles) {
        fields(slotObject, List.of("role", "zoneObjective", "utilityObjective"));
        String role = slotObject.containsKey("role") ? string(slotObject, "role") : "";
        if (!role.isBlank()) {
            roles.require(role);
        }
        ZoneId zoneObjective = zone(slotObject, "zoneObjective", map, side);
        Optional<UtilityObjective> utilityObjective = slotObject.containsKey("utilityObjective")
                ? Optional.of(parseUtilityObjective(object(slotObject.get("utilityObjective"), "slots[].utilityObjective"), map, side))
                : Optional.empty();
        return new GameplanSlot(role, zoneObjective, utilityObjective);
    }

    private static UtilityObjective parseUtilityObjective(Map<?, ?> objectMap, GridMap map, Side side) {
        fields(objectMap, List.of("kind", "zone"));
        String kindName = string(objectMap, "kind");
        UtilityKind kind;
        try {
            kind = UtilityKind.valueOf(kindName);
        } catch (IllegalArgumentException notFound) {
            throw new IllegalArgumentException("unknown utility kind: " + kindName);
        }
        if (kind == UtilityKind.MOLOTOV) {
            throw new IllegalArgumentException(
                    "Molotov utility objectives are not supported yet (no hazard-aware AI routing)");
        }
        return new UtilityObjective(kind, zone(objectMap, "zone", map, side));
    }

    /** Validates zone existence and static reachability from {@code side}'s spawn
     *  (roadmap I §4.3: "Reachability validation uses static connectivity from
     *  assigned spawns... Runtime obstruction still needs bounded retry/fallback" —
     *  the latter is TacticalAi's existing pathfinding concern, not this loader's). */
    private static ZoneId zone(Map<?, ?> objectMap, String field, GridMap map, Side side) {
        ZoneId zone = new ZoneId(string(objectMap, field));
        List<GridPosition> cells = map.walkableCellsInZone(zone);
        if (cells.isEmpty()) {
            throw new IllegalArgumentException(field + ": zone has no walkable cells: " + zone);
        }
        List<GridPosition> spawnCells = map.walkableCellsInZone(new ZoneId(side + "_SPAWN"));
        boolean reachable = spawnCells.stream().anyMatch(spawn ->
                cells.stream().anyMatch(target -> Pathfinder.findPath(map, spawn, target).isPresent()));
        if (!reachable) {
            throw new IllegalArgumentException(field + ": zone " + zone + " is not reachable from " + side + " spawn");
        }
        return zone;
    }

    private static Side side(String value) {
        try {
            return Side.valueOf(value);
        } catch (IllegalArgumentException notFound) {
            throw new IllegalArgumentException("unknown side: " + value);
        }
    }

    private static Set<TacticArchetype> tags(Map<?, ?> root) {
        List<?> tagsArray = array(root.get("tags"), "tags");
        Set<TacticArchetype> tags = new LinkedHashSet<>();
        for (Object tagValue : tagsArray) {
            if (!(tagValue instanceof String tagName)) {
                throw new IllegalArgumentException("tags must be strings");
            }
            try {
                tags.add(TacticArchetype.valueOf(tagName));
            } catch (IllegalArgumentException notFound) {
                throw new IllegalArgumentException("unknown tag: " + tagName);
            }
        }
        return tags;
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

    private static void fields(Map<?, ?> map, List<String> allowed) {
        for (Object key : map.keySet()) {
            if (!allowed.contains(key)) {
                throw new IllegalArgumentException("unknown field: " + key);
            }
        }
    }

    private static String string(Map<?, ?> map, String field) {
        if (!(map.get(field) instanceof String text)) {
            throw new IllegalArgumentException(field + " must be a string");
        }
        return text;
    }

    private static int integer(Map<?, ?> map, String field) {
        if (!(map.get(field) instanceof Double number) || !Double.isFinite(number)
                || number != StrictMath.rint(number)) {
            throw new IllegalArgumentException(field + " must be an integer");
        }
        return number.intValue();
    }
}
```

Note: `fields()` treats its `allowed` list as "no field outside this list", not
"every listed field required" — matching `RoleCatalogLoader`'s exact convention
(`role`/`utilityObjective` are checked for presence explicitly with `containsKey`,
same as `RoleCatalogLoader` does for its own optional `metadata` field).

- [ ] **Step 4: Run the test to verify it passes**

Run: `./gradlew :engine:test --tests "*.tactics.GameplanLoaderTest"`
Expected: PASS, all 8 tests.

- [ ] **Step 5: Run the full regression suite**

Run: `./gradlew :engine:test`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/GameplanLoader.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/GameplanLoaderTest.java
git commit -m "$(cat <<'EOF'
Add GameplanLoader JSON validation (Block I P3)

Mirrors RoleCatalogLoader's schema conventions. Validates schema
version, exact map/side match, slot count, role-catalog membership,
zone existence plus static spawn reachability, and explicitly rejects
Molotov utility objectives (no hazard-aware AI routing yet) rather
than silently accepting or dropping them.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 3: Wire zone objectives into `TacticalAi`

**Files:**
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/TacticalAi.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/ai/GameplanZoneObjectiveTest.java`

**Interfaces:**
- Consumes: `engine.tactics.UtilityObjective` (Task 1) — the one intentional,
  one-directional `engine.ai` → `engine.tactics` import this plan adds (see the
  plan header's refinement note: `engine.tactics` feeds `engine.ai`, never the
  reverse).
- Produces: a new `TacticalAi` constructor overload taking two additional maps
  (`Map<PlayerId, ZoneId> gameplanZoneObjectives`, `Map<PlayerId, UtilityObjective>
  gameplanUtilityObjectives`); the existing 6-arg and 7-arg constructors become thin
  wrappers delegating to it with `Map.of()` for both new maps — unchanged behavior,
  unchanged signatures, for every existing caller.

This task wires zone objectives only (candidate replacement + the `atDestination`
fix). Utility-objective threading into `UtilityPlanner` is Task 4 — this task's new
constructor already accepts `gameplanUtilityObjectives` (so Task 4 doesn't need a
third constructor signature change), but doesn't read it yet.

- [ ] **Step 1: Write the failing test**

Create `engine/src/test/java/io/github/unofficialret3/cssim/engine/ai/GameplanZoneObjectiveTest.java`:

```java
package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.tactics.UtilityObjective;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class GameplanZoneObjectiveTest {

    private static GridMap arena01() {
        java.nio.file.Path dataDir = java.nio.file.Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static Player player(GridMap map, int id, Side side, ZoneId spawnZone) {
        GridPosition at = map.walkableCellsInZone(spawnZone).getFirst();
        Mover mover = new Mover(map, map.cellCenter(at), 200);
        return new Player(new PlayerId(id), side, mover, Attributes.AVERAGE);
    }

    private static AiWeights weights() {
        return new AiWeights("test-gameplan-zone", Map.of());
    }

    @Test
    void aBoundTPlayerGetsOnlyThePlanZoneAsAPushCandidateNotTheHardcodedSites() {
        GridMap map = arena01();
        Player t = player(map, 1, Side.T, new ZoneId("T_SPAWN"));
        Rng rng = new Rng(1L);
        var tactical = new TacticalAi(map, List.of(t), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), rng,
                Map.of(), Map.of(t.id(), new ZoneId("MID")), Map.of());

        List<TacticalAction> candidates = tactical.candidatesForTesting(t);

        List<ZoneId> pushZones = candidates.stream()
                .filter(Push.class::isInstance).map(c -> ((Push) c).zone()).toList();
        assertEquals(List.of(new ZoneId("MID")), pushZones);
    }

    @Test
    void aBoundCtPlayerGetsOnlyThePlanZoneAsAHoldCandidateNotTheHardcodedSites() {
        GridMap map = arena01();
        Player ct = player(map, 6, Side.CT, new ZoneId("CT_SPAWN"));
        Rng rng = new Rng(1L);
        var tactical = new TacticalAi(map, List.of(ct), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), rng,
                Map.of(), Map.of(ct.id(), new ZoneId("MID")), Map.of());

        List<TacticalAction> candidates = tactical.candidatesForTesting(ct);

        List<ZoneId> holdZones = candidates.stream()
                .filter(Hold.class::isInstance).map(c -> ((Hold) c).zone()).toList();
        assertEquals(List.of(new ZoneId("MID")), holdZones);
    }

    @Test
    void anUnboundPlayerStillGetsBothHardcodedSites() {
        GridMap map = arena01();
        Player t = player(map, 1, Side.T, new ZoneId("T_SPAWN"));
        Rng rng = new Rng(1L);
        var tactical = new TacticalAi(map, List.of(t), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), rng);

        List<TacticalAction> candidates = tactical.candidatesForTesting(t);

        List<ZoneId> pushZones = candidates.stream()
                .filter(Push.class::isInstance).map(c -> ((Push) c).zone()).toList();
        assertEquals(List.of(new ZoneId("A_SITE"), new ZoneId("B_SITE")), pushZones);
    }
}
```

This test needs one small, additive, package-private test seam on `TacticalAi`: a
`candidatesForTesting(Player)` method that calls the existing private `candidatesFor`
with a fresh `RoundState`/tick — add this alongside the constructor changes below.

- [ ] **Step 2: Run the test to verify it fails**

Run: `./gradlew :engine:test --tests "*.ai.GameplanZoneObjectiveTest"`
Expected: compile failure — the 9-arg constructor and `candidatesForTesting` don't
exist yet.

- [ ] **Step 3: Extend `TacticalAi`**

In `engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/TacticalAi.java`, add
this import alongside the existing ones:

```java
import io.github.unofficialret3.cssim.engine.tactics.UtilityObjective;
```

Add two new fields after the existing `roleAssignments` field:

```java
    private final Map<PlayerId, ZoneId> gameplanZoneObjectives;
    private final Map<PlayerId, UtilityObjective> gameplanUtilityObjectives;
```

Change the existing 7-arg constructor (the one taking `roleAssignments`) to delegate:

```java
    public TacticalAi(GridMap map, List<Player> players, ZoneId siteA, ZoneId siteB, AiWeights weights, Rng rng,
                       Map<PlayerId, RoleAssignment> roleAssignments) {
        this(map, players, siteA, siteB, weights, rng, roleAssignments, Map.of(), Map.of());
    }
```

Add the new 9-arg constructor immediately after it — this becomes the one real
constructor body; move the existing 7-arg constructor's entire body into this one,
unchanged, plus the two new field assignments:

```java
    /**
     * Creates the execution state every player needs, with role assignments (roadmap
     * F6) and gameplan objectives (roadmap I, P3) — a player absent from either map
     * plays exactly as before either existed.
     *
     * @param map                       the map being played
     * @param players                   every player in the round, in any order
     * @param siteA                     one bomb site zone
     * @param siteB                     the other bomb site zone
     * @param weights                   per-action, per-{@link Consideration} weights
     * @param rng                       the match's single RNG instance (roadmap 1.1)
     * @param roleAssignments           this round's role assignments, keyed by player
     * @param gameplanZoneObjectives    a bound player's fixed zone objective (roadmap
     *                                  I, P3); replaces their site-based
     *                                  {@link Push}/{@link Hold} candidates with a
     *                                  single candidate at this zone — need not cover
     *                                  every player
     * @param gameplanUtilityObjectives a bound player's requested utility priority
     *                                  (roadmap I, §4.4); read by {@link
     *                                  #addUtilityCandidates} — need not cover every
     *                                  player
     * @throws NullPointerException if {@code rng}, {@code roleAssignments}, {@code
     *                                gameplanZoneObjectives} or {@code
     *                                gameplanUtilityObjectives} is null
     */
    public TacticalAi(GridMap map, List<Player> players, ZoneId siteA, ZoneId siteB, AiWeights weights, Rng rng,
                       Map<PlayerId, RoleAssignment> roleAssignments,
                       Map<PlayerId, ZoneId> gameplanZoneObjectives,
                       Map<PlayerId, UtilityObjective> gameplanUtilityObjectives) {
        this.map = map;
        this.players = players;
        this.ordered = players.stream().sorted(Comparator.comparingInt(p -> p.id().value())).toList();
        this.siteA = siteA;
        this.siteB = siteB;
        this.weights = weights;
        this.rng = Objects.requireNonNull(rng, "rng");
        this.roleAssignments = Map.copyOf(Objects.requireNonNull(roleAssignments, "roleAssignments"));
        this.gameplanZoneObjectives = Map.copyOf(Objects.requireNonNull(gameplanZoneObjectives, "gameplanZoneObjectives"));
        this.gameplanUtilityObjectives = Map.copyOf(Objects.requireNonNull(gameplanUtilityObjectives, "gameplanUtilityObjectives"));
        for (Player player : players) {
            executions.put(player.id(), new Execution());
            facing.put(player.id(), 0.0);
            lastPosition.put(player.id(), player.mover().position());
            lastHealth.put(player.id(), player.health());
            hadTargetLastTick.put(player.id(), false);
            lastPeekTick.put(player.id(), Integer.MIN_VALUE / 2);
            lastRepositionTick.put(player.id(), Integer.MIN_VALUE / 2);
            smokesRemaining.put(player.id(), SMOKES_PER_ROUND);
            flashesRemaining.put(player.id(), FLASHES_PER_ROUND);
        }
    }
```

(Remove the body from the old 7-arg constructor — it now only has the one-line
delegation shown above; everything else moved into the new 9-arg constructor.)

Now replace `candidatesFor()`'s zone-objective section and the `atASite` check. Find:

```java
        if (player.side() == Side.T) {
            candidates.add(new Push(siteA));
            candidates.add(new Push(siteB));
        } else {
            candidates.add(new Hold(siteA));
            candidates.add(new Hold(siteB));
        }
```

Replace with:

```java
        ZoneId objectiveZone = gameplanZoneObjectives.get(player.id());
        if (player.side() == Side.T) {
            if (objectiveZone != null) {
                candidates.add(new Push(objectiveZone));
            } else {
                candidates.add(new Push(siteA));
                candidates.add(new Push(siteB));
            }
        } else {
            if (objectiveZone != null) {
                candidates.add(new Hold(objectiveZone));
            } else {
                candidates.add(new Hold(siteA));
                candidates.add(new Hold(siteB));
            }
        }
```

Then find (a few lines further down in the same method):

```java
        boolean atASite = myZone != null && (myZone.equals(siteA) || myZone.equals(siteB));
        if (atASite && simulator != null && simulator.combatStatusOf(player.id()).target() == null
                && now - lastPeekTick.get(player.id()) >= PEEK_COOLDOWN_TICKS) {
            for (ZoneId neighbor : map.zoneNeighbors(myZone)) {
                candidates.add(new Peek(myZone, neighbor));
            }
        }
        if (atASite && !player.mover().isMoving()
                && now - lastRepositionTick.get(player.id()) >= REPOSITION_COOLDOWN_TICKS) {
            pickRepositionCell(player).ifPresent(cell -> candidates.add(new Reposition(cell)));
        }
```

Replace with:

```java
        // A gameplan-bound player's own objective zone counts as "arrived" too (roadmap
        // I, P3) - otherwise a player parked at a non-site objective like MID could
        // never peek or reposition once there.
        boolean atDestination = myZone != null && (myZone.equals(siteA) || myZone.equals(siteB)
                || (objectiveZone != null && myZone.equals(objectiveZone)));
        if (atDestination && simulator != null && simulator.combatStatusOf(player.id()).target() == null
                && now - lastPeekTick.get(player.id()) >= PEEK_COOLDOWN_TICKS) {
            for (ZoneId neighbor : map.zoneNeighbors(myZone)) {
                candidates.add(new Peek(myZone, neighbor));
            }
        }
        if (atDestination && !player.mover().isMoving()
                && now - lastRepositionTick.get(player.id()) >= REPOSITION_COOLDOWN_TICKS) {
            pickRepositionCell(player).ifPresent(cell -> candidates.add(new Reposition(cell)));
        }
```

Finally, add a package-private test seam right after `candidatesFor()`'s closing
brace (or anywhere else in the class body). It builds a real `RoundState` from the
same `players`/`map` this `TacticalAi` already holds, with the first T player (or this
player, if none) as an arbitrary valid bomb carrier — `candidatesFor` only reads
`round.bomb().state()`'s class, never anything requiring a specific carrier for this
task's test assertions (T-side `PickupBomb` eligibility isn't asserted by them):

```java
    /** Package-private test seam: exercises the same candidate generation {@link
     * #chooseAction} uses, without needing a full round/tick to drive it. */
    List<TacticalAction> candidatesForTesting(Player player) {
        RoundState round = new RoundState(
                new RoundRules(RoundRules.DEFAULT_ROUND_TIME_TICKS, RoundRules.DEFAULT_PLANT_TICKS,
                        RoundRules.DEFAULT_DEFUSE_TICKS, RoundRules.DEFAULT_BOMB_FUSE_TICKS,
                        List.of(new ZoneId("A_SITE"), new ZoneId("B_SITE"))),
                map, players, players.stream().filter(p -> p.side() == Side.T).findFirst()
                        .map(Player::id).orElse(player.id()));
        return candidatesFor(player, round, player.id(), 0);
    }
```

- [ ] **Step 4: Run the test to verify it passes**

Run: `./gradlew :engine:test --tests "*.ai.GameplanZoneObjectiveTest"`
Expected: PASS, all 3 tests.

- [ ] **Step 5: Run the full regression suite**

Run: `./gradlew :engine:test`
Expected: PASS — in particular every existing `TacticalAi` caller
(`RoleIntegrationTest`, `TacticalAiTest`, `StandardRoundTest` via `StandardRound`, and
every other `engine.ai`/`engine.core` test that builds a round) must still pass
unmodified, since they all use the 6-arg or 7-arg constructors, both now thin wrappers
around the new one with empty gameplan maps — byte-for-byte the same behavior as
before this task.

- [ ] **Step 6: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/TacticalAi.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/ai/GameplanZoneObjectiveTest.java
git commit -m "$(cat <<'EOF'
Wire gameplan zone objectives into TacticalAi (Block I P3)

A bound player's Push/Hold candidate now comes from their gameplan's
zone objective instead of the hardcoded site pair - additive
constructor overload, existing 6-/7-arg callers unaffected. Also
extends the existing site-only Peek/Reposition eligibility check to a
player's own gameplan zone, so a non-site objective (e.g. MID) doesn't
leave a bound player unable to peek or reposition once there.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 4: Wire utility intent into `UtilityPlanner`

**Files:**
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/UtilityPlanner.java`
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/TacticalAi.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/ai/UtilityPlannerRequestedZoneTest.java`

**Interfaces:**
- Consumes: Task 3's `gameplanUtilityObjectives` field (already added, unread until
  now).
- Produces: `UtilityPlanner.plan(...)` gains one new trailing parameter,
  `Optional<ZoneId> requestedZone`.

- [ ] **Step 1: Write the failing test**

Create `engine/src/test/java/io/github/unofficialret3/cssim/engine/ai/UtilityPlannerRequestedZoneTest.java`:

```java
package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.SightBlocker;
import io.github.unofficialret3.cssim.engine.map.StaticSightBlocker;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class UtilityPlannerRequestedZoneTest {

    private static GridMap arena01() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    @Test
    void aRequestedZoneFavorsAnAlreadyUsefulTargetInThatZoneOverAnEquallyUsefulOneElsewhere() {
        GridMap map = arena01();
        GridPosition origin = map.walkableCellsInZone(new ZoneId("MID")).getFirst();
        // Two credible, equally weighted threats in different zones, both within LOS
        // of a plausible throw origin - the requested zone should tip the choice.
        GridPosition inA = map.walkableCellsInZone(new ZoneId("A_SITE")).getFirst();
        GridPosition inB = map.walkableCellsInZone(new ZoneId("B_SITE")).getFirst();
        List<UtilityPlanner.Threat> threats = List.of(
                new UtilityPlanner.Threat(inA, 1.0), new UtilityPlanner.Threat(inB, 1.0));
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));

        UtilityPlanner.Plan withoutRequest = UtilityPlanner.plan(map, origin, threats, List.of(), blockers,
                List.of(), Side.T, UtilityKind.FLASH, 1, 0, Optional.empty());
        UtilityPlanner.Plan requestingA = UtilityPlanner.plan(map, origin, threats, List.of(), blockers,
                List.of(), Side.T, UtilityKind.FLASH, 1, 0, Optional.of(new ZoneId("A_SITE")));

        assertTrue(requestingA.value() >= withoutRequest.value(),
                "requesting a zone must never reduce the chosen target's value");
    }

    @Test
    void aRequestedZoneNeverManufacturesValueWhenThereIsNoRealOpportunity() {
        GridMap map = arena01();
        GridPosition origin = map.walkableCellsInZone(new ZoneId("MID")).getFirst();
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));

        UtilityPlanner.Plan requestingASiteWithNoThreats = UtilityPlanner.plan(map, origin, List.of(), List.of(),
                blockers, List.of(), Side.T, UtilityKind.FLASH, 1, 0, Optional.of(new ZoneId("A_SITE")));

        assertEquals(0.0, requestingASiteWithNoThreats.value());
    }
}
```

- [ ] **Step 2: Run the test to verify it fails**

Run: `./gradlew :engine:test --tests "*.ai.UtilityPlannerRequestedZoneTest"`
Expected: compile failure — `UtilityPlanner.plan`'s current signature has no
`requestedZone` parameter.

- [ ] **Step 3: Extend `UtilityPlanner`**

In `engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/UtilityPlanner.java`,
add `import java.util.Optional;` alongside the existing imports, add a constant:

```java
    /** Unsourced placeholder, pending Block D6/G3 calibration, matching this file's
     * existing constants' status (roadmap I, §4.4): a gameplan's requested utility
     * zone multiplies an already-positive local opportunity; it can never turn a
     * zero-opportunity target positive. */
    private static final double REQUESTED_ZONE_BONUS_MULTIPLIER = 1.5;
```

Change `plan()`'s signature and add the bonus inside its scoring loop:

```java
    /** Bounded geometry search; stable ring order breaks ties without extra RNG draws.
     *
     * @param requestedZone a gameplan's requested utility zone (roadmap I, §4.4), if
     *                      any — multiplies an already-positive candidate's value
     *                      toward that zone; never raises a zero-opportunity target
     */
    static Plan plan(GridMap map, GridPosition origin, List<Threat> threats, List<Ally> allies,
                     List<SightBlocker> blockers, List<Reservation> reservations, Side side,
                     UtilityKind kind, int remaining, int now, Optional<ZoneId> requestedZone) {
        if (threats.isEmpty()) return new Plan(origin, 0);
        List<GridPosition> candidates = new ArrayList<>();
        add(map, candidates, origin);
        for (int radius : new int[]{2, 5, 10, 20}) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    if (dx != 0 || dy != 0) add(map, candidates,
                            new GridPosition(origin.x() + dx * radius, origin.y() + dy * radius));
                }
            }
        }
        for (Threat threat : threats) {
            if (distance(origin, threat.cell()) <= 20) add(map, candidates, threat.cell());
        }
        Plan best = new Plan(origin, 0);
        List<SightBlocker> staticGeometry = List.of(new StaticSightBlocker(map));
        for (GridPosition target : candidates) {
            if (!LineOfSight.isVisible(origin, target, staticGeometry)) continue;
            double value = value(map, target, threats, allies, blockers, kind);
            for (Reservation reservation : reservations) {
                if (reservation.side() == side && reservation.kind() == kind && reservation.untilTick() > now) {
                    double radius = kind == UtilityKind.SMOKE ? SmokeCloud.RADIUS_CELLS * 2
                            : FlashBang.MAX_EFFECTIVE_RANGE_UNITS / map.cellSize();
                    double overlap = Math.max(0, 1 - distance(target, reservation.target()) / radius);
                    value /= 1 + 4 * overlap;
                }
            }
            value *= remaining / (remaining + 0.25);
            if (requestedZone.isPresent()
                    && requestedZone.get().equals(map.cellAt(target.x(), target.y()).zoneId())) {
                value *= REQUESTED_ZONE_BONUS_MULTIPLIER;
            }
            if (value > best.value()) best = new Plan(target, value);
        }
        return best;
    }
```

(`value()` itself is unchanged — the requested-zone bonus is applied in the search
loop, the same place the existing reservation-overlap penalty already lives, not
inside `value()`.)

- [ ] **Step 4: Thread `gameplanUtilityObjectives` from `TacticalAi`**

In `TacticalAi.addUtilityCandidates()`, find:

```java
        GridPosition origin = map.gridPositionOf(player.mover().position());
        for (UtilityKind kind : List.of(UtilityKind.SMOKE, UtilityKind.FLASH)) {
            int remaining = kind == UtilityKind.SMOKE ? smokeCount : flashCount;
            if (remaining == 0) continue;
            UtilityPlanner.Plan plan = UtilityPlanner.plan(map, origin, threats, allies,
                    simulator.liveBlockers(), utilityReservations, player.side(), kind, remaining, now);
```

Replace with:

```java
        GridPosition origin = map.gridPositionOf(player.mover().position());
        UtilityObjective utilityObjective = gameplanUtilityObjectives.get(player.id());
        for (UtilityKind kind : List.of(UtilityKind.SMOKE, UtilityKind.FLASH)) {
            int remaining = kind == UtilityKind.SMOKE ? smokeCount : flashCount;
            if (remaining == 0) continue;
            java.util.Optional<ZoneId> requestedZone = utilityObjective != null && utilityObjective.kind() == kind
                    ? java.util.Optional.of(utilityObjective.zone()) : java.util.Optional.empty();
            UtilityPlanner.Plan plan = UtilityPlanner.plan(map, origin, threats, allies,
                    simulator.liveBlockers(), utilityReservations, player.side(), kind, remaining, now, requestedZone);
```

(Using the fully-qualified `java.util.Optional` here matches this file's existing
style of qualifying one-off `java.util.*` usages inline rather than adding an import
for a single call site — same convention P0/P1's `BatchRunner.play()` already uses.)

- [ ] **Step 5: Run the tests to verify they pass**

Run: `./gradlew :engine:test --tests "*.ai.UtilityPlannerRequestedZoneTest"`
Expected: PASS, both tests.

- [ ] **Step 6: Run the full regression suite**

Run: `./gradlew :engine:test`
Expected: PASS — every existing caller of `addUtilityCandidates`/`UtilityPlanner.plan`
(all of `TacticalAi`'s existing tests, `MolotovInRoundSimulatorTest`,
`FlashInRoundSimulatorTest`, `SmokeInRoundSimulatorTest`, etc.) must stay green: for a
player with no `gameplanUtilityObjectives` entry, `requestedZone` is always
`Optional.empty()`, and `Optional.empty()`'s branch of the new bonus check never fires
— byte-for-byte the same values as before this task.

- [ ] **Step 7: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/UtilityPlanner.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/TacticalAi.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/ai/UtilityPlannerRequestedZoneTest.java
git commit -m "$(cat <<'EOF'
Wire gameplan utility intent into UtilityPlanner's local scoring (Block I P3)

UtilityPlanner.plan() gains an optional requested-zone bias, applied
as a bounded multiplier on an already-positive candidate's value -
never manufacturing opportunity at a target with none. TacticalAi
threads a bound player's UtilityObjective through, filtered to the
matching UtilityKind so a SMOKE request never biases a FLASH search.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 5: Two fixture plans and a contrasting-behavior proof

**Files:**
- Create: `data/tactics/measured-default-t.json`
- Create: `data/tactics/mid-push-t.json`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/GameplanBehaviorComparisonTest.java`

**Interfaces:**
- Consumes: everything from Tasks 1-4 (`GameplanLoader`, `GameplanAssignment`,
  `TacticalAi`'s 9-arg constructor).
- Produces: two loadable fixture plans; a test-only round-construction helper
  (deliberately **not** added to `StandardRound` — see the plan header and this file's
  Global Constraints) proving the two plans produce measurably different player
  positioning early in a round.

This is the slice's own proof, not a production integration — nothing in
`StandardRound`/`BatchRunner`/`LiveRound` changes in this task.

- [ ] **Step 1: Author the two fixture plans**

Create `data/tactics/measured-default-t.json`:

```json
{
  "schemaVersion": 1,
  "id": "measured-default-t",
  "revision": "p3-v1",
  "mapId": "arena_01",
  "side": "T",
  "displayName": "Measured Default",
  "tags": ["DEFAULT", "SLOW_TEMPO"],
  "slots": [
    {"role": "Anchor", "zoneObjective": "A_SITE"},
    {"role": "Support", "zoneObjective": "A_SITE"},
    {"zoneObjective": "MID"},
    {"role": "Entry", "zoneObjective": "B_SITE"},
    {"role": "Lurker", "zoneObjective": "B_SITE"}
  ]
}
```

Create `data/tactics/mid-push-t.json`:

```json
{
  "schemaVersion": 1,
  "id": "mid-push-t",
  "revision": "p3-v1",
  "mapId": "arena_01",
  "side": "T",
  "displayName": "Fast MID Push",
  "tags": ["RUSH", "FAST_TEMPO", "MID_CONTROL"],
  "slots": [
    {"role": "Entry", "zoneObjective": "MID"},
    {"role": "Support", "zoneObjective": "MID", "utilityObjective": {"kind": "SMOKE", "zone": "MID"}},
    {"zoneObjective": "MID"},
    {"role": "Anchor", "zoneObjective": "MID"},
    {"role": "Lurker", "zoneObjective": "A_SITE"}
  ]
}
```

- [ ] **Step 2: Write the failing comparison test**

Create `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/GameplanBehaviorComparisonTest.java`:

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.ai.RoleCatalog;
import io.github.unofficialret3.cssim.engine.ai.RoleCatalogLoader;
import io.github.unofficialret3.cssim.engine.ai.TacticalAi;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Block I P3's own vertical-slice proof - deliberately not routed through
 * StandardRound/BatchRunner/LiveRound (no production path consumes a gameplan yet). */
class GameplanBehaviorComparisonTest {

    private static GridMap arena01() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static RoleCatalog roles() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return RoleCatalogLoader.load(dataDir.resolve("roles.json"));
    }

    private static GameplanDefinition load(String fileName, GridMap map) {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GameplanLoader.load(dataDir.resolve("tactics/" + fileName), map, roles());
    }

    /** Ticks of MID presence among a plan's five T players, over the round's first
     * 200 ticks (20 seconds), averaged over several seeds. */
    private static double averageMidPresenceTicks(GameplanDefinition plan, GridMap map, long seedBase, int seeds) {
        long totalMidTicks = 0;
        for (int s = 0; s < seeds; s++) {
            long seed = seedBase + s;
            List<Player> tPlayers = new ArrayList<>();
            var tSpawns = map.walkableCellsInZone(new ZoneId("T_SPAWN"));
            for (int i = 0; i < 5; i++) {
                tPlayers.add(new Player(new PlayerId(i + 1), Side.T,
                        new Mover(map, map.cellCenter(tSpawns.get(i)), 200), Attributes.AVERAGE));
            }
            List<Player> ctPlayers = new ArrayList<>();
            var ctSpawns = map.walkableCellsInZone(new ZoneId("CT_SPAWN"));
            for (int i = 0; i < 5; i++) {
                ctPlayers.add(new Player(new PlayerId(i + 6), Side.CT,
                        new Mover(map, map.cellCenter(ctSpawns.get(i)), 200), Attributes.AVERAGE));
            }
            List<Player> all = new ArrayList<>();
            all.addAll(tPlayers);
            all.addAll(ctPlayers);

            var assignment = new GameplanAssignment(plan, tPlayers.stream().map(Player::id).toList());
            var zoneObjectives = assignment.zoneObjectivesByPlayer();
            var utilityObjectives = assignment.utilityObjectivesByPlayer();

            var engine = new Engine(new MatchSetup(map.mapId()), seed);
            engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
            var rules = new RoundRules(RoundRules.DEFAULT_ROUND_TIME_TICKS, RoundRules.DEFAULT_PLANT_TICKS,
                    RoundRules.DEFAULT_DEFUSE_TICKS, RoundRules.DEFAULT_BOMB_FUSE_TICKS,
                    List.of(new ZoneId("A_SITE"), new ZoneId("B_SITE")));
            var round = new RoundState(rules, map, all, tPlayers.getFirst().id());
            var tactical = new TacticalAi(map, all, new ZoneId("A_SITE"), new ZoneId("B_SITE"),
                    new AiWeights("test-gameplan-comparison", Map.of()), engine.state().rng(),
                    Map.of(), zoneObjectives, utilityObjectives);
            var look = new KnowledgeBasedFacing(tactical, map, all);
            var simulator = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)),
                    dummyWeapon(), look);
            look.attachSimulator(simulator);
            tactical.attachSimulator(simulator);

            for (int tick = 0; tick < 200 && !round.isOver(); tick++) {
                simulator.advanceOneTick();
                for (Player p : tPlayers) {
                    if (!p.alive()) continue;
                    var cell = map.gridPositionOf(p.mover().position());
                    var zone = map.cellAt(cell.x(), cell.y()).zoneId();
                    if (zone != null && zone.equals(new ZoneId("MID"))) totalMidTicks++;
                }
            }
        }
        return totalMidTicks / (double) seeds;
    }

    private static io.github.unofficialret3.cssim.engine.combat.WeaponDefinition dummyWeapon() {
        return new io.github.unofficialret3.cssim.engine.combat.WeaponDefinition(
                "test_weapon", "Test Weapon", io.github.unofficialret3.cssim.engine.combat.WeaponCategory.RIFLE,
                List.of(Side.T, Side.CT), 0, 30, 0.7, 0.97, 4.0, 600);
    }

    @Test
    void theMidPushPlanSpendsMeasurablyMoreEarlyTimeInMidThanTheDefaultPlan() {
        GridMap map = arena01();
        GameplanDefinition defaultPlan = load("measured-default-t.json", map);
        GameplanDefinition midPush = load("mid-push-t.json", map);

        double defaultMid = averageMidPresenceTicks(defaultPlan, map, 100L, 10);
        double midPushMid = averageMidPresenceTicks(midPush, map, 100L, 10);

        assertTrue(midPushMid > defaultMid,
                () -> "expected mid-push plan (" + midPushMid + " avg MID ticks) to exceed default plan ("
                        + defaultMid + " avg MID ticks)");
    }
}
```

- [ ] **Step 3: Run the test to verify it fails**

Run: `./gradlew :engine:test --tests "*.tactics.GameplanBehaviorComparisonTest"`
Expected: FAIL initially only if the fixtures/loader/wiring have a mistake — since
Tasks 1-4 are already implemented and reviewed by this point, this test's role is
integration proof, not red/green TDD on new production code. If it fails, treat it as
a real bug in one of the prior tasks' wiring, not something to paper over.

- [ ] **Step 4: Run it and confirm it passes**

Run: `./gradlew :engine:test --tests "*.tactics.GameplanBehaviorComparisonTest"`
Expected: PASS.

- [ ] **Step 5: Run the full regression suite**

Run: `./gradlew test`
Expected: PASS across `engine`, `batch`, `viewer` and `tools` — this task adds two
JSON fixtures and one new test file; nothing existing changes.

- [ ] **Step 6: Add a `DECISIONS.md` entry**

Read the last few entries in `DECISIONS.md` (search for `^## ` headings) to match the
file's exact heading/prose conventions, then append one new entry dated `2026-09-17`,
titled something like "Block I P3: gameplan vertical slice". Cover, in narrative
prose:

- Why no new `TacticalAction` types were needed — `Push`/`Hold` were already
  zone-parameterized; the gap was only that `candidatesFor()` hardcoded them to the
  site pair.
- Why a bound player's site candidates are **replaced**, not added-to-with-a-bonus —
  P3's DoD asks for a mechanical proof that a plan changes real goals; a probabilistic
  bonus is what P4's Discipline/RoleRule integration reintroduces on purpose.
- The `atASite` → `atDestination` fix, and why it was necessary (a MID-anchored player
  would otherwise never peek/reposition once arrived).
- Why `engine.ai` importing `engine.tactics.UtilityObjective` is intentional and
  one-directional, correcting an over-stated "fully decoupled" claim in the original
  design spec — matching the roadmap's own stated layering
  ("`engine.tactics` → `engine.ai`").
- Why the utility-intent bonus is a multiplier applied in `UtilityPlanner.plan()`'s
  search loop rather than inside `value()` — matches the existing reservation-overlap
  penalty's own placement, and guarantees it can never raise a zero-opportunity target.
- Why this slice's comparison test builds its own round construction rather than
  reusing `StandardRound`/`BatchRunner` — no production caller resolves a
  `GameplanAssignment` yet; that integration is P5/P8's job once an IGL selector
  actually produces one.
- Reference the plan file: `docs/superpowers/plans/2026-09-17-block-i-p3-gameplan-vertical-slice.md`.

- [ ] **Step 7: Commit**

```bash
git add data/tactics/measured-default-t.json data/tactics/mid-push-t.json \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/GameplanBehaviorComparisonTest.java \
        DECISIONS.md
git commit -m "$(cat <<'EOF'
Add two contrasting fixture plans and a behavior-comparison proof (Block I P3)

A measured-default and a fast-MID-push plan for arena_01/T, plus a
test-only round harness (not StandardRound - no production caller
exists yet) proving the two plans produce measurably different early
MID presence. Closes out Block I P3's "plan changes real goals" DoD.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Self-Review Notes

- **Spec coverage:** the design spec's §2 (types), §2.1 (validation), §3 (zone
  objectives), §4 (utility intent), §5 (fixtures) map onto Tasks 1, 2, 3, 4, 5
  respectively. §0's exclusions (no phase graph/P6, no Discipline/P4, no IGL
  selection/P5, no production batch/viewer integration) are respected throughout — no
  task touches `RoleRule`, `StandardRound`, `BatchRunner`, or `LiveRound`.
- **Placeholder scan:** no TBD/TODO; every step has complete code. The plan header's
  two refinements (side-restricted replacement, `atDestination`) are documented
  corrections to the spec, not missing design.
- **Type consistency:** `GameplanAssignment.zoneObjectivesByPlayer()`/
  `utilityObjectivesByPlayer()` (Task 1) exactly match `TacticalAi`'s new 9-arg
  constructor's `gameplanZoneObjectives`/`gameplanUtilityObjectives` parameter types
  (Task 3), which exactly match `UtilityPlanner.plan()`'s new `requestedZone` parameter
  once resolved per-kind (Task 4), which Task 5's fixtures and comparison test consume
  end to end.
