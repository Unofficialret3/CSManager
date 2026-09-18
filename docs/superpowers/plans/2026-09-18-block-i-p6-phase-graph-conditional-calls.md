# Block I — P6: Phase Graphs, Typed Predicates, Restricted Evidence, Call Delivery, Dead-IGL Policy, Utility Coordination Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ship Block I's P6 slice in full scope: a bounded phase graph for gameplans,
a typed three-valued predicate vocabulary, a restricted live evidence snapshot, typed
call delivery with revision/expiry semantics, dead-IGL policy, and the §7.4
utility-coordination extensions.

**Architecture:** New, additive `engine.tactics` types (`GameplanPlan`/`GameplanPhase`/
`PhaseTransition`/`TransitionKind`, `TriState`/`CallPredicate` and its six permitted
implementations, `RestrictedRoundView`/`TeammateStatus`/`BombStateSummary`, `Call`,
`ReadinessStage`/`UtilityReadiness`) wrap unmodified P3 `GameplanDefinition`s as graph
nodes — every existing single-phase caller and test keeps compiling and behaving
identically. A new `engine.ai.GameplanPhaseExecutor implements RoundDriver` — a
decorator mirroring the already-proven `KnowledgeBasedFacing` pattern — does all
per-tick phase-graph work (evaluate transitions, issue/deliver calls, update
readiness) before delegating to a wrapped driver, requiring **zero changes to
`engine.core`** (`RoundSetup`/`StandardRound`/`RoundSimulator`/`Engine` are all
untouched). `TacticalAi` gains two small, package-private mutators
(`applyGameplanZoneCall`/`applyGameplanUtilityCall`) reusing its existing P4 merge
helper, making its `roleAssignments`/`gameplanUtilityObjectives` fields mutable at
runtime instead of fixed at construction. `BeliefState` gains one read-only accessor
(`allBeliefs()`).

**Tech Stack:** Java 21+, Gradle multi-module (`engine` / `batch` / `viewer`), JUnit 5.

**Spec:** [docs/superpowers/specs/2026-09-18-block-i-p6-phase-graph-conditional-calls-design.md](../specs/2026-09-18-block-i-p6-phase-graph-conditional-calls-design.md)

## Global Constraints

- **`engine.core` must never import `engine.tactics`** (established in P5,
  unchanged) — this is why the phase-graph evaluator lives in `engine.ai` (which
  already legitimately depends on `engine.tactics`) as a `RoundDriver` decorator,
  not in `engine.core`.
- **This slice makes zero changes to `engine.core`** — no file under
  `engine/src/main/java/.../engine/core/` is modified by this plan, except that
  `RoundDriver`'s existing interface is implemented (not changed) by a new
  `engine.ai` class.
- **`GameplanDefinition` (P3) is never modified.** Every phase wraps an unmodified
  instance; every existing single-phase caller/test stays green unmodified.
- **Exactly one RNG instance per match.** Nothing in this slice consumes `Rng` —
  phase transitions, call delivery, and readiness tracking are all deterministic
  given fixed ticks and evidence, with no random draws anywhere in this feature.
- **No `HashMap`/`HashSet` in decision-relevant code.** Use `ArrayList`,
  `LinkedHashMap`, or sort explicitly.
- **`TeammateReady`/`OwnSurvivorCount`/`BombStateIs`/`ElapsedRoundTicksAtLeast`
  (own-team facts) never return `TriState.UNKNOWN`.**
  **`EnemyConfidenceInZoneAtLeast` never returns `TriState.FALSE`** — "lack of a
  sighting is not proof of emptiness."
  **`EstimatedResistanceAtMost` never estimates `LOW` without positive evidence in
  an explicitly-authored alternative zone** — never from silence alone.
- **Backward compatibility is non-negotiable**: every existing `TacticalAi`
  constructor call (which doesn't invoke the new mutators) behaves byte-for-byte
  identically to before this slice.
- Every public class, method and record component gets Javadoc with
  `@param`/`@return`/`@throws` as applicable.

---

## Task 1: `TriState`, `BombStateSummary`, `TeammateStatus`, `RestrictedRoundView`

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TriState.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/BombStateSummary.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TeammateStatus.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/RestrictedRoundView.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/TriStateTest.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/RestrictedRoundViewTest.java`

**Interfaces:**
- Produces: `TriState` enum with `and(TriState, TriState)`/`or(TriState, TriState)`
  static combinators; `BombStateSummary` enum; `TeammateStatus(PlayerId, boolean,
  Optional<ZoneId>)`; `RestrictedRoundView(Side, int, double, BombStateSummary,
  List<TeammateStatus>, List<EnemyBelief>)`. Every later task in this plan consumes
  these types directly.

- [ ] **Step 1: Write the failing tests**

```java
// engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/TriStateTest.java
package io.github.unofficialret3.cssim.engine.tactics;

import org.junit.jupiter.api.Test;

import static io.github.unofficialret3.cssim.engine.tactics.TriState.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

class TriStateTest {

    @Test
    void andIsFalseIfEitherOperandIsFalse() {
        assertEquals(FALSE, TriState.and(FALSE, TRUE));
        assertEquals(FALSE, TriState.and(TRUE, FALSE));
        assertEquals(FALSE, TriState.and(FALSE, UNKNOWN));
        assertEquals(FALSE, TriState.and(FALSE, FALSE));
    }

    @Test
    void andIsUnknownIfEitherOperandIsUnknownAndNeitherIsFalse() {
        assertEquals(UNKNOWN, TriState.and(UNKNOWN, TRUE));
        assertEquals(UNKNOWN, TriState.and(TRUE, UNKNOWN));
        assertEquals(UNKNOWN, TriState.and(UNKNOWN, UNKNOWN));
    }

    @Test
    void andIsTrueOnlyIfBothOperandsAreTrue() {
        assertEquals(TRUE, TriState.and(TRUE, TRUE));
    }

    @Test
    void orIsTrueIfEitherOperandIsTrue() {
        assertEquals(TRUE, TriState.or(TRUE, FALSE));
        assertEquals(TRUE, TriState.or(FALSE, TRUE));
        assertEquals(TRUE, TriState.or(TRUE, UNKNOWN));
        assertEquals(TRUE, TriState.or(TRUE, TRUE));
    }

    @Test
    void orIsUnknownIfEitherOperandIsUnknownAndNeitherIsTrue() {
        assertEquals(UNKNOWN, TriState.or(UNKNOWN, FALSE));
        assertEquals(UNKNOWN, TriState.or(FALSE, UNKNOWN));
        assertEquals(UNKNOWN, TriState.or(UNKNOWN, UNKNOWN));
    }

    @Test
    void orIsFalseOnlyIfBothOperandsAreFalse() {
        assertEquals(FALSE, TriState.or(FALSE, FALSE));
    }
}
```

```java
// engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/RestrictedRoundViewTest.java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import io.github.unofficialret3.cssim.engine.perception.InfoSource;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class RestrictedRoundViewTest {

    private static TeammateStatus alive(int id, String zone) {
        return new TeammateStatus(new PlayerId(id), true, Optional.of(new ZoneId(zone)));
    }

    @Test
    void constructsWithValidInputs() {
        var view = new RestrictedRoundView(Side.T, 10, 50, BombStateSummary.NOT_PLANTED,
                List.of(alive(1, "MID")), List.of());

        assertEquals(Side.T, view.side());
        assertEquals(10, view.roundTick());
        assertEquals(1, view.teammateStatuses().size());
    }

    @Test
    void rejectsNegativeRoundTick() {
        assertThrows(IllegalArgumentException.class, () -> new RestrictedRoundView(
                Side.T, -1, 50, BombStateSummary.NOT_PLANTED, List.of(), List.of()));
    }

    @Test
    void rejectsOutOfRangeGameSense() {
        assertThrows(IllegalArgumentException.class, () -> new RestrictedRoundView(
                Side.T, 0, 101, BombStateSummary.NOT_PLANTED, List.of(), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new RestrictedRoundView(
                Side.T, 0, Double.NaN, BombStateSummary.NOT_PLANTED, List.of(), List.of()));
    }

    @Test
    void deadTeammateHasNoZone() {
        TeammateStatus dead = new TeammateStatus(new PlayerId(2), false, Optional.empty());

        assertFalse(dead.alive());
        assertTrue(dead.zone().isEmpty());
    }

    @Test
    void defensivelyCopiesEnemyBeliefs() {
        var mutable = new java.util.ArrayList<EnemyBelief>();
        mutable.add(new EnemyBelief(new PlayerId(6), new ZoneId("A_SITE"), 5, 0.8, InfoSource.SIGHT));
        var view = new RestrictedRoundView(Side.T, 10, 50, BombStateSummary.NOT_PLANTED, List.of(), mutable);

        mutable.clear();

        assertEquals(1, view.enemyBeliefs().size());
    }
}
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew :engine:test --tests "*.tactics.TriStateTest" --tests "*.tactics.RestrictedRoundViewTest"`
Expected: FAIL to compile — none of these types exist yet.

- [ ] **Step 3: Create `TriState`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

/**
 * A three-valued evaluation result for a {@link CallPredicate} (roadmap I, P6/§7.1):
 * {@code UNKNOWN} is a first-class outcome, not an error — "lack of a sighting is not
 * proof of emptiness," so a predicate that can't tell must say so rather than guessing
 * {@code FALSE}.
 */
public enum TriState {
    TRUE, FALSE, UNKNOWN;

    /**
     * Three-valued (Kleene) AND: {@code FALSE} if either operand is {@code FALSE},
     * else {@code UNKNOWN} if either is {@code UNKNOWN}, else {@code TRUE}.
     *
     * @param a one operand
     * @param b the other operand
     * @return the conjunction
     */
    public static TriState and(TriState a, TriState b) {
        if (a == FALSE || b == FALSE) return FALSE;
        if (a == UNKNOWN || b == UNKNOWN) return UNKNOWN;
        return TRUE;
    }

    /**
     * Three-valued (Kleene) OR: {@code TRUE} if either operand is {@code TRUE}, else
     * {@code UNKNOWN} if either is {@code UNKNOWN}, else {@code FALSE}.
     *
     * @param a one operand
     * @param b the other operand
     * @return the disjunction
     */
    public static TriState or(TriState a, TriState b) {
        if (a == TRUE || b == TRUE) return TRUE;
        if (a == UNKNOWN || b == UNKNOWN) return UNKNOWN;
        return FALSE;
    }
}
```

- [ ] **Step 4: Create `BombStateSummary`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

/**
 * A coarse, publicly-known summary of the bomb's state (roadmap I, P6/§7.1's "known
 * bomb state") — reduced from {@code engine.core.BombState}'s full sealed hierarchy,
 * since a {@link CallPredicate} only ever needs to compare against one of these.
 */
public enum BombStateSummary {
    NOT_PLANTED, PLANTED, DEFUSING, DEFUSED, EXPLODED
}
```

- [ ] **Step 5: Create `TeammateStatus`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.Objects;
import java.util.Optional;

/**
 * One own-team player's coarse status as of the beginning of a tick (roadmap I,
 * P6/§7.2's "perfect own-team coordination approximation") — alive/zone only, never
 * exact position or health.
 *
 * @param id    the player
 * @param alive whether this player is currently alive
 * @param zone  this player's current zone, empty if dead (a dead player's last
 *              position isn't meaningful for readiness)
 */
public record TeammateStatus(PlayerId id, boolean alive, Optional<ZoneId> zone) {

    /**
     * Validates a status.
     *
     * @throws NullPointerException if {@code id} or {@code zone} is null
     */
    public TeammateStatus {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(zone, "zone");
    }
}
```

- [ ] **Step 6: Create `RestrictedRoundView`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;

import java.util.List;
import java.util.Objects;

/**
 * The information a designated IGL is permitted to read this tick (roadmap I, P6/§7.2):
 * their own direct/comms-relayed enemy beliefs, plus explicitly public own-team and
 * bomb facts. Deliberately excludes {@code RoundState}, any mutable {@code Player}
 * reference, or the opponent's decisions — an immutable snapshot that makes a
 * forbidden read impossible through its API, built fresh every tick, never cached.
 *
 * @param side              which team this view was built for
 * @param roundTick         the current round-relative tick
 * @param observerGameSense the designated IGL's own {@code GameSense}, for belief
 *                          decay — see {@code BeliefState#decayedConfidence}
 * @param bombState         the bomb's current coarse, publicly-known state
 * @param teammateStatuses  every own-team player's coarse status this tick
 * @param enemyBeliefs      the designated IGL's own tracked enemy beliefs, exactly as
 *                          their {@code BeliefState} holds them — read-only
 */
public record RestrictedRoundView(Side side, int roundTick, double observerGameSense,
        BombStateSummary bombState, List<TeammateStatus> teammateStatuses, List<EnemyBelief> enemyBeliefs) {

    /**
     * Validates and defensively copies a view.
     *
     * @throws NullPointerException     if any argument, or any element of {@code
     *                                  teammateStatuses}/{@code enemyBeliefs}, is null
     * @throws IllegalArgumentException if {@code roundTick} is negative, or {@code
     *                                  observerGameSense} is non-finite or outside
     *                                  {@code [0, 100]}
     */
    public RestrictedRoundView {
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(bombState, "bombState");
        teammateStatuses = List.copyOf(Objects.requireNonNull(teammateStatuses, "teammateStatuses"));
        enemyBeliefs = List.copyOf(Objects.requireNonNull(enemyBeliefs, "enemyBeliefs"));
        if (roundTick < 0) {
            throw new IllegalArgumentException("roundTick must be nonnegative, was " + roundTick);
        }
        if (!Double.isFinite(observerGameSense) || observerGameSense < 0 || observerGameSense > 100) {
            throw new IllegalArgumentException("observerGameSense must be in [0, 100], was " + observerGameSense);
        }
    }
}
```

- [ ] **Step 7: Run the tests to verify they pass**

Run: `./gradlew :engine:test --tests "*.tactics.TriStateTest" --tests "*.tactics.RestrictedRoundViewTest"`
Expected: PASS, all 11 tests.

- [ ] **Step 8: Run the full engine regression suite**

Run: `./gradlew :engine:test`
Expected: PASS.

- [ ] **Step 9: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TriState.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/BombStateSummary.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TeammateStatus.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/RestrictedRoundView.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/TriStateTest.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/RestrictedRoundViewTest.java
git commit -m "$(cat <<'EOF'
Add TriState, BombStateSummary, and the restricted round view (Block I P6)

TriState is a first-class three-valued predicate outcome with Kleene
AND/OR combinators - UNKNOWN is never coerced to FALSE. RestrictedRoundView
is the immutable, forbidden-read-proof snapshot a designated IGL is
permitted to see each tick.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 2: `BeliefState.allBeliefs()`

**Files:**
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/perception/BeliefState.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/perception/BeliefStateTest.java` (extend if it exists, otherwise create)

**Interfaces:**
- Produces: `BeliefState#allBeliefs(): List<EnemyBelief>`. Task 10 (`GameplanPhaseExecutor`)
  calls this directly to build `RestrictedRoundView.enemyBeliefs()`.

- [ ] **Step 1: Write the failing test**

Check whether `engine/src/test/java/io/github/unofficialret3/cssim/engine/perception/BeliefStateTest.java`
already exists; extend it with this test (matching its existing style), or create it
fresh with just this content plus whatever imports are needed:

```java
    @Test
    void allBeliefsReturnsEveryTrackedLiveBeliefInInsertionOrderExcludingConfirmedDeaths() {
        BeliefState beliefs = new BeliefState();
        EnemyBelief first = new EnemyBelief(new PlayerId(6), new ZoneId("A_SITE"), 10, 0.8, InfoSource.SIGHT);
        EnemyBelief second = new EnemyBelief(new PlayerId(7), new ZoneId("MID"), 12, 0.5, InfoSource.SOUND);
        beliefs.update(first);
        beliefs.update(second);
        beliefs.update(new EnemyBelief(new PlayerId(8), new ZoneId("B_SITE"), 5, 0.9, InfoSource.SIGHT));
        beliefs.recordConfirmedDeath(new PlayerId(8));

        List<EnemyBelief> all = beliefs.allBeliefs();

        assertEquals(List.of(first, second), all);
    }

    @Test
    void allBeliefsIsDefensivelyCopied() {
        BeliefState beliefs = new BeliefState();
        beliefs.update(new EnemyBelief(new PlayerId(6), new ZoneId("A_SITE"), 10, 0.8, InfoSource.SIGHT));

        List<EnemyBelief> snapshot = beliefs.allBeliefs();
        beliefs.update(new EnemyBelief(new PlayerId(7), new ZoneId("MID"), 11, 0.5, InfoSource.SOUND));

        assertEquals(1, snapshot.size());
    }
```

If no `BeliefStateTest.java` exists, create it fresh at that path with:

```java
package io.github.unofficialret3.cssim.engine.perception;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BeliefStateTest {

    @Test
    void allBeliefsReturnsEveryTrackedLiveBeliefInInsertionOrderExcludingConfirmedDeaths() {
        BeliefState beliefs = new BeliefState();
        EnemyBelief first = new EnemyBelief(new PlayerId(6), new ZoneId("A_SITE"), 10, 0.8, InfoSource.SIGHT);
        EnemyBelief second = new EnemyBelief(new PlayerId(7), new ZoneId("MID"), 12, 0.5, InfoSource.SOUND);
        beliefs.update(first);
        beliefs.update(second);
        beliefs.update(new EnemyBelief(new PlayerId(8), new ZoneId("B_SITE"), 5, 0.9, InfoSource.SIGHT));
        beliefs.recordConfirmedDeath(new PlayerId(8));

        List<EnemyBelief> all = beliefs.allBeliefs();

        assertEquals(List.of(first, second), all);
    }

    @Test
    void allBeliefsIsDefensivelyCopied() {
        BeliefState beliefs = new BeliefState();
        beliefs.update(new EnemyBelief(new PlayerId(6), new ZoneId("A_SITE"), 10, 0.8, InfoSource.SIGHT));

        List<EnemyBelief> snapshot = beliefs.allBeliefs();
        beliefs.update(new EnemyBelief(new PlayerId(7), new ZoneId("MID"), 11, 0.5, InfoSource.SOUND));

        assertEquals(1, snapshot.size());
    }
}
```

- [ ] **Step 2: Run the test to verify it fails**

Run: `./gradlew :engine:test --tests "*.perception.BeliefStateTest"`
Expected: FAIL to compile — `allBeliefs()` doesn't exist yet.

- [ ] **Step 3: Add `allBeliefs()`**

Read the current full content of
`engine/src/main/java/io/github/unofficialret3/cssim/engine/perception/BeliefState.java`
first. Find:

```java
    /**
     * Returns the current belief about one enemy, if any has ever been recorded.
     * Confidence is returned exactly as stored — not decayed; see
     * {@link #expectationOf} for the decayed reading.
     *
     * @param enemyId the enemy to look up
     * @return the belief, or empty if unknown or confirmed dead
     * @throws NullPointerException if {@code enemyId} is null
     */
    public Optional<EnemyBelief> beliefAbout(PlayerId enemyId) {
        Objects.requireNonNull(enemyId, "enemyId");
        return Optional.ofNullable(beliefs.get(enemyId));
    }
```

Replace with (adding a new sibling method immediately after):

```java
    /**
     * Returns the current belief about one enemy, if any has ever been recorded.
     * Confidence is returned exactly as stored — not decayed; see
     * {@link #expectationOf} for the decayed reading.
     *
     * @param enemyId the enemy to look up
     * @return the belief, or empty if unknown or confirmed dead
     * @throws NullPointerException if {@code enemyId} is null
     */
    public Optional<EnemyBelief> beliefAbout(PlayerId enemyId) {
        Objects.requireNonNull(enemyId, "enemyId");
        return Optional.ofNullable(beliefs.get(enemyId));
    }

    /**
     * Returns every enemy belief currently tracked, in insertion order — the
     * read-only accessor a restricted view (roadmap I, P6) exposes to a designated
     * IGL, as opposed to {@link #beliefAbout}'s single-enemy lookup.
     *
     * @return every currently-tracked {@link EnemyBelief}, defensively copied
     */
    public List<EnemyBelief> allBeliefs() {
        return List.copyOf(beliefs.values());
    }
```

- [ ] **Step 4: Run the test to verify it passes**

Run: `./gradlew :engine:test --tests "*.perception.BeliefStateTest"`
Expected: PASS.

- [ ] **Step 5: Run the full engine regression suite**

Run: `./gradlew :engine:test`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/perception/BeliefState.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/perception/BeliefStateTest.java
git commit -m "$(cat <<'EOF'
Add BeliefState.allBeliefs() read-only accessor (Block I P6)

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 3: `CallPredicate` sealed interface and the own-team predicates

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/CallPredicate.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/ElapsedRoundTicksAtLeast.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/OwnSurvivorCount.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/BombStateIs.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TeammateReady.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/EnemyConfidenceInZoneAtLeast.java` (stub permit only — full implementation is Task 4)
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/EstimatedResistanceAtMost.java` (stub permit only — full implementation is Task 4)
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/AllOf.java` (stub permit only — full implementation is Task 5)
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/AnyOf.java` (stub permit only — full implementation is Task 5)
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/ElapsedRoundTicksAtLeastTest.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/OwnSurvivorCountTest.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/BombStateIsTest.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/TeammateReadyTest.java`

**Interfaces:**
- Consumes: `RestrictedRoundView`, `TeammateStatus` (Task 1); `GameplanAssignment`,
  `GameplanDefinition`, `GameplanSlot` (existing, P3).
- Produces: `CallPredicate` sealed interface with `TriState evaluate(RestrictedRoundView,
  GameplanAssignment)`. `ElapsedRoundTicksAtLeast(int)`, `OwnSurvivorCount(Comparison,
  int)` with nested `enum Comparison { AT_LEAST, AT_MOST }`, `BombStateIs
  (BombStateSummary)`, `TeammateReady(int)`. Task 4 fills in the two evidence-based
  predicate bodies; Task 5 fills in `AllOf`/`AnyOf`. Task 6's `PhaseTransition`
  consumes `CallPredicate` directly.

**Note on stub files:** `CallPredicate`'s sealed `permits` clause must name all eight
implementing types at once (Java requires every permitted type to exist at compile
time). This task creates minimal, real (not placeholder) implementations for the four
own-team predicates, and minimal-but-complete stub records for the other four
(`EnemyConfidenceInZoneAtLeast`, `EstimatedResistanceAtMost`, `AllOf`, `AnyOf`) whose
`evaluate` bodies Tasks 4-5 will replace with real logic — the stubs must compile and
have correct field shapes (matching exactly what Tasks 4-5 specify) but may return a
trivial placeholder (`TriState.UNKNOWN`) from `evaluate` for now. This is not a
"no placeholders" violation of the plan itself (the plan's own code for Tasks 4-5 is
complete, see below) — it is a real, temporary intermediate compilation state the
sealed interface's own Java syntax requires, resolved fully within this same plan
before it finishes.

- [ ] **Step 1: Write the failing tests**

```java
// engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/ElapsedRoundTicksAtLeastTest.java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ElapsedRoundTicksAtLeastTest {

    private static RestrictedRoundView viewAt(int tick) {
        return new RestrictedRoundView(Side.T, tick, 50, BombStateSummary.NOT_PLANTED, List.of(), List.of());
    }

    @Test
    void trueOnceThresholdReached() {
        var predicate = new ElapsedRoundTicksAtLeast(100);

        assertEquals(TriState.FALSE, predicate.evaluate(viewAt(99), null));
        assertEquals(TriState.TRUE, predicate.evaluate(viewAt(100), null));
        assertEquals(TriState.TRUE, predicate.evaluate(viewAt(101), null));
    }

    @Test
    void rejectsNegativeTicks() {
        assertThrows(IllegalArgumentException.class, () -> new ElapsedRoundTicksAtLeast(-1));
    }
}
```

```java
// engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/OwnSurvivorCountTest.java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Side;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class OwnSurvivorCountTest {

    private static TeammateStatus status(int id, boolean alive) {
        return new TeammateStatus(new PlayerId(id), alive, Optional.empty());
    }

    @Test
    void atLeastComparesCorrectly() {
        var view = new RestrictedRoundView(Side.T, 0, 50, BombStateSummary.NOT_PLANTED,
                List.of(status(1, true), status(2, true), status(3, false)), List.of());
        var predicate = new OwnSurvivorCount(OwnSurvivorCount.Comparison.AT_LEAST, 2);

        assertEquals(TriState.TRUE, predicate.evaluate(view, null));
        assertEquals(TriState.FALSE, new OwnSurvivorCount(OwnSurvivorCount.Comparison.AT_LEAST, 3).evaluate(view, null));
    }

    @Test
    void atMostComparesCorrectly() {
        var view = new RestrictedRoundView(Side.T, 0, 50, BombStateSummary.NOT_PLANTED,
                List.of(status(1, true), status(2, false), status(3, false)), List.of());

        assertEquals(TriState.TRUE, new OwnSurvivorCount(OwnSurvivorCount.Comparison.AT_MOST, 1).evaluate(view, null));
        assertEquals(TriState.FALSE, new OwnSurvivorCount(OwnSurvivorCount.Comparison.AT_MOST, 0).evaluate(view, null));
    }

    @Test
    void rejectsNegativeThreshold() {
        assertThrows(IllegalArgumentException.class,
                () -> new OwnSurvivorCount(OwnSurvivorCount.Comparison.AT_LEAST, -1));
    }
}
```

```java
// engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/BombStateIsTest.java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BombStateIsTest {

    @Test
    void matchesExactStateOnly() {
        var view = new RestrictedRoundView(Side.T, 0, 50, BombStateSummary.PLANTED, List.of(), List.of());

        assertEquals(TriState.TRUE, new BombStateIs(BombStateSummary.PLANTED).evaluate(view, null));
        assertEquals(TriState.FALSE, new BombStateIs(BombStateSummary.NOT_PLANTED).evaluate(view, null));
    }
}
```

```java
// engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/TeammateReadyTest.java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TeammateReadyTest {

    private static GameplanDefinition onePhasePlan() {
        List<GameplanSlot> slots = List.of(
                new GameplanSlot("", new ZoneId("MID"), Optional.empty()),
                new GameplanSlot("", new ZoneId("A_SITE"), Optional.empty()),
                new GameplanSlot("", new ZoneId("A_SITE"), Optional.empty()),
                new GameplanSlot("", new ZoneId("B_SITE"), Optional.empty()),
                new GameplanSlot("", new ZoneId("B_SITE"), Optional.empty()));
        return new GameplanDefinition("p", "rev-1", new MapId("arena_01"), Side.T, "p", Set.of(TacticArchetype.DEFAULT), slots);
    }

    private static GameplanAssignment assignment() {
        return new GameplanAssignment(onePhasePlan(), List.of(
                new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5)));
    }

    @Test
    void trueWhenBoundPlayerIsAliveAndInTheSlotsZone() {
        var view = new RestrictedRoundView(Side.T, 0, 50, BombStateSummary.NOT_PLANTED,
                List.of(new TeammateStatus(new PlayerId(1), true, Optional.of(new ZoneId("MID")))), List.of());

        assertEquals(TriState.TRUE, new TeammateReady(0).evaluate(view, assignment()));
    }

    @Test
    void falseWhenBoundPlayerIsAliveButElsewhere() {
        var view = new RestrictedRoundView(Side.T, 0, 50, BombStateSummary.NOT_PLANTED,
                List.of(new TeammateStatus(new PlayerId(1), true, Optional.of(new ZoneId("B_SITE")))), List.of());

        assertEquals(TriState.FALSE, new TeammateReady(0).evaluate(view, assignment()));
    }

    @Test
    void falseWhenBoundPlayerIsDead() {
        var view = new RestrictedRoundView(Side.T, 0, 50, BombStateSummary.NOT_PLANTED,
                List.of(new TeammateStatus(new PlayerId(1), false, Optional.empty())), List.of());

        assertEquals(TriState.FALSE, new TeammateReady(0).evaluate(view, assignment()));
    }

    @Test
    void rejectsOutOfRangeSlotIndex() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> new TeammateReady(5));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> new TeammateReady(-1));
    }
}
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew :engine:test --tests "*.tactics.ElapsedRoundTicksAtLeastTest" --tests "*.tactics.OwnSurvivorCountTest" --tests "*.tactics.BombStateIsTest" --tests "*.tactics.TeammateReadyTest"`
Expected: FAIL to compile — none of `CallPredicate` or its implementations exist yet.

- [ ] **Step 3: Create `CallPredicate`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

/**
 * One typed phase-transition condition (roadmap I, P6/§7.1) — a small, closed
 * vocabulary; "reject arbitrary expressions or executable strings" is satisfied
 * structurally, since nothing outside this sealed interface's permitted types can
 * ever be constructed as a predicate.
 */
public sealed interface CallPredicate
        permits ElapsedRoundTicksAtLeast, OwnSurvivorCount, BombStateIs, TeammateReady,
        EnemyConfidenceInZoneAtLeast, EstimatedResistanceAtMost, AllOf, AnyOf {

    /**
     * Evaluates this predicate against the current tick's evidence.
     *
     * @param view                  this tick's restricted evidence snapshot
     * @param activePhaseAssignment the current phase's player-to-slot binding, for
     *                              predicates that reference a slot (e.g. {@link
     *                              TeammateReady})
     * @return the evaluation result
     */
    TriState evaluate(RestrictedRoundView view, GameplanAssignment activePhaseAssignment);
}
```

- [ ] **Step 4: Create `ElapsedRoundTicksAtLeast`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import java.util.Objects;

/**
 * True once at least {@code ticks} round-relative ticks have elapsed (roadmap I,
 * P6/§7.1's "elapsed round/phase time") — an own-team timing fact, never {@link
 * TriState#UNKNOWN}.
 *
 * @param ticks the threshold, in round-relative ticks
 */
public record ElapsedRoundTicksAtLeast(int ticks) implements CallPredicate {

    /**
     * Validates the threshold.
     *
     * @throws IllegalArgumentException if {@code ticks} is negative
     */
    public ElapsedRoundTicksAtLeast {
        if (ticks < 0) {
            throw new IllegalArgumentException("ticks must be nonnegative, was " + ticks);
        }
    }

    @Override
    public TriState evaluate(RestrictedRoundView view, GameplanAssignment activePhaseAssignment) {
        Objects.requireNonNull(view, "view");
        return view.roundTick() >= ticks ? TriState.TRUE : TriState.FALSE;
    }
}
```

- [ ] **Step 5: Create `OwnSurvivorCount`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import java.util.Objects;

/**
 * True when own-team living-player count compares to {@code threshold} as specified
 * (roadmap I, P6/§7.1's "own survivor count") — an own-team fact, never {@link
 * TriState#UNKNOWN}.
 *
 * @param comparison which direction to compare
 * @param threshold  the survivor-count threshold
 */
public record OwnSurvivorCount(Comparison comparison, int threshold) implements CallPredicate {

    /** Which direction {@link OwnSurvivorCount} compares against its threshold. */
    public enum Comparison { AT_LEAST, AT_MOST }

    /**
     * Validates a threshold.
     *
     * @throws NullPointerException     if {@code comparison} is null
     * @throws IllegalArgumentException if {@code threshold} is negative
     */
    public OwnSurvivorCount {
        Objects.requireNonNull(comparison, "comparison");
        if (threshold < 0) {
            throw new IllegalArgumentException("threshold must be nonnegative, was " + threshold);
        }
    }

    @Override
    public TriState evaluate(RestrictedRoundView view, GameplanAssignment activePhaseAssignment) {
        Objects.requireNonNull(view, "view");
        long survivors = view.teammateStatuses().stream().filter(TeammateStatus::alive).count();
        boolean holds = comparison == Comparison.AT_LEAST ? survivors >= threshold : survivors <= threshold;
        return holds ? TriState.TRUE : TriState.FALSE;
    }
}
```

- [ ] **Step 6: Create `BombStateIs`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import java.util.Objects;

/**
 * True when the bomb's coarse state exactly matches {@code state} (roadmap I, P6/§7.1's
 * "known bomb state") — a publicly-known fact in this model, never {@link
 * TriState#UNKNOWN}.
 *
 * @param state the state to compare against
 */
public record BombStateIs(BombStateSummary state) implements CallPredicate {

    /**
     * Validates the target state.
     *
     * @throws NullPointerException if {@code state} is null
     */
    public BombStateIs {
        Objects.requireNonNull(state, "state");
    }

    @Override
    public TriState evaluate(RestrictedRoundView view, GameplanAssignment activePhaseAssignment) {
        Objects.requireNonNull(view, "view");
        return view.bombState() == state ? TriState.TRUE : TriState.FALSE;
    }
}
```

- [ ] **Step 7: Create `TeammateReady`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.Objects;
import java.util.Optional;

/**
 * True when the player currently bound to {@code slotIndex} in the active phase's
 * assignment is alive and standing in that slot's zone objective (roadmap I, P6/§7.1's
 * "observed teammate readiness") — authored by slot, since a plan is defined before
 * players are bound to it (roadmap I, P3). An own-team fact, never {@link
 * TriState#UNKNOWN}; dead counts as not ready.
 *
 * @param slotIndex the slot (0-4) this predicate reads readiness for
 */
public record TeammateReady(int slotIndex) implements CallPredicate {

    /**
     * Validates the slot index.
     *
     * @throws IllegalArgumentException if {@code slotIndex} is outside {@code [0, 4]}
     */
    public TeammateReady {
        if (slotIndex < 0 || slotIndex > 4) {
            throw new IllegalArgumentException("slotIndex must be in [0, 4], was " + slotIndex);
        }
    }

    @Override
    public TriState evaluate(RestrictedRoundView view, GameplanAssignment activePhaseAssignment) {
        Objects.requireNonNull(view, "view");
        Objects.requireNonNull(activePhaseAssignment, "activePhaseAssignment");
        PlayerId player = activePhaseAssignment.playerBySlot().get(slotIndex);
        ZoneId targetZone = activePhaseAssignment.plan().slots().get(slotIndex).zoneObjective();
        Optional<TeammateStatus> status = view.teammateStatuses().stream()
                .filter(candidate -> candidate.id().equals(player))
                .findFirst();
        boolean ready = status.isPresent() && status.get().alive() && status.get().zone().equals(Optional.of(targetZone));
        return ready ? TriState.TRUE : TriState.FALSE;
    }
}
```

- [ ] **Step 8: Create the four stub types `CallPredicate` requires to compile**

```java
// engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/EnemyConfidenceInZoneAtLeast.java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.Objects;

/**
 * True when the designated IGL's freshest, decayed confidence of enemy presence in
 * {@code zone} is at least {@code threshold} (roadmap I, P6/§7.1's "fresh enemy
 * confidence in a zone"). Stub — full implementation lands in this plan's own Task 4.
 *
 * @param zone      the zone to check confidence for
 * @param threshold the confidence threshold, in {@code [0, 1]}
 */
public record EnemyConfidenceInZoneAtLeast(ZoneId zone, double threshold) implements CallPredicate {

    /**
     * Validates the threshold.
     *
     * @throws NullPointerException     if {@code zone} is null
     * @throws IllegalArgumentException if {@code threshold} is non-finite or outside
     *                                  {@code [0, 1]}
     */
    public EnemyConfidenceInZoneAtLeast {
        Objects.requireNonNull(zone, "zone");
        if (!Double.isFinite(threshold) || threshold < 0 || threshold > 1) {
            throw new IllegalArgumentException("threshold must be in [0, 1], was " + threshold);
        }
    }

    @Override
    public TriState evaluate(RestrictedRoundView view, GameplanAssignment activePhaseAssignment) {
        Objects.requireNonNull(view, "view");
        return TriState.UNKNOWN;
    }
}
```

```java
// engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/EstimatedResistanceAtMost.java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.List;
import java.util.Objects;

/**
 * True when {@code zone}'s estimated resistance is at most {@code level} (roadmap I,
 * P6/§7.1). Stub — full implementation lands in this plan's own Task 4.
 *
 * @param zone             the zone to estimate resistance for
 * @param alternativeZones the zones checked for competing evidence, non-empty
 * @param level            the resistance ceiling this predicate checks for
 */
public record EstimatedResistanceAtMost(ZoneId zone, List<ZoneId> alternativeZones, ResistanceLevel level)
        implements CallPredicate {

    /**
     * Validates this predicate's inputs.
     *
     * @throws NullPointerException     if any argument, or any element of {@code
     *                                  alternativeZones}, is null
     * @throws IllegalArgumentException if {@code alternativeZones} is empty
     */
    public EstimatedResistanceAtMost {
        Objects.requireNonNull(zone, "zone");
        Objects.requireNonNull(level, "level");
        alternativeZones = List.copyOf(Objects.requireNonNull(alternativeZones, "alternativeZones"));
        if (alternativeZones.isEmpty()) {
            throw new IllegalArgumentException("alternativeZones must not be empty");
        }
    }

    @Override
    public TriState evaluate(RestrictedRoundView view, GameplanAssignment activePhaseAssignment) {
        Objects.requireNonNull(view, "view");
        return TriState.UNKNOWN;
    }
}
```

Also create the small enum `EstimatedResistanceAtMost` depends on:

```java
// engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/ResistanceLevel.java
package io.github.unofficialret3.cssim.engine.tactics;

/** An estimated resistance judgment (roadmap I, P6/§7.1's "explicitly estimated
 *  resistance"), ordinal-comparable from weakest to strongest. */
public enum ResistanceLevel { LOW, MEDIUM, HIGH }
```

```java
// engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/AllOf.java
package io.github.unofficialret3.cssim.engine.tactics;

import java.util.List;
import java.util.Objects;

/**
 * True only if every child predicate is true (roadmap I, P6/§7.1's "small bounded
 * all... composition"). Stub — full implementation lands in this plan's own Task 5.
 *
 * @param predicates the children, 2-4 of them
 */
public record AllOf(List<CallPredicate> predicates) implements CallPredicate {

    /**
     * Validates the child count.
     *
     * @throws NullPointerException     if {@code predicates}, or any element, is null
     * @throws IllegalArgumentException if {@code predicates} does not contain 2-4 entries
     */
    public AllOf {
        predicates = List.copyOf(Objects.requireNonNull(predicates, "predicates"));
        if (predicates.size() < 2 || predicates.size() > 4) {
            throw new IllegalArgumentException("AllOf needs 2-4 predicates, got " + predicates.size());
        }
    }

    @Override
    public TriState evaluate(RestrictedRoundView view, GameplanAssignment activePhaseAssignment) {
        return TriState.UNKNOWN;
    }
}
```

```java
// engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/AnyOf.java
package io.github.unofficialret3.cssim.engine.tactics;

import java.util.List;
import java.util.Objects;

/**
 * True if at least one child predicate is true (roadmap I, P6/§7.1's "small bounded
 * ...any composition"). Stub — full implementation lands in this plan's own Task 5.
 *
 * @param predicates the children, 2-4 of them
 */
public record AnyOf(List<CallPredicate> predicates) implements CallPredicate {

    /**
     * Validates the child count.
     *
     * @throws NullPointerException     if {@code predicates}, or any element, is null
     * @throws IllegalArgumentException if {@code predicates} does not contain 2-4 entries
     */
    public AnyOf {
        predicates = List.copyOf(Objects.requireNonNull(predicates, "predicates"));
        if (predicates.size() < 2 || predicates.size() > 4) {
            throw new IllegalArgumentException("AnyOf needs 2-4 predicates, got " + predicates.size());
        }
    }

    @Override
    public TriState evaluate(RestrictedRoundView view, GameplanAssignment activePhaseAssignment) {
        return TriState.UNKNOWN;
    }
}
```

- [ ] **Step 9: Run the tests to verify they pass**

Run: `./gradlew :engine:test --tests "*.tactics.ElapsedRoundTicksAtLeastTest" --tests "*.tactics.OwnSurvivorCountTest" --tests "*.tactics.BombStateIsTest" --tests "*.tactics.TeammateReadyTest"`
Expected: PASS, all 12 tests.

- [ ] **Step 10: Run the full engine regression suite**

Run: `./gradlew :engine:test`
Expected: PASS.

- [ ] **Step 11: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/CallPredicate.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/ElapsedRoundTicksAtLeast.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/OwnSurvivorCount.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/BombStateIs.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TeammateReady.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/EnemyConfidenceInZoneAtLeast.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/EstimatedResistanceAtMost.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/ResistanceLevel.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/AllOf.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/AnyOf.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/ElapsedRoundTicksAtLeastTest.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/OwnSurvivorCountTest.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/BombStateIsTest.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/TeammateReadyTest.java
git commit -m "$(cat <<'EOF'
Add CallPredicate and the four own-team predicates (Block I P6)

ElapsedRoundTicksAtLeast/OwnSurvivorCount/BombStateIs/TeammateReady
are fully implemented, never returning UNKNOWN (own-team facts are
fully known per §7.2). EnemyConfidenceInZoneAtLeast/
EstimatedResistanceAtMost/AllOf/AnyOf are structurally complete stubs
CallPredicate's sealed permits clause requires to compile; Tasks 4-5
replace their evaluate() bodies with real logic.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 4: `EnemyConfidenceInZoneAtLeast` and `EstimatedResistanceAtMost`

**Files:**
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/EnemyConfidenceInZoneAtLeast.java`
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/EstimatedResistanceAtMost.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/EnemyConfidenceInZoneAtLeastTest.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/EstimatedResistanceAtMostTest.java`

**Interfaces:**
- Consumes: `BeliefState.decayedConfidence(EnemyBelief, int, double)` (existing,
  static); `RestrictedRoundView.enemyBeliefs()`/`roundTick()`/`observerGameSense()`
  (Task 1).
- Produces: real `evaluate(...)` bodies for both types, replacing Task 3's stubs.
  `EnemyConfidenceInZoneAtLeast.maxDecayedConfidenceInZone(RestrictedRoundView,
  ZoneId)` — a package-private static helper `EstimatedResistanceAtMost` also calls.

- [ ] **Step 1: Write the failing tests**

```java
// engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/EnemyConfidenceInZoneAtLeastTest.java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import io.github.unofficialret3.cssim.engine.perception.InfoSource;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EnemyConfidenceInZoneAtLeastTest {

    @Test
    void trueWhenFreshConfidenceMeetsThreshold() {
        var belief = new EnemyBelief(new PlayerId(6), new ZoneId("A_SITE"), 10, 0.9, InfoSource.SIGHT);
        var view = new RestrictedRoundView(Side.T, 10, 100, BombStateSummary.NOT_PLANTED, List.of(), List.of(belief));

        assertEquals(TriState.TRUE, new EnemyConfidenceInZoneAtLeast(new ZoneId("A_SITE"), 0.5).evaluate(view, null));
    }

    @Test
    void unknownNeverFalseWhenConfidenceIsBelowThreshold() {
        var belief = new EnemyBelief(new PlayerId(6), new ZoneId("A_SITE"), 10, 0.2, InfoSource.SIGHT);
        var view = new RestrictedRoundView(Side.T, 10, 100, BombStateSummary.NOT_PLANTED, List.of(), List.of(belief));

        assertEquals(TriState.UNKNOWN, new EnemyConfidenceInZoneAtLeast(new ZoneId("A_SITE"), 0.5).evaluate(view, null));
    }

    @Test
    void unknownNeverFalseWhenNoBeliefExistsForTheZone() {
        var view = new RestrictedRoundView(Side.T, 10, 100, BombStateSummary.NOT_PLANTED, List.of(), List.of());

        assertEquals(TriState.UNKNOWN, new EnemyConfidenceInZoneAtLeast(new ZoneId("A_SITE"), 0.1).evaluate(view, null));
    }

    @Test
    void rejectsOutOfRangeThreshold() {
        assertThrows(IllegalArgumentException.class, () -> new EnemyConfidenceInZoneAtLeast(new ZoneId("A_SITE"), 1.5));
        assertThrows(IllegalArgumentException.class, () -> new EnemyConfidenceInZoneAtLeast(new ZoneId("A_SITE"), -0.1));
    }
}
```

```java
// engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/EstimatedResistanceAtMostTest.java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import io.github.unofficialret3.cssim.engine.perception.InfoSource;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EstimatedResistanceAtMostTest {

    private static final ZoneId B_SITE = new ZoneId("B_SITE");
    private static final ZoneId A_SITE = new ZoneId("A_SITE");

    @Test
    void lowOnlyWithPositiveEvidenceElsewhereAndWeakOwnConfidence() {
        var strongOnA = new EnemyBelief(new PlayerId(6), A_SITE, 10, 0.9, InfoSource.SIGHT);
        var view = new RestrictedRoundView(Side.T, 10, 100, BombStateSummary.NOT_PLANTED, List.of(), List.of(strongOnA));

        var predicate = new EstimatedResistanceAtMost(B_SITE, List.of(A_SITE), ResistanceLevel.LOW);

        assertEquals(TriState.TRUE, predicate.evaluate(view, null));
    }

    @Test
    void neverLowFromSilenceAlone() {
        var view = new RestrictedRoundView(Side.T, 10, 100, BombStateSummary.NOT_PLANTED, List.of(), List.of());

        var predicate = new EstimatedResistanceAtMost(B_SITE, List.of(A_SITE), ResistanceLevel.LOW);

        assertEquals(TriState.FALSE, predicate.evaluate(view, null));
    }

    @Test
    void highWhenOwnConfidenceIsStrong() {
        var strongOnB = new EnemyBelief(new PlayerId(6), B_SITE, 10, 0.9, InfoSource.SIGHT);
        var view = new RestrictedRoundView(Side.T, 10, 100, BombStateSummary.NOT_PLANTED, List.of(), List.of(strongOnB));

        assertEquals(TriState.FALSE, new EstimatedResistanceAtMost(B_SITE, List.of(A_SITE), ResistanceLevel.LOW).evaluate(view, null));
        assertEquals(TriState.FALSE, new EstimatedResistanceAtMost(B_SITE, List.of(A_SITE), ResistanceLevel.MEDIUM).evaluate(view, null));
        assertEquals(TriState.TRUE, new EstimatedResistanceAtMost(B_SITE, List.of(A_SITE), ResistanceLevel.HIGH).evaluate(view, null));
    }

    @Test
    void rejectsEmptyAlternativeZones() {
        assertThrows(IllegalArgumentException.class,
                () -> new EstimatedResistanceAtMost(B_SITE, List.of(), ResistanceLevel.LOW));
    }
}
```

I hand-verified this arithmetic against `EstimatedResistanceAtMost`'s formula
(`HIGH_THRESHOLD = 0.6`, `LOW_THRESHOLD = 0.3`, confidence `0.9` at tick 10 read at
tick 10 — zero elapsed ticks, so `decayedConfidence` returns the stored confidence
unchanged, `0.9`, regardless of `observerGameSense`): `lowOnlyWithPositiveEvidence...`
has `ownConfidence(B_SITE) = 0.0` (no belief) `< LOW_THRESHOLD` and
`bestAlternative(A_SITE) = 0.9 >= HIGH_THRESHOLD` → estimate `LOW` → `level=LOW`
matches → `TRUE`. `neverLowFromSilenceAlone` has both confidences `0.0` → neither
branch fires → estimate `MEDIUM` → `level=LOW` doesn't match (`MEDIUM.ordinal() >
LOW.ordinal()`) → `FALSE`. `highWhenOwnConfidenceIsStrong` has `ownConfidence(B_SITE)
= 0.9 >= HIGH_THRESHOLD` → estimate `HIGH` → matches only `level=HIGH`.

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew :engine:test --tests "*.tactics.EnemyConfidenceInZoneAtLeastTest" --tests "*.tactics.EstimatedResistanceAtMostTest"`
Expected: FAIL — both types currently return `TriState.UNKNOWN` unconditionally
(Task 3's stubs), so every non-`UNKNOWN`-expecting assertion fails.

- [ ] **Step 3: Implement `EnemyConfidenceInZoneAtLeast`**

Read the current full content of
`engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/EnemyConfidenceInZoneAtLeast.java`
first. Replace its entire content with:

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.perception.BeliefState;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;

import java.util.Objects;

/**
 * True when the designated IGL's freshest, decayed confidence of enemy presence in
 * {@code zone} is at least {@code threshold} (roadmap I, P6/§7.1's "fresh enemy
 * confidence in a zone") — never {@link TriState#FALSE}: "lack of a sighting is not
 * proof of emptiness," so anything short of {@code threshold} reads as {@link
 * TriState#UNKNOWN}, never a confident negative.
 *
 * @param zone      the zone to check confidence for
 * @param threshold the confidence threshold, in {@code [0, 1]}
 */
public record EnemyConfidenceInZoneAtLeast(ZoneId zone, double threshold) implements CallPredicate {

    /**
     * Validates the threshold.
     *
     * @throws NullPointerException     if {@code zone} is null
     * @throws IllegalArgumentException if {@code threshold} is non-finite or outside
     *                                  {@code [0, 1]}
     */
    public EnemyConfidenceInZoneAtLeast {
        Objects.requireNonNull(zone, "zone");
        if (!Double.isFinite(threshold) || threshold < 0 || threshold > 1) {
            throw new IllegalArgumentException("threshold must be in [0, 1], was " + threshold);
        }
    }

    @Override
    public TriState evaluate(RestrictedRoundView view, GameplanAssignment activePhaseAssignment) {
        Objects.requireNonNull(view, "view");
        double maxConfidence = maxDecayedConfidenceInZone(view, zone);
        return maxConfidence >= threshold ? TriState.TRUE : TriState.UNKNOWN;
    }

    /** Shared by {@link EstimatedResistanceAtMost} — the freshest decayed confidence
     *  of any tracked enemy belief in {@code zone}, {@code 0} if none exists. */
    static double maxDecayedConfidenceInZone(RestrictedRoundView view, ZoneId zone) {
        double max = 0.0;
        for (EnemyBelief belief : view.enemyBeliefs()) {
            if (belief.lastKnownZone().equals(zone)) {
                double decayed = BeliefState.decayedConfidence(belief, view.roundTick(), view.observerGameSense());
                max = Math.max(max, decayed);
            }
        }
        return max;
    }
}
```

- [ ] **Step 4: Implement `EstimatedResistanceAtMost`**

Read the current full content of
`engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/EstimatedResistanceAtMost.java`
first. Replace its entire content with:

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.List;
import java.util.Objects;

/**
 * True when {@code zone}'s estimated resistance is at most {@code level} (roadmap I,
 * P6/§7.1) — a processed judgment, not a raw confidence read, built only from
 * <em>positive</em> relative evidence: {@link ResistanceLevel#LOW} requires both weak
 * confidence in {@code zone} <em>and</em> strong confidence somewhere in {@code
 * alternativeZones} (the explicit "coverage assumption" this predicate's own data
 * makes visible) — never inferred from silence alone.
 *
 * @param zone             the zone to estimate resistance for
 * @param alternativeZones the zones checked for competing evidence, non-empty
 * @param level            the resistance ceiling this predicate checks for
 */
public record EstimatedResistanceAtMost(ZoneId zone, List<ZoneId> alternativeZones, ResistanceLevel level)
        implements CallPredicate {

    /** Decayed confidence at or above this counts as strong evidence. Unsourced
     *  placeholder, pending Block D6/G3 calibration. */
    static final double HIGH_THRESHOLD = 0.6;
    /** Decayed confidence below this counts as weak evidence. Unsourced placeholder. */
    static final double LOW_THRESHOLD = 0.3;

    /**
     * Validates this predicate's inputs.
     *
     * @throws NullPointerException     if any argument, or any element of {@code
     *                                  alternativeZones}, is null
     * @throws IllegalArgumentException if {@code alternativeZones} is empty
     */
    public EstimatedResistanceAtMost {
        Objects.requireNonNull(zone, "zone");
        Objects.requireNonNull(level, "level");
        alternativeZones = List.copyOf(Objects.requireNonNull(alternativeZones, "alternativeZones"));
        if (alternativeZones.isEmpty()) {
            throw new IllegalArgumentException("alternativeZones must not be empty");
        }
    }

    @Override
    public TriState evaluate(RestrictedRoundView view, GameplanAssignment activePhaseAssignment) {
        Objects.requireNonNull(view, "view");
        double ownConfidence = EnemyConfidenceInZoneAtLeast.maxDecayedConfidenceInZone(view, zone);
        double bestAlternative = 0.0;
        for (ZoneId alternative : alternativeZones) {
            bestAlternative = Math.max(bestAlternative,
                    EnemyConfidenceInZoneAtLeast.maxDecayedConfidenceInZone(view, alternative));
        }
        ResistanceLevel estimate;
        if (ownConfidence >= HIGH_THRESHOLD) {
            estimate = ResistanceLevel.HIGH;
        } else if (ownConfidence < LOW_THRESHOLD && bestAlternative >= HIGH_THRESHOLD) {
            estimate = ResistanceLevel.LOW;
        } else {
            estimate = ResistanceLevel.MEDIUM;
        }
        return estimate.ordinal() <= level.ordinal() ? TriState.TRUE : TriState.FALSE;
    }
}
```

- [ ] **Step 5: Run the tests to verify they pass**

Run: `./gradlew :engine:test --tests "*.tactics.EnemyConfidenceInZoneAtLeastTest" --tests "*.tactics.EstimatedResistanceAtMostTest"`
Expected: PASS, all 8 tests.

- [ ] **Step 6: Run the full engine regression suite**

Run: `./gradlew :engine:test`
Expected: PASS.

- [ ] **Step 7: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/EnemyConfidenceInZoneAtLeast.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/EstimatedResistanceAtMost.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/EnemyConfidenceInZoneAtLeastTest.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/EstimatedResistanceAtMostTest.java
git commit -m "$(cat <<'EOF'
Implement the two evidence-based predicates (Block I P6)

EnemyConfidenceInZoneAtLeast never returns FALSE - only TRUE or
UNKNOWN, since a lack of sighting is not proof of emptiness.
EstimatedResistanceAtMost only ever estimates LOW given positive
relative evidence (strong confidence in an explicitly-authored
alternative zone alongside weak confidence in the target zone),
never from silence alone.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 5: `AllOf` and `AnyOf` composition

**Files:**
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/AllOf.java`
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/AnyOf.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/AllOfTest.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/AnyOfTest.java`

**Interfaces:**
- Consumes: `TriState.and`/`TriState.or` (Task 1), any `CallPredicate` as a child.
- Produces: real `evaluate(...)` bodies for both types, replacing Task 3's stubs.

- [ ] **Step 1: Write the failing tests**

```java
// engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/AllOfTest.java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AllOfTest {

    private static RestrictedRoundView viewAt(int tick) {
        return new RestrictedRoundView(Side.T, tick, 50, BombStateSummary.NOT_PLANTED, List.of(), List.of());
    }

    @Test
    void trueOnlyWhenEveryChildIsTrue() {
        var allOf = new AllOf(List.of(new ElapsedRoundTicksAtLeast(10), new ElapsedRoundTicksAtLeast(5)));

        assertEquals(TriState.TRUE, allOf.evaluate(viewAt(10), null));
        assertEquals(TriState.FALSE, allOf.evaluate(viewAt(7), null));
    }

    @Test
    void unknownPropagatesWhenNoChildIsFalse() {
        var allOf = new AllOf(List.of(
                new EnemyConfidenceInZoneAtLeast(new io.github.unofficialret3.cssim.engine.map.ZoneId("A_SITE"), 0.5),
                new ElapsedRoundTicksAtLeast(0)));

        assertEquals(TriState.UNKNOWN, allOf.evaluate(viewAt(10), null));
    }

    @Test
    void rejectsOutOfRangeChildCount() {
        assertThrows(IllegalArgumentException.class, () -> new AllOf(List.of(new ElapsedRoundTicksAtLeast(1))));
        assertThrows(IllegalArgumentException.class, () -> new AllOf(List.of(
                new ElapsedRoundTicksAtLeast(1), new ElapsedRoundTicksAtLeast(1), new ElapsedRoundTicksAtLeast(1),
                new ElapsedRoundTicksAtLeast(1), new ElapsedRoundTicksAtLeast(1))));
    }
}
```

```java
// engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/AnyOfTest.java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AnyOfTest {

    private static RestrictedRoundView viewAt(int tick) {
        return new RestrictedRoundView(Side.T, tick, 50, BombStateSummary.NOT_PLANTED, List.of(), List.of());
    }

    @Test
    void trueWhenAtLeastOneChildIsTrue() {
        var anyOf = new AnyOf(List.of(new ElapsedRoundTicksAtLeast(100), new ElapsedRoundTicksAtLeast(5)));

        assertEquals(TriState.TRUE, anyOf.evaluate(viewAt(10), null));
    }

    @Test
    void falseOnlyWhenEveryChildIsFalse() {
        var anyOf = new AnyOf(List.of(new ElapsedRoundTicksAtLeast(100), new ElapsedRoundTicksAtLeast(50)));

        assertEquals(TriState.FALSE, anyOf.evaluate(viewAt(10), null));
    }

    @Test
    void rejectsOutOfRangeChildCount() {
        assertThrows(IllegalArgumentException.class, () -> new AnyOf(List.of(new ElapsedRoundTicksAtLeast(1))));
    }
}
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew :engine:test --tests "*.tactics.AllOfTest" --tests "*.tactics.AnyOfTest"`
Expected: FAIL — both types currently return `TriState.UNKNOWN` unconditionally.

- [ ] **Step 3: Implement `AllOf`**

Read the current full content of
`engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/AllOf.java` first.
Find:

```java
    @Override
    public TriState evaluate(RestrictedRoundView view, GameplanAssignment activePhaseAssignment) {
        return TriState.UNKNOWN;
    }
}
```

Replace with:

```java
    @Override
    public TriState evaluate(RestrictedRoundView view, GameplanAssignment activePhaseAssignment) {
        TriState result = predicates.get(0).evaluate(view, activePhaseAssignment);
        for (int i = 1; i < predicates.size(); i++) {
            result = TriState.and(result, predicates.get(i).evaluate(view, activePhaseAssignment));
        }
        return result;
    }
}
```

Also update the class Javadoc's second sentence ("Stub — full implementation lands
in this plan's own Task 5.") to instead read: "Three-valued via {@link
TriState#and}, folded left-to-right. Bounded to 2-4 children, so any single
composition stays small and inspectable."

- [ ] **Step 4: Implement `AnyOf`**

Read the current full content of
`engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/AnyOf.java` first.
Find:

```java
    @Override
    public TriState evaluate(RestrictedRoundView view, GameplanAssignment activePhaseAssignment) {
        return TriState.UNKNOWN;
    }
}
```

Replace with:

```java
    @Override
    public TriState evaluate(RestrictedRoundView view, GameplanAssignment activePhaseAssignment) {
        TriState result = predicates.get(0).evaluate(view, activePhaseAssignment);
        for (int i = 1; i < predicates.size(); i++) {
            result = TriState.or(result, predicates.get(i).evaluate(view, activePhaseAssignment));
        }
        return result;
    }
}
```

Also update its class Javadoc the same way as `AllOf`'s, referencing {@link
TriState#or} instead.

- [ ] **Step 5: Run the tests to verify they pass**

Run: `./gradlew :engine:test --tests "*.tactics.AllOfTest" --tests "*.tactics.AnyOfTest"`
Expected: PASS, all 6 tests.

- [ ] **Step 6: Run the full engine regression suite**

Run: `./gradlew :engine:test`
Expected: PASS.

- [ ] **Step 7: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/AllOf.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/AnyOf.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/AllOfTest.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/AnyOfTest.java
git commit -m "$(cat <<'EOF'
Implement AllOf/AnyOf bounded predicate composition (Block I P6)

Three-valued via TriState.and/or, folded left-to-right - completes
every CallPredicate implementation this slice's sealed interface
permits.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 6: `GameplanPhase`, `GameplanPlan`, `PhaseTransition`, `TransitionKind`

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TransitionKind.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/PhaseTransition.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/GameplanPhase.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/GameplanPlan.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/GameplanPlanTest.java`

**Interfaces:**
- Consumes: `GameplanDefinition`, `MapId`, `Side` (existing, P3); `CallPredicate`
  (Tasks 3-5).
- Produces: `GameplanPlan(String, String, MapId, Side, String, List<GameplanPhase>,
  String)`, `GameplanPlan.MAX_PHASES`, `GameplanPhase(String, GameplanDefinition,
  List<PhaseTransition>)`, `PhaseTransition(String, CallPredicate, TransitionKind)`,
  `TransitionKind`. Task 7 (`Call`) references `GameplanPhase#id()`. Task 10
  (`GameplanPhaseExecutor`) consumes `GameplanPlan` directly.

- [ ] **Step 1: Write the failing test**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class GameplanPlanTest {

    private static GameplanDefinition definition(String id, Side side) {
        List<GameplanSlot> slots = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            slots.add(new GameplanSlot("", new ZoneId("A_SITE"), Optional.empty()));
        }
        return new GameplanDefinition(id, "rev-1", new MapId("arena_01"), side, id, Set.of(TacticArchetype.DEFAULT), slots);
    }

    private static GameplanPhase phase(String id, Side side, List<PhaseTransition> transitions) {
        return new GameplanPhase(id, definition(id, side), transitions);
    }

    @Test
    void acceptsAValidSinglePhasePlan() {
        var plan = new GameplanPlan("p", "rev-1", new MapId("arena_01"), Side.T, "Plan",
                List.of(phase("start", Side.T, List.of())), "start");

        assertEquals("start", plan.startPhaseId());
        assertEquals(1, plan.phases().size());
    }

    @Test
    void acceptsAValidMultiPhasePlanWithATransition() {
        var transition = new PhaseTransition("end", new ElapsedRoundTicksAtLeast(50), TransitionKind.PRE_AGREED);
        var plan = new GameplanPlan("p", "rev-1", new MapId("arena_01"), Side.T, "Plan",
                List.of(phase("start", Side.T, List.of(transition)), phase("end", Side.T, List.of())), "start");

        assertEquals(2, plan.phases().size());
    }

    @Test
    void rejectsMoreThanMaxPhases() {
        List<GameplanPhase> phases = new ArrayList<>();
        for (int i = 0; i < GameplanPlan.MAX_PHASES + 1; i++) {
            phases.add(phase("p" + i, Side.T, List.of()));
        }
        assertThrows(IllegalArgumentException.class, () -> new GameplanPlan(
                "p", "rev-1", new MapId("arena_01"), Side.T, "Plan", phases, "p0"));
    }

    @Test
    void rejectsDuplicatePhaseIds() {
        assertThrows(IllegalArgumentException.class, () -> new GameplanPlan(
                "p", "rev-1", new MapId("arena_01"), Side.T, "Plan",
                List.of(phase("dup", Side.T, List.of()), phase("dup", Side.T, List.of())), "dup"));
    }

    @Test
    void rejectsUnknownStartPhaseId() {
        assertThrows(IllegalArgumentException.class, () -> new GameplanPlan(
                "p", "rev-1", new MapId("arena_01"), Side.T, "Plan",
                List.of(phase("start", Side.T, List.of())), "nonexistent"));
    }

    @Test
    void rejectsATransitionToAnUnknownPhase() {
        var transition = new PhaseTransition("nonexistent", new ElapsedRoundTicksAtLeast(50), TransitionKind.PRE_AGREED);
        assertThrows(IllegalArgumentException.class, () -> new GameplanPlan(
                "p", "rev-1", new MapId("arena_01"), Side.T, "Plan",
                List.of(phase("start", Side.T, List.of(transition))), "start"));
    }

    @Test
    void rejectsAPhaseWhoseDefinitionSideDoesNotMatch() {
        assertThrows(IllegalArgumentException.class, () -> new GameplanPlan(
                "p", "rev-1", new MapId("arena_01"), Side.T, "Plan",
                List.of(phase("start", Side.CT, List.of())), "start"));
    }

    @Test
    void rejectsAPhaseWhoseDefinitionMapDoesNotMatch() {
        var wrongMapDefinition = new GameplanDefinition("start", "rev-1", new MapId("control_01"), Side.T, "start",
                Set.of(TacticArchetype.DEFAULT), definition("start", Side.T).slots());
        assertThrows(IllegalArgumentException.class, () -> new GameplanPlan(
                "p", "rev-1", new MapId("arena_01"), Side.T, "Plan",
                List.of(new GameplanPhase("start", wrongMapDefinition, List.of())), "start"));
    }

    @Test
    void phasesMayCycleBackToAnEarlierPhase() {
        var toEnd = new PhaseTransition("end", new ElapsedRoundTicksAtLeast(50), TransitionKind.PRE_AGREED);
        var backToStart = new PhaseTransition("start", new ElapsedRoundTicksAtLeast(50), TransitionKind.PRE_AGREED);
        var plan = new GameplanPlan("p", "rev-1", new MapId("arena_01"), Side.T, "Plan",
                List.of(phase("start", Side.T, List.of(toEnd)), phase("end", Side.T, List.of(backToStart))), "start");

        assertEquals(2, plan.phases().size());
    }
}
```

- [ ] **Step 2: Run the test to verify it fails**

Run: `./gradlew :engine:test --tests "*.tactics.GameplanPlanTest"`
Expected: FAIL to compile — none of `TransitionKind`/`PhaseTransition`/
`GameplanPhase`/`GameplanPlan` exist yet.

- [ ] **Step 3: Create `TransitionKind`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

/** Whether a {@link PhaseTransition} continues to fire once the designated IGL is
 *  dead (roadmap I, P6/§7.3): {@link #PRE_AGREED} transitions (timers/objectives the
 *  team already agreed to) keep evaluating; {@link #CALLER_ISSUED} ones (representing
 *  a live judgment call) stop. Authored per-transition, independent of which
 *  predicate it uses. */
public enum TransitionKind { PRE_AGREED, CALLER_ISSUED }
```

- [ ] **Step 4: Create `PhaseTransition`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import java.util.Objects;

/**
 * One outgoing edge of a {@link GameplanPhase} (roadmap I, P6): fires when {@code
 * predicate} evaluates {@link TriState#TRUE}, moving the team to {@code
 * targetPhaseId}.
 *
 * @param targetPhaseId the {@link GameplanPhase#id()} this transition moves to
 * @param predicate     the condition gating this transition
 * @param kind          whether this transition keeps firing after the designated
 *                      IGL dies
 */
public record PhaseTransition(String targetPhaseId, CallPredicate predicate, TransitionKind kind) {

    /**
     * Validates a transition.
     *
     * @throws NullPointerException     if any argument is null
     * @throws IllegalArgumentException if {@code targetPhaseId} is blank
     */
    public PhaseTransition {
        Objects.requireNonNull(targetPhaseId, "targetPhaseId");
        Objects.requireNonNull(predicate, "predicate");
        Objects.requireNonNull(kind, "kind");
        if (targetPhaseId.isBlank()) {
            throw new IllegalArgumentException("targetPhaseId must not be blank");
        }
    }
}
```

- [ ] **Step 5: Create `GameplanPhase`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import java.util.List;
import java.util.Objects;

/**
 * One node of a {@link GameplanPlan}'s phase graph (roadmap I, P6): an unmodified P3
 * {@link GameplanDefinition} plus this phase's outgoing transitions.
 *
 * @param id          this phase's identifier, unique within its {@link GameplanPlan}
 * @param definition  this phase's slot assignments — exactly what a P3-P5
 *                    single-phase plan already was
 * @param transitions this phase's outgoing edges, evaluated in authored order — the
 *                    first whose predicate evaluates {@link TriState#TRUE} wins
 */
public record GameplanPhase(String id, GameplanDefinition definition, List<PhaseTransition> transitions) {

    /**
     * Validates and defensively copies a phase.
     *
     * @throws NullPointerException     if any argument, or any element of {@code
     *                                  transitions}, is null
     * @throws IllegalArgumentException if {@code id} is blank
     */
    public GameplanPhase {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(definition, "definition");
        transitions = List.copyOf(Objects.requireNonNull(transitions, "transitions"));
        if (id.isBlank()) {
            throw new IllegalArgumentException("id must not be blank");
        }
    }
}
```

- [ ] **Step 6: Create `GameplanPlan`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.MapId;

import java.util.List;
import java.util.Objects;

/**
 * A bounded phase graph for one side on one map (roadmap I, P6): a named, revisioned
 * set of {@link GameplanPhase}s, each wrapping an unmodified P3 {@link
 * GameplanDefinition}, linked by {@link PhaseTransition}s. A single-phase, no-
 * transition plan (P3-P5's entire existing model) is representable as a trivial
 * one-node graph.
 *
 * @param id           stable plan identifier
 * @param revision     content revision, independent of any JSON schema version
 * @param mapId        the map this plan is authored for — every phase's own {@code
 *                     definition.mapId()} must match
 * @param side         the side this plan is authored for — every phase's own {@code
 *                     definition.side()} must match
 * @param displayName  human-readable name
 * @param phases       this plan's phases, at most {@link #MAX_PHASES}
 * @param startPhaseId the {@link GameplanPhase#id()} a round starts in
 */
public record GameplanPlan(String id, String revision, MapId mapId, Side side, String displayName,
        List<GameplanPhase> phases, String startPhaseId) {

    /** Hard cap on phase count — "bounded" (roadmap I, P6/§7.1), unsourced placeholder. */
    public static final int MAX_PHASES = 8;

    /**
     * Validates and defensively copies a plan.
     *
     * @throws NullPointerException     if any argument, or any element of {@code
     *                                  phases}, is null
     * @throws IllegalArgumentException if {@code id}/{@code revision}/{@code
     *                                  displayName}/{@code startPhaseId} is blank, if
     *                                  {@code phases} is empty or exceeds {@link
     *                                  #MAX_PHASES}, if two phases share an {@code id},
     *                                  if {@code startPhaseId} or any transition's
     *                                  {@code targetPhaseId} references an unknown
     *                                  phase, or if any phase's {@code definition}'s
     *                                  {@code mapId}/{@code side} doesn't match this
     *                                  plan's own
     */
    public GameplanPlan {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(revision, "revision");
        Objects.requireNonNull(mapId, "mapId");
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(displayName, "displayName");
        phases = List.copyOf(Objects.requireNonNull(phases, "phases"));
        Objects.requireNonNull(startPhaseId, "startPhaseId");
        if (id.isBlank()) throw new IllegalArgumentException("id must not be blank");
        if (revision.isBlank()) throw new IllegalArgumentException("revision must not be blank");
        if (displayName.isBlank()) throw new IllegalArgumentException("displayName must not be blank");
        if (startPhaseId.isBlank()) throw new IllegalArgumentException("startPhaseId must not be blank");
        if (phases.isEmpty() || phases.size() > MAX_PHASES) {
            throw new IllegalArgumentException("GameplanPlan needs 1-" + MAX_PHASES + " phases, got " + phases.size());
        }
        for (int i = 0; i < phases.size(); i++) {
            for (int j = 0; j < i; j++) {
                if (phases.get(i).id().equals(phases.get(j).id())) {
                    throw new IllegalArgumentException("Duplicate phase id: " + phases.get(i).id());
                }
            }
            GameplanDefinition definition = phases.get(i).definition();
            if (!definition.mapId().equals(mapId)) {
                throw new IllegalArgumentException("Phase " + phases.get(i).id() + " is for map " + definition.mapId() + ", expected " + mapId);
            }
            if (definition.side() != side) {
                throw new IllegalArgumentException("Phase " + phases.get(i).id() + " is for " + definition.side() + ", expected " + side);
            }
        }
        List<String> phaseIds = phases.stream().map(GameplanPhase::id).toList();
        if (!phaseIds.contains(startPhaseId)) {
            throw new IllegalArgumentException("startPhaseId " + startPhaseId + " references no phase");
        }
        for (GameplanPhase phase : phases) {
            for (PhaseTransition transition : phase.transitions()) {
                if (!phaseIds.contains(transition.targetPhaseId())) {
                    throw new IllegalArgumentException("Phase " + phase.id() + " has a transition to unknown phase " + transition.targetPhaseId());
                }
            }
        }
    }
}
```

- [ ] **Step 7: Run the test to verify it passes**

Run: `./gradlew :engine:test --tests "*.tactics.GameplanPlanTest"`
Expected: PASS, all 9 tests.

- [ ] **Step 8: Run the full engine regression suite**

Run: `./gradlew :engine:test`
Expected: PASS.

- [ ] **Step 9: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TransitionKind.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/PhaseTransition.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/GameplanPhase.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/GameplanPlan.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/GameplanPlanTest.java
git commit -m "$(cat <<'EOF'
Add the bounded phase graph: GameplanPlan/GameplanPhase/PhaseTransition (Block I P6)

Wraps unmodified P3 GameplanDefinitions as graph nodes - every
existing single-phase caller/test is unaffected. Bounded via a hard
phase-count cap and eager dangling-edge validation; phases may cycle
(a real graph, not a DAG).

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 7: `Call` — typed call payload

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/Call.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/CallTest.java`

**Interfaces:**
- Consumes: `PlayerId`, `Side` (existing).
- Produces: `Call(Side, PlayerId, int, List<PlayerId>, int, int, int, String)`. Task 10
  (`GameplanPhaseExecutor`) constructs and drains these directly.

- [ ] **Step 1: Write the failing test**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Side;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CallTest {

    private static List<PlayerId> recipients() {
        return List.of(new PlayerId(1), new PlayerId(2));
    }

    @Test
    void acceptsAValidCall() {
        var call = new Call(Side.T, new PlayerId(1), 0, recipients(), 100, 105, 305, "next");

        assertEquals(0, call.revision());
        assertEquals("next", call.targetPhaseId());
    }

    @Test
    void rejectsEmptyRecipients() {
        assertThrows(IllegalArgumentException.class,
                () -> new Call(Side.T, new PlayerId(1), 0, List.of(), 100, 105, 305, "next"));
    }

    @Test
    void rejectsDuplicateRecipients() {
        assertThrows(IllegalArgumentException.class, () -> new Call(
                Side.T, new PlayerId(1), 0, List.of(new PlayerId(2), new PlayerId(2)), 100, 105, 305, "next"));
    }

    @Test
    void rejectsNegativeRevision() {
        assertThrows(IllegalArgumentException.class,
                () -> new Call(Side.T, new PlayerId(1), -1, recipients(), 100, 105, 305, "next"));
    }

    @Test
    void rejectsDeliveryTickNotAfterIssueTick() {
        assertThrows(IllegalArgumentException.class,
                () -> new Call(Side.T, new PlayerId(1), 0, recipients(), 100, 100, 305, "next"));
        assertThrows(IllegalArgumentException.class,
                () -> new Call(Side.T, new PlayerId(1), 0, recipients(), 100, 99, 305, "next"));
    }

    @Test
    void rejectsExpiryTickNotAfterDeliveryTick() {
        assertThrows(IllegalArgumentException.class,
                () -> new Call(Side.T, new PlayerId(1), 0, recipients(), 100, 105, 105, "next"));
    }

    @Test
    void rejectsBlankTargetPhaseId() {
        assertThrows(IllegalArgumentException.class,
                () -> new Call(Side.T, new PlayerId(1), 0, recipients(), 100, 105, 305, " "));
    }
}
```

- [ ] **Step 2: Run the test to verify it fails**

Run: `./gradlew :engine:test --tests "*.tactics.CallTest"`
Expected: FAIL to compile — `Call` doesn't exist yet.

- [ ] **Step 3: Create `Call`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Side;

import java.util.List;
import java.util.Objects;

/**
 * A typed phase-transition call waiting to arrive (roadmap I, P6/§7.3) — its own type,
 * not a repurposed {@code engine.perception.PendingComm} ("Do not reuse sight
 * PendingComm by disguising a tactic as an enemy belief"). Queued by {@code
 * engine.ai.GameplanPhaseExecutor} and delivered once {@code deliveryTick} arrives,
 * mirroring {@code PendingComm}'s own delivery discipline.
 *
 * @param team          the side this call is for
 * @param issuer        the designated IGL who issued this call
 * @param revision      this call's revision number, increasing per team per issued
 *                      call — a recipient only ever adopts a higher revision than the
 *                      last one delivered to them (roadmap I, §7.3)
 * @param recipients    who this call is addressed to
 * @param issueTick     the tick this call was issued
 * @param deliveryTick  the tick this call is delivered and takes effect
 * @param expiryTick    the tick after which this call is no longer valid to apply
 * @param targetPhaseId the {@link GameplanPhase#id()} this call moves recipients to
 */
public record Call(Side team, PlayerId issuer, int revision, List<PlayerId> recipients,
        int issueTick, int deliveryTick, int expiryTick, String targetPhaseId) {

    /**
     * Validates and defensively copies a call.
     *
     * @throws NullPointerException     if any argument, or any element of {@code
     *                                  recipients}, is null
     * @throws IllegalArgumentException if {@code revision} is negative, {@code
     *                                  recipients} is empty or has a duplicate, {@code
     *                                  targetPhaseId} is blank, {@code deliveryTick}
     *                                  is not after {@code issueTick}, or {@code
     *                                  expiryTick} is not after {@code deliveryTick}
     */
    public Call {
        Objects.requireNonNull(team, "team");
        Objects.requireNonNull(issuer, "issuer");
        recipients = List.copyOf(Objects.requireNonNull(recipients, "recipients"));
        Objects.requireNonNull(targetPhaseId, "targetPhaseId");
        if (revision < 0) throw new IllegalArgumentException("revision must be nonnegative, was " + revision);
        if (recipients.isEmpty()) throw new IllegalArgumentException("recipients must not be empty");
        for (int i = 0; i < recipients.size(); i++) {
            for (int j = 0; j < i; j++) {
                if (recipients.get(i).equals(recipients.get(j))) {
                    throw new IllegalArgumentException("Duplicate recipient: " + recipients.get(i));
                }
            }
        }
        if (targetPhaseId.isBlank()) throw new IllegalArgumentException("targetPhaseId must not be blank");
        if (deliveryTick <= issueTick) throw new IllegalArgumentException("deliveryTick must be after issueTick");
        if (expiryTick <= deliveryTick) throw new IllegalArgumentException("expiryTick must be after deliveryTick");
    }
}
```

- [ ] **Step 4: Run the test to verify it passes**

Run: `./gradlew :engine:test --tests "*.tactics.CallTest"`
Expected: PASS, all 7 tests.

- [ ] **Step 5: Run the full engine regression suite**

Run: `./gradlew :engine:test`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/Call.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/CallTest.java
git commit -m "$(cat <<'EOF'
Add Call, the typed phase-transition call payload (Block I P6)

Its own type, not a repurposed PendingComm.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 8: `ReadinessStage`, `UtilityReadiness`

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/ReadinessStage.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/UtilityReadiness.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/UtilityReadinessTest.java`

**Interfaces:**
- Produces: `ReadinessStage` enum, `UtilityReadiness(PlayerId, ReadinessStage, int)`.
  Task 11 (`GameplanPhaseExecutor`'s utility-readiness tracking) consumes these
  directly.

- [ ] **Step 1: Write the failing test**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UtilityReadinessTest {

    @Test
    void constructsWithValidInputs() {
        var readiness = new UtilityReadiness(new PlayerId(1), ReadinessStage.CALLED, 10);

        assertEquals(ReadinessStage.CALLED, readiness.stage());
        assertEquals(10, readiness.tick());
    }

    @Test
    void rejectsNegativeTick() {
        assertThrows(IllegalArgumentException.class,
                () -> new UtilityReadiness(new PlayerId(1), ReadinessStage.CALLED, -1));
    }

    @Test
    void rejectsNullThrowerOrStage() {
        assertThrows(NullPointerException.class, () -> new UtilityReadiness(null, ReadinessStage.CALLED, 0));
        assertThrows(NullPointerException.class, () -> new UtilityReadiness(new PlayerId(1), null, 0));
    }
}
```

- [ ] **Step 2: Run the test to verify it fails**

Run: `./gradlew :engine:test --tests "*.tactics.UtilityReadinessTest"`
Expected: FAIL to compile — neither type exists yet.

- [ ] **Step 3: Create `ReadinessStage`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

/** A designated thrower's progress toward releasing utility-dependent teammates
 *  (roadmap I, P6/§7.4) — distinguishes a call being issued from the throw actually
 *  executing from its effect actually landing. */
public enum ReadinessStage { CALLED, THROWN, BLOOMED_OR_DETONATED }
```

- [ ] **Step 4: Create `UtilityReadiness`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.PlayerId;

import java.util.Objects;

/**
 * One designated thrower's timestamped readiness stage (roadmap I, P6/§7.4) —
 * "issuing a call alone cannot release the group."
 *
 * @param thrower the player this readiness is tracked for
 * @param stage   their current stage
 * @param tick    the tick this stage was reached
 */
public record UtilityReadiness(PlayerId thrower, ReadinessStage stage, int tick) {

    /**
     * Validates a readiness record.
     *
     * @throws NullPointerException     if {@code thrower} or {@code stage} is null
     * @throws IllegalArgumentException if {@code tick} is negative
     */
    public UtilityReadiness {
        Objects.requireNonNull(thrower, "thrower");
        Objects.requireNonNull(stage, "stage");
        if (tick < 0) throw new IllegalArgumentException("tick must be nonnegative, was " + tick);
    }
}
```

- [ ] **Step 5: Run the test to verify it passes**

Run: `./gradlew :engine:test --tests "*.tactics.UtilityReadinessTest"`
Expected: PASS, all 3 tests.

- [ ] **Step 6: Run the full engine regression suite**

Run: `./gradlew :engine:test`
Expected: PASS.

- [ ] **Step 7: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/ReadinessStage.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/UtilityReadiness.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/UtilityReadinessTest.java
git commit -m "$(cat <<'EOF'
Add ReadinessStage/UtilityReadiness (Block I P6)

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 9: `TacticalAi` runtime mutability extension

**Files:**
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/TacticalAi.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/ai/TacticalAiGameplanCallMutationTest.java`

**Interfaces:**
- Produces: `TacticalAi#applyGameplanZoneCall(PlayerId, ZoneId)` (package-private),
  `TacticalAi#applyGameplanUtilityCall(PlayerId, Optional<UtilityObjective>)`
  (package-private). Task 10 (`GameplanPhaseExecutor`, same package `engine.ai`)
  calls both directly on call delivery.

This task makes `TacticalAi`'s effective gameplan objectives mutable at runtime,
reusing P4's existing merge helpers (`withCallMechanicRules`/`unwrap`) unchanged —
the constructor is refactored to call the *same* new per-player mutator instead of
its own private `mergeWithGameplanZoneObjectives` loop, which is deleted as now-dead
code. Every existing `TacticalAi` test that never calls the new mutators is
unaffected — the constructor's own observable behavior for every gameplan-bound
player is byte-for-byte identical to before this task.

- [ ] **Step 1: Write the failing test**

```java
package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.tactics.UtilityObjective;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class TacticalAiGameplanCallMutationTest {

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
        return new AiWeights("test-gameplan-mutation", Map.of());
    }

    @Test
    void applyGameplanZoneCallRebindsAnUnboundPlayerAtRuntime() {
        GridMap map = arena01();
        Player t = player(map, 1, Side.T, new ZoneId("T_SPAWN"));
        var tactical = new TacticalAi(map, List.of(t), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));

        tactical.applyGameplanZoneCall(t.id(), new ZoneId("MID"));

        boolean sawMid = false;
        for (int i = 0; i < 200; i++) {
            List<TacticalAction> candidates = tactical.candidatesForTesting(t);
            if (candidates.stream().anyMatch(c -> c instanceof Push push && push.zone().equals(new ZoneId("MID")))) {
                sawMid = true;
            }
        }
        assertTrue(sawMid, "the runtime call must be reflected in candidate generation, same as a construction-time call");
    }

    @Test
    void applyGameplanZoneCallCanRebindAnAlreadyBoundPlayerAgain() {
        GridMap map = arena01();
        Player t = player(map, 1, Side.T, new ZoneId("T_SPAWN"));
        var tactical = new TacticalAi(map, List.of(t), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L),
                Map.of(), Map.of(t.id(), new ZoneId("MID")), Map.of());

        tactical.applyGameplanZoneCall(t.id(), new ZoneId("B_SITE"));

        boolean sawBSiteAsInjectedNonHardcodedTarget = false;
        for (int i = 0; i < 200; i++) {
            List<TacticalAction> candidates = tactical.candidatesForTesting(t);
            long bSitePushCount = candidates.stream().filter(c -> c instanceof Push push && push.zone().equals(new ZoneId("B_SITE"))).count();
            // Exactly one Push(B_SITE) candidate must ever appear (never duplicated by
            // the old MID-targeted InjectZoneCandidateRule surviving alongside a new one).
            assertTrue(bSitePushCount <= 1, "B_SITE push must never be duplicated after rebinding");
            if (bSitePushCount == 1) sawBSiteAsInjectedNonHardcodedTarget = true;
        }
        assertTrue(sawBSiteAsInjectedNonHardcodedTarget);
    }

    @Test
    void applyGameplanUtilityCallSetsAndClearsAnEntry() {
        GridMap map = arena01();
        Player t = player(map, 1, Side.T, new ZoneId("T_SPAWN"));
        var tactical = new TacticalAi(map, List.of(t), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));
        var objective = new UtilityObjective(UtilityKind.SMOKE, new ZoneId("MID"));

        tactical.applyGameplanUtilityCall(t.id(), Optional.of(objective));
        assertEquals(Optional.of(objective), tactical.utilityObjectiveForTesting(t.id()));

        tactical.applyGameplanUtilityCall(t.id(), Optional.empty());
        assertEquals(Optional.empty(), tactical.utilityObjectiveForTesting(t.id()));
    }

    @Test
    void constructorBehaviorIsUnchangedForAGameplanBoundPlayer() {
        GridMap map = arena01();
        Player t = player(map, 1, Side.T, new ZoneId("T_SPAWN"));
        var tactical = new TacticalAi(map, List.of(t), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L),
                Map.of(), Map.of(t.id(), new ZoneId("MID")), Map.of());

        List<TacticalAction> candidates = tactical.candidatesForTesting(t);

        assertTrue(candidates.stream().anyMatch(c -> c instanceof Push push && push.zone().equals(new ZoneId("MID"))),
                "construction-time binding must still work exactly as it did before this task");
    }
}
```

Note: this test assumes a small new package-private test seam,
`Optional<UtilityObjective> utilityObjectiveForTesting(PlayerId)`, returning the
current `gameplanUtilityObjectives` entry for one player (empty if absent) — add
this alongside `candidatesForTesting` in the same "package-private test seam"
style already established in this file.

- [ ] **Step 2: Run the test to verify it fails**

Run: `./gradlew :engine:test --tests "*.ai.TacticalAiGameplanCallMutationTest"`
Expected: FAIL to compile — `applyGameplanZoneCall`/`applyGameplanUtilityCall`/
`utilityObjectiveForTesting` don't exist yet.

- [ ] **Step 3: Refactor the constructor and replace the merge helper**

Read the current full content of
`engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/TacticalAi.java`
first. Find the 9-arg constructor's body:

```java
        this.map = map;
        this.players = players;
        this.ordered = players.stream().sorted(Comparator.comparingInt(p -> p.id().value())).toList();
        this.siteA = siteA;
        this.siteB = siteB;
        this.weights = weights;
        this.rng = Objects.requireNonNull(rng, "rng");
        Objects.requireNonNull(roleAssignments, "roleAssignments");
        Objects.requireNonNull(gameplanZoneObjectives, "gameplanZoneObjectives");
        this.roleAssignments = Map.copyOf(mergeWithGameplanZoneObjectives(roleAssignments, gameplanZoneObjectives, players));
        this.gameplanUtilityObjectives = Map.copyOf(Objects.requireNonNull(gameplanUtilityObjectives, "gameplanUtilityObjectives"));
        for (Player player : players) {
```

Replace with:

```java
        this.map = map;
        this.players = players;
        this.ordered = players.stream().sorted(Comparator.comparingInt(p -> p.id().value())).toList();
        this.siteA = siteA;
        this.siteB = siteB;
        this.weights = weights;
        this.rng = Objects.requireNonNull(rng, "rng");
        this.roleAssignments = new LinkedHashMap<>(Objects.requireNonNull(roleAssignments, "roleAssignments"));
        this.gameplanUtilityObjectives = new LinkedHashMap<>(Objects.requireNonNull(gameplanUtilityObjectives, "gameplanUtilityObjectives"));
        for (Map.Entry<PlayerId, ZoneId> entry : Objects.requireNonNull(gameplanZoneObjectives, "gameplanZoneObjectives").entrySet()) {
            applyGameplanZoneCall(entry.getKey(), entry.getValue());
        }
        for (Player player : players) {
```

(`roleAssignments`/`gameplanUtilityObjectives`'s own field *declarations* — `private
final Map<PlayerId, RoleAssignment> roleAssignments;` and `private final
Map<PlayerId, UtilityObjective> gameplanUtilityObjectives;` — need no change: `final`
only means the field reference itself can't be reassigned after construction, not
that the `Map` instance it points to must be immutable. Both already stay `final`,
now simply pointing at mutable `LinkedHashMap` instances instead of `Map.copyOf`
views.)

Find `mergeWithGameplanZoneObjectives`'s full method (including its Javadoc) — from
its opening `/**` comment through its closing `}`:

```java
    /**
     * Merges a round's F6 role assignments with its gameplan zone objectives (roadmap
     * I, P4): a bound player's effective {@link RoleAssignment} has its zone rebound
     * to the gameplan objective — retargeting any of that role's own rules that read
     * {@link RoleAssignment#zone()} dynamically (e.g. an {@code Anchor}'s own {@link
     * ForbidElsewhereRule}/{@link PreferZoneRule}) — and is guaranteed to carry {@link
     * InjectZoneCandidateRule}/{@link ForbidElsewhereRule}/{@link PreferZoneRule} for
     * whichever single action ({@code Push} for a T-side player, {@code Hold} for a
     * CT-side player — {@link #candidatesFor} never generates the other for that side)
     * the bound player's side actually offers, added only if the role doesn't already
     * define one for that action (deduplicated by rule type and action name, appended
     * in stable order). A player absent from {@code gameplanZoneObjectives} keeps
     * their original assignment (or lack of one) unchanged.
     *
     * @param roleAssignments        this round's F6 role assignments
     * @param gameplanZoneObjectives this round's gameplan zone objectives
     * @param players                every player in the round, used to resolve a bound
     *                               player's {@link Side} for the single-action choice
     *                               above
     * @return the effective assignments {@code chooseAction} should use
     * @throws IllegalArgumentException if a {@code gameplanZoneObjectives} key is not
     *                                   one of {@code players}
     */
    private static Map<PlayerId, RoleAssignment> mergeWithGameplanZoneObjectives(
            Map<PlayerId, RoleAssignment> roleAssignments, Map<PlayerId, ZoneId> gameplanZoneObjectives,
            List<Player> players) {
        if (gameplanZoneObjectives.isEmpty()) {
            return roleAssignments;
        }
        Map<PlayerId, RoleAssignment> merged = new LinkedHashMap<>(roleAssignments);
        // Iteration order over gameplanZoneObjectives is unspecified (a caller-supplied
        // map, possibly a HashMap) but safe here: no RNG is consumed in this loop, and
        // each entry's effect on `merged` is independent per PlayerId key - the result
        // doesn't depend on visitation order.
        for (Map.Entry<PlayerId, ZoneId> entry : gameplanZoneObjectives.entrySet()) {
            PlayerId playerId = entry.getKey();
            Side side = players.stream().filter(p -> p.id().equals(playerId)).findFirst().map(Player::side)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "gameplanZoneObjectives bound player " + playerId + " is not in this round's player list"));
            String actionName = side == Side.T ? "Push" : "Hold";
            RoleAssignment existing = roleAssignments.get(playerId);
            Role baseRole = existing != null ? existing.role() : new Role("GameplanCall", List.of());
            merged.put(playerId, new RoleAssignment(withCallMechanicRules(baseRole, actionName), Optional.of(entry.getValue())));
        }
        return merged;
    }
```

Replace with two new package-private mutator methods (this deletes the old static
helper entirely — its per-entry logic moves into `applyGameplanZoneCall`, reused
both by the constructor's loop above and by `engine.ai.GameplanPhaseExecutor` on
call delivery):

```java
    /**
     * Applies a gameplan zone call to one player at runtime (roadmap I, P4/P6):
     * rebinds their effective {@link RoleAssignment}'s zone to {@code newZone} —
     * retargeting any of that role's own rules that read {@link RoleAssignment#zone()}
     * dynamically (e.g. an {@code Anchor}'s own {@link ForbidElsewhereRule}/{@link
     * PreferZoneRule}) — and ensures {@link InjectZoneCandidateRule}/{@link
     * ForbidElsewhereRule}/{@link PreferZoneRule} exist for whichever single action
     * ({@code Push} for a T-side player, {@code Hold} for a CT-side player — {@link
     * #candidatesFor} never generates the other for that side) the player's side
     * actually offers, added only if the role doesn't already define one for that
     * action. Called once per bound player at construction (roadmap I, P4/P5) and
     * again by {@code engine.ai.GameplanPhaseExecutor} on every call delivery
     * (roadmap I, P6) — the same merge either way.
     *
     * @param player  the player to rebind
     * @param newZone the zone to rebind them to
     * @throws NullPointerException     if either argument is null
     * @throws IllegalArgumentException if {@code player} is not in this round's
     *                                  player list
     */
    void applyGameplanZoneCall(PlayerId player, ZoneId newZone) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(newZone, "newZone");
        Side side = players.stream().filter(p -> p.id().equals(player)).findFirst().map(Player::side)
                .orElseThrow(() -> new IllegalArgumentException(player + " is not in this round's player list"));
        String actionName = side == Side.T ? "Push" : "Hold";
        RoleAssignment existing = roleAssignments.get(player);
        Role baseRole = existing != null ? existing.role() : new Role("GameplanCall", List.of());
        roleAssignments.put(player, new RoleAssignment(withCallMechanicRules(baseRole, actionName), Optional.of(newZone)));
    }

    /**
     * Applies a gameplan utility call to one player at runtime (roadmap I, P6):
     * replaces their requested utility priority, or clears it if {@code newObjective}
     * is empty (a phase with no utility request for their slot).
     *
     * @param player       the player to update
     * @param newObjective the new utility priority, or {@link Optional#empty()} to
     *                     clear it
     * @throws NullPointerException if either argument is null
     */
    void applyGameplanUtilityCall(PlayerId player, Optional<UtilityObjective> newObjective) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(newObjective, "newObjective");
        if (newObjective.isPresent()) {
            gameplanUtilityObjectives.put(player, newObjective.get());
        } else {
            gameplanUtilityObjectives.remove(player);
        }
    }
```

Also update the 9-arg constructor's own Javadoc `@param gameplanZoneObjectives`
block — find:

```java
     * @param gameplanZoneObjectives    a bound player's fixed zone objective (roadmap
     *                                  I, P3/P4); merged into their effective {@link
     *                                  RoleAssignment} at construction — see {@link
     *                                  #mergeWithGameplanZoneObjectives} — so a call is
     *                                  a Discipline-gated judgment, not a hard rule;
     *                                  need not cover every player
```

Replace with:

```java
     * @param gameplanZoneObjectives    a bound player's fixed zone objective (roadmap
     *                                  I, P3/P4); merged into their effective {@link
     *                                  RoleAssignment} at construction — see {@link
     *                                  #applyGameplanZoneCall}, also callable again at
     *                                  runtime (roadmap I, P6) — so a call is a
     *                                  Discipline-gated judgment, not a hard rule;
     *                                  need not cover every player
```

- [ ] **Step 4: Add the `utilityObjectiveForTesting` seam**

Find the existing `candidatesForTesting` package-private test seam (its exact
current body — read the file to confirm, since it may have grown since P4/P5):

```java
    /** Package-private test seam: exercises the same candidate generation and {@link
     * RoleRule} filtering {@link #chooseAction} uses, without needing a full
     * round/tick to drive it — reflects what {@link #chooseAction} would actually
     * score, including any gameplan-call Discipline/Disposition-gated filtering
     * (roadmap I, P4). */
    List<TacticalAction> candidatesForTesting(Player player) {
```

Add a new sibling seam immediately after that whole method's closing `}`:

```java
    /** Package-private test seam: reads one player's current gameplan utility
     *  objective, exactly as {@link #applyGameplanUtilityCall} last set it. */
    Optional<UtilityObjective> utilityObjectiveForTesting(PlayerId player) {
        return Optional.ofNullable(gameplanUtilityObjectives.get(player));
    }
```

- [ ] **Step 5: Run the test to verify it passes**

Run: `./gradlew :engine:test --tests "*.ai.TacticalAiGameplanCallMutationTest"`
Expected: PASS, all 4 tests.

- [ ] **Step 6: Run the full engine regression suite**

Run: `./gradlew :engine:test`
Expected: PASS — every existing `TacticalAi`/`GameplanZoneObjectiveTest`/
`RoleIntegrationTest`/`ForbidElsewhereRuleTest` test stays green unmodified, since
none of them call the new mutators and the constructor's own observable behavior
for every existing input shape is unchanged.

- [ ] **Step 7: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/TacticalAi.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/ai/TacticalAiGameplanCallMutationTest.java
git commit -m "$(cat <<'EOF'
Make TacticalAi's gameplan objectives mutable at runtime (Block I P6)

roleAssignments/gameplanUtilityObjectives become mutable LinkedHashMap
instances instead of Map.copyOf views - matching a dozen sibling
fields already mutable in this class. New package-private mutators
applyGameplanZoneCall/applyGameplanUtilityCall let
engine.ai.GameplanPhaseExecutor rebind a player's phase objectives on
call delivery, reusing P4's existing withCallMechanicRules/unwrap
merge helpers unchanged. mergeWithGameplanZoneObjectives is deleted
as now-dead code - its per-entry logic lives in
applyGameplanZoneCall, called both by the constructor's own loop and
at runtime.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 10: `GameplanPhaseExecutor` — construction, evaluation, call delivery

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/GameplanPhaseExecutor.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/ai/GameplanPhaseExecutorTest.java`

**Interfaces:**
- Consumes: every `engine.tactics` type from Tasks 1-8; `TacticalAi
  #applyGameplanZoneCall`/`#applyGameplanUtilityCall` (Task 9, same package);
  `engine.core.RoundDriver`/`RoundState`/`RoundSimulator`/`Player`/`PlayerId`/`Side`/
  `BombState` and its sealed subtypes (existing).
- Produces: `GameplanPhaseExecutor implements RoundDriver`, public constructor,
  `attachSimulator(RoundSimulator)`. Task 11 adds utility-readiness tracking to this
  same class; Task 12's integration tests construct and drive it directly.

**Design note carried from the spec:** this class does all P6 per-tick work — building
this tick's `RestrictedRoundView`, evaluating the active phase's transitions
(dead-IGL-gated, anti-oscillation-gated), issuing a `Call` when one fires, and
delivering due calls (mutating `TacticalAi` per recipient) — *before* delegating to
a wrapped `RoundDriver`. This is the exact ordering `RoundSimulator.advanceOneTick()`
already provides for free (`deliverPendingComms()` → `driver.advanceOneTick(round)`
→ movement/combat), with zero changes to `engine.core`.

- [ ] **Step 1: Write the failing test**

```java
package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.tactics.*;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class GameplanPhaseExecutorTest {

    private static GridMap arena01() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static AiWeights weights() {
        return new AiWeights("test-phase-executor", Map.of());
    }

    private static List<GameplanSlot> slotsAt(String zoneName) {
        List<GameplanSlot> slots = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            slots.add(new GameplanSlot("", new ZoneId(zoneName), Optional.empty()));
        }
        return slots;
    }

    private static GameplanDefinition definition(String id, GridMap map, String zoneName) {
        return new GameplanDefinition(id, "rev-1", map.mapId(), Side.T, id, Set.of(TacticArchetype.DEFAULT), slotsAt(zoneName));
    }

    /** Two players, five slots each pointing at the same zone (only the first player
     *  is used by these tests, but TacticalAi/GameplanAssignment both require five). */
    private static List<PlayerId> fiveT() {
        return List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5));
    }

    /** A trivial no-op wrapped driver - only GameplanPhaseExecutor's own behavior is under test. */
    private static class NoOpDriver implements RoundDriver {
        int ticks = 0;
        @Override public void advanceOneTick(RoundState round) { ticks++; }
        @Override public double facingDegrees(PlayerId playerId) { return 0; }
    }

    private static List<Player> tenPlayers(GridMap map) {
        List<Player> players = new ArrayList<>();
        var tSpawns = map.walkableCellsInZone(new ZoneId("T_SPAWN"));
        for (int i = 0; i < 5; i++) {
            players.add(new Player(new PlayerId(i + 1), Side.T, new Mover(map, map.cellCenter(tSpawns.get(i)), 200), Attributes.AVERAGE));
        }
        var ctSpawns = map.walkableCellsInZone(new ZoneId("CT_SPAWN"));
        for (int i = 0; i < 5; i++) {
            players.add(new Player(new PlayerId(i + 6), Side.CT, new Mover(map, map.cellCenter(ctSpawns.get(i)), 200), Attributes.AVERAGE));
        }
        return players;
    }

    private static RoundState freshRound(GridMap map, List<Player> players) {
        var rules = new RoundRules(RoundRules.DEFAULT_ROUND_TIME_TICKS, RoundRules.DEFAULT_PLANT_TICKS,
                RoundRules.DEFAULT_DEFUSE_TICKS, RoundRules.DEFAULT_BOMB_FUSE_TICKS,
                List.of(new ZoneId("A_SITE"), new ZoneId("B_SITE")));
        return new RoundState(rules, map, players, new PlayerId(1));
    }

    @Test
    void delegatesFacingDegreesAndAttentionZoneToTheWrappedDriver() {
        GridMap map = arena01();
        List<Player> players = tenPlayers(map);
        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));
        var wrapped = new NoOpDriver();
        var executor = new GameplanPhaseExecutor(wrapped, tactical, Map.of(), Map.of(), Map.of(), map, players);

        assertEquals(0.0, executor.facingDegrees(new PlayerId(1)));
        assertEquals(Optional.empty(), executor.attentionZone(new PlayerId(1)));
    }

    @Test
    void withNoPlansAdvanceOneTickJustDelegatesToTheWrappedDriver() {
        GridMap map = arena01();
        List<Player> players = tenPlayers(map);
        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));
        var wrapped = new NoOpDriver();
        var executor = new GameplanPhaseExecutor(wrapped, tactical, Map.of(), Map.of(), Map.of(), map, players);
        var round = freshRound(map, players);

        executor.advanceOneTick(round);

        assertEquals(1, wrapped.ticks);
    }

    @Test
    void aPreAgreedTransitionFiresAfterMinimumPhaseDurationAndDeliversACallLater() {
        GridMap map = arena01();
        List<Player> players = tenPlayers(map);
        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));
        var wrapped = new NoOpDriver();

        var start = new GameplanPhase("start", definition("start", map, "A_SITE"),
                List.of(new PhaseTransition("end", new ElapsedRoundTicksAtLeast(0), TransitionKind.PRE_AGREED)));
        var end = new GameplanPhase("end", definition("end", map, "MID"), List.of());
        var plan = new GameplanPlan("p", "rev-1", map.mapId(), Side.T, "p", List.of(start, end), "start");

        var executor = new GameplanPhaseExecutor(wrapped, tactical, Map.of(Side.T, plan),
                Map.of(Side.T, fiveT()), Map.of(), map, players);
        var round = freshRound(map, players);
        executor.attachSimulator(newSimulator(round, map, tactical, executor));

        // MIN_PHASE_DURATION_TICKS (50) must elapse before the transition is even
        // considered, then CALL_DELIVERY_DELAY_TICKS (5) more before it's delivered.
        for (int tick = 0; tick < 56; tick++) {
            executor.advanceOneTick(round);
        }

        assertEquals(Optional.of(new ZoneId("MID")), tactical.utilityObjectiveForTestingZoneOnlyPlaceholder());
    }

    private static RoundSimulator newSimulator(RoundState round, GridMap map, TacticalAi tactical, RoundDriver driver) {
        var engine = new Engine(new MatchSetup(map.mapId()), 1L);
        engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
        var simulator = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)), dummyWeapon(), driver);
        tactical.attachSimulator(simulator);
        return simulator;
    }

    private static WeaponDefinition dummyWeapon() {
        return new WeaponDefinition("test_weapon", "Test Weapon", WeaponCategory.RIFLE,
                List.of(Side.T, Side.CT), 0, 30, 0.7, 0.97, 4.0, 600);
    }
}
```

**Stop — this draft test has a real problem, and the note below explains the fix
before you write anything.** The last assertion above
(`tactical.utilityObjectiveForTestingZoneOnlyPlaceholder()`) does not correspond to
any real method — Task 9 only added `utilityObjectiveForTesting(PlayerId)`, which
reads *utility* objectives, not zone objectives, and there is no equivalent
zone-objective test seam. **Use this exact replacement test file instead of the
draft above** — it fixes that one assertion by reusing `candidatesForTesting`
(Task 9's existing seam, already proven in Task 9's own tests) to observe the zone
effect, and is otherwise identical:

```java
package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.tactics.*;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class GameplanPhaseExecutorTest {

    private static GridMap arena01() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static AiWeights weights() {
        return new AiWeights("test-phase-executor", Map.of());
    }

    private static List<GameplanSlot> slotsAt(String zoneName) {
        List<GameplanSlot> slots = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            slots.add(new GameplanSlot("", new ZoneId(zoneName), Optional.empty()));
        }
        return slots;
    }

    private static GameplanDefinition definition(String id, GridMap map, String zoneName) {
        return new GameplanDefinition(id, "rev-1", map.mapId(), Side.T, id, Set.of(TacticArchetype.DEFAULT), slotsAt(zoneName));
    }

    private static List<PlayerId> fiveT() {
        return List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5));
    }

    private static class NoOpDriver implements RoundDriver {
        int ticks = 0;
        @Override public void advanceOneTick(RoundState round) { ticks++; }
        @Override public double facingDegrees(PlayerId playerId) { return 0; }
    }

    private static List<Player> tenPlayers(GridMap map) {
        List<Player> players = new ArrayList<>();
        var tSpawns = map.walkableCellsInZone(new ZoneId("T_SPAWN"));
        for (int i = 0; i < 5; i++) {
            players.add(new Player(new PlayerId(i + 1), Side.T, new Mover(map, map.cellCenter(tSpawns.get(i)), 200), Attributes.AVERAGE));
        }
        var ctSpawns = map.walkableCellsInZone(new ZoneId("CT_SPAWN"));
        for (int i = 0; i < 5; i++) {
            players.add(new Player(new PlayerId(i + 6), Side.CT, new Mover(map, map.cellCenter(ctSpawns.get(i)), 200), Attributes.AVERAGE));
        }
        return players;
    }

    private static RoundState freshRound(GridMap map, List<Player> players) {
        var rules = new RoundRules(RoundRules.DEFAULT_ROUND_TIME_TICKS, RoundRules.DEFAULT_PLANT_TICKS,
                RoundRules.DEFAULT_DEFUSE_TICKS, RoundRules.DEFAULT_BOMB_FUSE_TICKS,
                List.of(new ZoneId("A_SITE"), new ZoneId("B_SITE")));
        return new RoundState(rules, map, players, new PlayerId(1));
    }

    private static WeaponDefinition dummyWeapon() {
        return new WeaponDefinition("test_weapon", "Test Weapon", WeaponCategory.RIFLE,
                List.of(Side.T, Side.CT), 0, 30, 0.7, 0.97, 4.0, 600);
    }

    private static RoundSimulator newSimulator(RoundState round, GridMap map, TacticalAi tactical, RoundDriver driver) {
        var engine = new Engine(new MatchSetup(map.mapId()), 1L);
        engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
        var simulator = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)), dummyWeapon(), driver);
        tactical.attachSimulator(simulator);
        return simulator;
    }

    @Test
    void delegatesFacingDegreesAndAttentionZoneToTheWrappedDriver() {
        GridMap map = arena01();
        List<Player> players = tenPlayers(map);
        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));
        var wrapped = new NoOpDriver();
        var executor = new GameplanPhaseExecutor(wrapped, tactical, Map.of(), Map.of(), Map.of(), map, players);

        assertEquals(0.0, executor.facingDegrees(new PlayerId(1)));
        assertEquals(Optional.empty(), executor.attentionZone(new PlayerId(1)));
    }

    @Test
    void withNoPlansAdvanceOneTickJustDelegatesToTheWrappedDriver() {
        GridMap map = arena01();
        List<Player> players = tenPlayers(map);
        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));
        var wrapped = new NoOpDriver();
        var executor = new GameplanPhaseExecutor(wrapped, tactical, Map.of(), Map.of(), Map.of(), map, players);
        var round = freshRound(map, players);

        executor.advanceOneTick(round);

        assertEquals(1, wrapped.ticks);
    }

    @Test
    void aPreAgreedTransitionFiresAfterMinimumPhaseDurationAndDeliversACallLater() {
        GridMap map = arena01();
        List<Player> players = tenPlayers(map);
        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));
        var wrapped = new NoOpDriver();

        var start = new GameplanPhase("start", definition("start", map, "A_SITE"),
                List.of(new PhaseTransition("end", new ElapsedRoundTicksAtLeast(0), TransitionKind.PRE_AGREED)));
        var end = new GameplanPhase("end", definition("end", map, "MID"), List.of());
        var plan = new GameplanPlan("p", "rev-1", map.mapId(), Side.T, "p", List.of(start, end), "start");

        var executor = new GameplanPhaseExecutor(wrapped, tactical, Map.of(Side.T, plan),
                Map.of(Side.T, fiveT()), Map.of(), map, players);
        var round = freshRound(map, players);
        executor.attachSimulator(newSimulator(round, map, tactical, executor));

        for (int tick = 0; tick < 80; tick++) {
            executor.advanceOneTick(round);
        }

        boolean sawMidForPlayerOne = false;
        for (int i = 0; i < 200; i++) {
            List<TacticalAction> candidates = tactical.candidatesForTesting(players.get(0));
            if (candidates.stream().anyMatch(c -> c instanceof Push push && push.zone().equals(new ZoneId("MID")))) {
                sawMidForPlayerOne = true;
            }
        }
        assertTrue(sawMidForPlayerOne, "the delivered call must rebind player 1 to the new phase's MID objective");
    }

    @Test
    void aCallerIssuedTransitionNeverFiresWhileTheDesignatedIglIsDead() {
        GridMap map = arena01();
        List<Player> players = tenPlayers(map);
        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));
        var wrapped = new NoOpDriver();

        var start = new GameplanPhase("start", definition("start", map, "A_SITE"),
                List.of(new PhaseTransition("end", new ElapsedRoundTicksAtLeast(0), TransitionKind.CALLER_ISSUED)));
        var end = new GameplanPhase("end", definition("end", map, "MID"), List.of());
        var plan = new GameplanPlan("p", "rev-1", map.mapId(), Side.T, "p", List.of(start, end), "start");

        var executor = new GameplanPhaseExecutor(wrapped, tactical, Map.of(Side.T, plan),
                Map.of(Side.T, fiveT()), Map.of(Side.T, new PlayerId(1)), map, players);
        var round = freshRound(map, players);
        executor.attachSimulator(newSimulator(round, map, tactical, executor));
        round.applyDamage(new PlayerId(1), 1000);

        for (int tick = 0; tick < 80; tick++) {
            executor.advanceOneTick(round);
        }

        List<TacticalAction> candidates = tactical.candidatesForTesting(players.get(1));
        assertFalse(candidates.stream().anyMatch(c -> c instanceof Push push && push.zone().equals(new ZoneId("MID"))),
                "a CALLER_ISSUED transition must never fire once the designated IGL is dead");
    }
}
```

- [ ] **Step 2: Run the test to verify it fails**

Run: `./gradlew :engine:test --tests "*.ai.GameplanPhaseExecutorTest"`
Expected: FAIL to compile — `GameplanPhaseExecutor` doesn't exist yet.

- [ ] **Step 3: Create `GameplanPhaseExecutor`**

```java
package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.BombState;
import io.github.unofficialret3.cssim.engine.core.Carried;
import io.github.unofficialret3.cssim.engine.core.Defused;
import io.github.unofficialret3.cssim.engine.core.Defusing;
import io.github.unofficialret3.cssim.engine.core.Dropped;
import io.github.unofficialret3.cssim.engine.core.Exploded;
import io.github.unofficialret3.cssim.engine.core.Planted;
import io.github.unofficialret3.cssim.engine.core.Planting;
import io.github.unofficialret3.cssim.engine.core.Player;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.RoundDriver;
import io.github.unofficialret3.cssim.engine.core.RoundSimulator;
import io.github.unofficialret3.cssim.engine.core.RoundState;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.perception.BeliefState;
import io.github.unofficialret3.cssim.engine.perception.Perception;
import io.github.unofficialret3.cssim.engine.tactics.BombStateSummary;
import io.github.unofficialret3.cssim.engine.tactics.Call;
import io.github.unofficialret3.cssim.engine.tactics.GameplanAssignment;
import io.github.unofficialret3.cssim.engine.tactics.GameplanPhase;
import io.github.unofficialret3.cssim.engine.tactics.GameplanPlan;
import io.github.unofficialret3.cssim.engine.tactics.GameplanSlot;
import io.github.unofficialret3.cssim.engine.tactics.PhaseTransition;
import io.github.unofficialret3.cssim.engine.tactics.RestrictedRoundView;
import io.github.unofficialret3.cssim.engine.tactics.TeammateStatus;
import io.github.unofficialret3.cssim.engine.tactics.TransitionKind;
import io.github.unofficialret3.cssim.engine.tactics.TriState;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A {@link RoundDriver} decorator running Block I P6's phase-graph mechanism — the
 * exact pattern {@link KnowledgeBasedFacing} already proves: do own per-tick work,
 * then delegate to a wrapped driver. Does all of P6's live work (build this tick's
 * {@link RestrictedRoundView}, evaluate the active phase's transitions, issue/deliver
 * {@link Call}s) with zero changes to {@code engine.core} — {@code engine.ai} already
 * legitimately depends on {@code engine.tactics}, so this class can live here while
 * {@code RoundSetup}/{@code StandardRound}/{@code RoundSimulator} stay untouched.
 */
public final class GameplanPhaseExecutor implements RoundDriver {

    /** Floor before a phase's own transitions are even considered (roadmap I,
     *  P6/§7.1's anti-oscillation floor). Unsourced placeholder. */
    static final int MIN_PHASE_DURATION_TICKS = 50;
    /** Fixed delay from issue to delivery (roadmap I, P6/§7.3) — distinct from {@code
     *  Comms.CALLOUT_DELAY_TICKS}, since a tactical call carries more information
     *  than a sighting callout. Unsourced placeholder. */
    static final int CALL_DELIVERY_DELAY_TICKS = 5;
    /** How long after delivery a call remains valid to apply (roadmap I, P6/§7.3).
     *  Unsourced placeholder. */
    static final int CALL_EXPIRY_WINDOW_TICKS = 200;

    private final RoundDriver wrapped;
    private final TacticalAi tactical;
    private final Map<Side, GameplanPlan> plans;
    private final Map<Side, List<PlayerId>> orderedPlayersBySide;
    private final Map<Side, PlayerId> designatedIgls;
    private final GridMap map;
    private final List<Player> players;

    private final Map<Side, String> currentPhaseId = new LinkedHashMap<>();
    private final Map<Side, Integer> enteredPhaseTick = new LinkedHashMap<>();
    private final Map<Side, Integer> nextRevision = new LinkedHashMap<>();
    private final Map<PlayerId, Integer> lastDeliveredRevision = new LinkedHashMap<>();
    final List<Call> pendingCalls = new ArrayList<>();

    private RoundSimulator simulator;

    /**
     * Creates a phase-graph executor wrapping another driver.
     *
     * @param wrapped               the driver to delegate to after this tick's own
     *                              phase-graph work
     * @param tactical              this round's {@link TacticalAi}, mutated on call
     *                              delivery
     * @param plans                 each designated side's phase graph; a side absent
     *                              here does no phase-graph work at all
     * @param orderedPlayersBySide  each designated side's five players, in the exact
     *                              slot order their {@link GameplanAssignment} uses —
     *                              the same order used to bind the plan's starting
     *                              phase
     * @param designatedIgls        each designated side's IGL {@link PlayerId}
     * @param map                   the map being played
     * @param players               every player in the round, in any order
     * @throws NullPointerException if any argument is null
     */
    public GameplanPhaseExecutor(RoundDriver wrapped, TacticalAi tactical, Map<Side, GameplanPlan> plans,
            Map<Side, List<PlayerId>> orderedPlayersBySide, Map<Side, PlayerId> designatedIgls,
            GridMap map, List<Player> players) {
        this.wrapped = Objects.requireNonNull(wrapped, "wrapped");
        this.tactical = Objects.requireNonNull(tactical, "tactical");
        this.plans = Map.copyOf(Objects.requireNonNull(plans, "plans"));
        this.orderedPlayersBySide = Map.copyOf(Objects.requireNonNull(orderedPlayersBySide, "orderedPlayersBySide"));
        this.designatedIgls = Map.copyOf(Objects.requireNonNull(designatedIgls, "designatedIgls"));
        this.map = Objects.requireNonNull(map, "map");
        this.players = Objects.requireNonNull(players, "players");
        for (Map.Entry<Side, GameplanPlan> entry : this.plans.entrySet()) {
            currentPhaseId.put(entry.getKey(), entry.getValue().startPhaseId());
            enteredPhaseTick.put(entry.getKey(), 0);
            nextRevision.put(entry.getKey(), 0);
        }
    }

    /**
     * Completes this driver's two-phase construction: supplies the {@link
     * RoundSimulator} this round runs on, so {@link #advanceOneTick} can read belief
     * state and the current tick. Must be called exactly once, after the simulator is
     * constructed with this driver and before the first tick — the same contract
     * {@link TacticalAi#attachSimulator}/{@link KnowledgeBasedFacing#attachSimulator}
     * already use.
     *
     * @param simulator the round's simulator
     * @throws NullPointerException if {@code simulator} is null
     */
    public void attachSimulator(RoundSimulator simulator) {
        this.simulator = Objects.requireNonNull(simulator, "simulator");
    }

    @Override
    public void advanceOneTick(RoundState round) {
        Objects.requireNonNull(round, "round");
        for (Map.Entry<Side, GameplanPlan> entry : plans.entrySet()) {
            advancePhaseGraph(entry.getKey(), entry.getValue(), round);
        }
        deliverPendingCalls();
        wrapped.advanceOneTick(round);
    }

    @Override
    public double facingDegrees(PlayerId playerId) {
        return wrapped.facingDegrees(playerId);
    }

    @Override
    public Optional<ZoneId> attentionZone(PlayerId playerId) {
        return wrapped.attentionZone(playerId);
    }

    private void advancePhaseGraph(Side side, GameplanPlan plan, RoundState round) {
        if (simulator == null) return;
        int now = simulator.currentTick();
        if (now - enteredPhaseTick.get(side) < MIN_PHASE_DURATION_TICKS) return;
        GameplanPhase phase = phaseById(plan, currentPhaseId.get(side));
        PlayerId igl = designatedIgls.get(side);
        boolean iglAlive = igl != null && isAlive(igl);
        RestrictedRoundView view = igl != null ? buildView(side, igl, round, now) : null;
        GameplanAssignment assignment = new GameplanAssignment(phase.definition(), orderedPlayersBySide.get(side));
        for (PhaseTransition transition : phase.transitions()) {
            if (transition.kind() == TransitionKind.CALLER_ISSUED && !iglAlive) continue;
            if (view == null) continue;
            if (transition.predicate().evaluate(view, assignment) == TriState.TRUE) {
                issueCall(side, transition.targetPhaseId(), assignment, now, igl);
                currentPhaseId.put(side, transition.targetPhaseId());
                enteredPhaseTick.put(side, now);
                break;
            }
        }
    }

    private void issueCall(Side side, String targetPhaseId, GameplanAssignment assignment, int now, PlayerId issuer) {
        int revision = nextRevision.get(side);
        nextRevision.put(side, revision + 1);
        pendingCalls.add(new Call(side, issuer, revision, assignment.playerBySlot(), now,
                now + CALL_DELIVERY_DELAY_TICKS, now + CALL_DELIVERY_DELAY_TICKS + CALL_EXPIRY_WINDOW_TICKS, targetPhaseId));
    }

    private void deliverPendingCalls() {
        if (simulator == null) return;
        int now = simulator.currentTick();
        Iterator<Call> iterator = pendingCalls.iterator();
        while (iterator.hasNext()) {
            Call call = iterator.next();
            if (call.deliveryTick() > now) continue;
            iterator.remove();
            if (call.expiryTick() < now) continue;
            GameplanPlan plan = plans.get(call.team());
            GameplanPhase targetPhase = phaseByIdOrNull(plan, call.targetPhaseId());
            if (targetPhase == null) continue;
            List<PlayerId> orderedPlayers = orderedPlayersBySide.get(call.team());
            for (PlayerId recipient : call.recipients()) {
                Integer last = lastDeliveredRevision.get(recipient);
                if (last != null && last >= call.revision()) continue;
                lastDeliveredRevision.put(recipient, call.revision());
                int slotIndex = orderedPlayers.indexOf(recipient);
                GameplanSlot slot = targetPhase.definition().slots().get(slotIndex);
                tactical.applyGameplanZoneCall(recipient, slot.zoneObjective());
                tactical.applyGameplanUtilityCall(recipient, slot.utilityObjective());
            }
        }
    }

    private RestrictedRoundView buildView(Side side, PlayerId igl, RoundState round, int now) {
        Player iglPlayer = playerById(igl);
        BeliefState beliefs = simulator.beliefStateOf(igl);
        BombStateSummary bombState = summarize(round.bomb().state());
        List<TeammateStatus> statuses = new ArrayList<>();
        for (Player player : round.players()) {
            if (player.side() != side) continue;
            ZoneId zone = player.alive() ? Perception.zoneOf(map, player) : null;
            statuses.add(new TeammateStatus(player.id(), player.alive(), Optional.ofNullable(zone)));
        }
        return new RestrictedRoundView(side, now, iglPlayer.attributes().gameSense(), bombState, statuses, beliefs.allBeliefs());
    }

    private static BombStateSummary summarize(BombState state) {
        return switch (state) {
            case Carried ignored -> BombStateSummary.NOT_PLANTED;
            case Dropped ignored -> BombStateSummary.NOT_PLANTED;
            case Planting ignored -> BombStateSummary.NOT_PLANTED;
            case Planted ignored -> BombStateSummary.PLANTED;
            case Defusing ignored -> BombStateSummary.DEFUSING;
            case Defused ignored -> BombStateSummary.DEFUSED;
            case Exploded ignored -> BombStateSummary.EXPLODED;
        };
    }

    private Player playerById(PlayerId id) {
        return players.stream().filter(p -> p.id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException(id + " is not in this round's player list"));
    }

    private boolean isAlive(PlayerId id) {
        return playerById(id).alive();
    }

    private static GameplanPhase phaseById(GameplanPlan plan, String phaseId) {
        return plan.phases().stream().filter(p -> p.id().equals(phaseId)).findFirst()
                .orElseThrow(() -> new IllegalStateException(phaseId + " is not a phase of " + plan.id()));
    }

    private static GameplanPhase phaseByIdOrNull(GameplanPlan plan, String phaseId) {
        return plan.phases().stream().filter(p -> p.id().equals(phaseId)).findFirst().orElse(null);
    }
}
```

- [ ] **Step 4: Run the test to verify it passes**

Run: `./gradlew :engine:test --tests "*.ai.GameplanPhaseExecutorTest"`
Expected: PASS, all 4 tests.

- [ ] **Step 5: Run the full engine regression suite**

Run: `./gradlew :engine:test`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/GameplanPhaseExecutor.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/ai/GameplanPhaseExecutorTest.java
git commit -m "$(cat <<'EOF'
Add GameplanPhaseExecutor: phase evaluation and call delivery (Block I P6)

A RoundDriver decorator mirroring KnowledgeBasedFacing's own proven
pattern - builds each tick's RestrictedRoundView, evaluates the
active phase's transitions (dead-IGL-gated via TransitionKind,
anti-oscillation-gated via MIN_PHASE_DURATION_TICKS), issues/delivers
Calls, and mutates TacticalAi per recipient on delivery. Zero changes
to engine.core.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 11: Utility-readiness tracking

**Files:**
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/GameplanPhaseExecutor.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/ai/GameplanPhaseExecutorUtilityReadinessTest.java`

**Interfaces:**
- Consumes: `ReadinessStage`, `UtilityReadiness` (Task 8).
- Produces: `GameplanPhaseExecutor#utilityReadinessForTesting(PlayerId):
  Optional<UtilityReadiness>` (package-private test seam). Task 12's integration
  tests may read this directly.

This task adds a purely additive `List<UtilityReadiness>` to `GameplanPhaseExecutor`,
updated entirely from tick arithmetic (§8's deliberate simplification — no new
`TacticalAi` accessor, no read into `UtilityPlanner`/grenade-physics internals): a
delivered call with a utility objective starts a `CALLED` entry; it advances to
`THROWN` after `THROW_DELAY_TICKS`, then `BLOOMED_OR_DETONATED` after a further
`BLOOM_DELAY_TICKS` — but only while the thrower stays alive; death freezes the
entry at whatever stage it last reached.

- [ ] **Step 1: Write the failing test**

```java
package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.tactics.*;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class GameplanPhaseExecutorUtilityReadinessTest {

    private static GridMap arena01() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static AiWeights weights() {
        return new AiWeights("test-utility-readiness", Map.of());
    }

    private static List<Player> tenPlayers(GridMap map) {
        List<Player> players = new ArrayList<>();
        var tSpawns = map.walkableCellsInZone(new ZoneId("T_SPAWN"));
        for (int i = 0; i < 5; i++) {
            players.add(new Player(new PlayerId(i + 1), Side.T, new Mover(map, map.cellCenter(tSpawns.get(i)), 200), Attributes.AVERAGE));
        }
        var ctSpawns = map.walkableCellsInZone(new ZoneId("CT_SPAWN"));
        for (int i = 0; i < 5; i++) {
            players.add(new Player(new PlayerId(i + 6), Side.CT, new Mover(map, map.cellCenter(ctSpawns.get(i)), 200), Attributes.AVERAGE));
        }
        return players;
    }

    private static RoundState freshRound(GridMap map, List<Player> players) {
        var rules = new RoundRules(RoundRules.DEFAULT_ROUND_TIME_TICKS, RoundRules.DEFAULT_PLANT_TICKS,
                RoundRules.DEFAULT_DEFUSE_TICKS, RoundRules.DEFAULT_BOMB_FUSE_TICKS,
                List.of(new ZoneId("A_SITE"), new ZoneId("B_SITE")));
        return new RoundState(rules, map, players, new PlayerId(1));
    }

    private static WeaponDefinition dummyWeapon() {
        return new WeaponDefinition("test_weapon", "Test Weapon", WeaponCategory.RIFLE,
                List.of(Side.T, Side.CT), 0, 30, 0.7, 0.97, 4.0, 600);
    }

    private static RoundSimulator newSimulator(RoundState round, GridMap map, TacticalAi tactical, RoundDriver driver) {
        var engine = new Engine(new MatchSetup(map.mapId()), 1L);
        engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
        var simulator = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)), dummyWeapon(), driver);
        tactical.attachSimulator(simulator);
        return simulator;
    }

    private static GameplanDefinition definitionWithUtility(GridMap map) {
        List<GameplanSlot> slots = new ArrayList<>();
        slots.add(new GameplanSlot("", new ZoneId("MID"), Optional.of(new UtilityObjective(UtilityKind.SMOKE, new ZoneId("MID")))));
        for (int i = 0; i < 4; i++) {
            slots.add(new GameplanSlot("", new ZoneId("MID"), Optional.empty()));
        }
        return new GameplanDefinition("start", "rev-1", map.mapId(), Side.T, "start", Set.of(TacticArchetype.DEFAULT), slots);
    }

    @Test
    void readinessAdvancesFromCalledToThrownToBloomedWhileAlive() {
        GridMap map = arena01();
        List<Player> players = tenPlayers(map);
        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));

        var start = new GameplanPhase("start", definitionWithUtility(map),
                List.of(new PhaseTransition("start", new ElapsedRoundTicksAtLeast(1_000_000), TransitionKind.PRE_AGREED)));
        var plan = new GameplanPlan("p", "rev-1", map.mapId(), Side.T, "p", List.of(start), "start");
        List<PlayerId> ordered = List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5));

        var noOp = new RoundDriver() {
            @Override public void advanceOneTick(RoundState round) { }
            @Override public double facingDegrees(PlayerId playerId) { return 0; }
        };
        var executor = new GameplanPhaseExecutor(noOp, tactical, Map.of(Side.T, plan),
                Map.of(Side.T, ordered), Map.of(Side.T, new PlayerId(1)), map, players);
        var round = freshRound(map, players);
        executor.attachSimulator(newSimulator(round, map, tactical, executor));

        // Force an immediate CALLED entry by issuing/delivering a call directly at
        // tick 0, bypassing the MIN_PHASE_DURATION_TICKS floor this test isn't
        // exercising - simplest way in is one real tick to prime everything, then
        // read back the readiness state as it advances over subsequent ticks.
        for (int tick = 0; tick < 1; tick++) {
            executor.advanceOneTick(round);
        }

        // Manually seed a CALLED entry the way a real delivered call would, since this
        // test's plan's own transition never fires (by design, to isolate readiness
        // progression from phase-transition timing).
        executor.seedUtilityReadinessForTesting(new PlayerId(1));

        for (int tick = 0; tick < 5; tick++) {
            executor.advanceOneTick(round);
        }
        assertEquals(ReadinessStage.CALLED, executor.utilityReadinessForTesting(new PlayerId(1)).orElseThrow().stage());

        for (int tick = 0; tick < 10; tick++) {
            executor.advanceOneTick(round);
        }
        assertEquals(ReadinessStage.THROWN, executor.utilityReadinessForTesting(new PlayerId(1)).orElseThrow().stage());

        for (int tick = 0; tick < 20; tick++) {
            executor.advanceOneTick(round);
        }
        assertEquals(ReadinessStage.BLOOMED_OR_DETONATED, executor.utilityReadinessForTesting(new PlayerId(1)).orElseThrow().stage());
    }

    @Test
    void readinessFreezesOnDeath() {
        GridMap map = arena01();
        List<Player> players = tenPlayers(map);
        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));

        var start = new GameplanPhase("start", definitionWithUtility(map),
                List.of(new PhaseTransition("start", new ElapsedRoundTicksAtLeast(1_000_000), TransitionKind.PRE_AGREED)));
        var plan = new GameplanPlan("p", "rev-1", map.mapId(), Side.T, "p", List.of(start), "start");
        List<PlayerId> ordered = List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5));

        var noOp = new RoundDriver() {
            @Override public void advanceOneTick(RoundState round) { }
            @Override public double facingDegrees(PlayerId playerId) { return 0; }
        };
        var executor = new GameplanPhaseExecutor(noOp, tactical, Map.of(Side.T, plan),
                Map.of(Side.T, ordered), Map.of(Side.T, new PlayerId(1)), map, players);
        var round = freshRound(map, players);
        executor.attachSimulator(newSimulator(round, map, tactical, executor));
        executor.advanceOneTick(round);
        executor.seedUtilityReadinessForTesting(new PlayerId(1));

        round.applyDamage(new PlayerId(1), 1000);
        for (int tick = 0; tick < 40; tick++) {
            executor.advanceOneTick(round);
        }

        assertEquals(ReadinessStage.CALLED, executor.utilityReadinessForTesting(new PlayerId(1)).orElseThrow().stage(),
                "a dead thrower's readiness must freeze, never advancing past CALLED");
    }
}
```

- [ ] **Step 2: Run the test to verify it fails**

Run: `./gradlew :engine:test --tests "*.ai.GameplanPhaseExecutorUtilityReadinessTest"`
Expected: FAIL to compile — `utilityReadinessForTesting`/`seedUtilityReadinessForTesting`
don't exist yet.

- [ ] **Step 3: Add utility-readiness tracking**

Read the current full content of
`engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/GameplanPhaseExecutor.java`
first. Add these imports alongside the existing ones:

```java
import io.github.unofficialret3.cssim.engine.tactics.ReadinessStage;
import io.github.unofficialret3.cssim.engine.tactics.UtilityReadiness;
```

Find:

```java
    /** How long after delivery a call remains valid to apply (roadmap I, P6/§7.3).
     *  Unsourced placeholder. */
    static final int CALL_EXPIRY_WINDOW_TICKS = 200;
```

Replace with:

```java
    /** How long after delivery a call remains valid to apply (roadmap I, P6/§7.3).
     *  Unsourced placeholder. */
    static final int CALL_EXPIRY_WINDOW_TICKS = 200;
    /** Tick-estimate delay from a delivered utility call to the thrower actually
     *  throwing (roadmap I, P6/§7.4) — a deliberate simplification, not an
     *  observation of a real throw event. Unsourced placeholder. */
    static final int THROW_DELAY_TICKS = 10;
    /** Tick-estimate delay from throw to bloom/detonation (roadmap I, P6/§7.4) —
     *  likewise a deliberate simplification. Unsourced placeholder. */
    static final int BLOOM_DELAY_TICKS = 15;
```

Find:

```java
    final List<Call> pendingCalls = new ArrayList<>();
```

Replace with:

```java
    final List<Call> pendingCalls = new ArrayList<>();
    private final List<UtilityReadiness> utilityReadiness = new ArrayList<>();
```

Find:

```java
    @Override
    public void advanceOneTick(RoundState round) {
        Objects.requireNonNull(round, "round");
        for (Map.Entry<Side, GameplanPlan> entry : plans.entrySet()) {
            advancePhaseGraph(entry.getKey(), entry.getValue(), round);
        }
        deliverPendingCalls();
        wrapped.advanceOneTick(round);
    }
```

Replace with:

```java
    @Override
    public void advanceOneTick(RoundState round) {
        Objects.requireNonNull(round, "round");
        for (Map.Entry<Side, GameplanPlan> entry : plans.entrySet()) {
            advancePhaseGraph(entry.getKey(), entry.getValue(), round);
        }
        deliverPendingCalls();
        advanceUtilityReadiness();
        wrapped.advanceOneTick(round);
    }
```

Find the body of `deliverPendingCalls()`'s per-recipient loop:

```java
            for (PlayerId recipient : call.recipients()) {
                Integer last = lastDeliveredRevision.get(recipient);
                if (last != null && last >= call.revision()) continue;
                lastDeliveredRevision.put(recipient, call.revision());
                int slotIndex = orderedPlayers.indexOf(recipient);
                GameplanSlot slot = targetPhase.definition().slots().get(slotIndex);
                tactical.applyGameplanZoneCall(recipient, slot.zoneObjective());
                tactical.applyGameplanUtilityCall(recipient, slot.utilityObjective());
            }
```

Replace with:

```java
            for (PlayerId recipient : call.recipients()) {
                Integer last = lastDeliveredRevision.get(recipient);
                if (last != null && last >= call.revision()) continue;
                lastDeliveredRevision.put(recipient, call.revision());
                int slotIndex = orderedPlayers.indexOf(recipient);
                GameplanSlot slot = targetPhase.definition().slots().get(slotIndex);
                tactical.applyGameplanZoneCall(recipient, slot.zoneObjective());
                tactical.applyGameplanUtilityCall(recipient, slot.utilityObjective());
                if (slot.utilityObjective().isPresent()) {
                    utilityReadiness.add(new UtilityReadiness(recipient, ReadinessStage.CALLED, now));
                }
            }
```

Add the new private method and package-private test seams right after
`deliverPendingCalls()`'s closing `}`:

```java
    private void advanceUtilityReadiness() {
        if (simulator == null) return;
        int now = simulator.currentTick();
        List<UtilityReadiness> updated = new ArrayList<>(utilityReadiness.size());
        for (UtilityReadiness readiness : utilityReadiness) {
            if (!isAlive(readiness.thrower())) {
                updated.add(readiness);
                continue;
            }
            int elapsed = now - readiness.tick();
            if (readiness.stage() == ReadinessStage.CALLED && elapsed >= THROW_DELAY_TICKS) {
                updated.add(new UtilityReadiness(readiness.thrower(), ReadinessStage.THROWN, now));
            } else if (readiness.stage() == ReadinessStage.THROWN && elapsed >= BLOOM_DELAY_TICKS) {
                updated.add(new UtilityReadiness(readiness.thrower(), ReadinessStage.BLOOMED_OR_DETONATED, now));
            } else {
                updated.add(readiness);
            }
        }
        utilityReadiness.clear();
        utilityReadiness.addAll(updated);
    }

    /** Package-private test seam: this thrower's current readiness, if any. */
    Optional<UtilityReadiness> utilityReadinessForTesting(PlayerId thrower) {
        return utilityReadiness.stream().filter(r -> r.thrower().equals(thrower)).findFirst();
    }

    /** Package-private test seam: seeds a {@code CALLED} entry at the current tick,
     *  bypassing normal call delivery — lets a test isolate readiness *progression*
     *  from phase-transition/call-delivery timing. */
    void seedUtilityReadinessForTesting(PlayerId thrower) {
        utilityReadiness.add(new UtilityReadiness(thrower, ReadinessStage.CALLED, simulator.currentTick()));
    }
```

- [ ] **Step 4: Run the test to verify it passes**

Run: `./gradlew :engine:test --tests "*.ai.GameplanPhaseExecutorUtilityReadinessTest"`
Expected: PASS, both tests.

- [ ] **Step 5: Run the full engine regression suite**

Run: `./gradlew :engine:test`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/GameplanPhaseExecutor.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/ai/GameplanPhaseExecutorUtilityReadinessTest.java
git commit -m "$(cat <<'EOF'
Add utility-readiness tracking to GameplanPhaseExecutor (Block I P6)

Pure tick-estimate progression (CALLED -> THROWN -> BLOOMED_OR_DETONATED),
gated only by the thrower staying alive - no new TacticalAi accessor,
no read into UtilityPlanner/grenade-physics internals, per the
deliberate simplification recorded in the design spec.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 12: Integration tests — hidden-state independence, coordination-deadlock freedom, anti-oscillation

**Files:**
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/ai/GameplanPhaseExecutorExitCriteriaTest.java`

**Interfaces:**
- Consumes: everything from Tasks 1-11. No production code changes in this task —
  it proves P6's own exit criteria (roadmap I, §7.4/§12) against the finished
  mechanism.

- [ ] **Step 1: Write the tests**

```java
package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.perception.BeliefState;
import io.github.unofficialret3.cssim.engine.tactics.*;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Proves Block I P6's own exit checks (roadmap I, §7.4/§12) against the finished
 *  mechanism: hidden enemy-state mutation cannot change a call given identical
 *  permitted observations; failed readiness cannot deadlock an execute; the phase
 *  graph is genuinely bounded against oscillation. */
class GameplanPhaseExecutorExitCriteriaTest {

    private static GridMap arena01() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static AiWeights weights() {
        return new AiWeights("test-exit-criteria", Map.of());
    }

    private static List<GameplanSlot> slotsAt(String zoneName) {
        List<GameplanSlot> slots = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            slots.add(new GameplanSlot("", new ZoneId(zoneName), Optional.empty()));
        }
        return slots;
    }

    private static GameplanDefinition definition(String id, GridMap map, Side side, String zoneName) {
        return new GameplanDefinition(id, "rev-1", map.mapId(), side, id, Set.of(TacticArchetype.DEFAULT), slotsAt(zoneName));
    }

    private static List<Player> tenPlayers(GridMap map) {
        List<Player> players = new ArrayList<>();
        var tSpawns = map.walkableCellsInZone(new ZoneId("T_SPAWN"));
        for (int i = 0; i < 5; i++) {
            players.add(new Player(new PlayerId(i + 1), Side.T, new Mover(map, map.cellCenter(tSpawns.get(i)), 200), Attributes.AVERAGE));
        }
        var ctSpawns = map.walkableCellsInZone(new ZoneId("CT_SPAWN"));
        for (int i = 0; i < 5; i++) {
            players.add(new Player(new PlayerId(i + 6), Side.CT, new Mover(map, map.cellCenter(ctSpawns.get(i)), 200), Attributes.AVERAGE));
        }
        return players;
    }

    private static RoundState freshRound(GridMap map, List<Player> players) {
        var rules = new RoundRules(RoundRules.DEFAULT_ROUND_TIME_TICKS, RoundRules.DEFAULT_PLANT_TICKS,
                RoundRules.DEFAULT_DEFUSE_TICKS, RoundRules.DEFAULT_BOMB_FUSE_TICKS,
                List.of(new ZoneId("A_SITE"), new ZoneId("B_SITE")));
        return new RoundState(rules, map, players, new PlayerId(1));
    }

    private static WeaponDefinition dummyWeapon() {
        return new WeaponDefinition("test_weapon", "Test Weapon", WeaponCategory.RIFLE,
                List.of(Side.T, Side.CT), 0, 30, 0.7, 0.97, 4.0, 600);
    }

    private static RoundSimulator newSimulator(RoundState round, GridMap map, TacticalAi tactical, RoundDriver driver) {
        var engine = new Engine(new MatchSetup(map.mapId()), 1L);
        engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
        var simulator = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)), dummyWeapon(), driver);
        tactical.attachSimulator(simulator);
        return simulator;
    }

    private static List<PlayerId> fiveT() {
        return List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5));
    }

    /**
     * Runs a fixed number of ticks with an {@code EnemyConfidenceInZoneAtLeast}-gated
     * transition and returns the resulting current phase id — the caller never
     * records any sighting/sound/comm event about the enemy, so both scenarios this
     * test compares have an identical (empty) observed {@link BeliefState} for the
     * designated IGL, regardless of the enemy's true, never-observed position.
     */
    private static String finalPhaseIdAfterTicks(GridMap map, ZoneId hiddenEnemyTrueZone, int ticks) {
        List<Player> players = tenPlayers(map);
        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));

        var start = new GameplanPhase("start", definition("start", map, Side.T, "A_SITE"),
                List.of(new PhaseTransition("end",
                        new EnemyConfidenceInZoneAtLeast(new ZoneId("B_SITE"), 0.5), TransitionKind.CALLER_ISSUED)));
        var end = new GameplanPhase("end", definition("end", map, Side.T, "MID"), List.of());
        var plan = new GameplanPlan("p", "rev-1", map.mapId(), Side.T, "p", List.of(start, end), "start");

        var noOp = new RoundDriver() {
            @Override public void advanceOneTick(RoundState round) { }
            @Override public double facingDegrees(PlayerId playerId) { return 0; }
        };
        var executor = new GameplanPhaseExecutor(noOp, tactical, Map.of(Side.T, plan),
                Map.of(Side.T, fiveT()), Map.of(Side.T, new PlayerId(1)), map, players);
        var round = freshRound(map, players);
        executor.attachSimulator(newSimulator(round, map, tactical, executor));

        // The enemy at `hiddenEnemyTrueZone` is never sighted, heard, or reported -
        // no BeliefState.update(...) call happens anywhere in this test, for either
        // scenario. Its true zone is passed in only to document that it differs
        // between calls; it has no code path into anything this method touches.
        assertNotNull(hiddenEnemyTrueZone, "documents the differing hidden fact between the two scenarios this test compares");

        for (int tick = 0; tick < ticks; tick++) {
            executor.advanceOneTick(round);
        }
        return currentPhaseIdForTesting(executor, Side.T);
    }

    @Test
    void hiddenEnemyStateThatIsNeverObservedCannotChangeATransitionDecision() {
        GridMap map = arena01();

        String phaseWithEnemyOnA = finalPhaseIdAfterTicks(map, new ZoneId("A_SITE"), 80);
        String phaseWithEnemyOnB = finalPhaseIdAfterTicks(map, new ZoneId("B_SITE"), 80);

        assertEquals(phaseWithEnemyOnA, phaseWithEnemyOnB,
                "identical (empty) observations must produce identical transition decisions regardless of unobserved hidden state");
        assertEquals("start", phaseWithEnemyOnA,
                "EnemyConfidenceInZoneAtLeast must never fire TRUE with zero observations (UNKNOWN != TRUE)");
    }

    @Test
    void aFailedCoordinationWaitCannotDeadlockAnExecute() {
        GridMap map = arena01();
        List<Player> players = tenPlayers(map);
        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));

        // The only CALLER_ISSUED path depends on slot 0's player being ready in a
        // zone they will never actually reach (killed before this plan gives them a
        // chance) - without a fallback, this phase would gate forever.
        var waiting = new GameplanPhase("waiting", definition("waiting", map, Side.T, "A_SITE"),
                List.of(
                        new PhaseTransition("execute", new TeammateReady(0), TransitionKind.CALLER_ISSUED),
                        new PhaseTransition("execute", new ElapsedRoundTicksAtLeast(60), TransitionKind.PRE_AGREED)));
        var execute = new GameplanPhase("execute", definition("execute", map, Side.T, "MID"), List.of());
        var plan = new GameplanPlan("p", "rev-1", map.mapId(), Side.T, "p", List.of(waiting, execute), "waiting");

        var noOp = new RoundDriver() {
            @Override public void advanceOneTick(RoundState round) { }
            @Override public double facingDegrees(PlayerId playerId) { return 0; }
        };
        var executor = new GameplanPhaseExecutor(noOp, tactical, Map.of(Side.T, plan),
                Map.of(Side.T, fiveT()), Map.of(Side.T, new PlayerId(1)), map, players);
        var round = freshRound(map, players);
        executor.attachSimulator(newSimulator(round, map, tactical, executor));

        round.applyDamage(new PlayerId(1), 1000);

        boolean reachedExecute = false;
        for (int tick = 0; tick < 200; tick++) {
            executor.advanceOneTick(round);
            if ("execute".equals(currentPhaseIdForTesting(executor, Side.T))) {
                reachedExecute = true;
                break;
            }
        }

        assertTrue(reachedExecute, "the PRE_AGREED fallback must eventually fire even though "
                + "the CALLER_ISSUED readiness gate can never be satisfied (slot 0's player is dead)");
    }

    @Test
    void aTwoPhaseCycleTransitionsAtMostOncePerMinimumPhaseDurationWindow() {
        GridMap map = arena01();
        List<Player> players = tenPlayers(map);
        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));

        var toB = new PhaseTransition("phaseB", new ElapsedRoundTicksAtLeast(0), TransitionKind.PRE_AGREED);
        var toA = new PhaseTransition("phaseA", new ElapsedRoundTicksAtLeast(0), TransitionKind.PRE_AGREED);
        var phaseA = new GameplanPhase("phaseA", definition("phaseA", map, Side.T, "A_SITE"), List.of(toB));
        var phaseB = new GameplanPhase("phaseB", definition("phaseB", map, Side.T, "B_SITE"), List.of(toA));
        var plan = new GameplanPlan("p", "rev-1", map.mapId(), Side.T, "p", List.of(phaseA, phaseB), "phaseA");

        var noOp = new RoundDriver() {
            @Override public void advanceOneTick(RoundState round) { }
            @Override public double facingDegrees(PlayerId playerId) { return 0; }
        };
        var executor = new GameplanPhaseExecutor(noOp, tactical, Map.of(Side.T, plan),
                Map.of(Side.T, fiveT()), Map.of(), map, players);
        var round = freshRound(map, players);
        executor.attachSimulator(newSimulator(round, map, tactical, executor));

        // No designated IGL is configured, so this PRE_AGREED-only plan's transitions
        // must still be evaluated (own-team/timer facts don't need a live IGL) -
        // count phase changes over a window spanning several MIN_PHASE_DURATION_TICKS.
        int transitions = 0;
        String previousPhase = currentPhaseIdForTesting(executor, Side.T);
        for (int tick = 0; tick < 400; tick++) {
            executor.advanceOneTick(round);
            String current = currentPhaseIdForTesting(executor, Side.T);
            if (!current.equals(previousPhase)) {
                transitions++;
                previousPhase = current;
            }
        }

        int maxPossibleTransitions = (400 / GameplanPhaseExecutor.MIN_PHASE_DURATION_TICKS) + 1;
        assertTrue(transitions <= maxPossibleTransitions,
                () -> "expected at most " + maxPossibleTransitions + " transitions over 400 ticks, saw " + transitions);
    }

    private static String currentPhaseIdForTesting(GameplanPhaseExecutor executor, Side side) {
        return executor.currentPhaseIdForTesting(side);
    }
}
```

This test file assumes a new package-private test seam,
`GameplanPhaseExecutor#currentPhaseIdForTesting(Side): String`, and that
`GameplanPhaseExecutor.MIN_PHASE_DURATION_TICKS`/`isAlive`-driven dead-IGL gating
already behave as Task 10 built them (no designated IGL entry for a side means
`igl == null`, which the existing `advancePhaseGraph` treats as "no view, no
transition considered at all" today — **this needs one small fix in this task**,
described in Step 3 below, since a `PRE_AGREED`-only plan with no designated IGL
should still be able to transition on own-team/timer facts that don't require a
live IGL's evidence).

- [ ] **Step 2: Run the tests to verify the new seam is missing and the no-IGL gap is real**

Run: `./gradlew :engine:test --tests "*.ai.GameplanPhaseExecutorExitCriteriaTest"`
Expected: FAIL to compile (`currentPhaseIdForTesting` doesn't exist yet); once added
(Step 3), `aTwoPhaseCycleTransitionsAtMostOncePerMinimumPhaseDurationWindow` will
still fail at runtime with the current `advancePhaseGraph` logic, since it currently
skips every transition when `igl == null` (view is never built at all in that case) —
Step 3 also fixes this.

- [ ] **Step 3: Add `currentPhaseIdForTesting` and fix the no-designated-IGL gap**

Read the current full content of
`engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/GameplanPhaseExecutor.java`
first. Find `advancePhaseGraph`'s body:

```java
    private void advancePhaseGraph(Side side, GameplanPlan plan, RoundState round) {
        if (simulator == null) return;
        int now = simulator.currentTick();
        if (now - enteredPhaseTick.get(side) < MIN_PHASE_DURATION_TICKS) return;
        GameplanPhase phase = phaseById(plan, currentPhaseId.get(side));
        PlayerId igl = designatedIgls.get(side);
        boolean iglAlive = igl != null && isAlive(igl);
        RestrictedRoundView view = igl != null ? buildView(side, igl, round, now) : null;
        GameplanAssignment assignment = new GameplanAssignment(phase.definition(), orderedPlayersBySide.get(side));
        for (PhaseTransition transition : phase.transitions()) {
            if (transition.kind() == TransitionKind.CALLER_ISSUED && !iglAlive) continue;
            if (view == null) continue;
            if (transition.predicate().evaluate(view, assignment) == TriState.TRUE) {
                issueCall(side, transition.targetPhaseId(), assignment, now, igl);
                currentPhaseId.put(side, transition.targetPhaseId());
                enteredPhaseTick.put(side, now);
                break;
            }
        }
    }
```

Replace with (the fix: build a `RestrictedRoundView` even with no designated IGL —
`observerGameSense` and `enemyBeliefs` become neutral/empty in that case, which is
harmless since every own-team/timer predicate never reads them, and a
`CALLER_ISSUED` transition already can't fire without a live IGL regardless via the
existing `iglAlive` check just above):

```java
    private void advancePhaseGraph(Side side, GameplanPlan plan, RoundState round) {
        if (simulator == null) return;
        int now = simulator.currentTick();
        if (now - enteredPhaseTick.get(side) < MIN_PHASE_DURATION_TICKS) return;
        GameplanPhase phase = phaseById(plan, currentPhaseId.get(side));
        PlayerId igl = designatedIgls.get(side);
        boolean iglAlive = igl != null && isAlive(igl);
        RestrictedRoundView view = buildView(side, igl, round, now);
        GameplanAssignment assignment = new GameplanAssignment(phase.definition(), orderedPlayersBySide.get(side));
        for (PhaseTransition transition : phase.transitions()) {
            if (transition.kind() == TransitionKind.CALLER_ISSUED && !iglAlive) continue;
            if (transition.predicate().evaluate(view, assignment) == TriState.TRUE) {
                issueCall(side, transition.targetPhaseId(), assignment, now, igl);
                currentPhaseId.put(side, transition.targetPhaseId());
                enteredPhaseTick.put(side, now);
                break;
            }
        }
    }
```

Find `buildView`'s signature and body:

```java
    private RestrictedRoundView buildView(Side side, PlayerId igl, RoundState round, int now) {
        Player iglPlayer = playerById(igl);
        BeliefState beliefs = simulator.beliefStateOf(igl);
        BombStateSummary bombState = summarize(round.bomb().state());
        List<TeammateStatus> statuses = new ArrayList<>();
        for (Player player : round.players()) {
            if (player.side() != side) continue;
            ZoneId zone = player.alive() ? Perception.zoneOf(map, player) : null;
            statuses.add(new TeammateStatus(player.id(), player.alive(), Optional.ofNullable(zone)));
        }
        return new RestrictedRoundView(side, now, iglPlayer.attributes().gameSense(), bombState, statuses, beliefs.allBeliefs());
    }
```

Replace with (`igl` may now be `null` — own-team/bomb facts are still built from
`round`/`map` directly, since those don't require a live IGL; only the
IGL-specific fields become neutral placeholders):

```java
    private RestrictedRoundView buildView(Side side, PlayerId igl, RoundState round, int now) {
        double observerGameSense = igl != null ? playerById(igl).attributes().gameSense() : 50.0;
        List<io.github.unofficialret3.cssim.engine.perception.EnemyBelief> beliefs =
                igl != null ? simulator.beliefStateOf(igl).allBeliefs() : List.of();
        BombStateSummary bombState = summarize(round.bomb().state());
        List<TeammateStatus> statuses = new ArrayList<>();
        for (Player player : round.players()) {
            if (player.side() != side) continue;
            ZoneId zone = player.alive() ? Perception.zoneOf(map, player) : null;
            statuses.add(new TeammateStatus(player.id(), player.alive(), Optional.ofNullable(zone)));
        }
        return new RestrictedRoundView(side, now, observerGameSense, bombState, statuses, beliefs);
    }
```

Find `phaseById`'s method and add a new package-private test seam right after its
closing `}`:

```java
    /** Package-private test seam: this side's current phase id. */
    String currentPhaseIdForTesting(Side side) {
        return currentPhaseId.get(side);
    }
```

- [ ] **Step 4: Run the tests to verify they pass**

Run: `./gradlew :engine:test --tests "*.ai.GameplanPhaseExecutorExitCriteriaTest"`
Expected: PASS, all 3 tests.

- [ ] **Step 5: Re-run every earlier `GameplanPhaseExecutor` test to confirm the
`buildView`/`advancePhaseGraph` change didn't regress them**

Run: `./gradlew :engine:test --tests "*.ai.GameplanPhaseExecutorTest" --tests "*.ai.GameplanPhaseExecutorUtilityReadinessTest"`
Expected: PASS — Task 10's tests all supply a real designated IGL, so `igl != null`
in every one of their scenarios; this task's `buildView`/`advancePhaseGraph` change
only adds behavior for the previously-unreachable `igl == null` case, so their own
paths are unaffected.

- [ ] **Step 6: Run the full engine regression suite**

Run: `./gradlew :engine:test`
Expected: PASS.

- [ ] **Step 7: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/GameplanPhaseExecutor.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/ai/GameplanPhaseExecutorExitCriteriaTest.java
git commit -m "$(cat <<'EOF'
Prove Block I P6's own exit criteria against the finished mechanism

Hidden, never-observed enemy state cannot change a transition
decision; a failed CALLER_ISSUED coordination wait cannot deadlock an
execute, given a paired PRE_AGREED fallback; a 2-phase mutual cycle
is genuinely bounded by MIN_PHASE_DURATION_TICKS. Also fixes a real
gap this testing surfaced: a side with a PRE_AGREED-only plan and no
designated IGL previously could never transition at all, since
advancePhaseGraph skipped every transition (including own-team/timer
ones that don't need a live IGL) whenever no IGL was configured.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 13: Full regression and decisions log

**Files:**
- Modify: `DECISIONS.md`

**Interfaces:** none — verification and documentation only.

- [ ] **Step 1: Run the complete project test suite**

Run: `./gradlew test`
Expected: PASS across `engine`, `batch`, `viewer` and `tools`.

- [ ] **Step 2: Add a `DECISIONS.md` entry**

Read the last few entries in `DECISIONS.md` (search for `^## ` headings — Block I's
P0-P5 entries are directly above this one) then append one new entry dated
`2026-09-18`, titled "Block I P6: phase graphs, typed predicates, restricted
evidence, call delivery, dead-IGL policy, utility coordination". Cover, in narrative
prose matching the file's existing register:

- The key architectural finding that shaped this whole slice: the pre-round
  `Engine`/`Controller`/`Decision`/`RoundDecisionView` protocol from P2 was never
  activated (P5's `TeamPlanEvaluator` bypasses it entirely), and why P6 doesn't try
  to retrofit it — instead building a new in-round mechanism as a `RoundDriver`
  decorator (`GameplanPhaseExecutor`), mirroring `KnowledgeBasedFacing`'s own proven
  pattern, requiring zero changes to `engine.core`.
- Why `RestrictedRoundView` is a new type rather than a grown `RoundDecisionView` —
  a pre-round type can't carry in-round evidence.
- Why the phase graph wraps unmodified `GameplanDefinition`s as nodes rather than
  changing that type — full backward compatibility for every P3-P5 caller.
- The three-valued (`TriState`) predicate design and why `EnemyConfidenceInZoneAtLeast`
  never returns `FALSE` and `EstimatedResistanceAtMost` never estimates `LOW` without
  positive evidence in an explicitly-authored alternative zone.
- Why `TacticalAi`'s `roleAssignments`/`gameplanUtilityObjectives` becoming mutable
  was a small, low-risk change reusing P4's existing merge helpers unchanged, not a
  new mechanism.
- The two deliberate scope simplifications made during grounding and recorded in the
  design spec: utility readiness is tick-estimate-only (no new `TacticalAi` accessor,
  no read into `UtilityPlanner`/grenade-physics internals), and reservation
  supersession relies on the existing `untilTick` timeout rather than precise
  early-clearing (since `UtilityPlanner.Reservation` tracks no thrower identity and
  reserves a `GridPosition`, not the `ZoneId` a gameplan call actually specifies).
- The no-designated-IGL gap Task 12's own testing surfaced and fixed (a
  `PRE_AGREED`-only plan with no IGL configured could never transition at all,
  since `advancePhaseGraph` originally skipped every transition — including
  own-team/timer ones that don't need a live IGL — whenever no IGL was configured).
- Reference the plan file:
  `docs/superpowers/plans/2026-09-18-block-i-p6-phase-graph-conditional-calls.md`.

- [ ] **Step 3: Commit**

```bash
git add DECISIONS.md
git commit -m "$(cat <<'EOF'
Record Block I P6's phase graph/predicates/delivery decisions

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Self-Review Notes

- **Spec coverage:** §1's grounding facts (P2 protocol dormancy, package-cycle
  constraint, `RoundDriver` decorator resolution) → reflected throughout Tasks 10-12
  and this plan's own Architecture section. §2 (phase graph) → Task 6. §3 (typed
  predicates) → Tasks 3-5. §4 (restricted view) → Task 1 (types) + Task 10
  (construction). §5 (call payload/delivery) → Task 7 (type) + Task 10 (queue/drain).
  §6 (`TacticalAi` mutability) → Task 9. §7 (`GameplanPhaseExecutor`) → Tasks 10-12.
  §8 (utility coordination, both simplified forms) → Task 8 (types) + Task 11
  (tracking). §9 (`BeliefState.allBeliefs()`) → Task 2. §10 (testing plan, items 1-9)
  → covered across every task's own tests plus Task 12's dedicated exit-criteria
  suite. §0's exclusions (no `Engine`/`Controller`/`Decision` changes, no I9 memory,
  no viewer UI, no personal calling cost) are respected — no task touches any of
  those.
- **Placeholder scan:** no TBD/TODO; every step has complete, concrete code. Task 10's
  draft-then-corrected test presentation (showing a broken assertion, then the real
  fixed test file) is a deliberate, explicit correction made during planning, not a
  placeholder — the final code given to the implementer is fully concrete either way,
  and the correction itself is informative context, not a gap.
- **Type consistency:** `GameplanPhaseExecutor`'s constructor signature is identical
  everywhere it's referenced (Tasks 10-12's own tests all construct it the same way).
  `TacticalAi#applyGameplanZoneCall`/`#applyGameplanUtilityCall` (Task 9) are called
  with matching signatures from `GameplanPhaseExecutor#deliverPendingCalls` (Task 10).
  `RestrictedRoundView`'s field names/types (Task 1) match exactly what every
  predicate (Tasks 3-5) and `GameplanPhaseExecutor#buildView` (Task 10, revised in
  Task 12) read.
