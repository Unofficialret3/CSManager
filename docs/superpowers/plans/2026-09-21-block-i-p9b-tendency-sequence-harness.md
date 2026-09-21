# Block I P9b: Tendency Sequence Harness Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add `engine.igl.SiteCommitmentObserver` (pure `BombPlanted` extraction from a
finished round's `EventStream`) and `batch.SequenceRunner` (runs N dependent rounds
against one fixed `Scenario`, tendency memory carried forward round to round), so a
real played round can produce a real observation for P9a's `SiteCommitmentTracker`.

**Architecture:** Two new files. `SiteCommitmentObserver` is pure and engine-layer,
testable with hand-built `EventStream`s. `SequenceRunner` is a thin batch-layer
orchestrator matching `BatchRunner`'s established shape (static entry point, immutable
report record) — it composes already-existing, already-proven pieces (`Scenario`,
`Engine`, `DummyController`/`Acknowledge`, P9a's tracker) rather than adding new
decision logic.

**Tech Stack:** Java 21, JUnit 5.

**Spec:** `docs/superpowers/specs/2026-09-21-block-i-p9b-tendency-sequence-harness-design.md`

## Global Constraints

- No `HashMap`/`HashSet` in decision-relevant code.
- Every public class, method, and record component gets a Javadoc comment: what it
  does, `@param` for every parameter, `@return` for non-void methods, `@throws` for
  every exception a caller could reasonably hit.
- `SequenceRunner` does not use P8b's `GameplanChoice`/decision-barrier path — both
  sides resolve `RoundStart` with a bare `Acknowledge`, exactly like `LiveRound`'s own
  auto-resume path does when nothing needs deciding.
- `SequenceRunner.run`'s round seeds are `seed + i` (0-based within that call),
  matching `BatchRunner`'s established per-sample derivation — `Engine` has no
  Rng-injection seam, so this is not a shortcut, it's the only mechanism available.

---

### Task 1: `SiteCommitmentObserver`

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/SiteCommitmentObserver.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/igl/SiteCommitmentObserverTest.java`

**Interfaces:**
- Consumes: `io.github.unofficialret3.cssim.engine.core.EventStream` (public no-arg
  constructor, public `add(Event)`, `events(): List<Event>` — all existing),
  `io.github.unofficialret3.cssim.engine.core.BombPlanted(int tickIndex, PlayerId
  player, ZoneId site)` (existing record), `io.github.unofficialret3.cssim.engine.core.Tick(int
  tickIndex)` (existing record, used only by this task's tests as a non-matching
  event type to mix in).
- Produces: `SiteCommitmentObserver.deriveObservedSite(EventStream): Optional<ZoneId>`
  — consumed by Task 2.

- [ ] **Step 1: Write `SiteCommitmentObserver.java`**

```java
package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.core.BombPlanted;
import io.github.unofficialret3.cssim.engine.core.Event;
import io.github.unofficialret3.cssim.engine.core.EventStream;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.Objects;
import java.util.Optional;

/**
 * Reads which bombsite, if any, was committed to during a finished round (roadmap I,
 * P9/§11.1) - the one unambiguous public fact available. A round with no {@link
 * BombPlanted} event produced no observable commitment; this returns empty rather than
 * guessing from partial information, matching {@code SiteCommitmentTracker}'s own
 * "no-opportunity round, no call to observe" convention.
 */
public final class SiteCommitmentObserver {

    private SiteCommitmentObserver() {
    }

    /**
     * Derives this round's committed site, if any.
     *
     * @param events a finished round's event stream
     * @return the planted site, or empty if no plant occurred this round
     * @throws NullPointerException if {@code events} is null
     */
    public static Optional<ZoneId> deriveObservedSite(EventStream events) {
        Objects.requireNonNull(events, "events");
        for (Event event : events.events()) {
            if (event instanceof BombPlanted planted) {
                return Optional.of(planted.site());
            }
        }
        return Optional.empty();
    }
}
```

- [ ] **Step 2: Run `./gradlew :engine:compileJava`**

Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Write `SiteCommitmentObserverTest.java`**

```java
package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.core.BombPlanted;
import io.github.unofficialret3.cssim.engine.core.EventStream;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Tick;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SiteCommitmentObserverTest {

    private static final ZoneId A_SITE = new ZoneId("A_SITE");
    private static final ZoneId B_SITE = new ZoneId("B_SITE");

    @Test
    void returnsThePlantedSiteWhenABombPlantedEventIsPresent() {
        var events = new EventStream();
        events.add(new Tick(0));
        events.add(new BombPlanted(50, new PlayerId(3), A_SITE));
        events.add(new Tick(51));

        assertEquals(Optional.of(A_SITE), SiteCommitmentObserver.deriveObservedSite(events));
    }

    @Test
    void returnsBSiteWhenThatIsWhatWasPlanted() {
        var events = new EventStream();
        events.add(new BombPlanted(80, new PlayerId(8), B_SITE));

        assertEquals(Optional.of(B_SITE), SiteCommitmentObserver.deriveObservedSite(events));
    }

    @Test
    void returnsEmptyWhenNoPlantOccurred() {
        var events = new EventStream();
        events.add(new Tick(0));
        events.add(new Tick(1));
        events.add(new Tick(2));

        assertEquals(Optional.empty(), SiteCommitmentObserver.deriveObservedSite(events));
    }

    @Test
    void returnsEmptyForACompletelyEmptyStream() {
        assertEquals(Optional.empty(), SiteCommitmentObserver.deriveObservedSite(new EventStream()));
    }

    @Test
    void rejectsNullEventStream() {
        assertThrows(NullPointerException.class, () -> SiteCommitmentObserver.deriveObservedSite(null));
    }
}
```

Note: this file needs `import java.util.Optional;` if your editor doesn't add it
automatically for the `Optional.of(...)`/`Optional.empty()` calls above - add it
alongside the other imports if missing.

- [ ] **Step 4: Run the new test class**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.igl.SiteCommitmentObserverTest"`
Expected: BUILD SUCCESSFUL, all 5 tests PASS.

- [ ] **Step 5: Write `SiteCommitmentObservationPipelineTest.java`**

This proves the spec's §5.2 requirement: the derive-then-fold pipeline
(`SiteCommitmentObserver` → `SiteCommitmentTracker`) composes correctly across a
scripted sequence of rounds, without needing a real `Engine` or fighting AI
nondeterminism. P9a already proved the update math itself converges/recovers directly
against `SiteCommitmentTracker`; this test proves the *derivation step feeding into
it* is wired correctly, which P9a could not test (it only ever took a `ZoneId`
directly, never an `EventStream`).

```java
package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.core.BombPlanted;
import io.github.unofficialret3.cssim.engine.core.EventStream;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.Tick;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Proves the derive-then-fold pipeline (SiteCommitmentObserver -> SiteCommitmentTracker)
 *  composes correctly across a scripted sequence of rounds, without needing a real
 *  Engine or fighting AI nondeterminism - the convergence/recovery math itself was
 *  already proven directly against SiteCommitmentTracker in P9a. */
class SiteCommitmentObservationPipelineTest {

    private static final ZoneId A_SITE = new ZoneId("A_SITE");
    private static final ZoneId B_SITE = new ZoneId("B_SITE");
    private static final MapId MAP = new MapId("arena_01");

    private static EventStream plantedAt(ZoneId site) {
        var events = new EventStream();
        events.add(new Tick(0));
        events.add(new BombPlanted(80, new PlayerId(1), site));
        return events;
    }

    private static EventStream noPlant() {
        var events = new EventStream();
        events.add(new Tick(0));
        events.add(new Tick(1));
        return events;
    }

    @Test
    void aConsistentOpponentConvergesTheEstimateTowardTheCommittedSite() {
        List<EventStream> rounds = List.of(
                plantedAt(A_SITE), plantedAt(A_SITE), plantedAt(A_SITE),
                noPlant(),
                plantedAt(A_SITE), plantedAt(A_SITE));
        var tendency = SiteCommitmentTendency.initial(Side.CT, MAP);
        int roundIndex = 0;
        for (EventStream round : rounds) {
            var observed = SiteCommitmentObserver.deriveObservedSite(round);
            if (observed.isPresent()) {
                tendency = SiteCommitmentTracker.observe(tendency, observed.get(), 0.5, roundIndex);
            }
            roundIndex++;
        }

        assertTrue(tendency.aSiteEstimate() > 0.9, "five A_SITE observations at adaptability 0.5 should converge strongly");
        assertEquals(5, tendency.opportunities(), "the no-plant round must not count as an opportunity");
    }

    @Test
    void aMidSequenceChangeIsRecoveredFromWhenObservationsComeThroughTheRealDerivationStep() {
        var tendency = SiteCommitmentTendency.initial(Side.CT, MAP);
        int roundIndex = 0;
        for (int i = 0; i < 8; i++) {
            var observed = SiteCommitmentObserver.deriveObservedSite(plantedAt(A_SITE));
            tendency = SiteCommitmentTracker.observe(tendency, observed.orElseThrow(), 0.8, roundIndex++);
        }
        assertTrue(tendency.aSiteEstimate() > 0.5);

        for (int i = 0; i < 8; i++) {
            var observed = SiteCommitmentObserver.deriveObservedSite(plantedAt(B_SITE));
            tendency = SiteCommitmentTracker.observe(tendency, observed.orElseThrow(), 0.8, roundIndex++);
        }

        assertTrue(tendency.aSiteEstimate() < 0.5, "the estimate must recover to favor B_SITE after the opponent's real change");
    }
}
```

- [ ] **Step 6: Run the new pipeline test class**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.igl.SiteCommitmentObservationPipelineTest"`
Expected: BUILD SUCCESSFUL, both tests PASS.

- [ ] **Step 7: Run the full engine test suite**

Run: `./gradlew :engine:test`
Expected: BUILD SUCCESSFUL, all tests PASS.

- [ ] **Step 8: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/SiteCommitmentObserver.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/igl/SiteCommitmentObserverTest.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/igl/SiteCommitmentObservationPipelineTest.java
git commit -m "$(cat <<'EOF'
Add SiteCommitmentObserver: derive a round's committed site from events

Second of four ordered sub-slices for Block I P9 (I9 - opponent
tendencies, roadmap IGL-prework.md §11). Pure extraction: a
BombPlanted event in a finished round's EventStream is the one
unambiguous public fact revealing site commitment; no plant means
no observation, matching SiteCommitmentTracker's existing
no-opportunity convention. No dependency on batch or Engine.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

### Task 2: `SequenceRunner`

**Files:**
- Create: `batch/src/main/java/io/github/unofficialret3/cssim/batch/SequenceRunner.java`
- Test: `batch/src/test/java/io/github/unofficialret3/cssim/batch/SequenceRunnerTest.java`

**Interfaces:**
- Consumes: `engine.igl.SiteCommitmentObserver.deriveObservedSite(EventStream):
  Optional<ZoneId>` (Task 1), `engine.igl.SiteCommitmentTendency` and
  `engine.igl.SiteCommitmentTracker.observe(SiteCommitmentTendency, ZoneId, double,
  int): SiteCommitmentTendency` (P9a, already merged), `batch.Scenario` (`a()`, `b()`,
  `aSide()`, `map()`, `toRoundSetup()` - all existing, public), `batch.Roster`
  (`iglName()`, `players()`, `name()` - existing), `batch.Roster.Member` (`name()`,
  `iglProfile()` - existing), `engine.igl.IglProfile.adaptability()` (existing),
  `engine.core.Engine(RoundSetup, long)`, `Engine.advanceToNextDecisionPoint()`,
  `Engine.submit(Decision)`, `Engine.submit(Side, Decision)`, `Engine.isFinished()`,
  `Engine.advanceOneTick()`, `Engine.state().eventStream()` (all existing, same
  pattern `viewer.LiveRound`'s non-lab constructor already uses),
  `engine.core.DummyController().decide(DecisionPoint)`, `engine.core.Acknowledge`
  (existing).
- Produces: `SequenceRunner.RoundOutcome(int, long, Optional<ZoneId>,
  SiteCommitmentTendency)`, `SequenceRunner.SequenceReport(List<RoundOutcome>,
  SiteCommitmentTendency)`, `SequenceRunner.run(Scenario, SiteCommitmentTendency, int,
  long): SequenceReport` — consumed by a later slice (P9c), not by anything in this plan.

- [ ] **Step 1: Write `SequenceRunner.java`**

```java
package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.Acknowledge;
import io.github.unofficialret3.cssim.engine.core.DummyController;
import io.github.unofficialret3.cssim.engine.core.Engine;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.igl.SiteCommitmentObserver;
import io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTendency;
import io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTracker;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Runs several fresh, dependent rounds against one fixed scenario (roadmap I,
 * P9/§11.3): fixed rosters/map for the whole run, fresh round state each round,
 * {@link SiteCommitmentTendency} carried forward round to round. Matches {@code
 * BatchRunner}'s shape (static entry point, immutable report record) - this class adds
 * no decision logic of its own, it composes {@link SiteCommitmentObserver} and {@link
 * SiteCommitmentTracker} around an otherwise ordinary sequence of {@code Engine} runs.
 */
public final class SequenceRunner {

    private SequenceRunner() {
    }

    /**
     * One round's contribution to a sequence.
     *
     * @param roundIndex   this round's position within this {@link #run} call, 0-based
     * @param seed         this round's own seed ({@code run}'s {@code seed + roundIndex})
     * @param observedSite the site committed to this round, if any
     * @param tendencyAfter the tendency immediately after folding this round's
     *                      observation in - unchanged from the prior entry's tendency
     *                      when {@code observedSite} is empty
     */
    public record RoundOutcome(int roundIndex, long seed, Optional<ZoneId> observedSite,
            SiteCommitmentTendency tendencyAfter) {

        /**
         * Validates and defensively copies a round outcome.
         *
         * @throws NullPointerException if {@code observedSite} or {@code tendencyAfter}
         *                              is null
         */
        public RoundOutcome {
            Objects.requireNonNull(observedSite, "observedSite");
            Objects.requireNonNull(tendencyAfter, "tendencyAfter");
        }
    }

    /**
     * A full sequence run's result.
     *
     * @param rounds        one entry per round, in round order
     * @param finalTendency always {@code rounds.getLast().tendencyAfter()} - kept as
     *                      its own field for caller convenience
     */
    public record SequenceReport(List<RoundOutcome> rounds, SiteCommitmentTendency finalTendency) {

        /**
         * Validates and defensively copies a sequence report.
         *
         * @throws NullPointerException     if either argument, or any element of
         *                                  {@code rounds}, is null
         * @throws IllegalArgumentException if {@code rounds} is empty
         */
        public SequenceReport {
            rounds = List.copyOf(Objects.requireNonNull(rounds, "rounds"));
            Objects.requireNonNull(finalTendency, "finalTendency");
            if (rounds.isEmpty()) {
                throw new IllegalArgumentException("rounds must not be empty");
            }
        }
    }

    /**
     * Runs {@code roundCount} fresh, dependent rounds against one fixed scenario.
     * Round indices passed to {@link SiteCommitmentTracker#observe} continue from
     * {@code startingTendency.lastUpdatedRound() + 1} (0 for a fresh {@link
     * SiteCommitmentTendency#initial}), so resuming a sequence with a different
     * observed pattern never trips {@code observe}'s strictly-increasing validation.
     *
     * @param scenario         fixed rosters/map/weapon/weights for every round in this
     *                         run; the side opposite {@code startingTendency.observedSide()}
     *                         must have a non-blank designated IGL, whose {@code
     *                         IglProfile#adaptability()} drives every fold
     * @param startingTendency the tendency to continue from
     * @param roundCount       how many rounds to run, at least 1
     * @param seed             this run's own seed; round {@code i} (0-based within
     *                         this call) uses {@code seed + i}
     * @return one report entry per round, in order, plus the resulting tendency
     * @throws NullPointerException     if {@code scenario} or {@code startingTendency}
     *                                  is null
     * @throws IllegalArgumentException if {@code roundCount} is less than 1, if the
     *                                  side opposite {@code startingTendency.observedSide()}
     *                                  has no designated IGL, or if {@code
     *                                  scenario.map().mapId()} does not equal {@code
     *                                  startingTendency.map()}
     */
    public static SequenceReport run(Scenario scenario, SiteCommitmentTendency startingTendency,
            int roundCount, long seed) {
        Objects.requireNonNull(scenario, "scenario");
        Objects.requireNonNull(startingTendency, "startingTendency");
        if (roundCount < 1) {
            throw new IllegalArgumentException("roundCount must be at least 1, was " + roundCount);
        }
        if (!scenario.map().mapId().equals(startingTendency.map())) {
            throw new IllegalArgumentException("scenario map " + scenario.map().mapId()
                    + " does not match startingTendency map " + startingTendency.map());
        }

        Side observedSide = startingTendency.observedSide();
        Side observingSide = observedSide == Side.T ? Side.CT : Side.T;
        Roster observingRoster = observingSide == scenario.aSide() ? scenario.a() : scenario.b();
        if (observingRoster.iglName().isBlank()) {
            throw new IllegalArgumentException("Side " + observingSide + " has no designated IGL to track with");
        }
        Roster.Member iglMember = observingRoster.players().stream()
                .filter(member -> member.name().equals(observingRoster.iglName())).findFirst()
                .orElseThrow(() -> new IllegalStateException("Roster " + observingRoster.name()
                        + "'s iglName " + observingRoster.iglName() + " matches no member"));
        double adaptability = iglMember.iglProfile().adaptability();

        List<RoundOutcome> outcomes = new ArrayList<>();
        SiteCommitmentTendency tendency = startingTendency;
        int nextTendencyRoundIndex = startingTendency.lastUpdatedRound() + 1;
        for (int i = 0; i < roundCount; i++) {
            long roundSeed = seed + i;
            var setup = scenario.toRoundSetup();
            Engine engine = new Engine(setup, roundSeed);
            engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
            var roundStart = engine.advanceToNextDecisionPoint();
            var controller = new DummyController();
            engine.submit(Side.T, controller.decide(roundStart));
            engine.submit(Side.CT, controller.decide(roundStart));
            while (!engine.isFinished()) {
                engine.advanceOneTick();
            }
            Optional<ZoneId> observedSite = SiteCommitmentObserver.deriveObservedSite(engine.state().eventStream());
            if (observedSite.isPresent()) {
                tendency = SiteCommitmentTracker.observe(tendency, observedSite.get(), adaptability, nextTendencyRoundIndex);
                nextTendencyRoundIndex++;
            }
            outcomes.add(new RoundOutcome(i, roundSeed, observedSite, tendency));
        }
        return new SequenceReport(List.copyOf(outcomes), tendency);
    }
}
```

- [ ] **Step 2: Run `./gradlew :batch:compileJava`**

Expected: BUILD SUCCESSFUL. If it fails on `DummyController`/`Acknowledge`/`Engine`
not being visible, confirm the imports above are exactly as given - these are the
same `engine.core` types `viewer.LiveRound`'s non-lab constructor already uses this
exact way.

- [ ] **Step 3: Write `SequenceRunnerTest.java`**

```java
package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.engine.core.Disposition;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTendency;
import io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTracker;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.MapId;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SequenceRunnerTest {

    private static Roster designatedIglRoster(String iglName, double adaptability) {
        var igl = new Roster.Member(iglName, new Attributes(50, 50, 50, 50, 50, 50, 50, 50, 50),
                Disposition.NEUTRAL, "", "", new IglProfile(List.of(), 0.0, adaptability));
        var members = new java.util.ArrayList<Roster.Member>();
        members.add(igl);
        for (int i = 2; i <= 5; i++) members.add(new Roster.Member("p" + i, Attributes.AVERAGE));
        return new Roster("Team A", members, iglName);
    }

    private static Scenario scenarioWithObservingSideT() {
        GridMap map = Inputs.map("arena_01");
        Roster a = designatedIglRoster("igl", 0.6);
        Roster b = Inputs.roster("", false);
        return new Scenario(a, b, map, Inputs.weapons(""), "ak_47", Side.T);
    }

    @Test
    void runsTheRequestedNumberOfRoundsInOrder() {
        Scenario scenario = scenarioWithObservingSideT();
        var starting = SiteCommitmentTendency.initial(Side.CT, scenario.map().mapId());

        var report = SequenceRunner.run(scenario, starting, 3, 100L);

        assertEquals(3, report.rounds().size());
        for (int i = 0; i < 3; i++) {
            assertEquals(i, report.rounds().get(i).roundIndex());
            assertEquals(100L + i, report.rounds().get(i).seed());
        }
        assertEquals(report.rounds().get(2).tendencyAfter(), report.finalTendency());
    }

    @Test
    void tendencyOnlyChangesOnRoundsWithAnObservedSite() {
        Scenario scenario = scenarioWithObservingSideT();
        var starting = SiteCommitmentTendency.initial(Side.CT, scenario.map().mapId());

        var report = SequenceRunner.run(scenario, starting, 5, 200L);

        SiteCommitmentTendency previous = starting;
        for (var round : report.rounds()) {
            if (round.observedSite().isEmpty()) {
                assertEquals(previous, round.tendencyAfter(),
                        "a no-observation round must not change the tendency");
            } else {
                var expected = SiteCommitmentTracker.observe(previous, round.observedSite().get(),
                        0.6, previous.lastUpdatedRound() + 1);
                assertEquals(expected, round.tendencyAfter());
            }
            previous = round.tendencyAfter();
        }
    }

    @Test
    void resumingASequenceContinuesRoundIndexingWithoutThrowing() {
        Scenario scenario = scenarioWithObservingSideT();
        var starting = SiteCommitmentTendency.initial(Side.CT, scenario.map().mapId());

        var first = SequenceRunner.run(scenario, starting, 4, 300L);
        var second = SequenceRunner.run(scenario, first.finalTendency(), 4, 400L);

        assertEquals(4, second.rounds().size());
        assertTrue(second.finalTendency().lastUpdatedRound() >= first.finalTendency().lastUpdatedRound());
    }

    @Test
    void rejectsRoundCountBelowOne() {
        Scenario scenario = scenarioWithObservingSideT();
        var starting = SiteCommitmentTendency.initial(Side.CT, scenario.map().mapId());

        assertThrows(IllegalArgumentException.class, () -> SequenceRunner.run(scenario, starting, 0, 1L));
    }

    @Test
    void rejectsAnObservingSideWithNoDesignatedIgl() {
        GridMap map = Inputs.map("arena_01");
        Scenario scenario = new Scenario(Inputs.roster("", true), Inputs.roster("", false), map,
                Inputs.weapons(""), "ak_47", Side.T);
        var starting = SiteCommitmentTendency.initial(Side.CT, map.mapId());

        assertThrows(IllegalArgumentException.class, () -> SequenceRunner.run(scenario, starting, 1, 1L));
    }

    @Test
    void rejectsAMismatchedMap() {
        Scenario scenario = scenarioWithObservingSideT();
        var starting = SiteCommitmentTendency.initial(Side.CT, new MapId("control_01"));

        assertThrows(IllegalArgumentException.class, () -> SequenceRunner.run(scenario, starting, 1, 1L));
    }
}
```

- [ ] **Step 4: Run the new test class**

Run: `./gradlew :batch:test --tests "io.github.unofficialret3.cssim.batch.SequenceRunnerTest"`
Expected: BUILD SUCCESSFUL, all 6 tests PASS.

- [ ] **Step 5: Run the full batch and engine test suites**

Run: `./gradlew :batch:test :engine:test`
Expected: BUILD SUCCESSFUL, all tests PASS.

- [ ] **Step 6: Commit**

```bash
git add batch/src/main/java/io/github/unofficialret3/cssim/batch/SequenceRunner.java \
        batch/src/test/java/io/github/unofficialret3/cssim/batch/SequenceRunnerTest.java
git commit -m "$(cat <<'EOF'
Add SequenceRunner: dependent-round harness for tendency learning

Second of four ordered sub-slices for Block I P9 (I9 - opponent
tendencies, roadmap IGL-prework.md §11.3). Runs N fresh rounds
against one fixed Scenario, deriving each round's site-commitment
observation via SiteCommitmentObserver and folding it into a
SiteCommitmentTendency carried forward round to round. Matches
BatchRunner's established shape; resolves RoundStart with a bare
Acknowledge on both sides, same as LiveRound's own auto-resume path.
No dependency on P8b's GameplanChoice barrier or on scripting real
AI toward a specific site - this slice's tests prove the
observe-then-fold plumbing is wired correctly, not the underlying
convergence/recovery math, which P9a already proved.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```
