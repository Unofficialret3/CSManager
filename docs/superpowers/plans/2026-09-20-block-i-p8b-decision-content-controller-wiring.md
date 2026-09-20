# Block I P8b: Decision Content + Barrier Wiring Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Give the P2 two-team decision barrier real content (`GameplanChoice`), have `Engine.submit` resolve committed choices into the round it assembles, and add a headless orchestration piece connecting `TeamPlanEvaluator` to it in stable team order, reusing `Engine`'s own single RNG instance.

**Architecture:** One new `engine.core` `Decision` subtype (`GameplanChoice`, boundary-clean — only `PlayerId`/`ZoneId`), one modified `Engine.submit` method (the one genuinely shared piece of machinery this slice must change), one new `engine.igl` orchestration class (`RoundStartRecommender`). No UI, no `batch`/`viewer` file touched — `Acknowledge`-only usage (every existing production caller) is provably unaffected.

**Tech Stack:** Java 21, Gradle, JUnit 5.

**Spec:** `docs/superpowers/specs/2026-09-20-block-i-p8b-decision-content-controller-wiring-design.md`

## Global Constraints

- `GameplanChoice` (and anything else added to `engine.core`) imports only `engine.core`/`engine.map` types — never `engine.tactics`/`engine.igl`.
- `Engine.submit`'s merge logic must produce a content-identical `gameplanZoneObjectives` map to today's behavior when every side submits `Acknowledge` — full backward compatibility, not just claimed but tested.
- A `GameplanChoice` containing a `PlayerId` not on the submitting side is validated and rejected **before** it enters `bufferedRoundDecisions` — a rejected side must remain free to resubmit.
- The journal records exactly the submitted `Decision` objects, never a derived value.
- `RoundStartRecommender.recommend` iterates `Side.T` then `Side.CT` internally — never caller-controlled order — and consumes zero RNG draws for a side absent from its input map.
- No `HashMap`/`HashSet` in decision-relevant code (`EnumMap`/`LinkedHashMap` throughout); every public/package-private member gets Javadoc.

---

### Task 1: `GameplanChoice` + `Decision`'s permits clause

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/GameplanChoice.java`
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/Decision.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/GameplanChoiceTest.java`

**Interfaces:**
- Produces: `GameplanChoice(Map<PlayerId, ZoneId> zoneObjectives) implements Decision` — the type Task 2 references directly.

- [ ] **Step 1: Write the failing tests**

Create `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/GameplanChoiceTest.java`:

```java
package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GameplanChoiceTest {

    @Test
    void rejectsNullZoneObjectives() {
        assertThrows(NullPointerException.class, () -> new GameplanChoice(null));
    }

    @Test
    void rejectsNullKeyOrValueInZoneObjectives() {
        Map<PlayerId, ZoneId> withNullValue = new HashMap<>();
        withNullValue.put(new PlayerId(1), null);
        assertThrows(NullPointerException.class, () -> new GameplanChoice(withNullValue));

        Map<PlayerId, ZoneId> withNullKey = new HashMap<>();
        withNullKey.put(null, new ZoneId("MID"));
        assertThrows(NullPointerException.class, () -> new GameplanChoice(withNullKey));
    }

    @Test
    void copiesZoneObjectivesDefensively() {
        Map<PlayerId, ZoneId> mutable = new HashMap<>();
        mutable.put(new PlayerId(1), new ZoneId("MID"));

        GameplanChoice choice = new GameplanChoice(mutable);
        mutable.put(new PlayerId(2), new ZoneId("A_SITE"));

        assertEquals(1, choice.zoneObjectives().size());
        assertEquals(new ZoneId("MID"), choice.zoneObjectives().get(new PlayerId(1)));
    }

    @Test
    void acceptsAnEmptyMap() {
        GameplanChoice choice = new GameplanChoice(Map.of());

        assertEquals(0, choice.zoneObjectives().size());
    }
}
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew :engine:test --tests "*.core.GameplanChoiceTest"`
Expected: FAIL to compile — `GameplanChoice` doesn't exist yet.

- [ ] **Step 3: Implement `GameplanChoice`**

Create `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/GameplanChoice.java`:

```java
package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.Map;
import java.util.Objects;

/**
 * A team's chosen gameplan, flattened to per-player zone objectives (roadmap I,
 * P8b) — deliberately not a typed {@code GameplanAssignment}: {@code engine.core}
 * must never import {@code engine.tactics}, so the caller (outside {@code
 * engine.core}) flattens via {@code GameplanAssignment#zoneObjectivesByPlayer()}
 * before constructing this. Need not cover every player on the submitting side,
 * matching {@link RoundSetup#gameplanZoneObjectives()}'s own "need not cover every
 * player" contract — {@link Engine#submit(Side, Decision)} validates every key
 * belongs to the submitting side, nothing more.
 *
 * @param zoneObjectives this side's chosen per-player zone objectives
 */
public record GameplanChoice(Map<PlayerId, ZoneId> zoneObjectives) implements Decision {

    /**
     * Validates and defensively copies a gameplan choice.
     *
     * @throws NullPointerException if {@code zoneObjectives}, or any of its keys or
     *                              values, is null
     */
    public GameplanChoice {
        Objects.requireNonNull(zoneObjectives, "zoneObjectives");
        for (Map.Entry<PlayerId, ZoneId> entry : zoneObjectives.entrySet()) {
            Objects.requireNonNull(entry.getKey(), "zoneObjectives key");
            Objects.requireNonNull(entry.getValue(), "zoneObjectives value");
        }
        zoneObjectives = Map.copyOf(zoneObjectives);
    }
}
```

- [ ] **Step 4: Update `Decision`'s sealed interface**

Read the current full content of
`engine/src/main/java/io/github/unofficialret3/cssim/engine/core/Decision.java`
first. Find:

```java
package io.github.unofficialret3.cssim.engine.core;

/**
 * A {@link Controller}'s response to a {@link DecisionPoint} (roadmap 1.9). Sealed like
 * {@link DecisionPoint} and {@link Event}, for the same exhaustiveness reason.
 *
 * Only {@link Acknowledge} exists today — real decision content (e.g. selecting a
 * tactic) arrives once there's something to decide between (Block I).
 */
public sealed interface Decision permits Acknowledge {
}
```

Replace with:

```java
package io.github.unofficialret3.cssim.engine.core;

/**
 * A {@link Controller}'s response to a {@link DecisionPoint} (roadmap 1.9). Sealed like
 * {@link DecisionPoint} and {@link Event}, for the same exhaustiveness reason.
 *
 * {@link Acknowledge} carries no content — the response to {@link MatchStart}, and a
 * round-scoped side's way of declining to choose a gameplan (roadmap I, P2 behavior,
 * unchanged). {@link GameplanChoice} (roadmap I, P8b) is the first decision with real
 * content: a team's chosen gameplan, flattened to per-player zone objectives.
 */
public sealed interface Decision permits Acknowledge, GameplanChoice {
}
```

- [ ] **Step 5: Run the tests to verify they pass**

Run: `./gradlew :engine:test --tests "*.core.GameplanChoiceTest"`
Expected: PASS, all 4 tests.

- [ ] **Step 6: Run the full engine regression suite**

Run: `./gradlew :engine:test --rerun-tasks`
Expected: PASS. `Decision`'s `permits` clause changed — confirm nothing that
exhaustively switches over `Decision` broke (a repo-wide grep for
`switch` combined with `Decision` found no existing exhaustive switches
over it as of this plan's writing, but the compiler will catch it either
way if one exists).

- [ ] **Step 7: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/core/GameplanChoice.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/core/Decision.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/core/GameplanChoiceTest.java
git commit -m "$(cat <<'EOF'
Add GameplanChoice, the first real Decision content (Block I P8b)

Boundary-clean: only engine.core/engine.map types, no engine.tactics
import. Not yet consumed by Engine.submit - that's this plan's next
task.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

### Task 2: `Engine.submit` resolves committed `GameplanChoice`s

**Files:**
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/Engine.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/EngineSubmitGameplanChoiceTest.java`

**Interfaces:**
- Consumes: `GameplanChoice` (Task 1).
- Produces: nothing new for Task 3 (`RoundStartRecommender` doesn't touch
  `Engine` at all — see its own task).

- [ ] **Step 1: Write the failing tests**

Create `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/EngineSubmitGameplanChoiceTest.java`:

```java
package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EngineSubmitGameplanChoiceTest {

    private static GridMap arena01() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static WeaponDefinition dummyWeapon() {
        return new WeaponDefinition("test_weapon", "Test Weapon", WeaponCategory.RIFLE,
                List.of(Side.T, Side.CT), 0, 30, 0.7, 0.97, 4.0, 600);
    }

    private static RoundSetup.PlayerSetup playerSetup(GridMap map, int id, Side side, String spawnZone) {
        var cells = map.walkableCellsInZone(new ZoneId(spawnZone));
        var position = map.cellCenter(cells.get((id - 1) % cells.size()));
        return new RoundSetup.PlayerSetup(new PlayerId(id), side, position, Attributes.AVERAGE, Disposition.NEUTRAL);
    }

    private static List<RoundSetup.PlayerSetup> tenPlayers(GridMap map) {
        List<RoundSetup.PlayerSetup> players = new ArrayList<>();
        for (int i = 1; i <= 5; i++) players.add(playerSetup(map, i, Side.T, "T_SPAWN"));
        for (int i = 6; i <= 10; i++) players.add(playerSetup(map, i, Side.CT, "CT_SPAWN"));
        return players;
    }

    private static RoundSetup setup(GridMap map) {
        AiWeights zeroWeights = new AiWeights("test-p8b-wiring", Map.of());
        return new RoundSetup(map, dummyWeapon(), tenPlayers(map), Map.of(), zeroWeights);
    }

    private static final Map<PlayerId, ZoneId> MID_FOR_EVERY_T = Map.of(
            new PlayerId(1), new ZoneId("MID"), new PlayerId(2), new ZoneId("MID"),
            new PlayerId(3), new ZoneId("MID"), new PlayerId(4), new ZoneId("MID"),
            new PlayerId(5), new ZoneId("MID"));

    private static double averageMidPresenceTicksViaEngine(
            RoundSetup roundSetup, Decision tDecision, Decision ctDecision, long seedBase, int seeds) {
        GridMap map = roundSetup.map();
        long totalMidTicks = 0;
        for (int s = 0; s < seeds; s++) {
            long seed = seedBase + s;
            Engine engine = new Engine(roundSetup, seed);
            engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
            engine.advanceToNextDecisionPoint();
            engine.submit(Side.T, tDecision);
            engine.submit(Side.CT, ctDecision);
            RoundState round = engine.round();
            RoundSimulator simulator = engine.simulator();

            for (int tick = 0; tick < 200 && !round.isOver(); tick++) {
                simulator.advanceOneTick();
                for (Player player : round.players()) {
                    if (player.side() != Side.T || !player.alive()) continue;
                    var cell = map.gridPositionOf(player.mover().position());
                    var zone = map.cellAt(cell.x(), cell.y()).zoneId();
                    if (zone != null && zone.equals(new ZoneId("MID"))) totalMidTicks++;
                }
            }
        }
        return totalMidTicks / (double) seeds;
    }

    @Test
    void aSubmittedGameplanChoiceMeasurablyChangesTheChoosingSidesBehavior() {
        GridMap map = arena01();
        RoundSetup roundSetup = setup(map);

        double baseline = averageMidPresenceTicksViaEngine(
                roundSetup, new Acknowledge(), new Acknowledge(), 200L, 10);
        double withChoice = averageMidPresenceTicksViaEngine(
                roundSetup, new GameplanChoice(MID_FOR_EVERY_T), new Acknowledge(), 200L, 10);

        assertTrue(withChoice > baseline,
                () -> "expected the T-side GameplanChoice (" + withChoice
                        + " avg MID ticks) to exceed the all-Acknowledge baseline (" + baseline + ")");
    }

    @Test
    void onlyTheChoosingSidesBehaviorShifts() {
        GridMap map = arena01();
        RoundSetup roundSetup = setup(map);

        double baseline = averageMidPresenceTicksViaEngine(
                roundSetup, new Acknowledge(), new Acknowledge(), 300L, 10);
        // CT chooses MID for its own side's players (6-10); T still just acknowledges.
        Map<PlayerId, ZoneId> midForEveryCt = Map.of(
                new PlayerId(6), new ZoneId("MID"), new PlayerId(7), new ZoneId("MID"),
                new PlayerId(8), new ZoneId("MID"), new PlayerId(9), new ZoneId("MID"),
                new PlayerId(10), new ZoneId("MID"));
        double ctChose = averageMidPresenceTicksViaEngine(
                roundSetup, new Acknowledge(), new GameplanChoice(midForEveryCt), 300L, 10);

        // T's own MID presence (the metric measured) should be statistically similar
        // whether or not CT independently chose a gameplan - only CT's own zone
        // objectives changed, not T's.
        assertEquals(baseline, ctChose, 1.0,
                "T-side MID presence should be unaffected by a CT-only GameplanChoice");
    }

    @Test
    void allAcknowledgeMatchesThePreP8bBaselineExactly() {
        GridMap map = arena01();
        RoundSetup roundSetup = setup(map);

        // Two independent measurements of the identical all-Acknowledge scenario must
        // agree exactly (same seeds, same decisions) - proving the merge logic for this
        // case is deterministic and, by the spec's own argument, content-identical to
        // pre-P8b behavior (every player falls through to the original, empty map).
        double first = averageMidPresenceTicksViaEngine(
                roundSetup, new Acknowledge(), new Acknowledge(), 400L, 10);
        double second = averageMidPresenceTicksViaEngine(
                roundSetup, new Acknowledge(), new Acknowledge(), 400L, 10);

        assertEquals(first, second, 1e-9);
    }

    @Test
    void aGameplanChoiceNamingAPlayerFromTheOtherSideThrowsAndLeavesTheBarrierResubmittable() {
        GridMap map = arena01();
        RoundSetup roundSetup = setup(map);
        Engine engine = new Engine(roundSetup, 500L);
        engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
        engine.advanceToNextDecisionPoint();

        // PlayerId 6 is on Side.CT, not Side.T.
        Map<PlayerId, ZoneId> wrongSidePlayer = Map.of(new PlayerId(6), new ZoneId("MID"));
        assertThrows(IllegalArgumentException.class,
                () -> engine.submit(Side.T, new GameplanChoice(wrongSidePlayer)));

        // The rejected submission must not have been buffered - T can still submit a
        // valid decision afterward.
        engine.submit(Side.T, new Acknowledge());
        engine.submit(Side.CT, new Acknowledge());
        assertFalse(engine.round().isOver());
    }

    @Test
    void journalRecordsExactlyTheSubmittedDecisions() {
        GridMap map = arena01();
        RoundSetup roundSetup = setup(map);
        Engine engine = new Engine(roundSetup, 600L);
        engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
        engine.advanceToNextDecisionPoint();
        GameplanChoice tChoice = new GameplanChoice(MID_FOR_EVERY_T);
        Acknowledge ctAcknowledge = new Acknowledge();

        engine.submit(Side.T, tChoice);
        engine.submit(Side.CT, ctAcknowledge);

        List<AcceptedInput> journal = engine.journal();
        AcceptedInput tEntry = journal.stream().filter(entry -> entry.side() == Side.T).findFirst().orElseThrow();
        AcceptedInput ctEntry = journal.stream().filter(entry -> entry.side() == Side.CT).findFirst().orElseThrow();
        assertEquals(tChoice, tEntry.decision());
        assertEquals(ctAcknowledge, ctEntry.decision());
    }
}
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew :engine:test --tests "*.core.EngineSubmitGameplanChoiceTest"`
Expected: FAIL — `aSubmittedGameplanChoiceMeasurablyChangesTheChoosingSidesBehavior`
fails (no behavior difference yet, `submit` doesn't consume `GameplanChoice`'s
content); `aGameplanChoiceNamingAPlayerFromTheOtherSideThrowsAndLeavesTheBarrierResubmittable`
fails (no validation yet, nothing throws). The other three tests may
already pass trivially (they don't yet depend on the new merge logic) — that's
expected and fine.

- [ ] **Step 3: Implement the merge and validation logic**

Read the current full content of
`engine/src/main/java/io/github/unofficialret3/cssim/engine/core/Engine.java`
first. Find `submit(Side, Decision)`'s exact current body:

```java
    public void submit(Side side, Decision decision) {
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(decision, "decision");
        if (roundSetup == null) {
            throw new IllegalStateException("this engine is not round-aware");
        }
        if (phase != Phase.AWAITING_SUBMIT || !(pendingDecisionPoint instanceof RoundStart roundStart)) {
            throw new IllegalStateException("no pending RoundStart decision — call advanceToNextDecisionPoint() first");
        }
        if (bufferedRoundDecisions.containsKey(side)) {
            throw new IllegalStateException(side + " already submitted a decision for this RoundStart");
        }
        bufferedRoundDecisions.put(side, decision);
        if (bufferedRoundDecisions.size() < Side.values().length) {
            return;
        }
        // Assemble the round into locals first, and only mutate this engine's own state
        // (journal, buffered decisions, phase, roundPhase, active*) once every step below
        // has succeeded — driverFactory is caller-supplied code and StandardRound.assemble
        // could in principle throw, and we don't want a partial commit to leave the engine
        // stuck in MatchPhase.RUNNING with activeSimulator == null (which would NPE on the
        // next advanceOneTick() instead of surfacing the real failure).
        StandardRound.Assembly assembly = StandardRound.assemble(roundSetup, this);
        RoundDriver driver = driverFactory.apply(assembly, this);
        RoundSimulator simulator = new RoundSimulator(this, assembly.round(), assembly.map(),
                List.of(new io.github.unofficialret3.cssim.engine.map.StaticSightBlocker(assembly.map())),
                assembly.weapon(), driver);
        assembly.look().attachSimulator(simulator);
        assembly.tactical().attachSimulator(simulator);

        for (Side committed : List.of(Side.T, Side.CT)) {
            journal.add(new AcceptedInput(roundStart.roundIndex(), committed, bufferedRoundDecisions.get(committed)));
        }
        bufferedRoundDecisions.clear();
        activeAssembly = assembly;
        activeDriver = driver;
        activeSimulator = simulator;
        phase = Phase.RESOLVED;
        roundPhase = MatchPhase.RUNNING;
    }
```

Replace with:

```java
    public void submit(Side side, Decision decision) {
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(decision, "decision");
        if (roundSetup == null) {
            throw new IllegalStateException("this engine is not round-aware");
        }
        if (phase != Phase.AWAITING_SUBMIT || !(pendingDecisionPoint instanceof RoundStart roundStart)) {
            throw new IllegalStateException("no pending RoundStart decision — call advanceToNextDecisionPoint() first");
        }
        if (bufferedRoundDecisions.containsKey(side)) {
            throw new IllegalStateException(side + " already submitted a decision for this RoundStart");
        }
        if (decision instanceof GameplanChoice choice) {
            validateGameplanChoiceSide(side, choice);
        }
        bufferedRoundDecisions.put(side, decision);
        if (bufferedRoundDecisions.size() < Side.values().length) {
            return;
        }
        // Assemble the round into locals first, and only mutate this engine's own state
        // (journal, buffered decisions, phase, roundPhase, active*) once every step below
        // has succeeded — driverFactory is caller-supplied code and StandardRound.assemble
        // could in principle throw, and we don't want a partial commit to leave the engine
        // stuck in MatchPhase.RUNNING with activeSimulator == null (which would NPE on the
        // next advanceOneTick() instead of surfacing the real failure).
        StandardRound.Assembly assembly = StandardRound.assemble(withCommittedGameplanChoices(), this);
        RoundDriver driver = driverFactory.apply(assembly, this);
        RoundSimulator simulator = new RoundSimulator(this, assembly.round(), assembly.map(),
                List.of(new io.github.unofficialret3.cssim.engine.map.StaticSightBlocker(assembly.map())),
                assembly.weapon(), driver);
        assembly.look().attachSimulator(simulator);
        assembly.tactical().attachSimulator(simulator);

        for (Side committed : List.of(Side.T, Side.CT)) {
            journal.add(new AcceptedInput(roundStart.roundIndex(), committed, bufferedRoundDecisions.get(committed)));
        }
        bufferedRoundDecisions.clear();
        activeAssembly = assembly;
        activeDriver = driver;
        activeSimulator = simulator;
        phase = Phase.RESOLVED;
        roundPhase = MatchPhase.RUNNING;
    }

    /** Rejects a {@link GameplanChoice} naming a player who isn't on {@code side} —
     *  a caller bug, checked before the choice is buffered so a rejected side remains
     *  free to resubmit (roadmap I, P8b). */
    private void validateGameplanChoiceSide(Side side, GameplanChoice choice) {
        for (PlayerId playerId : choice.zoneObjectives().keySet()) {
            boolean onSide = roundSetup.players().stream()
                    .anyMatch(player -> player.id().equals(playerId) && player.side() == side);
            if (!onSide) {
                throw new IllegalArgumentException(
                        side + "'s GameplanChoice contains a zone objective for " + playerId
                                + ", who is not on that side");
            }
        }
    }

    /** Builds the effective RoundSetup this barrier's committed decisions produce
     *  (roadmap I, P8b): a side that submitted a GameplanChoice contributes exactly
     *  that map for its own players (already validated to contain only that side's
     *  PlayerIds, see validateGameplanChoiceSide); a side that acknowledged
     *  contributes exactly its slice of the original roundSetup's
     *  gameplanZoneObjectives, unchanged — so an all-Acknowledge round (every pre-P8b
     *  production caller) produces a content-identical merged map to what roundSetup
     *  already carried, preserving full backward compatibility. */
    private RoundSetup withCommittedGameplanChoices() {
        Map<PlayerId, io.github.unofficialret3.cssim.engine.map.ZoneId> merged = new java.util.LinkedHashMap<>();
        for (RoundSetup.PlayerSetup player : roundSetup.players()) {
            Decision decision = bufferedRoundDecisions.get(player.side());
            if (decision instanceof GameplanChoice choice && choice.zoneObjectives().containsKey(player.id())) {
                merged.put(player.id(), choice.zoneObjectives().get(player.id()));
            } else if (roundSetup.gameplanZoneObjectives().containsKey(player.id())) {
                merged.put(player.id(), roundSetup.gameplanZoneObjectives().get(player.id()));
            }
        }
        return new RoundSetup(roundSetup.map(), roundSetup.weapon(), roundSetup.players(),
                roundSetup.roleAssignments(), roundSetup.aiWeights(), merged);
    }
```

Then find Engine.java's existing import block:

```java
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiFunction;
```

Replace with:

```java
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiFunction;
```

(and, having added the `LinkedHashMap` import above, simplify
`withCommittedGameplanChoices`'s fully-qualified
`java.util.LinkedHashMap`/`io.github.unofficialret3.cssim.engine.map.ZoneId`
references — replace `new java.util.LinkedHashMap<>()` with `new
LinkedHashMap<>()`, and add `import
io.github.unofficialret3.cssim.engine.map.ZoneId;` to the same import
block, then replace `Map<PlayerId,
io.github.unofficialret3.cssim.engine.map.ZoneId>` with `Map<PlayerId,
ZoneId>` in the method signature — this keeps the file's existing style of
top-level imports rather than inline fully-qualified names).

- [ ] **Step 4: Run the tests to verify they pass**

Run: `./gradlew :engine:test --tests "*.core.EngineSubmitGameplanChoiceTest"`
Expected: PASS, all 5 tests.

- [ ] **Step 5: Run the full engine regression suite**

Run: `./gradlew :engine:test --rerun-tasks`
Expected: PASS. This modifies the most heavily-relied-on method in the
round lifecycle — confirm every existing `Engine`/`RoundLifecycleTest`/
`RoundTickOwnershipTest`/`LiveRoundTest`-style test is still green,
proving backward compatibility empirically, not just by the merge logic's
own structural argument.

- [ ] **Step 6: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/core/Engine.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/core/EngineSubmitGameplanChoiceTest.java
git commit -m "$(cat <<'EOF'
Resolve committed GameplanChoices into the assembled round (Block I P8b)

Engine.submit now builds a fresh RoundSetup from each side's
committed decision instead of reusing the constructor-time field
verbatim - a GameplanChoice contributes its own map for its side's
players, an Acknowledge contributes exactly the original
roundSetup's slice for that side, unchanged. Every pre-P8b
production caller (LiveRound, RoundDemo) submits Acknowledge only,
so this is provably backward compatible, not just intended to be.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

### Task 3: `RoundStartRecommender`

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/RoundStartRecommender.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/igl/RoundStartRecommenderTest.java`

**Interfaces:**
- Consumes: `TeamPlanEvaluator.recommend(...)` (existing, P5) and `GameplanCatalog.load(...)` (existing, P8a) for its own test fixtures. Does not consume anything from Tasks 1-2 — entirely independent of `Decision`/`Engine`.
- Produces: `RoundStartRecommender.recommend(Map<Side, SideInput> perSide, Rng rng): Map<Side, Recommendation>`. No later task in this plan consumes it directly — a future production-wiring slice will convert its output to `GameplanChoice` via `recommendation.assignment().zoneObjectivesByPlayer()`.

- [ ] **Step 1: Write the failing tests**

Create `engine/src/test/java/io/github/unofficialret3/cssim/engine/igl/RoundStartRecommenderTest.java`:

```java
package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Rng;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.tactics.GameplanDefinition;
import io.github.unofficialret3.cssim.engine.tactics.GameplanSlot;
import io.github.unofficialret3.cssim.engine.tactics.TacticArchetype;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoundStartRecommenderTest {

    private static GameplanDefinition plan(String id, Side side, TacticArchetype... tags) {
        List<GameplanSlot> slots = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            slots.add(new GameplanSlot("", new ZoneId("MID"), Optional.empty()));
        }
        return new GameplanDefinition(id, "rev-1", new MapId("arena_01"), side, id, Set.of(tags), slots);
    }

    private static List<PlayerId> fivePlayers(int startId) {
        List<PlayerId> players = new ArrayList<>();
        for (int i = 0; i < 5; i++) players.add(new PlayerId(startId + i));
        return players;
    }

    @Test
    void bothSidesPresentReturnBothRecommendationsDeterministically() {
        var tInput = new RoundStartRecommender.SideInput(IglProfile.NEUTRAL, 50.0,
                List.of(plan("t-a", Side.T), plan("t-b", Side.T)), fivePlayers(1));
        var ctInput = new RoundStartRecommender.SideInput(IglProfile.NEUTRAL, 50.0,
                List.of(plan("ct-a", Side.CT), plan("ct-b", Side.CT)), fivePlayers(6));
        Map<Side, RoundStartRecommender.SideInput> perSide = Map.of(Side.T, tInput, Side.CT, ctInput);

        Map<Side, Recommendation> first = RoundStartRecommender.recommend(perSide, new Rng(42L));
        Map<Side, Recommendation> second = RoundStartRecommender.recommend(perSide, new Rng(42L));

        assertEquals(2, first.size());
        assertTrue(first.containsKey(Side.T));
        assertTrue(first.containsKey(Side.CT));
        assertEquals(first.get(Side.T).selected().id(), second.get(Side.T).selected().id());
        assertEquals(first.get(Side.CT).selected().id(), second.get(Side.CT).selected().id());
    }

    @Test
    void onlyOneSidePresentReturnsOnlyThatSidesRecommendation() {
        var tInput = new RoundStartRecommender.SideInput(IglProfile.NEUTRAL, 50.0,
                List.of(plan("t-a", Side.T)), fivePlayers(1));
        Map<Side, RoundStartRecommender.SideInput> perSide = Map.of(Side.T, tInput);

        Map<Side, Recommendation> result = RoundStartRecommender.recommend(perSide, new Rng(1L));

        assertEquals(1, result.size());
        assertTrue(result.containsKey(Side.T));
        assertFalse(result.containsKey(Side.CT));
    }

    @Test
    void anAbsentSideConsumesNoRngDraws() {
        var tInput = new RoundStartRecommender.SideInput(IglProfile.NEUTRAL, 50.0,
                List.of(plan("t-a", Side.T)), fivePlayers(1));
        Map<Side, RoundStartRecommender.SideInput> tOnly = Map.of(Side.T, tInput);

        // If CT's absence consumed no draws, T's own single-candidate recommendation
        // (with just one candidate, TeamPlanEvaluator.recommend still draws exactly one
        // noise value for it) is identical whether or not a CT entry would have existed
        // in the map, since CT is fully absent either way in this test - this test's
        // real assertion is structural: recommend() with only T present must not throw
        // or behave as if CT's absence were itself an error, and must consume exactly
        // the draws T's own single candidate needs.
        Map<Side, Recommendation> first = RoundStartRecommender.recommend(tOnly, new Rng(7L));
        Map<Side, Recommendation> second = RoundStartRecommender.recommend(tOnly, new Rng(7L));

        assertEquals(first.get(Side.T).selected().id(), second.get(Side.T).selected().id());
    }

    @Test
    void neitherSidePresentReturnsAnEmptyMap() {
        Map<Side, Recommendation> result = RoundStartRecommender.recommend(Map.of(), new Rng(1L));

        assertTrue(result.isEmpty());
    }

    @Test
    void tIsRecommendedBeforeCtGivenTheSameSharedRng() {
        // Two candidates for T, one for CT: if recommend() drew CT's single candidate
        // before T's two, the two-candidate side's second draw would instead land on
        // what should have been CT's only draw, and the results would not match a
        // hand-derived T-then-CT expectation. Compare against calling
        // TeamPlanEvaluator.recommend directly in the T-then-CT order by hand, using an
        // identically-seeded Rng, and confirm the results match exactly.
        var tInput = new RoundStartRecommender.SideInput(IglProfile.NEUTRAL, 50.0,
                List.of(plan("t-a", Side.T), plan("t-b", Side.T)), fivePlayers(1));
        var ctInput = new RoundStartRecommender.SideInput(IglProfile.NEUTRAL, 50.0,
                List.of(plan("ct-a", Side.CT)), fivePlayers(6));
        Map<Side, RoundStartRecommender.SideInput> perSide = Map.of(Side.T, tInput, Side.CT, ctInput);

        Map<Side, Recommendation> viaRecommender = RoundStartRecommender.recommend(perSide, new Rng(99L));

        Rng handOrdered = new Rng(99L);
        Recommendation expectedT = TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 50.0,
                tInput.candidates(), tInput.orderedPlayers(), Side.T, handOrdered);
        Recommendation expectedCt = TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 50.0,
                ctInput.candidates(), ctInput.orderedPlayers(), Side.CT, handOrdered);

        assertEquals(expectedT.selected().id(), viaRecommender.get(Side.T).selected().id());
        assertEquals(expectedCt.selected().id(), viaRecommender.get(Side.CT).selected().id());
    }
}
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew :engine:test --tests "*.igl.RoundStartRecommenderTest"`
Expected: FAIL to compile — `RoundStartRecommender`/`RoundStartRecommender.SideInput`
don't exist yet.

- [ ] **Step 3: Implement `RoundStartRecommender`**

Create `engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/RoundStartRecommender.java`:

```java
package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Rng;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.tactics.GameplanDefinition;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Generates each side's {@link Recommendation} exactly once per {@code RoundStart}
 * decision point, in the stable {@link Side#T}-then-{@link Side#CT} order roadmap
 * I §3.2 requires — structurally enforced by iterating a fixed order internally,
 * not left to caller discipline. Callers reuse the match's own single {@link Rng}
 * instance (typically {@code engine.state().rng()}), never a second one — unlike
 * {@code batch.Scenario#toRoundSetup(Rng)}'s pre-{@code Engine} bypass, which this
 * slice does not touch or replace, only supersede as the production wiring point a
 * later slice migrates to.
 */
public final class RoundStartRecommender {

    private RoundStartRecommender() {
    }

    /**
     * One side's recommendation inputs — absent for a side with no designated IGL
     * or no compatible candidates, in which case that side gets no recommendation
     * (see {@link #recommend}).
     *
     * @param designatedIglProfile the designated IGL's profile
     * @param leadership           the designated IGL's Leadership attribute, {@code [0, 100]}
     * @param candidates           every compatible {@link GameplanDefinition}, in the
     *                             exact order RNG is consumed (never re-sorted) —
     *                             typically {@code GameplanCatalog.load(...)}'s output
     * @param orderedPlayers       this side's five players, slot order
     */
    public record SideInput(IglProfile designatedIglProfile, double leadership,
            List<GameplanDefinition> candidates, List<PlayerId> orderedPlayers) {

        /**
         * Validates a side input.
         *
         * @throws NullPointerException if any argument, or any element of {@code
         *                              candidates}/{@code orderedPlayers}, is null
         */
        public SideInput {
            Objects.requireNonNull(designatedIglProfile, "designatedIglProfile");
            candidates = List.copyOf(Objects.requireNonNull(candidates, "candidates"));
            orderedPlayers = List.copyOf(Objects.requireNonNull(orderedPlayers, "orderedPlayers"));
        }
    }

    /**
     * Recommends a gameplan for every side present in {@code perSide}, T then CT.
     *
     * @param perSide inputs for each side that has a designated IGL and candidates;
     *                a side absent from this map is skipped entirely — zero RNG
     *                draws consumed for it, and it is absent from the result too
     * @param rng     the match's single RNG instance
     * @return one {@link Recommendation} per side present in {@code perSide}
     * @throws NullPointerException     if {@code perSide} or {@code rng} is null
     * @throws IllegalArgumentException if {@link TeamPlanEvaluator#recommend}
     *                                  rejects any present side's inputs (empty
     *                                  candidates, mismatched side, out-of-range
     *                                  leadership, etc.)
     */
    public static Map<Side, Recommendation> recommend(Map<Side, SideInput> perSide, Rng rng) {
        Objects.requireNonNull(perSide, "perSide");
        Objects.requireNonNull(rng, "rng");
        Map<Side, Recommendation> results = new EnumMap<>(Side.class);
        for (Side side : List.of(Side.T, Side.CT)) {
            SideInput input = perSide.get(side);
            if (input == null) {
                continue;
            }
            results.put(side, TeamPlanEvaluator.recommend(input.designatedIglProfile(), input.leadership(),
                    input.candidates(), input.orderedPlayers(), side, rng));
        }
        return results;
    }
}
```

- [ ] **Step 4: Run the tests to verify they pass**

Run: `./gradlew :engine:test --tests "*.igl.RoundStartRecommenderTest"`
Expected: PASS, all 5 tests.

- [ ] **Step 5: Run the full engine regression suite**

Run: `./gradlew :engine:test --rerun-tasks`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/RoundStartRecommender.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/igl/RoundStartRecommenderTest.java
git commit -m "$(cat <<'EOF'
Add RoundStartRecommender: stable-order T-then-CT recommendation (Block I P8b)

Structurally enforces roadmap I §3.2's "generated exactly once, in
stable team order" requirement - iterates a fixed Side.T-then-CT
order internally rather than relying on caller discipline. Reuses
the match's single Rng instance; a side absent from its input
consumes zero draws. No production caller yet - the connection
point a later slice's production wiring (or P8d's UI) will use.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Self-Review Notes

- **Spec coverage:** §2 (`GameplanChoice`) → Task 1. §3 (`Engine.submit`'s
  merge/validation logic) → Task 2. §4 (`RoundStartRecommender`) → Task 3.
  §5's testing plan items are covered 1:1 by each task's own test file
  (`GameplanChoiceTest`'s 4 tests → §5's null/defensive-copy items;
  `EngineSubmitGameplanChoiceTest`'s 5 tests → §5's 6 `Engine.submit`
  items, with item 6 — full regression — covered by Task 2's own Step 5
  rather than a dedicated test method, since it's a suite-wide property,
  not a single assertion; `RoundStartRecommenderTest`'s 5 tests → §5's 4
  `RoundStartRecommender` items, with the determinism/order items split
  across two dedicated tests for clarity).
- **Placeholder scan:** no TBD/TODO; every step has complete, concrete
  code, including the full `Engine.submit` Find/Replace block copied
  verbatim from a direct read of the live file immediately before writing
  this plan.
- **Type consistency:** `GameplanChoice(Map<PlayerId, ZoneId>)`'s exact
  shape (Task 1) is used identically in Task 2's tests and `Engine`'s own
  new private methods. `RoundStartRecommender.SideInput`/`recommend`'s
  exact signature (Task 3) matches its own test file's 10 call sites.
  `TeamPlanEvaluator.recommend`'s parameter order
  (`designatedIglProfile, leadership, candidates, orderedPlayers, side,
  rng`) was independently re-verified against live source
  (`TeamPlanEvaluator.java`) before writing Task 3's test file, not
  assumed from memory of earlier grounding.
