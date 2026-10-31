# Block I — P0/P1 Shared Round Construction Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Give `BatchRunner` and the viewer's standard `LiveRound` one shared, engine-owned
round-construction path, so they can no longer drift out of sync — and fix the three
concrete places where the viewer already has: dropped player dispositions, dropped role
assignments, and hardcoded (instead of scenario) AI weights.

**Architecture:** Add an engine-owned immutable `RoundSetup` value type and a
`StandardRound` factory (`engine.core`) that assembles a standard round's `Engine`,
`RoundState`, `TacticalAi` and `KnowledgeBasedFacing` from pure engine types — no
knowledge of `batch`'s `Scenario`/`Roster` DTOs, so `engine` gains zero new project
dependencies. `batch.Scenario` gets a `toRoundSetup()` conversion carrying the
spawn/role/weapon/weight construction logic that today lives duplicated inline in
`BatchRunner.play()` and `LiveRound`'s constructor. Both callers become thin wrappers
around `Scenario.toRoundSetup()` + `StandardRound.assemble()`. `CombatLab`/lab mode is
untouched — it never came from a `Scenario` roster and keeps building its own round
directly, exactly as today.

**Tech Stack:** Java 21+, Gradle multi-module (`engine` / `batch` / `viewer`), JUnit 5.

**Spec:** [roadmap.md](../../../roadmap.md) Block I (line 1758) and
[IGL-prework.md](../../archive/IGL-prework.md) — this plan implements exactly the P0/P1 slice
described there (§1 "Block I order", §12 "P1: shared round construction", §17 "Suggested
first implementation session"). IGL-prework.md §2's table names the current parity gap
this plan fixes: *"Standard `LiveRound` constructs players without roster dispositions,
loads default weights and supplies no role assignments."*

## Global Constraints

- Exactly one RNG instance per match, consumed in a fixed order per tick (roadmap 1.1) —
  this plan must not add a second RNG draw site or change existing draw order.
- No `HashMap`/`HashSet` in decision-relevant code — use `ArrayList`, `LinkedHashMap`, or
  sort explicitly (roadmap 1.1).
- No `System.currentTimeMillis()`/`nanoTime()` inside `engine` (roadmap 1.1).
- No parallelism inside a single match (roadmap 1.1).
- `engine` must never gain a `project(...)` dependency on `batch`/`viewer` (CLAUDE.md,
  roadmap Teil 2); the new `RoundSetup`/`StandardRound` types live in `engine.core` and
  reference only engine-native types.
- Every public class, method and record component gets a Javadoc comment: what it does,
  `@param` for every parameter, `@return` for non-void methods, `@throws` for any
  exception a caller could reasonably hit (CLAUDE.md "Documentation").
- Do not add tactics, gameplan, `Leadership`, IGL designation, or calling-cost work in
  this patch — IGL-prework.md §1 "Block I order" and §17 are explicit that P0/P1 is a
  refactor plus the viewer's missing-configuration correction, nothing else.
- Preserve `CombatLab` as an explicit, behaviorally untouched test mode (IGL-prework.md
  §12, P1 exit criterion).
- Exit criterion this plan must satisfy (IGL-prework.md §12): *"Same default events;
  configured live and batch now agree on weights/dispositions/roles; engine has no
  project dependency."*

---

## Task 1: `RoundSetup` — engine-owned round construction input

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundSetup.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/RoundSetupTest.java`

**Interfaces:**
- Produces: `record RoundSetup(GridMap map, WeaponDefinition weapon, List<PlayerSetup> players, Map<PlayerId, RoleAssignment> roleAssignments, AiWeights aiWeights)` and its nested `record RoundSetup.PlayerSetup(PlayerId id, Side side, Position spawn, Attributes attributes, Disposition disposition)`, both in package `io.github.unofficialret3.cssim.engine.core`. `players` must contain exactly five `Side.T` and five `Side.CT` entries or the constructor throws `IllegalArgumentException`. Both records defensively copy their collection arguments into unmodifiable copies.

- [ ] **Step 1: Write the failing tests**

Create `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/RoundSetupTest.java`:

```java
package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RoundSetupTest {

    private static GridMap openMap() {
        String json = """
                {
                  "mapId": "test",
                  "cellSize": 32,
                  "width": 10,
                  "height": 1,
                  "legend": { ".": { "walkable": true, "blocksSight": false } },
                  "cells": [".........."],
                  "zoneLegend": { ".": null },
                  "zones": [".........."]
                }
                """;
        return GridMapLoader.load(json);
    }

    private static WeaponDefinition weapon() {
        return new WeaponDefinition(
                "test_weapon", "Test Weapon", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0,
                30, 0.7, 0.97, 4.0, 600);
    }

    private static List<RoundSetup.PlayerSetup> tenPlayers(GridMap map) {
        List<RoundSetup.PlayerSetup> players = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            players.add(new RoundSetup.PlayerSetup(new PlayerId(i + 1), Side.T,
                    map.cellCenter(new GridPosition(i, 0)), Attributes.AVERAGE, Disposition.NEUTRAL));
        }
        for (int i = 0; i < 5; i++) {
            players.add(new RoundSetup.PlayerSetup(new PlayerId(i + 6), Side.CT,
                    map.cellCenter(new GridPosition(i + 5, 0)), Attributes.AVERAGE, Disposition.NEUTRAL));
        }
        return players;
    }

    private static AiWeights weights() {
        return new AiWeights("test-round-setup", Map.of());
    }

    @Test
    void acceptsExactlyFiveTAndFiveCt() {
        GridMap map = openMap();
        RoundSetup setup = new RoundSetup(map, weapon(), tenPlayers(map), Map.of(), weights());
        assertEquals(10, setup.players().size());
    }

    @Test
    void rejectsAnythingOtherThanFiveTAndFiveCt() {
        GridMap map = openMap();
        List<RoundSetup.PlayerSetup> nine = tenPlayers(map).subList(0, 9);
        assertThrows(IllegalArgumentException.class,
                () -> new RoundSetup(map, weapon(), nine, Map.of(), weights()));
    }

    @Test
    void rejectsNullConstructorArguments() {
        GridMap map = openMap();
        List<RoundSetup.PlayerSetup> players = tenPlayers(map);
        assertThrows(NullPointerException.class, () -> new RoundSetup(null, weapon(), players, Map.of(), weights()));
        assertThrows(NullPointerException.class, () -> new RoundSetup(map, null, players, Map.of(), weights()));
        assertThrows(NullPointerException.class, () -> new RoundSetup(map, weapon(), null, Map.of(), weights()));
        assertThrows(NullPointerException.class, () -> new RoundSetup(map, weapon(), players, null, weights()));
        assertThrows(NullPointerException.class, () -> new RoundSetup(map, weapon(), players, Map.of(), null));
    }

    @Test
    void copiesPlayersAndRoleAssignmentsDefensivelyAndImmutably() {
        GridMap map = openMap();
        List<RoundSetup.PlayerSetup> mutablePlayers = new ArrayList<>(tenPlayers(map));
        Map<PlayerId, io.github.unofficialret3.cssim.engine.ai.RoleAssignment> mutableRoles = new LinkedHashMap<>();

        RoundSetup setup = new RoundSetup(map, weapon(), mutablePlayers, mutableRoles, weights());
        mutablePlayers.clear();
        mutableRoles.put(new PlayerId(1), null);

        assertEquals(10, setup.players().size());
        assertTrue(setup.roleAssignments().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> setup.players().add(null));
    }

    @Test
    void playerSetupRejectsNullFields() {
        GridMap map = openMap();
        var spawn = map.cellCenter(new GridPosition(0, 0));
        assertThrows(NullPointerException.class,
                () -> new RoundSetup.PlayerSetup(null, Side.T, spawn, Attributes.AVERAGE, Disposition.NEUTRAL));
        assertThrows(NullPointerException.class,
                () -> new RoundSetup.PlayerSetup(new PlayerId(1), null, spawn, Attributes.AVERAGE, Disposition.NEUTRAL));
        assertThrows(NullPointerException.class,
                () -> new RoundSetup.PlayerSetup(new PlayerId(1), Side.T, null, Attributes.AVERAGE, Disposition.NEUTRAL));
        assertThrows(NullPointerException.class,
                () -> new RoundSetup.PlayerSetup(new PlayerId(1), Side.T, spawn, null, Disposition.NEUTRAL));
        assertThrows(NullPointerException.class,
                () -> new RoundSetup.PlayerSetup(new PlayerId(1), Side.T, spawn, Attributes.AVERAGE, null));
    }
}
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew :engine:test --tests "*.core.RoundSetupTest"`
Expected: compile failure — `RoundSetup` does not exist yet.

- [ ] **Step 3: Implement `RoundSetup`**

Create `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundSetup.java`:

```java
package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.ai.RoleAssignment;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.Position;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Engine-owned, pure-engine-type description of everything needed to build one
 * standard 5v5 round (roadmap I, P1): map, weapon, ten players and their spawn
 * positions/skills, role assignments and AI scoring weights. Deliberately excludes
 * anything batch/viewer-specific (JSON, rosters, fingerprints, sweeps) — {@code
 * batch.Scenario} converts itself into one of these via {@code toRoundSetup()};
 * {@code engine} never depends on {@code batch}'s types (roadmap 1.1, CLAUDE.md).
 *
 * @param map             the map players spawn and move on
 * @param weapon          the shared weapon every player is treated as carrying
 *                        (roadmap 1.8/J: no economy/per-player loadout yet)
 * @param players         ten players, five per side; order follows whatever identity
 *                        scheme the caller used to build this setup — not necessarily
 *                        side order
 * @param roleAssignments this round's role assignments, keyed by player (roadmap F6);
 *                        need not cover every player
 * @param aiWeights       per-action, per-consideration scoring weights (roadmap F2)
 */
public record RoundSetup(
        GridMap map,
        WeaponDefinition weapon,
        List<PlayerSetup> players,
        Map<PlayerId, RoleAssignment> roleAssignments,
        AiWeights aiWeights) {

    /**
     * Validates and defensively copies a round setup.
     *
     * @throws NullPointerException     if any argument, or any element of
     *                                   {@code players}, is null
     * @throws IllegalArgumentException if {@code players} does not contain exactly
     *                                   five {@link Side#T} and five {@link Side#CT}
     *                                   entries
     */
    public RoundSetup {
        Objects.requireNonNull(map, "map");
        Objects.requireNonNull(weapon, "weapon");
        Objects.requireNonNull(aiWeights, "aiWeights");
        players = List.copyOf(Objects.requireNonNull(players, "players"));
        roleAssignments = Map.copyOf(Objects.requireNonNull(roleAssignments, "roleAssignments"));
        long tCount = players.stream().filter(p -> p.side() == Side.T).count();
        long ctCount = players.stream().filter(p -> p.side() == Side.CT).count();
        if (tCount != 5 || ctCount != 5) {
            throw new IllegalArgumentException(
                    "RoundSetup needs exactly five T and five CT players, got " + tCount + " T and " + ctCount + " CT");
        }
    }

    /**
     * One player's identity, side, spawn position and skills — everything
     * {@code StandardRound.assemble} needs to construct a {@link Player}.
     *
     * @param id          player identity
     * @param side        team side
     * @param spawn       where this player starts, in map units
     * @param attributes  skill attributes
     * @param disposition tactical preferences (roadmap F5)
     */
    public record PlayerSetup(PlayerId id, Side side, Position spawn, Attributes attributes, Disposition disposition) {

        /**
         * Validates a player setup.
         *
         * @throws NullPointerException if any argument is null
         */
        public PlayerSetup {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(side, "side");
            Objects.requireNonNull(spawn, "spawn");
            Objects.requireNonNull(attributes, "attributes");
            Objects.requireNonNull(disposition, "disposition");
        }
    }
}
```

- [ ] **Step 4: Run the tests to verify they pass**

Run: `./gradlew :engine:test --tests "*.core.RoundSetupTest"`
Expected: PASS, all 5 tests.

- [ ] **Step 5: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundSetup.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/core/RoundSetupTest.java
git commit -m "$(cat <<'EOF'
Add engine-owned RoundSetup value type (Block I P0/P1)

Pure-engine description of a standard round's construction inputs (map,
weapon, players, role assignments, AI weights), with no knowledge of
batch's Scenario/Roster DTOs. First step toward one shared batch/viewer
round-construction path.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 2: `StandardRound` — engine-owned round assembly factory

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/StandardRound.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/StandardRoundTest.java`

**Interfaces:**
- Consumes: `RoundSetup`/`RoundSetup.PlayerSetup` from Task 1.
- Produces: `StandardRound.assemble(RoundSetup setup, long seed) -> StandardRound.Assembly`, and `record StandardRound.Assembly(Engine engine, RoundState round, GridMap map, WeaponDefinition weapon, TacticalAi tactical, KnowledgeBasedFacing look)`, both in `io.github.unofficialret3.cssim.engine.core`. `assemble` submits the placeholder `MatchStart` decision itself, so the returned `engine` is already past that decision point. The caller still must construct `RoundSimulator` from the `Assembly`'s fields and call `look.attachSimulator(simulator)` / `tactical.attachSimulator(simulator)` once, before the first tick — this mirrors `KnowledgeBasedFacing`/`TacticalAi`'s existing two-phase-construction contract and lets a caller (e.g. batch's optional `EncounterTrace`) wrap `look` before `RoundSimulator` is built.

- [ ] **Step 1: Write the failing tests**

Create `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/StandardRoundTest.java`:

```java
package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.SightBlocker;
import io.github.unofficialret3.cssim.engine.map.StaticSightBlocker;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class StandardRoundTest {

    private static GridMap arena01() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static WeaponDefinition weapon() {
        return new WeaponDefinition(
                "test_weapon", "Test Weapon", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0,
                30, 0.7, 0.97, 4.0, 600);
    }

    private static RoundSetup standardSetup(GridMap map) {
        List<RoundSetup.PlayerSetup> players = new ArrayList<>();
        var tSpawns = map.walkableCellsInZone(new ZoneId("T_SPAWN"));
        var ctSpawns = map.walkableCellsInZone(new ZoneId("CT_SPAWN"));
        for (int slot = 0; slot < 5; slot++) {
            players.add(new RoundSetup.PlayerSetup(new PlayerId(slot + 1), Side.T,
                    map.cellCenter(tSpawns.get(slot)), Attributes.AVERAGE, Disposition.NEUTRAL));
        }
        for (int slot = 0; slot < 5; slot++) {
            players.add(new RoundSetup.PlayerSetup(new PlayerId(slot + 6), Side.CT,
                    map.cellCenter(ctSpawns.get(slot)), Attributes.AVERAGE, Disposition.NEUTRAL));
        }
        return new RoundSetup(map, weapon(), players, Map.of(), new AiWeights("test-standard-round", Map.of()));
    }

    @Test
    void assemblesTenPlayersFiveASideWithTheFirstTCarryingTheBomb() {
        GridMap map = arena01();
        StandardRound.Assembly assembly = StandardRound.assemble(standardSetup(map), 42L);

        assertEquals(10, assembly.round().players().size());
        assertEquals(5, assembly.round().livingPlayers(Side.T).size());
        assertEquals(5, assembly.round().livingPlayers(Side.CT).size());
        assertTrue(assembly.round().bomb().state() instanceof Carried carried
                && carried.carrierId().equals(new PlayerId(1)));
        assertEquals(0, assembly.engine().state().tickIndex());
    }

    @Test
    void assembledRoundRunsRealTicksThroughTheAttachedDriverAndSimulator() {
        GridMap map = arena01();
        StandardRound.Assembly assembly = StandardRound.assemble(standardSetup(map), 42L);

        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));
        RoundSimulator simulator = new RoundSimulator(assembly.engine(), assembly.round(), assembly.map(),
                blockers, assembly.weapon(), assembly.look());
        assembly.look().attachSimulator(simulator);
        assembly.tactical().attachSimulator(simulator);

        for (int i = 0; i < 10; i++) {
            simulator.advanceOneTick();
        }

        assertEquals(10, assembly.engine().state().tickIndex());
        assertFalse(assembly.engine().state().eventStream().events().isEmpty());
    }

    @Test
    void rejectsNullSetup() {
        assertThrows(NullPointerException.class, () -> StandardRound.assemble(null, 42L));
    }
}
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew :engine:test --tests "*.core.StandardRoundTest"`
Expected: compile failure — `StandardRound` does not exist yet.

- [ ] **Step 3: Implement `StandardRound`**

Create `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/StandardRound.java`:

```java
package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.ai.TacticalAi;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.Mover;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Engine-owned factory that assembles the pieces of one standard 5v5 round from a
 * {@link RoundSetup} (roadmap I, P1) — the single construction path {@code batch} and
 * {@code viewer} both call, replacing the duplicated construction that used to live in
 * {@code BatchRunner.play()} and {@code LiveRound}'s constructor and had drifted out of
 * sync (the viewer was missing dispositions, role assignments and scenario AI weights).
 *
 * <p>Deliberately stops short of constructing {@link RoundSimulator} itself: a caller
 * may need to wrap the returned {@link Assembly#look()} driver first (e.g. batch's
 * optional {@code EncounterTrace}), and {@link RoundSimulator}'s constructor needs that
 * final driver up front. Callers finish the two remaining steps themselves: build the
 * {@link RoundSimulator} with whatever driver they chose, then call
 * {@link TacticalAi#attachSimulator} and {@link KnowledgeBasedFacing#attachSimulator}
 * once each, before the first tick — the same two-phase-construction contract those
 * classes already document.
 */
public final class StandardRound {

    /** Every standard round's shared placeholder movement speed (roadmap 1.8/J: no
     * per-player speed skill or economy-driven loadout yet). */
    public static final double MOVE_SPEED_UNITS_PER_SECOND = 200.0;

    private StandardRound() {
    }

    /**
     * Assembles one standard round's {@link Engine}, {@link RoundState},
     * {@link TacticalAi} and {@link KnowledgeBasedFacing} from a {@link RoundSetup}.
     * Submits the placeholder {@link MatchStart} decision so the returned engine is
     * already past that decision point, exactly as every existing caller expects.
     *
     * @param setup this round's map/weapon/players/roles/weights
     * @param seed  the match seed (roadmap 1.1)
     * @return the assembled, not-yet-simulated round
     * @throws NullPointerException if {@code setup} is null
     */
    public static Assembly assemble(RoundSetup setup, long seed) {
        Objects.requireNonNull(setup, "setup");
        GridMap map = setup.map();

        Engine engine = new Engine(new MatchSetup(map.mapId()), seed);
        engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));

        List<Player> players = new ArrayList<>();
        for (RoundSetup.PlayerSetup spec : setup.players()) {
            Mover mover = new Mover(map, spec.spawn(), MOVE_SPEED_UNITS_PER_SECOND);
            players.add(new Player(spec.id(), spec.side(), mover, spec.attributes(), spec.disposition()));
        }

        RoundRules rules = new RoundRules(RoundRules.DEFAULT_ROUND_TIME_TICKS, RoundRules.DEFAULT_PLANT_TICKS,
                RoundRules.DEFAULT_DEFUSE_TICKS, RoundRules.DEFAULT_BOMB_FUSE_TICKS,
                List.of(new ZoneId("A_SITE"), new ZoneId("B_SITE")));
        PlayerId carrier = players.stream().filter(p -> p.side() == Side.T).findFirst().orElseThrow().id();
        RoundState round = new RoundState(rules, map, players, carrier);

        // Side-first command assignment preserves tactics when team-A/B labels are swapped.
        List<Player> aiPlayers = Stream.concat(
                players.stream().filter(p -> p.side() == Side.T),
                players.stream().filter(p -> p.side() == Side.CT)).toList();

        TacticalAi tactical = new TacticalAi(map, aiPlayers, new ZoneId("A_SITE"), new ZoneId("B_SITE"),
                setup.aiWeights(), engine.state().rng(), setup.roleAssignments());
        KnowledgeBasedFacing look = new KnowledgeBasedFacing(tactical, map, aiPlayers);

        return new Assembly(engine, round, map, setup.weapon(), tactical, look);
    }

    /**
     * The pieces {@link #assemble} produced, ready for a caller to finish wiring into a
     * {@link RoundSimulator}.
     *
     * @param engine   the round's engine, already past {@link MatchStart}
     * @param round    the round's state, not yet simulated
     * @param map      the map being played
     * @param weapon   the shared weapon every player is treated as carrying
     * @param tactical the round's {@link TacticalAi}; needs
     *                 {@link TacticalAi#attachSimulator} called once the
     *                 {@link RoundSimulator} exists
     * @param look     the round's {@link KnowledgeBasedFacing}, wrapping {@code
     *                 tactical}; needs {@link KnowledgeBasedFacing#attachSimulator}
     *                 called the same way
     */
    public record Assembly(
            Engine engine,
            RoundState round,
            GridMap map,
            WeaponDefinition weapon,
            TacticalAi tactical,
            KnowledgeBasedFacing look) {
    }
}
```

- [ ] **Step 4: Run the tests to verify they pass**

Run: `./gradlew :engine:test --tests "*.core.StandardRoundTest"`
Expected: PASS, all 3 tests.

- [ ] **Step 5: Run the full engine test suite to confirm no regressions**

Run: `./gradlew :engine:test`
Expected: PASS (no existing engine test touches `RoundSetup`/`StandardRound`, so this is a
pure addition check).

- [ ] **Step 6: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/core/StandardRound.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/core/StandardRoundTest.java
git commit -m "$(cat <<'EOF'
Add engine-owned StandardRound assembly factory (Block I P0/P1)

Assembles Engine/RoundState/TacticalAi/KnowledgeBasedFacing from a
RoundSetup, reproducing BatchRunner.play()'s existing construction
order exactly. Not yet used by batch/viewer - that's Tasks 3-5.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 3: `Scenario.toRoundSetup()` conversion

**Files:**
- Modify: `batch/src/main/java/io/github/unofficialret3/cssim/batch/Scenario.java`
- Test: `batch/src/test/java/io/github/unofficialret3/cssim/batch/ScenarioTest.java`

**Interfaces:**
- Consumes: `RoundSetup`/`RoundSetup.PlayerSetup` (Task 1); `Scenario`'s own existing fields (`a`, `b`, `map`, `weapons`, `weaponId`, `aSide`, `aiWeights`) and package-private `zoneCells(GridMap, String)` helper; `Inputs.roles()` (package-private, already used elsewhere in `Scenario`).
- Produces: `Scenario#toRoundSetup() -> RoundSetup`, a new public instance method. Team A occupies `PlayerId` 1-5, team B occupies 6-10, in roster slot order — the exact identity scheme `BatchRunner.play()` and `LiveRound` already use today. A member's role assignment is included only when `member.role()` is non-blank.

- [ ] **Step 1: Write the failing test**

Create `batch/src/test/java/io/github/unofficialret3/cssim/batch/ScenarioTest.java`:

```java
package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.ai.RoleAssignment;
import io.github.unofficialret3.cssim.engine.core.Disposition;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ScenarioTest {

    @Test
    void toRoundSetupCarriesDispositionsRolesWeaponAndWeightsThrough() {
        var base = BatchRunnerTest.scenario();
        var disposition = new Disposition(.8, .4, .3);
        var members = base.a().players().stream()
                .map(p -> new Roster.Member(p.name(), p.attributes(), disposition, "Entry", "A_SITE"))
                .toList();
        var weights = new AiWeights("test-scenario-round-setup", Map.of("Push", Map.of("teamBalance", 1.0)));
        var scenario = new Scenario(new Roster("roles", members), base.b(), base.map(), base.weapons(),
                base.weaponId(), base.aSide(), weights);

        var setup = scenario.toRoundSetup();

        assertEquals(10, setup.players().size());
        assertEquals(5, setup.players().stream().filter(p -> p.side() == Side.T).count());
        assertEquals(5, setup.players().stream().filter(p -> p.side() == Side.CT).count());

        var firstA = setup.players().stream().filter(p -> p.id().equals(new PlayerId(1))).findFirst().orElseThrow();
        assertEquals(disposition, firstA.disposition());
        assertEquals(members.getFirst().attributes(), firstA.attributes());

        assertEquals(5, setup.roleAssignments().size());
        RoleAssignment assignment = setup.roleAssignments().get(new PlayerId(1));
        assertNotNull(assignment);
        assertEquals(new ZoneId("A_SITE"), assignment.zone().orElseThrow());

        assertEquals(weights, setup.aiWeights());
        assertEquals(scenario.weapons().require(scenario.weaponId()), setup.weapon());
        assertEquals(scenario.map(), setup.map());
    }

    @Test
    void toRoundSetupOmitsRoleAssignmentsForBlankRoles() {
        var scenario = BatchRunnerTest.scenario();
        assertTrue(scenario.toRoundSetup().roleAssignments().isEmpty());
    }
}
```

- [ ] **Step 2: Run the test to verify it fails**

Run: `./gradlew :batch:test --tests "*.ScenarioTest"`
Expected: compile failure — `Scenario.toRoundSetup()` does not exist yet.

- [ ] **Step 3: Implement `Scenario.toRoundSetup()`**

In `batch/src/main/java/io/github/unofficialret3/cssim/batch/Scenario.java`, add these imports
alongside the existing ones:

```java
import io.github.unofficialret3.cssim.engine.ai.RoleAssignment;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.RoundSetup;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Optional;
```

Then add this method to the `Scenario` record body (e.g. right after `fingerprint()`):

```java
    /**
     * Converts this scenario into the engine-owned {@link RoundSetup} used to assemble
     * a standard round (roadmap I, P1) — the single construction path {@code
     * BatchRunner} and the viewer's standard {@code LiveRound} both use. Team A
     * occupies player ids 1-5, team B occupies ids 6-10, in roster slot order.
     *
     * @return an immutable {@link RoundSetup} built from this scenario's rosters, map,
     *         weapon and weights
     */
    public RoundSetup toRoundSetup() {
        List<RoundSetup.PlayerSetup> players = new ArrayList<>();
        Map<PlayerId, RoleAssignment> roleAssignments = new LinkedHashMap<>();
        var catalog = Inputs.roles();
        for (int team = 0; team < 2; team++) {
            Side side = team == 0 ? aSide : (aSide == Side.T ? Side.CT : Side.T);
            var cells = zoneCells(map, side == Side.T ? "T_SPAWN" : "CT_SPAWN");
            var roster = team == 0 ? a : b;
            for (int slot = 0; slot < 5; slot++) {
                var member = roster.players().get(slot);
                var id = new PlayerId(team * 5 + slot + 1);
                var position = cells.get(slot * (cells.size() - 1) / 4);
                players.add(new RoundSetup.PlayerSetup(id, side, map.cellCenter(position),
                        member.attributes(), member.disposition()));
                if (!member.role().isBlank()) {
                    roleAssignments.put(id, new RoleAssignment(catalog.require(member.role()),
                            member.zone().isBlank() ? Optional.empty() : Optional.of(new ZoneId(member.zone()))));
                }
            }
        }
        return new RoundSetup(map, weapons.require(weaponId), players, roleAssignments, aiWeights);
    }
```

- [ ] **Step 4: Run the test to verify it passes**

Run: `./gradlew :batch:test --tests "*.ScenarioTest"`
Expected: PASS, both tests.

- [ ] **Step 5: Run the full batch test suite to confirm no regressions**

Run: `./gradlew :batch:test`
Expected: PASS (this task only adds a method; nothing existing calls it yet).

- [ ] **Step 6: Commit**

```bash
git add batch/src/main/java/io/github/unofficialret3/cssim/batch/Scenario.java \
        batch/src/test/java/io/github/unofficialret3/cssim/batch/ScenarioTest.java
git commit -m "$(cat <<'EOF'
Add Scenario.toRoundSetup() conversion (Block I P0/P1)

Relocates the spawn/role/weapon/weight construction logic that lives
duplicated inline in BatchRunner.play() and LiveRound's constructor
into one place on Scenario, producing the engine-owned RoundSetup.
Not yet called by either - that's Tasks 4-5.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 4: Refactor `BatchRunner.play()` onto the shared factory

**Files:**
- Modify: `batch/src/main/java/io/github/unofficialret3/cssim/batch/BatchRunner.java:172-222`

**Interfaces:**
- Consumes: `Scenario#toRoundSetup()` (Task 3), `StandardRound.assemble()` / `StandardRound.Assembly` (Task 2).
- Produces: no change to `BatchRunner`'s public API (`run`, `sweep`, `compare`, `runWithEvents`, `sweepValues` all keep their existing signatures) — this task only changes `play()`'s implementation, which is package-private.

This task is a pure refactor: the goal is that `BatchRunner.play()` produces the exact
same `EventStream` it did before, for every scenario/seed it already handles today —
proven by the existing `BatchRunnerTest`, `CalibrationInputsTest` and `LiveRoundTest`
suites staying green.

- [ ] **Step 1: Replace `play()`'s body**

In `batch/src/main/java/io/github/unofficialret3/cssim/batch/BatchRunner.java`, replace the
existing package-local `play` method (currently lines 172-221) with:

```java
    /** Optional package-local observer reuses exactly the production setup and simulation path. */
    static EventStream play(Scenario scenario, long seed, EncounterTrace trace) {
        var setup = scenario.toRoundSetup();
        var assembly = StandardRound.assemble(setup, seed);

        RoundDriver driver = assembly.look();
        if (trace != null) {
            driver = new RoundDriver() {
                @Override public void advanceOneTick(RoundState state) {
                    assembly.look().advanceOneTick(state);
                    trace.sample(assembly.engine().state().tickIndex(), state, assembly.tactical(), assembly.look());
                }
                @Override public double facingDegrees(PlayerId id) { return assembly.look().facingDegrees(id); }
                @Override public java.util.Optional<ZoneId> attentionZone(PlayerId id) { return assembly.look().attentionZone(id); }
            };
        }

        var simulator = new RoundSimulator(assembly.engine(), assembly.round(), assembly.map(),
                List.of(new StaticSightBlocker(assembly.map())), assembly.weapon(), driver);
        if (trace != null) {
            trace.attach(simulator);
        }
        assembly.look().attachSimulator(simulator);
        assembly.tactical().attachSimulator(simulator);
        simulator.runToCompletion();
        return assembly.engine().state().eventStream();
    }
```

Then remove the now-unused import `io.github.unofficialret3.cssim.engine.ai.TacticalAi` from
this file's import list (it was only referenced inside the old `play()` body). Leave every
other method (`run`, `sweep`, `compare`, `runWithEvents`, `sweepValues`, `simulate`) unchanged.

- [ ] **Step 2: Run the full batch test suite**

Run: `./gradlew :batch:test`
Expected: PASS — in particular `BatchRunnerTest.serialAndParallelAreIdenticalForTenRounds`,
`CalibrationInputsTest.preservesAllOtherAttributesAndRoleInputs`, and
`CalibrationInputsTest.disciplineRequiresAndReachesTheRoleMechanic` must still pass exactly
as before, since they exercise the role/discipline/weight paths this refactor moved.

- [ ] **Step 3: Run the full viewer test suite (it depends on `batch`)**

Run: `./gradlew :viewer:test`
Expected: PASS, including the existing `LiveRoundTest.liveRoundsMatchBatchAndKeepCompleteRosters`
parity assertion against `BatchRunner.runWithEvents`.

- [ ] **Step 4: Commit**

```bash
git add batch/src/main/java/io/github/unofficialret3/cssim/batch/BatchRunner.java
git commit -m "$(cat <<'EOF'
Refactor BatchRunner.play() onto Scenario.toRoundSetup()/StandardRound (Block I P0/P1)

Pure refactor: play() now builds its round through the shared
engine-owned factory instead of duplicating construction inline.
Event output is unchanged - existing BatchRunnerTest/CalibrationInputsTest/
LiveRoundTest suites confirm it.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 5: Fix `LiveRound`'s parity bugs by using the shared factory

**Files:**
- Modify: `viewer/src/main/java/io/github/unofficialret3/cssim/viewer/LiveRound.java:14-69`
- Modify: `viewer/src/test/java/io/github/unofficialret3/cssim/viewer/LiveRoundTest.java`

**Interfaces:**
- Consumes: `Scenario#toRoundSetup()` (Task 3), `StandardRound.assemble()` (Task 2). `LiveRound`'s own package-private surface (`combat`, `step`, `finish`, `round`, `map`, `tick`, `events`, `player`, `name`, `weapon`, `position`, `cone`, `visible`, `beliefAbout`, `decayedConfidence`, `zoneCenter`) is unchanged — only the constructor's standard-round branch changes internally.

This is the task that actually fixes the three parity bugs (missing disposition, missing
role assignments, hardcoded weights). Following TDD: first write a regression test that
fails against today's `LiveRound`, confirm the failure, then fix it.

- [ ] **Step 1: Write the failing regression test**

Add this test method to `viewer/src/test/java/io/github/unofficialret3/cssim/viewer/LiveRoundTest.java`
(inside the existing `LiveRoundTest` class, alongside the other `@Test` methods):

```java
    /** Block I P0/P1: the viewer used to silently drop dispositions/roles and hardcode
     * weights instead of the scenario's own — invisible with the bundled default roster
     * (which has none of those set), so this uses a scenario that does. */
    @Test
    void liveRoundsMatchBatchWithNonDefaultDispositionsRolesAndWeights() throws Exception {
        var baseA = Inputs.roster("", true);
        var members = baseA.players().stream()
                .map(p -> new Roster.Member(p.name(), p.attributes(), new Disposition(.8, .3, .6), "Entry", "A_SITE"))
                .toList();
        var weights = new AiWeights("test-live-round-parity", java.util.Map.of(
                "Push", java.util.Map.of("teamBalance", 1.0),
                "Hold", java.util.Map.of("beliefMatch", 1.0)));
        var scenario = new Scenario(new Roster("roles", members), Inputs.roster("", false),
                Inputs.map("arena_01"), Inputs.weapons(""), "ak_47", Side.T, weights);

        for (long seed = 40; seed < 44; seed++) {
            var live = new LiveRound(scenario, seed);
            live.finish();
            String hash = live.events().contentHash();
            BatchRunner.runWithEvents(scenario, 1, seed,
                    (index, actualSeed, events) -> assertEquals(hash, events.contentHash()));
        }
    }
```

Add the two new imports this test needs at the top of `LiveRoundTest.java`:

```java
import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.core.Disposition;
```

(`Roster`, `Scenario`, `Inputs`, `BatchRunner` are already reachable through the existing
`io.github.unofficialret3.cssim.batch.*` wildcard import in this file.)

- [ ] **Step 2: Run the test to verify it fails**

Run: `./gradlew :viewer:test --tests "*.LiveRoundTest.liveRoundsMatchBatchWithNonDefaultDispositionsRolesAndWeights"`
Expected: FAIL — `assertEquals(hash, events.contentHash())` fails, because today's
`LiveRound` drops the disposition/role assignments and uses `Inputs.aiWeights("")` instead
of `scenario.aiWeights()`, producing a different event stream than `BatchRunner`.

- [ ] **Step 3: Fix `LiveRound`'s constructor**

In `viewer/src/main/java/io/github/unofficialret3/cssim/viewer/LiveRound.java`, replace the
existing constructor body (currently lines 26-69) with:

```java
    /** Internal optional combat demonstration; simulation rules remain shared. */
    LiveRound(Scenario scenario, long seed, String mode) {
        boolean lab = !mode.equals("Standard round");
        boolean support = mode.equals("Support swing");
        this.scenario = scenario;
        var map = scenario.map();

        if (lab) {
            var players = new ArrayList<Player>();
            for (int team = 0; team < 2; team++) {
                Side side = team == 0 ? scenario.aSide() : (scenario.aSide() == Side.T ? Side.CT : Side.T);
                for (int slot = 0; slot < 5; slot++) {
                    players.add(new Player(new PlayerId(team * 5 + slot + 1), side,
                            new Mover(map, map.cellCenter(CombatLab.spawn(team * 5 + slot, support)), 320),
                            new Attributes(50, 50, 50, 50, 50, 100, 50)));
                }
            }
            engine = new Engine(new MatchSetup(map.mapId()), seed);
            engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
            var rules = new RoundRules(100, RoundRules.DEFAULT_PLANT_TICKS,
                    RoundRules.DEFAULT_DEFUSE_TICKS, RoundRules.DEFAULT_BOMB_FUSE_TICKS,
                    List.of(new ZoneId("A_SITE"), new ZoneId("B_SITE")));
            round = new RoundState(rules, map, players,
                    players.stream().filter(p -> p.side() == Side.T).findFirst().orElseThrow().id());
            blockers = List.of(new StaticSightBlocker(map));
            ai = new CombatLab(map, support);
            simulator = new RoundSimulator(engine, round, map, blockers, scenario.weapons().require(scenario.weaponId()), ai);
        } else {
            var setup = scenario.toRoundSetup();
            var assembly = StandardRound.assemble(setup, seed);
            engine = assembly.engine();
            round = assembly.round();
            ai = assembly.look();
            blockers = List.of(new StaticSightBlocker(assembly.map()));
            simulator = new RoundSimulator(engine, round, assembly.map(), blockers, assembly.weapon(), ai);
            assembly.look().attachSimulator(simulator);
            assembly.tactical().attachSimulator(simulator);
        }
    }
```

Then remove the two now-unused imports from the top of `LiveRound.java`:
`import io.github.unofficialret3.cssim.batch.Inputs;` and
`import io.github.unofficialret3.cssim.engine.ai.TacticalAi;` (both were only used by the old
standard-round branch: `Inputs.aiWeights("")` — the bug — and the local `TacticalAi tacticalAi`
variable).

- [ ] **Step 4: Run the new test to verify it passes**

Run: `./gradlew :viewer:test --tests "*.LiveRoundTest.liveRoundsMatchBatchWithNonDefaultDispositionsRolesAndWeights"`
Expected: PASS.

- [ ] **Step 5: Run the full viewer test suite to confirm no regressions**

Run: `./gradlew :viewer:test`
Expected: PASS — in particular:
- `LiveRoundTest.liveRoundsMatchBatchAndKeepCompleteRosters` (the pre-existing default-roster
  parity test) must still pass.
- `LiveRoundTest.beliefsArePopulatedDuringARealRoundAndZoneCentersAreOnTheMap` must still pass.
- `LiveRoundTest.combatLabsDemonstrateWoundedEscapeAndHelpingALivingTeammate` must still pass
  unchanged — this proves the `lab` branch (untouched code) still behaves exactly as before.
- `ArenaDemoTest` must still pass.

- [ ] **Step 6: Run the complete project test suite**

Run: `./gradlew test`
Expected: PASS across `engine`, `batch` and `viewer`.

- [ ] **Step 7: Commit**

```bash
git add viewer/src/main/java/io/github/unofficialret3/cssim/viewer/LiveRound.java \
        viewer/src/test/java/io/github/unofficialret3/cssim/viewer/LiveRoundTest.java
git commit -m "$(cat <<'EOF'
Fix LiveRound's dropped dispositions/roles/weights via shared factory (Block I P0/P1)

LiveRound's standard-round path now builds through
Scenario.toRoundSetup()/StandardRound.assemble(), the same path
BatchRunner uses - fixing three silent parity bugs the bundled default
roster never exposed: dropped Disposition, dropped role assignments,
and a hardcoded AiWeights instead of the scenario's own. CombatLab/lab
mode is untouched. New regression test uses a non-default roster to
prove it; existing default-roster parity test still passes too.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Self-Review Notes

- **Spec coverage:** IGL-prework.md §12's P1 row ("Engine-owned immutable setup/runtime
  factory; adapt Scenario and standard LiveRound; preserve CombatLab") is covered by
  Tasks 1-2 (factory), Task 3 (Scenario adaptation), Task 4 (batch adoption), Task 5
  (viewer adoption + CombatLab left untouched). The exit criterion ("Same default events;
  configured live and batch now agree on weights/dispositions/roles; engine has no
  project dependency") is covered by: Task 4's regression run against the existing
  default-roster suites (same default events), Task 5's new non-default-roster test
  (agreement on weights/dispositions/roles), and Task 1-2 living entirely in
  `engine.core` with only `engine.*` imports (no project dependency). §17's explicit
  scope gate ("Do not add tactics, Leadership, cost or call noise in the same patch") is
  respected — no task touches tactics/gameplan/Leadership/cost.
- **Placeholder scan:** no TBD/TODO markers; every step has real code and real commands.
- **Type consistency:** `RoundSetup`, `RoundSetup.PlayerSetup`, `StandardRound.assemble`,
  and `StandardRound.Assembly` are named and shaped identically across Tasks 1, 2, 3, 4
  and 5 — checked field-by-field against each consuming call site.
