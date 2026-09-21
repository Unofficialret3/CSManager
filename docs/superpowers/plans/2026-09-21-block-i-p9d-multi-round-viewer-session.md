# Block I P9d: Multi-Round Viewer Session Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a "Next Round" affordance to the viewer that carries a
`SiteCommitmentTendency` forward across consecutive rounds in the same session,
feeding it into P9c's already-reviewed `opponentTendency` plumbing — the first
production caller of that contract.

**Architecture:** `LiveRound` gains a 4th constructor parameter
(`Optional<SiteCommitmentTendency> sessionTendency`) and a new
`nextSessionTendency()` method that folds a finished round's observation into it,
reusing `SiteCommitmentTendency.lastUpdatedRound()` for round-index bookkeeping
instead of a separate counter. `ViewerApp` gains one new button, wired the same way
its existing buttons are, plus a one-clause addition to the existing status label.

**Tech Stack:** Java 21, JavaFX 25, JUnit 5.

**Spec:** `docs/superpowers/specs/2026-09-21-block-i-p9d-multi-round-viewer-session-design.md`

## Global Constraints

- No `HashMap`/`HashSet` in decision-relevant code.
- Every public/package-private class, method, and record component gets a Javadoc
  comment (match this file's existing one-line-comment convention for
  package-private members, not full `@param`/`@return` ceremony — see
  `preparedRoundStart()`/`resume()` for the pattern already in this file).
- No new `ReasonCode`, and no change to `TeamPlanEvaluator`/`RoundStartRecommender`/
  `resolveRoundStartIfNeeded`/`showDecisionDialog` — this slice only adds a new
  caller of already-reviewed P9c/P8d contracts.
- The `desktopSmokeCheck` Gradle task cannot run headless — no task in this plan
  requires it to pass; a human verifies the rendered button/label separately.

---

### Task 1: `LiveRound` session-continuation support

**Files:**
- Modify: `viewer/src/main/java/io/github/unofficialret3/cssim/viewer/LiveRound.java`
- Modify: `viewer/src/test/java/io/github/unofficialret3/cssim/viewer/LiveRoundTest.java`

**Interfaces:**
- Consumes: `io.github.unofficialret3.cssim.engine.igl.SiteCommitmentObserver.deriveObservedSite(EventStream):
  Optional<ZoneId>` (P9b, existing), `io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTendency`
  and `.initial(Side, MapId)` (P9a, existing), `io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTracker.observe(SiteCommitmentTendency,
  ZoneId, double, int): SiteCommitmentTendency` (P9a, existing).
- Produces: `LiveRound(Scenario, long, String, Optional<SiteCommitmentTendency>)`
  (new constructor), `LiveRound.nextSessionTendency(): Optional<SiteCommitmentTendency>`
  — both consumed by Task 2.

- [ ] **Step 1: Rewrite `LiveRound.java`**

Replace the entire contents of
`viewer/src/main/java/io/github/unofficialret3/cssim/viewer/LiveRound.java` with:

```java
package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.batch.Roster;
import io.github.unofficialret3.cssim.batch.Scenario;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.igl.Recommendation;
import io.github.unofficialret3.cssim.engine.igl.RoundStartRecommender;
import io.github.unofficialret3.cssim.engine.igl.SiteCommitmentObserver;
import io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTendency;
import io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTracker;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import io.github.unofficialret3.cssim.engine.tactics.GameplanDefinition;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Viewer-owned live session; package-private so UI state never becomes engine policy. */
final class LiveRound {
    private final Scenario scenario;
    private final Engine engine;
    private RoundState round;
    private RoundDriver ai;
    private RoundSimulator simulator;
    private final List<SightBlocker> blockers;
    private final boolean lab;
    private final Optional<SiteCommitmentTendency> sessionTendency;
    private PreparedRoundStart preparedRoundStart;

    /** RoundStart recommendations computed during construction, pending {@link #resume}
     *  (roadmap I, P8d) - present only when at least one side has a real pending
     *  decision; a side absent from {@code recommendations} gets a bare Acknowledge. */
    record PreparedRoundStart(Map<Side, Recommendation> recommendations) { }

    /** Internal session factory follows the batch runner's spawn and command policy. */
    LiveRound(Scenario scenario, long seed) { this(scenario, seed, "Standard round", Optional.empty()); }

    /** Internal optional combat demonstration; simulation rules remain shared. */
    LiveRound(Scenario scenario, long seed, String mode) { this(scenario, seed, mode, Optional.empty()); }

    /** Internal session continuation (roadmap I, P9d): {@code sessionTendency} carries
     *  a prior round's learned opponent read into this one's CT recommendation, or is
     *  empty for a session's first round (or any round with nothing carried forward). */
    LiveRound(Scenario scenario, long seed, String mode, Optional<SiteCommitmentTendency> sessionTendency) {
        this.lab = !mode.equals("Standard round");
        boolean support = mode.equals("Support swing");
        this.scenario = scenario;
        this.sessionTendency = sessionTendency;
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
            engine.advanceToNextDecisionPoint(); // opens the RoundStart barrier; resume() submits both sides' decisions
            blockers = List.of(new StaticSightBlocker(scenario.map()));
            Map<Side, Recommendation> recommendations = computeRecommendations(setup);
            if (recommendations.isEmpty()) {
                resume(Map.of(Side.T, new Acknowledge(), Side.CT, new Acknowledge()));
            } else {
                preparedRoundStart = new PreparedRoundStart(recommendations);
            }
        }
    }

    /** Internal per-side recommendation computation (roadmap I, P8d/P9c): reuses
     *  {@code Scenario#toRoundSetup(Rng)}'s own two gating checks - a non-blank
     *  designated IGL and at least one candidate compatible with (side, this
     *  scenario's map) - driving {@link RoundStartRecommender} through the real
     *  RoundStart barrier. CT's {@code SideInput} carries {@link #sessionTendency};
     *  T's never does - a tendency can only ever validly describe {@code Side.T}'s
     *  own commitment (roadmap I, P9b/P9c), so it is only ever valid input for a
     *  {@code Side.CT} call. A side that fails either gating check contributes
     *  nothing. */
    private Map<Side, Recommendation> computeRecommendations(RoundSetup setup) {
        Map<Side, RoundStartRecommender.SideInput> perSide = new EnumMap<>(Side.class);
        for (Side side : List.of(Side.T, Side.CT)) {
            Roster roster = rosterFor(side);
            if (roster.iglName().isBlank()) continue;
            List<GameplanDefinition> candidates = scenario.candidatePlans().stream()
                    .filter(p -> p.side() == side && p.mapId().equals(scenario.map().mapId()))
                    .toList();
            if (candidates.isEmpty()) continue;
            var iglMember = resolveDesignatedIgl(roster);
            List<PlayerId> orderedPlayers = setup.players().stream()
                    .filter(player -> player.side() == side).map(RoundSetup.PlayerSetup::id).toList();
            Optional<SiteCommitmentTendency> tendencyForThisSide = side == Side.CT ? sessionTendency : Optional.empty();
            perSide.put(side, new RoundStartRecommender.SideInput(iglMember.iglProfile(),
                    iglMember.attributes().leadership(), candidates, orderedPlayers, tendencyForThisSide));
        }
        return perSide.isEmpty() ? Map.of() : RoundStartRecommender.recommend(perSide, engine.state().rng());
    }

    /** Internal roster lookup follows Scenario's own team-A/side pairing. */
    private Roster rosterFor(Side side) {
        return side == scenario.aSide() ? scenario.a() : scenario.b();
    }

    /** Internal designated-IGL lookup, shared by {@link #computeRecommendations} and
     *  {@link #nextSessionTendency} so this file states the "iglName matches no
     *  member is a data bug" invariant exactly once. */
    private static Roster.Member resolveDesignatedIgl(Roster roster) {
        return roster.players().stream()
                .filter(member -> member.name().equals(roster.iglName())).findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Roster " + roster.name() + "'s iglName " + roster.iglName() + " matches no member"));
    }

    /** Internal tendency continuation (roadmap I, P9d): folds this round's own
     *  observed outcome into {@link #sessionTendency} for the next round in the same
     *  viewer session, starting a fresh tendency if none was carried in yet. Returns
     *  empty when CT has no designated IGL (nothing to track) or this is a lab
     *  session (no real rounds to observe). Only meaningful once this round has
     *  actually finished - callers step/finish first. */
    Optional<SiteCommitmentTendency> nextSessionTendency() {
        if (lab) return Optional.empty();
        Roster ctRoster = rosterFor(Side.CT);
        if (ctRoster.iglName().isBlank()) return Optional.empty();
        SiteCommitmentTendency base = sessionTendency.orElseGet(
                () -> SiteCommitmentTendency.initial(Side.T, scenario.map().mapId()));
        Optional<ZoneId> observedSite = SiteCommitmentObserver.deriveObservedSite(events());
        if (observedSite.isEmpty()) return Optional.of(base);
        var iglMember = resolveDesignatedIgl(ctRoster);
        double adaptability = iglMember.iglProfile().adaptability();
        return Optional.of(SiteCommitmentTracker.observe(base, observedSite.get(), adaptability,
                base.lastUpdatedRound() + 1));
    }

    /** Internal non-lab session access: present only when a real recommendation is
     *  waiting on at least one side; always empty for a lab session or once {@link
     *  #resume} has run. */
    Optional<PreparedRoundStart> preparedRoundStart() {
        return Optional.ofNullable(preparedRoundStart);
    }

    /**
     * Submits each side's RoundStart decision and finishes constructing this session
     * (roadmap I, P8d). Called automatically by the constructor when nothing needs
     * deciding; a caller resumes explicitly only when {@link #preparedRoundStart()} was
     * present.
     *
     * @param decisions one {@link Decision} per {@link Side}, keyed by {@code Side.T}
     *                   and {@code Side.CT}
     * @throws IllegalStateException if this session's RoundStart barrier is already
     *                                resolved
     */
    void resume(Map<Side, Decision> decisions) {
        if (round != null) {
            throw new IllegalStateException("RoundStart decisions already resolved for this session");
        }
        engine.submit(Side.T, decisions.get(Side.T));
        engine.submit(Side.CT, decisions.get(Side.CT));
        round = engine.round();
        ai = engine.driver();
        simulator = engine.simulator();
        preparedRoundStart = null;
    }

    /** Internal combat snapshot keeps the viewer independent of scheduler implementation. */
    CombatStatus combat(int index) { return simulator.combatStatusOf(player(index).id()); }

    /** Internal stepping keeps JavaFX cadence outside the simulation. */
    void step() { if (lab) simulator.advanceOneTick(); else engine.advanceOneTick(); }
    /** Internal batch path used to verify live/batch equivalence. */
    void finish() { if (lab) simulator.runToCompletion(); else { while (!engine.isFinished()) engine.advanceOneTick(); } }
    /** Internal state access for the ground-truth renderer. */
    RoundState round() { return round; }
    /** Internal immutable map access. */
    GridMap map() { return scenario.map(); }
    /** Internal clock access. */
    int tick() { return engine.state().tickIndex(); }
    /** Internal event access for the log and determinism checks. */
    EventStream events() { return engine.state().eventStream(); }
    /** Internal stable roster-index access; IDs remain engine IDs. */
    Player player(int index) { return round.players().get(index); }
    /** Internal display identity from the input roster. */
    String name(int index) { return (index < 5 ? scenario.a() : scenario.b()).players().get(index % 5).name(); }
    /** Internal equipped-weapon display follows the simulator's shared weapon policy. */
    String weapon(int index) { return player(index).alive() ? scenario.weapons().require(scenario.weaponId()).name() : "—"; }
    /** Internal position access for map projection. */
    Position position(int index) { return player(index).mover().position(); }
    /** Internal cone uses the simulator's actual facing and fixed 90-degree FOV. */
    SightCone cone(int index) { return new SightCone(ai.facingDegrees(player(index).id()), 90); }
    /** Internal geometry query; this is deliberately not a belief query. */
    boolean visible(int observer, int target) {
        return observer != target && player(observer).alive() && player(target).alive()
                && cone(observer).isVisible(map(), position(observer), position(target), blockers);
    }

    /** Internal perception query (roadmap E5): what {@code observer} currently believes about {@code target}, if anything. */
    Optional<EnemyBelief> beliefAbout(int observer, int target) {
        return simulator.beliefStateOf(player(observer).id()).beliefAbout(player(target).id());
    }

    /** Internal decay query: a belief's confidence right now, from {@code observer}'s own GameSense. */
    double decayedConfidence(int observer, EnemyBelief belief) {
        return io.github.unofficialret3.cssim.engine.perception.BeliefState.decayedConfidence(
                belief, tick(), player(observer).attributes().gameSense());
    }

    /** Internal representative point for a zone (roadmap E5): delegates to {@link GridMap#zoneCenter}. */
    Position zoneCenter(ZoneId zone) {
        return map().zoneCenter(zone);
    }
}
```

- [ ] **Step 2: Compile**

Run: `./gradlew :viewer:compileJava`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Run the existing viewer test suite to confirm nothing broke**

Run: `./gradlew :viewer:test`
Expected: BUILD SUCCESSFUL, every pre-existing test PASSES unchanged (the two
existing constructors now delegate through the new 4-arg one with `Optional.empty()`,
reproducing identical behavior).

- [ ] **Step 4: Extend `LiveRoundTest.java` with new tests**

Open `viewer/src/test/java/io/github/unofficialret3/cssim/viewer/LiveRoundTest.java`.
Add these imports alongside the existing ones (this file already has helpers for a
designated-IGL roster and inline `GameplanDefinition` construction from its P9-era
tests - reuse `designatedIglRoster`/`fiveSlotPlan` if they already exist in this
file; if they don't, add them exactly as shown below):

```java
import io.github.unofficialret3.cssim.engine.igl.CandidateScore;
import io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTendency;
import java.util.Optional;
```

(Skip any import already present in the file - check first.)

Add these test methods (and the two private helpers, only if this file doesn't
already have equivalents from its P8d-era additions - check first; if it does,
reuse them and only add the new `@Test` methods below):

```java
    private static Roster designatedIglRoster(String iglName, IglProfile profile, double leadership) {
        var igl = new Roster.Member(iglName, new Attributes(50, 50, 50, 50, 50, 50, 50, 50, leadership),
                Disposition.NEUTRAL, "", "", profile);
        var members = new java.util.ArrayList<Roster.Member>();
        members.add(igl);
        for (int i = 2; i <= 5; i++) members.add(new Roster.Member("p" + i, Attributes.AVERAGE));
        return new Roster("Team A", members, iglName);
    }

    private static GameplanDefinition fiveSlotPlan(String id, GridMap map, Side side, String zone, TacticArchetype tag) {
        List<GameplanSlot> slots = new java.util.ArrayList<>();
        for (int i = 0; i < 5; i++) slots.add(new GameplanSlot("", new ZoneId(zone), Optional.empty()));
        return new GameplanDefinition(id, "rev-1", map.mapId(), side, id, Set.of(tag), slots);
    }

    @Test
    void nextSessionTendencyIsEmptyForALabSession() {
        var scenario = new Scenario(Inputs.roster("", true), Inputs.roster("", false),
                Inputs.map("combat_lab"), Inputs.weapons(""), "glock_18", Side.T);
        var live = new LiveRound(scenario, 42, "Peek & retreat");

        assertTrue(live.nextSessionTendency().isEmpty());
    }

    @Test
    void nextSessionTendencyIsEmptyWhenCtHasNoDesignatedIgl() {
        var scenario = new Scenario(Inputs.roster("", true), Inputs.roster("", false),
                Inputs.map("arena_01"), Inputs.weapons(""), "ak_47", Side.T);
        var live = new LiveRound(scenario, 41);
        live.finish();

        assertTrue(live.nextSessionTendency().isEmpty());
    }

    @Test
    void nextSessionTendencyStartsFreshAndFoldsARealObservation() {
        GridMap map = Inputs.map("arena_01");
        var b = designatedIglRoster("igl", new IglProfile(List.of(), 0.0, 0.6), 50);
        var scenario = new Scenario(Inputs.roster("", true), b, map, Inputs.weapons(""), "ak_47", Side.T);
        // Seed 31 is a known-reproducible hit against this exact fixture shape
        // (bundled default T roster, an all-50/leadership-50/adaptability-0.6 CT IGL
        // roster, arena_01, ak_47, DummyController both sides): it produces a real
        // BombPlanted(A_SITE) - found via the same seed search this session already
        // used for P9b's SequenceRunnerTest (seeds 31/104/150/... all hit this
        // fixture shape identically regardless of which side carries the IglProfile).
        var live = new LiveRound(scenario, 31);
        live.finish();

        var next = live.nextSessionTendency();

        assertTrue(next.isPresent());
        assertEquals(Side.T, next.get().observedSide());
        assertEquals(map.mapId(), next.get().map());
        assertEquals(1, next.get().opportunities(), "seed 31 must produce exactly one real observation");
        assertNotEquals(SiteCommitmentTendency.NEUTRAL_PRIOR, next.get().aSiteEstimate(),
                "a real observation must move the estimate away from the neutral prior");
    }

    @Test
    void nextSessionTendencyLeavesTheTendencyUnchangedWhenTheRoundProducedNoObservation() {
        GridMap map = Inputs.map("arena_01");
        var b = designatedIglRoster("igl", new IglProfile(List.of(), 0.0, 0.6), 50);
        var scenario = new Scenario(Inputs.roster("", true), b, map, Inputs.weapons(""), "ak_47", Side.T);
        var startingTendency = SiteCommitmentTendency.initial(Side.T, map.mapId());
        // Seed 41 is a known-reproducible miss against this exact fixture shape - no
        // BombPlanted occurs, confirmed via the same seed search referenced above.
        var live = new LiveRound(scenario, 41, "Standard round", Optional.of(startingTendency));
        live.finish();

        assertEquals(startingTendency, live.nextSessionTendency().orElseThrow(),
                "a round with no observation must return the starting tendency completely unchanged");
    }

    @Test
    void aSessionCarriedTendencyReachesARealRecommendationWithANonzeroTacticalValue() {
        GridMap map = Inputs.map("arena_01");
        var midPush = fiveSlotPlan("mid-push", map, Side.CT, "A_SITE", TacticArchetype.DEFAULT);
        var b = designatedIglRoster("igl", new IglProfile(List.of(), 0.0, 0.6), 50);
        var scenario = new Scenario(Inputs.roster("", true), b, map, Inputs.weapons(""), "ak_47", Side.T,
                Inputs.aiWeights(""), List.of(midPush));
        var strongTendency = new SiteCommitmentTendency(Side.T, map.mapId(), 20, 0.95, 5);
        var live = new LiveRound(scenario, 41, "Standard round", Optional.of(strongTendency));

        var prepared = live.preparedRoundStart();
        assertTrue(prepared.isPresent());
        var ctRecommendation = prepared.get().recommendations().get(Side.CT);
        assertTrue(ctRecommendation != null && !ctRecommendation.candidateScores().isEmpty());
        assertTrue(ctRecommendation.candidateScores().get(0).estimatedTacticalValue() != 0.0,
                "a strong session-carried tendency must reach a real, nonzero contribution in the recommendation");
    }

    @Test
    void chainingTwoLiveRoundsWithACarriedTendencyNeverThrows() {
        GridMap map = Inputs.map("arena_01");
        var b = designatedIglRoster("igl", new IglProfile(List.of(), 0.0, 0.6), 50);
        var scenario = new Scenario(Inputs.roster("", true), b, map, Inputs.weapons(""), "ak_47", Side.T);
        var first = new LiveRound(scenario, 41);
        first.finish();
        var carried = first.nextSessionTendency();

        var second = new LiveRound(scenario, 42, "Standard round", carried);
        second.finish();

        assertTrue(second.round().isOver());
    }

    @Test
    void existingConstructorOverloadsStillProduceASessionWithNoCarriedTendency() {
        var scenario = new Scenario(Inputs.roster("", true), Inputs.roster("", false),
                Inputs.map("arena_01"), Inputs.weapons(""), "ak_47", Side.T);
        var live = new LiveRound(scenario, 41);

        assertTrue(live.preparedRoundStart().isEmpty());
        live.finish();
        assertTrue(live.nextSessionTendency().isEmpty());
    }
```

Note: if `LiveRoundTest.java` already imports `IglProfile`, `TacticArchetype`,
`GameplanSlot`, `GridMap`, `ZoneId`, `Set` from its existing P8d/P9-era test
additions, don't duplicate those imports - check the top of the file first and only
add what's genuinely missing.

- [ ] **Step 5: Run the new tests**

Run: `./gradlew :viewer:test --tests "io.github.unofficialret3.cssim.viewer.LiveRoundTest"`
Expected: BUILD SUCCESSFUL, all tests (existing + 7 new) PASS.

- [ ] **Step 6: Run the full viewer test suite**

Run: `./gradlew :viewer:test`
Expected: BUILD SUCCESSFUL, all tests PASS.

- [ ] **Step 7: Commit**

```bash
git add viewer/src/main/java/io/github/unofficialret3/cssim/viewer/LiveRound.java \
        viewer/src/test/java/io/github/unofficialret3/cssim/viewer/LiveRoundTest.java
git commit -m "$(cat <<'EOF'
Add session-continuation support to LiveRound for multi-round tracking

Fourth and final sub-slice for Block I P9 (I9 - opponent tendencies,
roadmap IGL-prework.md §11). LiveRound gains a 4th constructor
parameter and nextSessionTendency(), which folds a finished round's
observed outcome into a carried SiteCommitmentTendency, reusing the
tendency's own lastUpdatedRound() for round-index bookkeeping
instead of a separate counter (matching P9b's SequenceRunner).
computeRecommendations threads the carried tendency into CT's
SideInput only - a tendency can only ever validly describe Side.T's
commitment, so it's only ever valid input for a Side.CT call. The
two existing constructor overloads delegate through the new one
with Optional.empty(), so every existing caller/test is unaffected.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

### Task 2: `ViewerApp` "Next Round" button + status display

**Files:**
- Modify: `viewer/src/main/java/io/github/unofficialret3/cssim/viewer/ViewerApp.java`

**Interfaces:**
- Consumes: `LiveRound(Scenario, long, String, Optional<SiteCommitmentTendency>)`,
  `LiveRound.nextSessionTendency(): Optional<SiteCommitmentTendency>` (Task 1).
- Produces: nothing consumed elsewhere - this is the plan's last task.

- [ ] **Step 1: Add the new import**

In `viewer/src/main/java/io/github/unofficialret3/cssim/viewer/ViewerApp.java`, add
this import alongside the existing `io.github.unofficialret3.cssim.engine.igl.*`
imports (added in the P8d/P9c-era imports block near the top of the file - find
`import io.github.unofficialret3.cssim.engine.igl.Recommendation;` and add this line
next to it):

```java
import io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTendency;
```

- [ ] **Step 2: Add the `sessionTendency` field**

Find:

```java
    private LiveRound demo;
```

Replace with:

```java
    private LiveRound demo;
    private Optional<SiteCommitmentTendency> sessionTendency = Optional.empty();
```

- [ ] **Step 3: Clear `sessionTendency` in the `reset` handler**

Find (around line 170-180):

```java
        reset.setOnAction(event -> {
            playback.stop();
            play.setText("Play");
            demo = new LiveRound(scenario, seed, activeMode);
            resolveRoundStartIfNeeded(stage);
            eventCursor = 0;
            shots.clear();
            nades.clear();
            log.clear();
            render();
        });
```

Replace with:

```java
        reset.setOnAction(event -> {
            playback.stop();
            play.setText("Play");
            sessionTendency = Optional.empty();
            demo = new LiveRound(scenario, seed, activeMode);
            resolveRoundStartIfNeeded(stage);
            eventCursor = 0;
            shots.clear();
            nades.clear();
            log.clear();
            render();
        });
```

- [ ] **Step 4: Clear `sessionTendency` in the `load` handler, and add the "Next Round" button right after it**

Find (around line 237-263):

```java
        var load = new Button("Load round");
        load.setOnAction(event -> {
            playback.stop();
            play.setText("Play");
            try {
                long nextSeed = Long.parseLong(seedInput.getText().trim());
                String nextMode = mode.getValue();
                var nextMap = mapInput.getValue().load();
                var next = new Scenario(scenario.a(), scenario.b(), nextMap,
                        scenario.weapons(), weaponInput.getValue().id(), scenario.aSide(),
                        scenario.aiWeights(), loadCandidatePlans(nextMap));
                var session = new LiveRound(next, nextSeed, nextMode);
                activeMode = nextMode;
                scenario = next;
                seed = nextSeed;
                demo = session;
                resolveRoundStartIfNeeded(stage);
                eventCursor = 0;
                shots.clear();
                nades.clear();
                log.clear();
                configureMap();
                render();
            } catch (RuntimeException error) {
                new Alert(Alert.AlertType.ERROR, error.getMessage(), ButtonType.OK).showAndWait();
            }
        });
        var controls = new FlowPane(12, 8, play, step, reset, new Label("Speed"), speed, speedLabel, tick);
```

Replace with:

```java
        var load = new Button("Load round");
        load.setOnAction(event -> {
            playback.stop();
            play.setText("Play");
            try {
                long nextSeed = Long.parseLong(seedInput.getText().trim());
                String nextMode = mode.getValue();
                var nextMap = mapInput.getValue().load();
                var next = new Scenario(scenario.a(), scenario.b(), nextMap,
                        scenario.weapons(), weaponInput.getValue().id(), scenario.aSide(),
                        scenario.aiWeights(), loadCandidatePlans(nextMap));
                sessionTendency = Optional.empty();
                var session = new LiveRound(next, nextSeed, nextMode);
                activeMode = nextMode;
                scenario = next;
                seed = nextSeed;
                demo = session;
                resolveRoundStartIfNeeded(stage);
                eventCursor = 0;
                shots.clear();
                nades.clear();
                log.clear();
                configureMap();
                render();
            } catch (RuntimeException error) {
                new Alert(Alert.AlertType.ERROR, error.getMessage(), ButtonType.OK).showAndWait();
            }
        });
        var nextRound = new Button("Next round");
        nextRound.setId("next-round");
        nextRound.setOnAction(event -> {
            if (demo.round() == null || !demo.round().isOver()) return;
            playback.stop();
            play.setText("Play");
            sessionTendency = demo.nextSessionTendency();
            seed = seed + 1;
            seedInput.setText(Long.toString(seed));
            demo = new LiveRound(scenario, seed, activeMode, sessionTendency);
            resolveRoundStartIfNeeded(stage);
            eventCursor = 0;
            shots.clear();
            nades.clear();
            log.clear();
            render();
        });
        var controls = new FlowPane(12, 8, play, step, reset, nextRound, new Label("Speed"), speed, speedLabel, tick);
```

- [ ] **Step 5: Add the tendency clause to the status label**

Find (around line 556-559):

```java
        status.setText(demo.map().mapId().value() + " · Seed " + seed + " · CT "
                + demo.round().livingPlayers(Side.CT).size() + " alive / T " + demo.round().livingPlayers(Side.T).size()
                + " alive · " + (demo.round().isOver() ? demo.round().outcome().toString() : "Round in progress")
                + " · Bomb: " + bombStatus());
```

Replace with:

```java
        status.setText(demo.map().mapId().value() + " · Seed " + seed + " · CT "
                + demo.round().livingPlayers(Side.CT).size() + " alive / T " + demo.round().livingPlayers(Side.T).size()
                + " alive · " + (demo.round().isOver() ? demo.round().outcome().toString() : "Round in progress")
                + " · Bomb: " + bombStatus()
                + sessionTendency.map(t -> String.format(Locale.ROOT, " · CT read: A_SITE %.0f%% (%d observed)",
                        t.aSiteEstimate() * 100, t.opportunities())).orElse(""));
```

- [ ] **Step 6: Compile**

Run: `./gradlew :viewer:compileJava`
Expected: BUILD SUCCESSFUL. If `seedInput` is unresolved inside the `nextRound`
handler, confirm the button was placed after `seedInput`'s own declaration (it's
declared earlier in `start()`, alongside `mapInput`/`weaponInput` - the `load`
button already depends on it the same way, so placing `nextRound` right after
`load`'s own block guarantees it's in scope).

- [ ] **Step 7: Run the full viewer test suite**

Run: `./gradlew :viewer:test`
Expected: BUILD SUCCESSFUL, all tests PASS (this task's new code has no headless
test coverage of its own - only Task 1's `LiveRoundTest` additions exercise the
logic it calls into; matching P8d's own precedent for UI-only code in this file).
State this limitation explicitly in your report rather than overstating what was
verified - the rendered button/label have not been executed by anyone at this point.

- [ ] **Step 8: Commit**

```bash
git add viewer/src/main/java/io/github/unofficialret3/cssim/viewer/ViewerApp.java
git commit -m "$(cat <<'EOF'
Add Next Round button carrying a tendency forward across rounds

Fourth and final sub-slice for Block I P9. A new "Next Round"
button keeps the current Scenario, advances the seed by one, and
carries the session's accumulated SiteCommitmentTendency into the
next LiveRound - only enabled once the current round has finished.
Reset and Load round both clear the accumulated tendency (roadmap
I, §11.2: reset tendency memory for a new opponent/session); only
Next Round continues it. The status label gains a one-clause
summary of the current CT read when a tendency is present. No
change to the P8d decision dialog - it already renders whatever
Recommendation it's given, real or placeholder.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```
