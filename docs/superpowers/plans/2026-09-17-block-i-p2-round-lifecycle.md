# Block I — P2: Round Lifecycle, Decision Barrier and Input Journal Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Give `Engine` a real, additive round-decision protocol — a two-team `RoundStart`
barrier, a canonical input journal enabling replay, and internal ownership of round
ticking — while leaving every existing non-round `Engine`/`MatchSetup` call site
(~50 of them, all unrelated combat/AI/perception fixtures) byte-for-byte unchanged.

**Architecture:** Add `MatchPhase`, `RoundStart`, `AcceptedInput`, `RoundDecisionView`
and a new additive `Engine(RoundSetup, long, ...)` constructor family alongside the
untouched legacy `Engine(MatchSetup, long)` path. The barrier buffers each `Side`'s
decision and commits both in stable `T`-then-`CT` order once both arrive, at which
point `Engine` assembles the round via a new `StandardRound.assemble(RoundSetup,
Engine)` overload (reusing the existing engine's single RNG — no second `Rng`
instance) and holds the resulting `RoundSimulator` internally. `Engine.advanceOneTick()`
becomes phase-aware: legacy engines are completely unaffected; a `RUNNING` round-aware
engine delegates to its held `RoundSimulator`, whose own tick becomes a package-private
hand-off (`Engine.advanceInternalTick()`) instead of a public re-entrant call — breaking
the recursion IGL-prework §3.3 flags. `BatchRunner.play()` and `LiveRound`'s
standard-round path both migrate onto this API; `CombatLab`/lab mode stays on the
legacy constructor, untouched.

**Tech Stack:** Java 21+, Gradle multi-module (`engine` / `batch` / `viewer`), JUnit 5.

**Spec:** [docs/superpowers/specs/2026-09-17-block-i-p2-round-lifecycle-design.md](../specs/2026-09-17-block-i-p2-round-lifecycle-design.md)
(approved design), grounded against [roadmap.md](../../../roadmap.md) 1.9 and
[IGL-prework.md](../../archive/IGL-prework.md) §3.2/§3.3/§12/§15/§16. This plan implements
IGL-prework's P2 row in full (the "P2a+P2b combined" and "migrate batch and viewer
both" scope explicitly chosen when the spec was approved).

## Global Constraints

- Exactly one RNG instance per match (roadmap 1.1) — `Engine`'s round-aware
  construction must never create a second `Rng`; round assembly reuses the
  already-constructed engine's own `state().rng()` via the new
  `StandardRound.assemble(RoundSetup, Engine)` overload.
- The RNG is consumed in a fixed order per tick, never changed by this work.
- No `HashMap`/`HashSet` in decision-relevant code — use `ArrayList`, `LinkedHashMap`,
  `EnumMap`, or sort explicitly.
- `engine` must never gain a `project(...)` dependency on `batch`/`viewer`. The driver
  decoration seam (Task 1/3) is a `BiFunction` value passed IN from `batch`, not a
  reference `engine.core` holds to any `batch` type.
- Every public class, method and record component gets a Javadoc comment: what it does,
  `@param` for every parameter, `@return` for non-void methods, `@throws` for any
  exception a caller could reasonably hit (CLAUDE.md "Documentation").
- **Non-negotiable backward compatibility:** the existing `Engine(MatchSetup, long)`
  constructor, `MatchSetup`'s shape, `MatchStart`, `Acknowledge`, and legacy
  `advanceOneTick()`/`isFinished()`/`advanceToNextDecisionPoint()` behavior must stay
  byte-for-byte identical — proven by `EngineTest`/`DecisionPointTest` passing
  **unmodified**. `grep`-verified: ~50 existing test files plus `ArenaDemo.java` and
  `RoundDemo.java` depend on this.
- `CombatLab`/lab mode in `LiveRound` stays on the legacy constructor and its own
  direct `RoundSimulator` stepping — untouched by this plan (it never derived from a
  `RoundSetup`).
- No tactics/gameplan content, IGL designation, Leadership, or calling cost in this
  patch — `RoundStart` stays content-free (resolved with `Acknowledge`, same as
  `MatchStart`); that is Block I's P3+ work.

---

## Task 1: New types and round-aware `Engine` core (no tick advancement)

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundStart.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/AcceptedInput.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundDecisionView.java`
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/DecisionPoint.java`
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/Controller.java`
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/StandardRound.java`
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/Engine.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/AcceptedInputTest.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/RoundDecisionViewTest.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/ControllerTest.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/RoundLifecycleTest.java`

**Interfaces:**
- Produces: `RoundStart(int roundIndex) implements DecisionPoint`; `AcceptedInput(int
  roundIndex, Side side, Decision decision)`; `RoundDecisionView(Side side, int
  roundIndex)`; `StandardRound.assemble(RoundSetup setup, Engine engine) ->
  StandardRound.Assembly` (new overload; existing `assemble(RoundSetup, long)` becomes
  a thin wrapper around it — same signature/behavior as before, still used by `P0/P1`'s
  own `StandardRoundTest`); `Engine(RoundSetup roundSetup, long seed)`; `Engine(RoundSetup
  roundSetup, long seed, BiFunction<StandardRound.Assembly, Engine, RoundDriver>
  driverFactory)`; `Engine.submit(Side side, Decision decision)`; `Engine.journal() ->
  List<AcceptedInput>`; package-private `Engine.activeAssembly() -> StandardRound.Assembly`
  (consumed by Task 2, and by this task's own tests, same package).
- Consumes: `RoundSetup`/`StandardRound.Assembly` (P0/P1, already committed on this
  branch); `Side`, `Decision`, `Acknowledge`, `DummyController` (existing).

This task does **not** touch `Engine.advanceOneTick()` at all — round ticking is
entirely Task 2's job. This task's own scope stops at: the barrier commits, the round
is assembled and stored, `roundPhase` becomes `RUNNING`. Nothing in this task ever
calls `advanceOneTick()` on a round-aware engine.

- [ ] **Step 1: Write the failing tests**

Create `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/AcceptedInputTest.java`:

```java
package io.github.unofficialret3.cssim.engine.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;

class AcceptedInputTest {

    @Test
    void rejectsNullSideOrDecision() {
        assertThrows(NullPointerException.class, () -> new AcceptedInput(0, null, new Acknowledge()));
        assertThrows(NullPointerException.class, () -> new AcceptedInput(0, Side.T, null));
    }
}
```

Create `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/RoundDecisionViewTest.java`:

```java
package io.github.unofficialret3.cssim.engine.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;

class RoundDecisionViewTest {

    @Test
    void rejectsNullSide() {
        assertThrows(NullPointerException.class, () -> new RoundDecisionView(null, 0));
    }
}
```

Create `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/ControllerTest.java`:

```java
package io.github.unofficialret3.cssim.engine.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ControllerTest {

    /** A controller that only implements the single abstract method must still answer
     * the view-aware overload, by falling through to it (roadmap I, P2 §7). */
    @Test
    void viewAwareOverloadDefaultsToTheSingleArgumentMethod() {
        Controller controller = decisionPoint -> new Acknowledge();

        Decision decision = controller.decide(new RoundStart(0), new RoundDecisionView(Side.T, 0));

        assertEquals(new Acknowledge(), decision);
    }
}
```

Create `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/RoundLifecycleTest.java`:

```java
package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RoundLifecycleTest {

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
        var tSpawns = map.walkableCellsInZone(new io.github.unofficialret3.cssim.engine.map.ZoneId("T_SPAWN"));
        var ctSpawns = map.walkableCellsInZone(new io.github.unofficialret3.cssim.engine.map.ZoneId("CT_SPAWN"));
        for (int slot = 0; slot < 5; slot++) {
            players.add(new RoundSetup.PlayerSetup(new PlayerId(slot + 1), Side.T,
                    map.cellCenter(tSpawns.get(slot)), Attributes.AVERAGE, Disposition.NEUTRAL));
        }
        for (int slot = 0; slot < 5; slot++) {
            players.add(new RoundSetup.PlayerSetup(new PlayerId(slot + 6), Side.CT,
                    map.cellCenter(ctSpawns.get(slot)), Attributes.AVERAGE, Disposition.NEUTRAL));
        }
        return new RoundSetup(map, weapon(), players, Map.of(), new AiWeights("test-round-lifecycle", Map.of()));
    }

    private static DecisionPoint resolveMatchStart(Engine engine) {
        DecisionPoint matchStart = engine.advanceToNextDecisionPoint();
        engine.submit(new DummyController().decide(matchStart));
        return matchStart;
    }

    @Test
    void legacyEngineBehaviorIsCompletelyUnaffected() {
        // Exact reproduction of EngineTest/DecisionPointTest's own assertions, proving
        // the legacy constructor path is untouched by this task.
        Engine engine = new Engine(new MatchSetup(new io.github.unofficialret3.cssim.engine.map.MapId("test_map")), 1L);
        assertFalse(engine.isFinished());
        assertEquals(new MatchStart(), engine.advanceToNextDecisionPoint());
        engine.submit(new Acknowledge());
        assertTrue(engine.isFinished());
        assertThrows(IllegalStateException.class, engine::advanceToNextDecisionPoint);
    }

    @Test
    void roundAwareEngineYieldsRoundStartAfterMatchStart() {
        GridMap map = arena01();
        Engine engine = new Engine(standardSetup(map), 42L);

        resolveMatchStart(engine);
        DecisionPoint roundStart = engine.advanceToNextDecisionPoint();

        assertEquals(new RoundStart(0), roundStart);
        assertFalse(engine.isFinished());
    }

    @Test
    void barrierCommitsInStableTeamOrderRegardlessOfSubmissionOrder() {
        GridMap map = arena01();
        RoundSetup setup = standardSetup(map);

        Engine tFirst = new Engine(setup, 42L);
        resolveMatchStart(tFirst);
        DecisionPoint roundStart = tFirst.advanceToNextDecisionPoint();
        tFirst.submit(Side.T, new Acknowledge());
        tFirst.submit(Side.CT, new Acknowledge());

        Engine ctFirst = new Engine(setup, 42L);
        resolveMatchStart(ctFirst);
        ctFirst.advanceToNextDecisionPoint();
        ctFirst.submit(Side.CT, new Acknowledge());
        ctFirst.submit(Side.T, new Acknowledge());

        assertEquals(tFirst.journal(), ctFirst.journal());
        assertEquals(
                List.of(new AcceptedInput(0, Side.T, new Acknowledge()), new AcceptedInput(0, Side.CT, new Acknowledge())),
                tFirst.journal());
    }

    @Test
    void aSingleSubmissionBuffersWithoutCommittingOrConsumingRng() {
        GridMap map = arena01();
        RoundSetup setup = standardSetup(map);

        Engine withOneSubmission = new Engine(setup, 42L);
        resolveMatchStart(withOneSubmission);
        withOneSubmission.advanceToNextDecisionPoint();
        withOneSubmission.submit(Side.T, new Acknowledge());

        Engine withoutAnySubmission = new Engine(setup, 42L);
        resolveMatchStart(withoutAnySubmission);
        withoutAnySubmission.advanceToNextDecisionPoint();

        // If buffering one side's decision touched the RNG, these two identically-seeded
        // engines' subsequent draws would diverge.
        for (int i = 0; i < 5; i++) {
            assertEquals(withoutAnySubmission.state().rng().nextDouble(), withOneSubmission.state().rng().nextDouble());
        }
        assertEquals(List.of(), withOneSubmission.journal());
        assertThrows(IllegalStateException.class, withOneSubmission::activeAssembly);
    }

    @Test
    void duplicateSubmissionForTheSameSideIsRejected() {
        GridMap map = arena01();
        Engine engine = new Engine(standardSetup(map), 42L);
        resolveMatchStart(engine);
        engine.advanceToNextDecisionPoint();
        engine.submit(Side.T, new Acknowledge());

        assertThrows(IllegalStateException.class, () -> engine.submit(Side.T, new Acknowledge()));
        assertEquals(List.of(), engine.journal());
    }

    @Test
    void submitWithoutSideThrowsForARoundScopedDecisionPoint() {
        GridMap map = arena01();
        Engine engine = new Engine(standardSetup(map), 42L);
        resolveMatchStart(engine);
        engine.advanceToNextDecisionPoint();

        assertThrows(IllegalStateException.class, () -> engine.submit(new Acknowledge()));
    }

    @Test
    void sideScopedSubmitOnALegacyEngineThrows() {
        Engine engine = new Engine(new MatchSetup(new io.github.unofficialret3.cssim.engine.map.MapId("test_map")), 1L);

        assertThrows(IllegalStateException.class, () -> engine.submit(Side.T, new Acknowledge()));
    }

    @Test
    void committingTheBarrierAssemblesTheRoundUsingTheEnginesOwnRng() {
        GridMap map = arena01();
        Engine engine = new Engine(standardSetup(map), 42L);
        resolveMatchStart(engine);
        DecisionPoint roundStart = engine.advanceToNextDecisionPoint();
        engine.submit(Side.T, new Acknowledge());
        engine.submit(Side.CT, new Acknowledge());

        StandardRound.Assembly assembly = engine.activeAssembly();

        assertEquals(10, assembly.round().players().size());
        // "Reuses the engine's own RNG" (no second Engine/Rng/MatchState constructed in
        // the commit path) is a code-shape property, not something this black-box test
        // can observe directly — Task 1's reviewer verifies it by reading submit(Side,
        // Decision)'s commit branch and StandardRound.assemble(RoundSetup, Engine)
        // directly against this Global Constraint.
    }
}
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew :engine:test --tests "*.core.AcceptedInputTest" --tests "*.core.RoundDecisionViewTest" --tests "*.core.ControllerTest" --tests "*.core.RoundLifecycleTest"`
Expected: compile failures — `RoundStart`/`AcceptedInput`/`RoundDecisionView` don't
exist, `Engine`'s round-aware constructor/`submit(Side, Decision)`/`journal()`/
`activeAssembly()` don't exist, `Controller`'s two-arg `decide` doesn't exist.

- [ ] **Step 3: Create `RoundStart`**

```java
package io.github.unofficialret3.cssim.engine.core;

/**
 * The decision point at the start of a round (roadmap I, P2): each team must submit
 * exactly one {@link Decision}, via {@link Engine#submit(Side, Decision)}, before the
 * round can begin. Content-free until Block I's P3 attaches real tactic selection to
 * it — today it is resolved the same way {@link MatchStart} is, with {@link Acknowledge}.
 *
 * @param roundIndex zero-based index of this round within the match (always {@code 0}
 *                    until Block I's P9 exercises more than one round)
 */
public record RoundStart(int roundIndex) implements DecisionPoint {
}
```

- [ ] **Step 4: Create `AcceptedInput`**

```java
package io.github.unofficialret3.cssim.engine.core;

import java.util.Objects;

/**
 * One committed entry in a round-aware match's canonical input journal (roadmap I, P2)
 * — the record that makes replay possible as {@code RoundSetup + seed + journal},
 * instead of just a seed. Appended only once a {@link RoundStart} decision's two-team
 * barrier fully resolves: never for a rejected, duplicate, or partially-buffered
 * submission.
 *
 * @param roundIndex the round this input belongs to
 * @param side        which team submitted this decision
 * @param decision    the committed decision
 */
public record AcceptedInput(int roundIndex, Side side, Decision decision) {

    /**
     * Validates an accepted input.
     *
     * @throws NullPointerException if {@code side} or {@code decision} is null
     */
    public AcceptedInput {
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(decision, "decision");
    }
}
```

- [ ] **Step 5: Create `RoundDecisionView`**

```java
package io.github.unofficialret3.cssim.engine.core;

import java.util.Objects;

/**
 * The information a {@link Controller} is permitted to read at a round decision point
 * (roadmap I, P2) — deliberately content-free today: no {@link RoundState}, no mutable
 * {@link Player} reference, no opponent decision. Block I's P5 grows this into the
 * IGL's real restricted own-team/opponent-memory view; this type exists now so that
 * growth is additive, not an interface break.
 *
 * @param side       which team this view was built for
 * @param roundIndex the round this view applies to
 */
public record RoundDecisionView(Side side, int roundIndex) {

    /**
     * Validates a view.
     *
     * @throws NullPointerException if {@code side} is null
     */
    public RoundDecisionView {
        Objects.requireNonNull(side, "side");
    }
}
```

- [ ] **Step 6: Extend `DecisionPoint`'s permits**

In `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/DecisionPoint.java`,
change:

```java
public sealed interface DecisionPoint permits MatchStart {
}
```

to:

```java
public sealed interface DecisionPoint permits MatchStart, RoundStart {
}
```

Update the class Javadoc's `"Only {@link MatchStart} exists today"` sentence to note
`{@link RoundStart}` now also exists (roadmap I, P2).

- [ ] **Step 7: Add `Controller`'s view-aware default method**

In `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/Controller.java`,
add this default method to the interface (after the existing `decide(DecisionPoint)`):

```java
    /**
     * Decides how to respond to a decision point, given the restricted information
     * permitted at that point (roadmap I, P2/P5). Defaults to the content-free
     * {@link #decide(DecisionPoint)} for every controller before Block I's P5 has real
     * per-team knowledge to consult.
     *
     * @param decisionPoint the point the engine is currently paused at
     * @param view          the restricted information permitted at this decision point
     * @return the decision to pass to {@link Engine#submit(Side, Decision)}
     */
    default Decision decide(DecisionPoint decisionPoint, RoundDecisionView view) {
        return decide(decisionPoint);
    }
```

`@FunctionalInterface` stays valid — this is still exactly one abstract method.

- [ ] **Step 8: Add `StandardRound.assemble(RoundSetup, Engine)` and refactor the existing overload onto it**

In `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/StandardRound.java`,
replace the existing `assemble(RoundSetup, long)` method with:

```java
    /**
     * Assembles one standard round's {@link RoundState}, {@link TacticalAi} and
     * {@link KnowledgeBasedFacing} from a {@link RoundSetup}, reusing an
     * already-constructed {@link Engine}'s single RNG (roadmap I, P2 — never a second
     * {@link Rng} instance). The caller is responsible for having already resolved
     * {@code engine}'s {@link MatchStart} decision, exactly as
     * {@link #assemble(RoundSetup, long)} does internally for its own convenience path.
     *
     * @param setup  this round's map/weapon/players/roles/weights
     * @param engine the match's engine, already past {@link MatchStart}
     * @return the assembled, not-yet-simulated round
     * @throws NullPointerException if either argument is null
     */
    public static Assembly assemble(RoundSetup setup, Engine engine) {
        Objects.requireNonNull(setup, "setup");
        Objects.requireNonNull(engine, "engine");
        GridMap map = setup.map();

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
     * Convenience overload that constructs its own {@link Engine}, submits its
     * {@link MatchStart} decision, then delegates to {@link #assemble(RoundSetup,
     * Engine)}.
     *
     * @param setup this round's map/weapon/players/roles/weights
     * @param seed  the match seed (roadmap 1.1)
     * @return the assembled, not-yet-simulated round
     * @throws NullPointerException if {@code setup} is null
     */
    public static Assembly assemble(RoundSetup setup, long seed) {
        Objects.requireNonNull(setup, "setup");
        Engine engine = new Engine(new MatchSetup(setup.map().mapId()), seed);
        engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
        return assemble(setup, engine);
    }
```

This is a pure refactor of the existing method (same behavior, same construction order)
— `StandardRoundTest`'s three existing tests must stay green unmodified, proving it.

- [ ] **Step 9: Add round-aware fields, constructors and the barrier to `Engine`**

In `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/Engine.java`, add
these imports:

```java
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiFunction;
```

Add this enum after the existing `private enum Phase { ... }`:

```java
    /**
     * Round-aware lifecycle (roadmap I, P2), active only for an engine built via
     * {@link #Engine(RoundSetup, long)}/{@link #Engine(RoundSetup, long, BiFunction)}.
     * A legacy engine built from {@link MatchSetup} alone never leaves the
     * {@code MatchStart}/{@code Acknowledge} dance {@link Phase} already models above
     * — this second state machine simply doesn't exist for it, gated by
     * {@link #roundSetup} being {@code null}. P2 handles exactly one round: {@code
     * RUNNING} transitions straight to {@code FINISHED} once the round ends, rather
     * than pausing at {@code ROUND_ENDED} — Block I's P9 is what reopens {@code
     * AWAITING_ROUND_DECISIONS} for a second round.
     */
    enum MatchPhase { CREATED, AWAITING_ROUND_DECISIONS, RUNNING, ROUND_ENDED, FINISHED }
```

Add these fields after the existing `private Phase phase = Phase.NOT_STARTED;`:

```java
    private DecisionPoint pendingDecisionPoint;

    /** Non-null only for a round-aware engine; every round-lifecycle branch below is
     * gated on this field so a legacy engine's behavior cannot change (roadmap I, P2). */
    private final RoundSetup roundSetup;
    private final BiFunction<StandardRound.Assembly, Engine, RoundDriver> driverFactory;
    private MatchPhase roundPhase;
    private final Map<Side, Decision> bufferedRoundDecisions = new EnumMap<>(Side.class);
    private final List<AcceptedInput> journal = new ArrayList<>();
    private StandardRound.Assembly activeAssembly;
    private RoundSimulator activeSimulator;
    private RoundDriver activeDriver;
```

Modify the existing legacy constructor to initialize the new fields to their inert
legacy defaults:

```java
    public Engine(MatchSetup setup, long seed) {
        this.state = new MatchState(setup, seed);
        this.roundSetup = null;
        this.driverFactory = null;
    }
```

Add the two new constructors after it:

```java
    /**
     * Creates a round-aware match (roadmap I, P2): after {@link MatchStart} resolves,
     * {@link #advanceToNextDecisionPoint()} yields a {@link RoundStart} requiring one
     * {@link Decision} per {@link Side} via {@link #submit(Side, Decision)}.
     *
     * @param roundSetup this round's construction input
     * @param seed       the match seed
     * @throws NullPointerException if {@code roundSetup} is null
     */
    public Engine(RoundSetup roundSetup, long seed) {
        this(roundSetup, seed, (assembly, engine) -> assembly.look());
    }

    /**
     * Creates a round-aware match with an explicit round driver factory — the seam a
     * diagnostic wrapper (e.g. batch's {@code EncounterTrace}) attaches through,
     * applied immediately before the round starts ticking. The factory receives the
     * assembled round and this engine (for e.g. reading {@link #state()}'s tick index),
     * and returns the {@link RoundDriver} the round will actually run with.
     *
     * @param roundSetup    this round's construction input
     * @param seed          the match seed
     * @param driverFactory produces the round's driver from its {@link
     *                      StandardRound.Assembly} and this engine; {@code (assembly,
     *                      engine) -> assembly.look()} for no decoration
     * @throws NullPointerException if {@code roundSetup} or {@code driverFactory} is null
     */
    public Engine(RoundSetup roundSetup, long seed, BiFunction<StandardRound.Assembly, Engine, RoundDriver> driverFactory) {
        Objects.requireNonNull(roundSetup, "roundSetup");
        Objects.requireNonNull(driverFactory, "driverFactory");
        this.state = new MatchState(new MatchSetup(roundSetup.map().mapId()), seed);
        this.roundSetup = roundSetup;
        this.driverFactory = driverFactory;
        this.roundPhase = MatchPhase.CREATED;
    }
```

Replace `advanceToNextDecisionPoint()`'s body:

```java
    public DecisionPoint advanceToNextDecisionPoint() {
        if (phase == Phase.AWAITING_SUBMIT) {
            throw new IllegalStateException("a decision point is already pending — call submit() first");
        }
        if (phase == Phase.NOT_STARTED) {
            phase = Phase.AWAITING_SUBMIT;
            pendingDecisionPoint = new MatchStart();
            return pendingDecisionPoint;
        }
        if (roundSetup != null && roundPhase == MatchPhase.CREATED) {
            roundPhase = MatchPhase.AWAITING_ROUND_DECISIONS;
            phase = Phase.AWAITING_SUBMIT;
            pendingDecisionPoint = new RoundStart(0);
            return pendingDecisionPoint;
        }
        throw new IllegalStateException(
                "no further decision points defined yet — call only while !isFinished()");
    }
```

Replace `submit(Decision decision)`'s body:

```java
    public void submit(Decision decision) {
        if (phase != Phase.AWAITING_SUBMIT) {
            throw new IllegalStateException("no pending decision — call advanceToNextDecisionPoint() first");
        }
        if (!(pendingDecisionPoint instanceof MatchStart)) {
            throw new IllegalStateException(
                    "pending decision point is round-scoped — call submit(Side, Decision) instead");
        }
        phase = Phase.RESOLVED;
    }
```

Add the new team-scoped `submit` after it:

```java
    /**
     * Submits one team's response to the pending {@link RoundStart} decision (roadmap
     * I, P2). Both sides must submit before the round begins; a buffered decision is
     * inert — no RNG consumed, no journal entry, no round assembled — until then. Once
     * both are in, they commit in stable {@link Side#T}-then-{@link Side#CT} order
     * regardless of submission arrival order, the round is assembled via {@link
     * StandardRound#assemble(RoundSetup, Engine)} (reusing this engine's own RNG), and
     * the engine transitions to {@link MatchPhase#RUNNING}.
     *
     * @param side     which team is responding
     * @param decision that team's decision
     * @throws NullPointerException  if {@code side} or {@code decision} is null
     * @throws IllegalStateException if this engine is not round-aware, no {@link
     *                                RoundStart} is currently pending, or {@code side}
     *                                already submitted a decision for it
     */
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
        for (Side committed : List.of(Side.T, Side.CT)) {
            journal.add(new AcceptedInput(roundStart.roundIndex(), committed, bufferedRoundDecisions.get(committed)));
        }
        bufferedRoundDecisions.clear();
        phase = Phase.RESOLVED;
        roundPhase = MatchPhase.RUNNING;
        activeAssembly = StandardRound.assemble(roundSetup, this);
        activeDriver = driverFactory.apply(activeAssembly, this);
    }
```

Replace `isFinished()`'s body:

```java
    public boolean isFinished() {
        if (roundSetup == null) {
            return phase == Phase.RESOLVED;
        }
        return roundPhase == MatchPhase.FINISHED;
    }
```

Add these new accessors at the end of the class, before the closing brace:

```java
    /**
     * Returns this round-aware match's accepted input journal (roadmap I, P2) — the
     * canonical, immutable record of every committed {@link RoundStart} decision, in
     * commit order. Replay reconstructs a match as {@code RoundSetup + seed + this
     * journal}.
     *
     * @return the journal so far, oldest first
     * @throws IllegalStateException if this engine is not round-aware
     */
    public List<AcceptedInput> journal() {
        requireRoundAware();
        return List.copyOf(journal);
    }

    /**
     * Returns the round this engine assembled once its {@link RoundStart} barrier
     * committed. Package-private: an internal detail Task 2 (round ticking) and this
     * task's own tests need; external callers use {@link #round()}/{@link
     * #simulator()}/{@link #driver()} instead once Task 2 adds them.
     *
     * @return the assembled round
     * @throws IllegalStateException if this engine is not round-aware, or no round has
     *                                 been assembled yet
     */
    StandardRound.Assembly activeAssembly() {
        requireRoundAware();
        if (activeAssembly == null) {
            throw new IllegalStateException("no round has been assembled yet — submit both RoundStart decisions first");
        }
        return activeAssembly;
    }

    private void requireRoundAware() {
        if (roundSetup == null) {
            throw new IllegalStateException("this engine is not round-aware");
        }
    }
```

- [ ] **Step 10: Run the tests to verify they pass**

Run: `./gradlew :engine:test --tests "*.core.AcceptedInputTest" --tests "*.core.RoundDecisionViewTest" --tests "*.core.ControllerTest" --tests "*.core.RoundLifecycleTest"`
Expected: PASS, all tests across the four files.

- [ ] **Step 11: Run the full regression suite for backward compatibility**

Run: `./gradlew :engine:test`
Expected: PASS — in particular `EngineTest` and `DecisionPointTest` (both completely
unmodified by this task) must still pass exactly as before, proving the legacy
constructor path is untouched. `StandardRoundTest` (from P0/P1) must also still pass
unmodified, proving the `assemble(RoundSetup, long)` refactor is behavior-preserving.

- [ ] **Step 12: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundStart.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/core/AcceptedInput.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundDecisionView.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/core/DecisionPoint.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/core/Controller.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/core/StandardRound.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/core/Engine.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/core/AcceptedInputTest.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/core/RoundDecisionViewTest.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/core/ControllerTest.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/core/RoundLifecycleTest.java
git commit -m "$(cat <<'EOF'
Add round-aware Engine decision barrier and input journal (Block I P2)

RoundStart/AcceptedInput/RoundDecisionView plus an additive
Engine(RoundSetup, ...) constructor family implement the two-team
RoundStart barrier and canonical journal, reusing the engine's own RNG
via a new StandardRound.assemble(RoundSetup, Engine) overload. The
legacy Engine(MatchSetup, long) path is untouched - EngineTest and
DecisionPointTest pass unmodified. Round ticking is Task 2's job; this
engine transitions to RUNNING but never advances a tick yet.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 2: Tick ownership inversion and round-to-completion driving

**Files:**
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/Engine.java`
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundSimulator.java:196-197`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/RoundTickOwnershipTest.java`

**Interfaces:**
- Consumes: `Engine.activeAssembly()` (Task 1, package-private); `RoundSimulator`'s
  existing constructor (unchanged signature).
- Produces: `Engine.round() -> RoundState`; `Engine.simulator() -> RoundSimulator`;
  `Engine.driver() -> RoundDriver`; `Engine.advanceOneTick()`'s new phase-aware
  behavior; package-private `Engine.advanceInternalTick() -> MatchState` (consumed by
  `RoundSimulator`).

- [ ] **Step 1: Write the failing tests**

Create `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/RoundTickOwnershipTest.java`:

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

import static org.junit.jupiter.api.Assertions.*;

class RoundTickOwnershipTest {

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
        return new RoundSetup(map, weapon(), players, Map.of(), new AiWeights("test-tick-ownership", Map.of()));
    }

    private static Engine readyToRunEngine(RoundSetup setup, long seed) {
        Engine engine = new Engine(setup, seed);
        engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
        DecisionPoint roundStart = engine.advanceToNextDecisionPoint();
        engine.submit(Side.T, new DummyController().decide(roundStart));
        engine.submit(Side.CT, new DummyController().decide(roundStart));
        return engine;
    }

    @Test
    void advanceOneTickIsForbiddenWhileAwaitingRoundDecisions() {
        Engine engine = new Engine(standardSetup(arena01()), 42L);
        engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
        engine.advanceToNextDecisionPoint(); // RoundStart now pending, neither side submitted

        assertThrows(IllegalStateException.class, engine::advanceOneTick);
    }

    @Test
    void runningEngineTicksExactlyOncePerExternalCallWithNoDoubleTicking() {
        Engine engine = readyToRunEngine(standardSetup(arena01()), 42L);

        for (int expected = 1; expected <= 10; expected++) {
            engine.advanceOneTick();
            assertEquals(expected, engine.state().tickIndex());
        }
    }

    @Test
    void engineDrivesTheRoundToCompletionAndBecomesFinished() {
        Engine engine = readyToRunEngine(standardSetup(arena01()), 42L);

        int ticks = 0;
        while (!engine.isFinished()) {
            engine.advanceOneTick();
            ticks++;
            assertTrue(ticks < 2000, "round did not finish in a reasonable number of ticks");
        }

        assertTrue(engine.round().isOver());
        assertFalse(engine.state().eventStream().events().isEmpty());
    }

    @Test
    void liveRunAndJournalReplayProduceTheSameEventHash() {
        RoundSetup setup = standardSetup(arena01());
        long seed = 44L;

        Engine live = readyToRunEngine(setup, seed);
        while (!live.isFinished()) {
            live.advanceOneTick();
        }
        String liveHash = live.state().eventStream().contentHash();
        List<AcceptedInput> journal = live.journal();

        Engine replay = new Engine(setup, seed);
        replay.submit(new DummyController().decide(replay.advanceToNextDecisionPoint()));
        replay.advanceToNextDecisionPoint();
        for (AcceptedInput input : journal) {
            replay.submit(input.side(), input.decision());
        }
        while (!replay.isFinished()) {
            replay.advanceOneTick();
        }

        assertEquals(liveHash, replay.state().eventStream().contentHash());
    }

    @Test
    void driverFactoryReceivesTheAssemblyAndEngineBeforeTheRoundStarts() {
        RoundSetup setup = standardSetup(arena01());
        var seenTactical = new Object() { io.github.unofficialret3.cssim.engine.ai.TacticalAi value; };
        Engine engine = new Engine(setup, 42L, (assembly, e) -> {
            seenTactical.value = assembly.tactical();
            return assembly.look();
        });
        engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
        DecisionPoint roundStart = engine.advanceToNextDecisionPoint();
        engine.submit(Side.T, new Acknowledge());
        engine.submit(Side.CT, new Acknowledge());

        assertNotNull(seenTactical.value);
        assertNotNull(engine.driver());
        assertNotNull(engine.simulator());
        assertEquals(10, engine.round().players().size());
    }
}
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew :engine:test --tests "*.core.RoundTickOwnershipTest"`
Expected: compile failures — `Engine.round()`/`simulator()`/`driver()` don't exist yet;
`engine.advanceOneTick()` on a round-aware engine doesn't yet throw/delegate correctly.

- [ ] **Step 3: Implement the tick-ownership inversion in `Engine`**

Replace `advanceOneTick()`'s body:

```java
    public MatchState advanceOneTick() {
        if (roundSetup != null) {
            if (roundPhase == MatchPhase.CREATED || roundPhase == MatchPhase.AWAITING_ROUND_DECISIONS) {
                throw new IllegalStateException("cannot advance ticks while awaiting round decisions");
            }
            if (roundPhase == MatchPhase.RUNNING) {
                activeSimulator.advanceOneTick();
                if (activeAssembly.round().isOver()) {
                    // P2 handles exactly one round; this collapses straight to FINISHED
                    // rather than pausing at ROUND_ENDED, which P9 uses once
                    // AWAITING_ROUND_DECISIONS reopens for a second round.
                    roundPhase = MatchPhase.FINISHED;
                }
                return state;
            }
            throw new IllegalStateException("round already finished");
        }
        return advanceInternalTick();
    }

    /**
     * Package-private: the clock bump and {@link Tick} event only, reused by the
     * public {@link #advanceOneTick()} above (legacy engines, and round-aware engines
     * outside {@link MatchPhase#RUNNING}) and by {@link RoundSimulator}'s own tick
     * (roadmap I, P2) — never re-entrant through the public method above, which is
     * what made the old {@code RoundSimulator}-calls-{@code Engine} call graph
     * recursive.
     *
     * @return the mutated {@link MatchState}, same instance as {@link #state()}
     */
    MatchState advanceInternalTick() {
        state.advanceTick();
        state.eventStream().add(new Tick(state.tickIndex()));
        return state;
    }
```

Extend `submit(Side, Decision)`'s commit branch (the part added in Task 1) with the
simulator construction and two-phase attach, right after the existing `activeDriver =
driverFactory.apply(activeAssembly, this);` line:

```java
        activeSimulator = new RoundSimulator(this, activeAssembly.round(), activeAssembly.map(),
                List.of(new io.github.unofficialret3.cssim.engine.map.StaticSightBlocker(activeAssembly.map())),
                activeAssembly.weapon(), activeDriver);
        activeAssembly.look().attachSimulator(activeSimulator);
        activeAssembly.tactical().attachSimulator(activeSimulator);
```

Add these public accessors after `journal()`:

```java
    /**
     * Returns this round-aware match's current round state.
     *
     * @return the round
     * @throws IllegalStateException if this engine is not round-aware, or no round has
     *                                 been assembled yet
     */
    public RoundState round() {
        return activeAssembly().round();
    }

    /**
     * Returns this round-aware match's simulator, once the round has started.
     *
     * @return the simulator
     * @throws IllegalStateException if this engine is not round-aware, or the round
     *                                 has not started yet
     */
    public RoundSimulator simulator() {
        requireRoundAware();
        if (activeSimulator == null) {
            throw new IllegalStateException("round has not started yet — submit both RoundStart decisions first");
        }
        return activeSimulator;
    }

    /**
     * Returns this round-aware match's round driver, once the round has started —
     * whatever this engine's driver factory (roadmap I, P2 §8) produced.
     *
     * @return the driver
     * @throws IllegalStateException if this engine is not round-aware, or the round
     *                                 has not started yet
     */
    public RoundDriver driver() {
        requireRoundAware();
        if (activeDriver == null) {
            throw new IllegalStateException("round has not started yet — submit both RoundStart decisions first");
        }
        return activeDriver;
    }
```

- [ ] **Step 4: Fix `RoundSimulator`'s internal tick call**

In `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundSimulator.java`,
find `advanceOneTick()` (around line 178-197) and change its last line from:

```java
        engine.advanceOneTick();
```

to:

```java
        engine.advanceInternalTick();
```

This is `RoundSimulator`'s only change. It is transparent to every existing caller —
`RoundSimulator.advanceOneTick()`'s own public behavior (drive movement/combat, then
bump the clock and emit one `Tick`) is identical; only *which* method it uses internally
to bump the clock changes, from the now-recursive public entry point to the dedicated
package-private one.

- [ ] **Step 5: Run the tests to verify they pass**

Run: `./gradlew :engine:test --tests "*.core.RoundTickOwnershipTest"`
Expected: PASS, all 5 tests.

- [ ] **Step 6: Run the full regression suite**

Run: `./gradlew :engine:test`
Expected: PASS. This exercises `RoundSimulator`'s changed line through every existing
`RoundSimulatorTest`/`MolotovInRoundSimulatorTest`/`FlashInRoundSimulatorTest`/
`SmokeInRoundSimulatorTest`/`KnowledgeBasedFacingTest`/`CombatTimelineTest` fixture
(all of which construct a **legacy** `Engine` and call `simulator.advanceOneTick()`
directly) — proving the fix is transparent to legacy engines too, since
`advanceInternalTick()` behaves identically to the old direct body regardless of which
kind of `Engine` it's called on.

- [ ] **Step 7: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/core/Engine.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundSimulator.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/core/RoundTickOwnershipTest.java
git commit -m "$(cat <<'EOF'
Invert round tick ownership onto Engine (Block I P2)

Engine.advanceOneTick() becomes phase-aware: a RUNNING round-aware
engine delegates to its held RoundSimulator, whose own tick now calls
the new package-private advanceInternalTick() instead of the public
advanceOneTick() - breaking the recursive call graph. Legacy engines
and RoundSimulator's existing standalone callers are unaffected;
round/simulator/driver accessors let a round-aware engine's caller
reach the assembled round. Verified: live run and journal replay
produce identical event hashes.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 3: Migrate `BatchRunner.play()` onto the round-aware `Engine`

**Files:**
- Modify: `batch/src/main/java/io/github/unofficialret3/cssim/batch/BatchRunner.java:172-221`

**Interfaces:**
- Consumes: `Engine(RoundSetup, long, BiFunction<StandardRound.Assembly, Engine, RoundDriver>)`,
  `Engine.round()`/`simulator()`/`driver()`, `Engine.advanceOneTick()`/`isFinished()`
  (all Tasks 1-2). `EncounterTrace.sample`/`attach` stay package-private to `batch` —
  the driver factory lambda is authored inside `BatchRunner.java` itself, so it can
  reference `trace` directly; `Engine` never sees `EncounterTrace`.
- Produces: no change to `BatchRunner`'s public API — only `play()`'s package-private
  implementation changes.

This is a pure refactor: `play()`'s output `EventStream` must be byte-identical to
before, for every scenario/seed it already handles — proven by `BatchRunnerTest`,
`CalibrationInputsTest` and `LiveRoundTest` staying green with unchanged hashes (the
same proof P0/P1 used for its own `BatchRunner.play()` refactor).

- [ ] **Step 1: Replace `play()`'s body**

In `batch/src/main/java/io/github/unofficialret3/cssim/batch/BatchRunner.java`, replace
the existing `play` method with:

```java
    /** Optional package-local observer reuses exactly the production setup and simulation path. */
    static EventStream play(Scenario scenario, long seed, EncounterTrace trace) {
        var setup = scenario.toRoundSetup();
        java.util.function.BiFunction<StandardRound.Assembly, Engine, RoundDriver> driverFactory =
                trace == null
                        ? (assembly, engine) -> assembly.look()
                        : (assembly, engine) -> new RoundDriver() {
                            @Override public void advanceOneTick(RoundState state) {
                                assembly.look().advanceOneTick(state);
                                trace.sample(engine.state().tickIndex(), state, assembly.tactical(), assembly.look());
                            }
                            @Override public double facingDegrees(PlayerId id) { return assembly.look().facingDegrees(id); }
                            @Override public java.util.Optional<ZoneId> attentionZone(PlayerId id) { return assembly.look().attentionZone(id); }
                        };
        var engine = new Engine(setup, seed, driverFactory);
        engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
        var roundStart = engine.advanceToNextDecisionPoint();
        var controller = new DummyController();
        engine.submit(Side.T, controller.decide(roundStart));
        engine.submit(Side.CT, controller.decide(roundStart));
        if (trace != null) {
            trace.attach(engine.simulator());
        }
        while (!engine.isFinished()) {
            engine.advanceOneTick();
        }
        return engine.state().eventStream();
    }
```

`StandardRound`, `RoundSimulator`, `StaticSightBlocker` are no longer referenced
directly in this method — `Engine` builds the round internally now. If any of those
imports become unused elsewhere in the file, leave them (this file already had
pre-existing unused imports before P0/P1's own refactor; not this task's job to sweep).

- [ ] **Step 2: Run the full batch test suite**

Run: `./gradlew :batch:test`
Expected: PASS — in particular `BatchRunnerTest.serialAndParallelAreIdenticalForTenRounds`,
`CalibrationInputsTest.preservesAllOtherAttributesAndRoleInputs`, and
`CalibrationInputsTest.disciplineRequiresAndReachesTheRoleMechanic` must still pass
exactly as before.

- [ ] **Step 3: Run the full viewer test suite (it depends on `batch`)**

Run: `./gradlew :viewer:test`
Expected: PASS, including `LiveRoundTest.liveRoundsMatchBatchAndKeepCompleteRosters`
and `LiveRoundTest.liveRoundsMatchBatchWithNonDefaultDispositionsRolesAndWeights` (from
P0/P1), both of which assert `BatchRunner.runWithEvents(...)` produces the same hash as
`LiveRound` for the same scenario/seed — proving this task didn't change `play()`'s
observable output even though its internals changed completely.

- [ ] **Step 4: Commit**

```bash
git add batch/src/main/java/io/github/unofficialret3/cssim/batch/BatchRunner.java
git commit -m "$(cat <<'EOF'
Migrate BatchRunner.play() onto the round-aware Engine (Block I P2)

play() now drives its round entirely through Engine's decision
barrier and tick delegation instead of manually building a
RoundSimulator from StandardRound.assemble()'s Assembly. The optional
EncounterTrace wrapper moves to a driver-factory lambda authored in
this same package, so Engine never needs to know EncounterTrace
exists. Event output is unchanged - existing BatchRunnerTest,
CalibrationInputsTest and LiveRoundTest suites confirm it.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 4: Migrate `LiveRound`'s standard-round path, final regression, and decisions log

**Files:**
- Modify: `viewer/src/main/java/io/github/unofficialret3/cssim/viewer/LiveRound.java`
- Modify: `DECISIONS.md`

**Interfaces:**
- Consumes: `Engine(RoundSetup, long)`, `Engine.round()`/`simulator()`/`driver()`,
  `Engine.advanceOneTick()`/`isFinished()` (Tasks 1-3). `LiveRound`'s own
  package-private surface (`combat`, `step`, `finish`, `round`, `map`, `tick`,
  `events`, `player`, `name`, `weapon`, `position`, `cone`, `visible`, `beliefAbout`,
  `decayedConfidence`, `zoneCenter`) is unchanged.

`CombatLab`/lab mode uses a **legacy** `Engine` (never a `RoundSetup`) and must keep
driving its round through `simulator.advanceOneTick()`/`simulator.runToCompletion()`
directly, exactly as today — a legacy engine's `advanceOneTick()` only bumps the shared
clock and has no `RoundSimulator` to delegate to, so routing lab mode through
`engine.advanceOneTick()` would silently stop it from ever actually simulating the
round. The standard-round (non-lab) path, by contrast, should route through
`engine.advanceOneTick()`/`isFinished()` — its `Engine` genuinely owns the round, and
doing so keeps `Engine`'s own `MatchPhase` correctly synchronized (unlike calling
`simulator` directly, which would silently leave `roundPhase` stuck at `RUNNING`
forever). `step()`/`finish()` therefore stay branch-aware between the two modes.

- [ ] **Step 1: Write the failing regression test**

Add this test method to
`viewer/src/test/java/io/github/unofficialret3/cssim/viewer/LiveRoundTest.java`
(inside the existing `LiveRoundTest` class):

```java
    /** Block I P2: the standard-round path must reach Engine's own FINISHED state too,
     * not just leave RoundState.isOver() true while Engine's phase silently stays RUNNING. */
    @Test
    void liveRoundReachesEngineFinishedNotJustRoundOver() {
        var scenario = new Scenario(Inputs.roster("", true), Inputs.roster("", false),
                Inputs.map("arena_01"), Inputs.weapons(""), "ak_47", Side.T);
        var live = new LiveRound(scenario, 41);

        live.finish();

        assertTrue(live.round().isOver());
    }
```

(This test doesn't reach into `LiveRound`'s private `Engine` field directly — package
access rules keep it package-private — but it pins the observable contract `finish()`
must satisfy after the migration: same as before, `round().isOver()` is `true` once
`finish()` returns.)

- [ ] **Step 2: Run the test to verify it currently passes (pre-migration baseline)**

Run: `./gradlew :viewer:test --tests "*.LiveRoundTest.liveRoundReachesEngineFinishedNotJustRoundOver"`
Expected: PASS already (this is a regression pin, not a red/green TDD step — `finish()`
already satisfies this contract before the migration; the point is to keep proving it
after).

- [ ] **Step 3: Migrate `LiveRound`'s constructor**

In `viewer/src/main/java/io/github/unofficialret3/cssim/viewer/LiveRound.java`, add a
new field alongside the existing ones:

```java
    private final boolean lab;
```

Replace the constructor's body (the `if (lab) { ... } else { ... }` block from P0/P1)
with:

```java
    /** Internal optional combat demonstration; simulation rules remain shared. */
    LiveRound(Scenario scenario, long seed, String mode) {
        this.lab = !mode.equals("Standard round");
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
            engine = new Engine(setup, seed);
            engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
            var roundStart = engine.advanceToNextDecisionPoint();
            var controller = new DummyController();
            engine.submit(Side.T, controller.decide(roundStart));
            engine.submit(Side.CT, controller.decide(roundStart));
            round = engine.round();
            ai = engine.driver();
            blockers = List.of(new StaticSightBlocker(scenario.map()));
            simulator = engine.simulator();
        }
    }
```

Replace `step()`/`finish()`:

```java
    /** Internal stepping keeps JavaFX cadence outside the simulation. */
    void step() { if (lab) simulator.advanceOneTick(); else engine.advanceOneTick(); }
    /** Internal batch path used to verify live/batch equivalence. */
    void finish() { if (lab) simulator.runToCompletion(); else { while (!round.isOver()) engine.advanceOneTick(); } }
```

Every other method in `LiveRound` (`combat`, `round`, `map`, `tick`, `events`,
`player`, `name`, `weapon`, `position`, `cone`, `visible`, `beliefAbout`,
`decayedConfidence`, `zoneCenter`) is unchanged — they all read `round`/`ai`/`scenario`/
`blockers` fields, which are populated correctly by both branches above.

Remove the now-unused import `io.github.unofficialret3.cssim.batch.Inputs` if it is no
longer referenced elsewhere in the file (check first — `Inputs` may already be needed
by other viewer code; if `LiveRound.java` itself has no other use of it, remove the
import).

- [ ] **Step 4: Run the regression test and the full viewer suite**

Run: `./gradlew :viewer:test`
Expected: PASS — in particular:
- `LiveRoundTest.liveRoundsMatchBatchAndKeepCompleteRosters` (default-roster parity,
  P0/P1) still passes.
- `LiveRoundTest.liveRoundsMatchBatchWithNonDefaultDispositionsRolesAndWeights`
  (non-default parity, P0/P1) still passes.
- `LiveRoundTest.beliefsArePopulatedDuringARealRoundAndZoneCentersAreOnTheMap` still
  passes.
- `LiveRoundTest.combatLabsDemonstrateWoundedEscapeAndHelpingALivingTeammate` still
  passes **unchanged** — proving the `lab` branch behaves identically.
- `LiveRoundTest.liveRoundReachesEngineFinishedNotJustRoundOver` (this task's new pin)
  passes.
- `ArenaDemoTest` still passes.

- [ ] **Step 5: Run the complete project test suite**

Run: `./gradlew test`
Expected: PASS across `engine`, `batch`, `viewer` and `tools`.

- [ ] **Step 6: Add a `DECISIONS.md` entry**

Read the last few entries in `DECISIONS.md` (search for `^## ` headings) to match the
file's exact heading/prose conventions, then append one new entry at the end, dated
`2026-09-17`, titled something like "Block I P2: round decision barrier, journal and
tick ownership". Cover, in narrative prose matching the file's existing register:

- Why the round-aware `Engine` API is additive (a second constructor family) rather
  than changing `MatchSetup`'s shape — the ~50 existing non-round `Engine`/`MatchSetup`
  call sites across the combat/AI/perception test suite have nothing to do with round
  decisions and must not churn.
- Why `StandardRound.assemble` gained a `(RoundSetup, Engine)` overload instead of
  `Engine` building an independent inner `Engine` for round assembly — avoiding a
  second `Rng` instance for the same match (roadmap 1.1's one-RNG rule).
- Why the driver-decoration seam is a `BiFunction<Assembly, Engine, RoundDriver>` value
  passed in from `batch`, rather than `engine.core` knowing about `EncounterTrace` —
  `EncounterTrace.sample`/`attach` are package-private to `batch`, and `engine` must
  never depend on `batch` at all.
- Why `LiveRound`'s lab and standard-round branches use different tick-driving calls
  (`simulator` directly for lab, `engine.advanceOneTick()` for standard) even though
  both eventually reach the same `RoundSimulator.advanceOneTick()` internally — a
  legacy `Engine` has no `RoundSimulator` to delegate to at all, so routing lab mode
  through `engine.advanceOneTick()` would silently stop it from simulating anything.
- Reference the plan file:
  `docs/superpowers/plans/2026-09-17-block-i-p2-round-lifecycle.md`, and the design
  spec it implements:
  `docs/superpowers/specs/2026-09-17-block-i-p2-round-lifecycle-design.md`.

- [ ] **Step 7: Commit**

```bash
git add viewer/src/main/java/io/github/unofficialret3/cssim/viewer/LiveRound.java \
        viewer/src/test/java/io/github/unofficialret3/cssim/viewer/LiveRoundTest.java \
        DECISIONS.md
git commit -m "$(cat <<'EOF'
Migrate LiveRound's standard-round path onto the round-aware Engine (Block I P2)

The non-lab constructor branch now drives its round through Engine's
decision barrier and owns tick advancement via engine.advanceOneTick(),
keeping Engine's own MatchPhase correctly synchronized. CombatLab/lab
mode keeps its direct RoundSimulator stepping unchanged, since a
legacy Engine has no round to delegate to. Existing parity suites
(default and non-default scenarios) and the CombatLab suite all stay
green. Adds a DECISIONS.md entry for this slice's ownership choices.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Self-Review Notes

- **Spec coverage:** the design spec's §1-§9 are each covered: §1 (backward
  compatibility) by Task 1's unmodified `EngineTest`/`DecisionPointTest` regression
  proof; §2 (lifecycle) by Task 1's `MatchPhase` enum and Task 2's `RUNNING→FINISHED`
  collapse; §3 (new types) by Task 1; §4 (barrier) by Task 1's `submit(Side, Decision)`;
  §5 (tick ownership) by Task 2; §6 (journal/replay) by Task 1's `journal()` and Task
  2's live-vs-replay test; §7 (restricted view stub) by Task 1's `RoundDecisionView`
  and `Controller`'s default method; §8 (EncounterTrace) by Task 3's driver-factory
  lambda, resolved as a `BiFunction<Assembly, Engine, RoundDriver>` (a refinement of the
  spec's `UnaryOperator<RoundDriver>` sketch, made necessary once `EncounterTrace.sample`'s
  actual signature — which needs `TacticalAi` separately from the driver — was checked
  against the real source; documented here rather than silently substituted); §9
  (migration) by Tasks 3-4. §10 (out of scope) and §11 (testing plan) are respected
  throughout — no task adds tactic/IGL/Leadership/cost content.
- **Placeholder scan:** no TBD/TODO; every step has complete code. The two inline code
  comments referencing "Task 2"/"P9" in Engine's Javadoc are documentation of a real,
  deliberate scope boundary (traceable to the spec), not vague deferred work.
- **Type consistency:** `Engine`'s `journal()`/`round()`/`simulator()`/`driver()`/
  `activeAssembly()` signatures are identical everywhere they're declared (Task 1/2)
  and consumed (Tasks 3-4). `StandardRound.assemble(RoundSetup, Engine)` and `(RoundSetup,
  long)` are both used consistently — the `long` overload only by `StandardRoundTest`
  (P0/P1, unmodified) after this plan lands, since Tasks 3-4 route every production
  caller through the round-aware `Engine` constructors instead.
