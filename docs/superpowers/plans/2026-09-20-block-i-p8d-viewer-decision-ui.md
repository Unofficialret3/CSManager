# Block I P8d: Viewer Pause/Decision UI Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Wire the already-complete gameplan catalog (P8a), typed `GameplanChoice`/barrier
(P8b), and replay persistence (P8c) into a real pause in the viewer's live session: at
`RoundStart`, a side with a designated IGL and compatible candidate gameplans blocks on
a JavaFX dialog showing the recommended plan (pre-selected) plus every alternative,
before the round proceeds.

**Architecture:** `LiveRound`'s non-lab constructor splits into an implicit `prepare`
phase (opens the engine's `RoundStart` barrier, computes each side's recommendation via
`RoundStartRecommender`) and an explicit `resume(Map<Side, Decision>)` phase (submits
both sides' decisions and finishes construction). The constructor auto-calls `resume`
itself with bare `Acknowledge` when no side has anything to decide — every existing
caller (every current `LiveRoundTest` test, all three `ViewerApp` construction sites)
keeps working with zero changes for the common no-IGL case. `ViewerApp` calls a new
`resolveRoundStartIfNeeded` right after constructing a `LiveRound`; when there's a real
pending decision, it shows a `Dialog<Void>` per side and calls `resume` with whichever
candidate the dialog's `ToggleGroup` ends up on.

**Tech Stack:** Java 21, JavaFX 25 (`javafx.scene.control.Dialog`), JUnit 5, Gradle.

**Spec:** `docs/superpowers/specs/2026-09-20-block-i-p8d-viewer-decision-ui-design.md`

## Global Constraints

- Exactly one `Rng` instance per match — `LiveRound` must use `engine.state().rng()`,
  never construct a second `Rng`.
- No `HashMap`/`HashSet` in decision-relevant code — use `LinkedHashMap`/`EnumMap`/sorted
  structures (`RoundStartRecommender` already fixes `List.of(Side.T, Side.CT)` order
  internally; callers must not re-sort or reorder that).
- `engine.core` must never import `engine.tactics` or `engine.igl` — not touched by this
  plan (`viewer`/`batch` have no such restriction; their own `build.gradle.kts` files
  already depend on the whole `engine` module).
- Every public class, method, and record component gets a Javadoc comment: what it
  does, `@param` for every parameter, `@return` for non-void methods, `@throws` for any
  exception a caller could reasonably hit.
- The `desktopSmokeCheck` Gradle task opens a real window and cannot run headless — no
  task in this plan requires it to pass as part of its own test cycle; only
  `./gradlew :viewer:test` (headless) gates each task.

---

### Task 1: `LiveRound` prepare/resume split + `Inputs.roles()` visibility

**Files:**
- Modify: `batch/src/main/java/io/github/unofficialret3/cssim/batch/Inputs.java:112`
- Modify: `viewer/src/main/java/io/github/unofficialret3/cssim/viewer/LiveRound.java` (whole file, rewritten below)
- Test: `viewer/src/test/java/io/github/unofficialret3/cssim/viewer/LiveRoundTest.java` (append)

**Interfaces:**
- Consumes: `io.github.unofficialret3.cssim.engine.igl.RoundStartRecommender.SideInput(IglProfile, double, List<GameplanDefinition>, List<PlayerId>)` and
  `RoundStartRecommender.recommend(Map<Side, SideInput>, Rng): Map<Side, Recommendation>`
  (already implemented, roadmap I P8b — do not modify).
  `io.github.unofficialret3.cssim.engine.igl.Recommendation(GameplanDefinition selected, GameplanAssignment assignment, List<CandidateScore> candidateScores, List<ReasonCode> reasons)`
  (already implemented — do not modify).
  `batch.Scenario`'s record accessors `a()`, `b()`, `map()`, `aSide()`, `candidatePlans()`
  (already implemented, public — do not modify).
- Produces: `LiveRound.PreparedRoundStart(Map<Side, Recommendation> recommendations)` (a
  package-private nested record), `LiveRound.preparedRoundStart(): Optional<PreparedRoundStart>`,
  `LiveRound.resume(Map<Side, Decision> decisions): void` — both consumed by `ViewerApp`
  in Task 2. `batch.Inputs.roles(): RoleCatalog` becomes `public` (was package-private) —
  consumed by `ViewerApp` in Task 2 to build `GameplanCatalog.load`'s role predicate.

- [ ] **Step 1: Widen `Inputs.roles()` to public**

In `batch/src/main/java/io/github/unofficialret3/cssim/batch/Inputs.java`, find this
line (currently around line 112):

```java
    /** Package-local catalog serves validation and fresh per-round assignments. */
    static io.github.unofficialret3.cssim.engine.ai.RoleCatalog roles() { return ROLES; }
```

Replace it with:

```java
    /** Bundled role catalog, shared with any module that needs the same rules without
     *  loading a second, possibly-divergent copy (roadmap I, P8d's viewer consumer). */
    public static io.github.unofficialret3.cssim.engine.ai.RoleCatalog roles() { return ROLES; }
```

This is a pure visibility widening — no behavior change. Every existing caller inside
`batch` keeps compiling unchanged.

- [ ] **Step 2: Run the existing batch test suite to confirm nothing broke**

Run: `./gradlew :batch:test`
Expected: all tests PASS (this step only changed a modifier).

- [ ] **Step 3: Rewrite `LiveRound.java`**

Replace the entire contents of
`viewer/src/main/java/io/github/unofficialret3/cssim/viewer/LiveRound.java` with:

```java
package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.batch.Roster;
import io.github.unofficialret3.cssim.batch.Scenario;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.igl.Recommendation;
import io.github.unofficialret3.cssim.engine.igl.RoundStartRecommender;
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
    private PreparedRoundStart preparedRoundStart;

    /** RoundStart recommendations computed during construction, pending {@link #resume}
     *  (roadmap I, P8d) - present only when at least one side has a real pending
     *  decision; a side absent from {@code recommendations} gets a bare Acknowledge. */
    record PreparedRoundStart(Map<Side, Recommendation> recommendations) { }

    /** Internal session factory follows the batch runner's spawn and command policy. */
    LiveRound(Scenario scenario, long seed) { this(scenario, seed, "Standard round"); }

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

    /** Internal per-side recommendation computation (roadmap I, P8d): reuses {@code
     *  Scenario#toRoundSetup(Rng)}'s own two gating checks - a non-blank designated IGL
     *  and at least one candidate compatible with (side, this scenario's map) - driving
     *  {@link RoundStartRecommender} through the real RoundStart barrier instead of that
     *  method's pre-Engine bypass. A side that fails either check contributes nothing. */
    private Map<Side, Recommendation> computeRecommendations(RoundSetup setup) {
        Map<Side, RoundStartRecommender.SideInput> perSide = new EnumMap<>(Side.class);
        for (Side side : List.of(Side.T, Side.CT)) {
            Roster roster = rosterFor(side);
            if (roster.iglName().isBlank()) continue;
            List<GameplanDefinition> candidates = scenario.candidatePlans().stream()
                    .filter(p -> p.side() == side && p.mapId().equals(scenario.map().mapId()))
                    .toList();
            if (candidates.isEmpty()) continue;
            var iglMember = roster.players().stream()
                    .filter(member -> member.name().equals(roster.iglName())).findFirst()
                    .orElseThrow(() -> new IllegalStateException(
                            "Roster " + roster.name() + "'s iglName " + roster.iglName() + " matches no member"));
            List<PlayerId> orderedPlayers = setup.players().stream()
                    .filter(player -> player.side() == side).map(RoundSetup.PlayerSetup::id).toList();
            perSide.put(side, new RoundStartRecommender.SideInput(iglMember.iglProfile(),
                    iglMember.attributes().leadership(), candidates, orderedPlayers));
        }
        return perSide.isEmpty() ? Map.of() : RoundStartRecommender.recommend(perSide, engine.state().rng());
    }

    /** Internal roster lookup follows Scenario's own team-A/side pairing. */
    private Roster rosterFor(Side side) {
        return side == scenario.aSide() ? scenario.a() : scenario.b();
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

Note: `round`, `ai`, and `simulator` changed from `final` to non-final fields (they are
now assigned either directly in the lab branch, or by `resume()` for the non-lab
branch — both still run exactly once per instance). `blockers` stays `final`: it only
depends on `scenario.map()`, never on the RoundStart barrier.

- [ ] **Step 4: Compile to catch any typo before writing tests**

Run: `./gradlew :viewer:compileJava`
Expected: BUILD SUCCESSFUL

- [ ] **Step 5: Extend `LiveRoundTest.java` with five new tests**

Open `viewer/src/test/java/io/github/unofficialret3/cssim/viewer/LiveRoundTest.java`.
Add these imports alongside the existing ones (after `import io.github.unofficialret3.cssim.engine.core.Disposition;`):

```java
import io.github.unofficialret3.cssim.engine.igl.CandidateScore;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.tactics.GameplanAssignment;
import io.github.unofficialret3.cssim.engine.tactics.GameplanDefinition;
import io.github.unofficialret3.cssim.engine.tactics.GameplanSlot;
import io.github.unofficialret3.cssim.engine.tactics.TacticArchetype;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
```

Add this private helper method and these five `@Test` methods just before the final
closing brace of the class (after `combatLabsDemonstrateWoundedEscapeAndHelpingALivingTeammate`):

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

    /** Block I P8d: the default bundled rosters have no designated IGL, so construction
     *  must fully resolve itself with zero pending decision - every other test in this
     *  file relies on exactly this behavior and must keep working unchanged. */
    @Test
    void nonLabRoundWithNoDesignatedIglHasNoPendingRoundStartDecision() {
        var scenario = new Scenario(Inputs.roster("", true), Inputs.roster("", false),
                Inputs.map("arena_01"), Inputs.weapons(""), "ak_47", Side.T);
        var live = new LiveRound(scenario, 41);

        assertTrue(live.preparedRoundStart().isEmpty());
        assertFalse(live.round().isOver());
    }

    /** Lab sessions never go through the RoundStart barrier at all. */
    @Test
    void labRoundNeverHasAPendingRoundStartDecision() {
        var scenario = new Scenario(Inputs.roster("", true), Inputs.roster("", false),
                Inputs.map("combat_lab"), Inputs.weapons(""), "glock_18", Side.T);
        var live = new LiveRound(scenario, 42, "Peek & retreat");

        assertTrue(live.preparedRoundStart().isEmpty());
    }

    /** A designated IGL with a compatible candidate exposes a real pending
     *  recommendation instead of silently auto-resolving. */
    @Test
    void nonLabRoundWithADesignatedIglAndCandidatesExposesAPendingRecommendation() {
        GridMap map = Inputs.map("arena_01");
        GameplanDefinition midPush = fiveSlotPlan("mid-push", map, Side.T, "MID", TacticArchetype.RUSH);
        var a = designatedIglRoster("igl", new IglProfile(List.of(TacticArchetype.RUSH), 0.5, 0.5), 90);
        var scenario = new Scenario(a, Inputs.roster("", false), map, Inputs.weapons(""), "ak_47", Side.T,
                Inputs.aiWeights(""), List.of(midPush));

        var live = new LiveRound(scenario, 41);

        var prepared = live.preparedRoundStart();
        assertTrue(prepared.isPresent());
        assertTrue(prepared.get().recommendations().containsKey(Side.T));
        assertFalse(prepared.get().recommendations().containsKey(Side.CT));
        assertEquals(midPush, prepared.get().recommendations().get(Side.T).selected());
    }

    /** Resuming with the recommended choice reaches a real, playable, finishable round. */
    @Test
    void resumeWithTheRecommendedChoiceReachesAPlayableRound() {
        GridMap map = Inputs.map("arena_01");
        GameplanDefinition midPush = fiveSlotPlan("mid-push", map, Side.T, "MID", TacticArchetype.RUSH);
        var a = designatedIglRoster("igl", new IglProfile(List.of(TacticArchetype.RUSH), 0.5, 0.5), 90);
        var scenario = new Scenario(a, Inputs.roster("", false), map, Inputs.weapons(""), "ak_47", Side.T,
                Inputs.aiWeights(""), List.of(midPush));
        var live = new LiveRound(scenario, 41);
        var recommendation = live.preparedRoundStart().orElseThrow().recommendations().get(Side.T);
        var choice = new GameplanChoice(recommendation.assignment().zoneObjectivesByPlayer());

        live.resume(Map.of(Side.T, choice, Side.CT, new Acknowledge()));

        assertTrue(live.preparedRoundStart().isEmpty());
        live.finish();
        assertTrue(live.round().isOver());
    }

    /** A caller can override the recommendation with any other compatible candidate. */
    @Test
    void resumeCanOverrideWithADifferentCandidateThanTheRecommendation() {
        GridMap map = Inputs.map("arena_01");
        GameplanDefinition midPush = fiveSlotPlan("mid-push", map, Side.T, "MID", TacticArchetype.RUSH);
        GameplanDefinition siteA = fiveSlotPlan("site-a", map, Side.T, "A_SITE", TacticArchetype.DEFAULT);
        var a = designatedIglRoster("igl", new IglProfile(List.of(TacticArchetype.RUSH), 0.5, 0.5), 90);
        var scenario = new Scenario(a, Inputs.roster("", false), map, Inputs.weapons(""), "ak_47", Side.T,
                Inputs.aiWeights(""), List.of(midPush, siteA));
        var live = new LiveRound(scenario, 41);
        var recommendation = live.preparedRoundStart().orElseThrow().recommendations().get(Side.T);
        var overridePlan = recommendation.candidateScores().stream().map(CandidateScore::plan)
                .filter(plan -> !plan.equals(recommendation.selected())).findFirst().orElseThrow();
        var overrideAssignment = new GameplanAssignment(overridePlan, recommendation.assignment().playerBySlot());
        var choice = new GameplanChoice(overrideAssignment.zoneObjectivesByPlayer());

        live.resume(Map.of(Side.T, choice, Side.CT, new Acknowledge()));

        assertTrue(live.preparedRoundStart().isEmpty());
        live.finish();
        assertTrue(live.round().isOver());
    }
```

- [ ] **Step 6: Run the full viewer test suite**

Run: `./gradlew :viewer:test`
Expected: BUILD SUCCESSFUL, all tests (existing + 5 new) PASS. If
`nonLabRoundWithADesignatedIglAndCandidatesExposesAPendingRecommendation` or either
`resume*` test fails with an `IllegalArgumentException` from `TeamPlanEvaluator`, check
that `fiveSlotPlan`'s tag isn't combined with a conflicting one — this plan only ever
uses one tag per plan, which is always valid (the only rejected combination is
`SLOW_TEMPO` + `FAST_TEMPO` together).

- [ ] **Step 7: Commit**

```bash
git add batch/src/main/java/io/github/unofficialret3/cssim/batch/Inputs.java \
        viewer/src/main/java/io/github/unofficialret3/cssim/viewer/LiveRound.java \
        viewer/src/test/java/io/github/unofficialret3/cssim/viewer/LiveRoundTest.java
git commit -m "$(cat <<'EOF'
Split LiveRound construction into prepare/resume for RoundStart pause

Widens Inputs.roles() to public so viewer can build the same role
predicate GameplanCatalog needs, and restructures LiveRound so a
side with a designated IGL and compatible candidate plans exposes a
real pending RoundStartRecommender recommendation instead of always
silently submitting a bare Acknowledge. Construction auto-resumes
itself when nothing needs deciding, so every existing caller keeps
working unchanged.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

### Task 2: `ViewerApp` candidate loading + decision dialog wiring

**Files:**
- Modify: `viewer/build.gradle.kts`
- Modify: `viewer/src/main/java/io/github/unofficialret3/cssim/viewer/ViewerApp.java`

**Interfaces:**
- Consumes: `LiveRound.preparedRoundStart(): Optional<LiveRound.PreparedRoundStart>`,
  `LiveRound.resume(Map<Side, Decision>): void`, `LiveRound.PreparedRoundStart.recommendations(): Map<Side, Recommendation>`
  (all from Task 1 — do not modify `LiveRound` further in this task).
  `io.github.unofficialret3.cssim.engine.tactics.GameplanCatalog.load(Path, GridMap, Side, Predicate<String>): List<GameplanDefinition>`
  (already implemented, roadmap I P8a — do not modify).
  `batch.Inputs.roles(): RoleCatalog` (now public, from Task 1).
  `batch.Scenario`'s 8-arg constructor `(Roster, Roster, GridMap, WeaponCatalog, String, Side, AiWeights, List<GameplanDefinition>)`.
- Produces: nothing consumed by a later task — this is the UI-facing end of the slice.

- [ ] **Step 1: Add `cssim.dataDir` to the `run` and `desktopSmokeCheck` Gradle tasks**

In `viewer/build.gradle.kts`, the file currently has (near the top):

```kotlin
application {
    mainClass.set("io.github.unofficialret3.cssim.viewer.ViewerApp")
    applicationDefaultJvmArgs = listOf("--enable-native-access=javafx.graphics")
}

// Explicit opt-in: this check opens a real window and is not part of headless CI.
tasks.register<JavaExec>("desktopSmokeCheck") {
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("io.github.unofficialret3.cssim.viewer.ViewerSmokeCheck")
    if (project.hasProperty("viewerSnapshot")) args(project.property("viewerSnapshot").toString())
    if (project.hasProperty("viewerSnapshot2")) args(project.property("viewerSnapshot2").toString())
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}
```

Replace it with (two additions: a new `tasks.named<JavaExec>("run")` block right after
`application { ... }`, and one new line inside `desktopSmokeCheck`):

```kotlin
application {
    mainClass.set("io.github.unofficialret3.cssim.viewer.ViewerApp")
    applicationDefaultJvmArgs = listOf("--enable-native-access=javafx.graphics")
}

// Same convention as batch/build.gradle.kts and engine/build.gradle.kts: Gradle's
// default JavaExec/application working directory is this project directory, not the
// repo root, so ViewerApp resolves its optional gameplan-tactics directory (roadmap I,
// P8d) through this property rather than a bare relative path.
tasks.named<JavaExec>("run") {
    systemProperty("cssim.dataDir", rootProject.layout.projectDirectory.dir("data").asFile.absolutePath)
}

// Explicit opt-in: this check opens a real window and is not part of headless CI.
tasks.register<JavaExec>("desktopSmokeCheck") {
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("io.github.unofficialret3.cssim.viewer.ViewerSmokeCheck")
    systemProperty("cssim.dataDir", rootProject.layout.projectDirectory.dir("data").asFile.absolutePath)
    if (project.hasProperty("viewerSnapshot")) args(project.property("viewerSnapshot").toString())
    if (project.hasProperty("viewerSnapshot2")) args(project.property("viewerSnapshot2").toString())
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}
```

- [ ] **Step 2: Add new imports to `ViewerApp.java`**

Open `viewer/src/main/java/io/github/unofficialret3/cssim/viewer/ViewerApp.java`. Its
current imports (lines 1-27) end with:

```java
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
```

Replace those three lines with:

```java
import io.github.unofficialret3.cssim.engine.igl.CandidateScore;
import io.github.unofficialret3.cssim.engine.igl.Recommendation;
import io.github.unofficialret3.cssim.engine.igl.ReasonCode;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.tactics.GameplanAssignment;
import io.github.unofficialret3.cssim.engine.tactics.GameplanCatalog;
import io.github.unofficialret3.cssim.engine.tactics.GameplanDefinition;
import javafx.scene.text.Text;

import java.nio.file.Path;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
```

(`List` was not previously imported by name — `ViewerApp.java` used
`java.util.List<ShotTrace>`/`java.util.List<NadeVisual>` fully-qualified inline for its
two existing usages; those two lines do not need to change, the new `import java.util.List;`
just also covers the new code this task adds.)

- [ ] **Step 3: Add `loadCandidatePlans` and wire it into `start()` and the `load` handler**

In `ViewerApp.java`, find the `start(Stage stage)` method's first two lines (around
line 122):

```java
        scenario = new Scenario(Inputs.roster("", true), Inputs.roster("", false),
                Inputs.map("arena_01"), Inputs.weapons(""), "ak_47", Side.T);
        demo = new LiveRound(scenario, seed, activeMode);
```

Replace with:

```java
        var initialMap = Inputs.map("arena_01");
        scenario = new Scenario(Inputs.roster("", true), Inputs.roster("", false),
                initialMap, Inputs.weapons(""), "ak_47", Side.T, Inputs.aiWeights(""), loadCandidatePlans(initialMap));
        demo = new LiveRound(scenario, seed, activeMode);
        resolveRoundStartIfNeeded(stage);
```

Find the `load` button's handler (around line 221-244):

```java
        var load = new Button("Load round");
        load.setOnAction(event -> {
            playback.stop();
            play.setText("Play");
            try {
                long nextSeed = Long.parseLong(seedInput.getText().trim());
                String nextMode = mode.getValue();
                var next = new Scenario(scenario.a(), scenario.b(), mapInput.getValue().load(),
                        scenario.weapons(), weaponInput.getValue().id(), scenario.aSide());
                var session = new LiveRound(next, nextSeed, nextMode);
                activeMode = nextMode;
                scenario = next;
                seed = nextSeed;
                demo = session;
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
```

Replace the body's `try` block with (only the `var next = ...`/`var session = ...`
lines change, plus one new line after `demo = session;`):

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
```

Find the `reset` button's handler (around line 155-164):

```java
        reset.setOnAction(event -> {
            playback.stop();
            play.setText("Play");
            demo = new LiveRound(scenario, seed, activeMode);
            eventCursor = 0;
            shots.clear();
            nades.clear();
            log.clear();
            render();
        });
```

Insert one new line right after `demo = new LiveRound(scenario, seed, activeMode);`:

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

- [ ] **Step 4: Add `loadCandidatePlans`, `resolveRoundStartIfNeeded`, `showDecisionDialog`, and `describeReasons`**

In `ViewerApp.java`, find the `configureMap()` method (around line 316-326):

```java
    private double cellSize = CELL;

    /** Internal map projection setup rebuilds canvas dimensions and deterministic zone colors. */
    private void configureMap() {
```

Insert these four new private methods right before `private double cellSize = CELL;`:

```java
    /** Internal optional content (roadmap I, P8d): gameplan JSON is dev-authored
     *  filesystem input, not a bundled resource, so a missing/unreadable tactics
     *  directory leaves the viewer fully usable, just without round-start
     *  recommendations - identical in spirit to a roster with no designated IGL. */
    private static List<GameplanDefinition> loadCandidatePlans(GridMap map) {
        String configured = System.getProperty("cssim.dataDir");
        Path tacticsDir = (configured == null ? Path.of("data") : Path.of(configured)).resolve("tactics");
        List<GameplanDefinition> result = new java.util.ArrayList<>();
        for (Side side : List.of(Side.T, Side.CT)) {
            try {
                result.addAll(GameplanCatalog.load(tacticsDir, map, side, Inputs.roles()::contains));
            } catch (java.io.UncheckedIOException missingDirectory) {
                // no tactics directory available at this location; this side gets no candidates
            }
        }
        return result;
    }

    /** Internal RoundStart pause (roadmap I, P8d/§10): shows one decision dialog per
     *  side that has a real recommendation pending, then resumes construction. A no-op
     *  for a lab session or a non-lab session where no side has a pending decision
     *  (LiveRound auto-resumes itself with bare Acknowledge in that case). */
    private void resolveRoundStartIfNeeded(Stage owner) {
        var prepared = demo.preparedRoundStart();
        if (prepared.isEmpty()) return;
        Map<Side, Decision> decisions = new EnumMap<>(Side.class);
        for (Side side : List.of(Side.T, Side.CT)) {
            Recommendation recommendation = prepared.get().recommendations().get(side);
            decisions.put(side, recommendation == null ? new Acknowledge() : showDecisionDialog(owner, side, recommendation));
        }
        demo.resume(decisions);
    }

    /** Internal blocking gameplan choice: a pre-selected recommendation the human can
     *  override with any other compatible candidate before the round starts. */
    private GameplanChoice showDecisionDialog(Stage owner, Side side, Recommendation recommendation) {
        var dialog = new Dialog<Void>();
        dialog.initOwner(owner);
        dialog.setTitle(side + " round start");
        dialog.setHeaderText("Choose a gameplan for " + side);
        dialog.getDialogPane().setId("round-start-dialog-" + side.name().toLowerCase(Locale.ROOT));

        var group = new ToggleGroup();
        var cards = new VBox(8);
        for (CandidateScore candidate : recommendation.candidateScores()) {
            var plan = candidate.plan();
            var button = new RadioButton(plan.displayName() + " ("
                    + plan.tags().stream().map(Enum::name).sorted().collect(Collectors.joining(", ")) + ")");
            button.setId("round-start-candidate-" + plan.id());
            button.setToggleGroup(group);
            button.setUserData(plan);
            if (plan.equals(recommendation.selected())) button.setSelected(true);
            cards.getChildren().add(button);
        }
        var reasoning = new Text(describeReasons(recommendation.reasons()));
        reasoning.setWrappingWidth(360);
        dialog.getDialogPane().setContent(new VBox(12, cards, reasoning));

        var continueButton = new ButtonType("Continue", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().add(continueButton);
        dialog.getDialogPane().lookupButton(continueButton).setId("round-start-continue-" + side.name().toLowerCase(Locale.ROOT));

        dialog.showAndWait();
        var selectedToggle = group.getSelectedToggle();
        var chosenPlan = selectedToggle == null ? recommendation.selected() : (GameplanDefinition) selectedToggle.getUserData();
        var chosenAssignment = new GameplanAssignment(chosenPlan, recommendation.assignment().playerBySlot());
        return new GameplanChoice(chosenAssignment.zoneObjectivesByPlayer());
    }

    /** Internal reason-code prose (roadmap I, §10's "restricted situation information")
     *  - a caller renders text from Recommendation.reasons(), never inventing knowledge
     *  the evaluator didn't have. */
    private static String describeReasons(List<ReasonCode> reasons) {
        if (reasons.isEmpty()) return "No additional context for this recommendation.";
        Map<ReasonCode, String> prose = Map.of(
                ReasonCode.PREFERRED_STYLE, "Matches the IGL's preferred playstyle.",
                ReasonCode.RISK_ALIGNED, "Aligns with the IGL's risk tolerance.",
                ReasonCode.NOISE_INFLUENCED_SELECTION, "Leadership-driven uncertainty affected this pick.",
                ReasonCode.LOW_LEADERSHIP, "Low Leadership widens this IGL's margin for error.");
        return reasons.stream().map(prose::get).collect(Collectors.joining(" "));
    }

```

Note: `Dialog`, `ToggleGroup`, `RadioButton`, `ButtonType`, `ButtonBar`, `VBox` are
already covered by this file's existing `import javafx.scene.control.*;` and
`import javafx.scene.layout.*;` wildcard imports — only `javafx.scene.text.Text` needed
a new explicit import (added in Step 2), since this file already imports
`javafx.scene.text.Font` by name rather than by wildcard.

- [ ] **Step 5: Compile**

Run: `./gradlew :viewer:compileJava`
Expected: BUILD SUCCESSFUL. If it fails on `Dialog`/`ToggleGroup`/`RadioButton`/
`ButtonBar` being unresolved, confirm Step 2's edit didn't accidentally remove the
existing `import javafx.scene.control.*;` line near the top of the file (line 17 in the
original file) — this task must not touch that line.

- [ ] **Step 6: Run the headless viewer test suite**

Run: `./gradlew :viewer:test`
Expected: BUILD SUCCESSFUL, all tests PASS (this includes Task 1's five new
`LiveRoundTest` tests, which are unaffected by this task's `ViewerApp`-only changes,
plus every pre-existing test). This task's own new code (`ViewerApp`) has no headless
test coverage of its own — only `ViewerSmokeCheck` (desktop-only, Task 3) exercises it,
and that cannot run in this environment. Note this explicitly in your report: this
task's new `ViewerApp` code is verified by compilation and by Task 1's now-passing
`LiveRoundTest` coverage of the logic it calls into, but the actual rendered dialog has
not been executed by anyone at this point in the plan.

- [ ] **Step 7: Commit**

```bash
git add viewer/build.gradle.kts viewer/src/main/java/io/github/unofficialret3/cssim/viewer/ViewerApp.java
git commit -m "$(cat <<'EOF'
Wire the RoundStart decision dialog into ViewerApp

ViewerApp now loads compatible gameplan candidates via
GameplanCatalog (resolved through the same cssim.dataDir convention
batch/engine already use for tests, applied here to the run and
desktopSmokeCheck tasks since Gradle's JavaExec working directory is
the project directory, not the repo root) and shows a per-side
Dialog at RoundStart whenever LiveRound exposes a pending
recommendation, pre-selecting the recommendation with every
alternative available as an override.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

### Task 3: Desktop smoke check — no-dialog regression guard

**Files:**
- Modify: `viewer/src/test/java/io/github/unofficialret3/cssim/viewer/ViewerSmokeCheck.java`

**Interfaces:**
- Consumes: `ViewerApp` (Task 2), node ids `#round-start-dialog-t`/`#round-start-dialog-ct`
  (Task 2's `showDecisionDialog`, only present while a dialog is actually showing).
- Produces: nothing consumed elsewhere — this is the plan's last task.

This task is explicitly scoped down from attempting to script an actual dialog
interaction (clicking a `RadioButton`/`Continue` inside a modal `Dialog.showAndWait()`
requires a `Platform.runLater` polling technique that cannot be validated without a
real display to run it against — getting it wrong risks leaving a smoke check that
hangs forever for whichever human runs it next, which is worse than not adding that
coverage). Instead, this task adds one cheap, safe regression guard: proving the
common no-designated-IGL path — which is what `ViewerApp`'s own bundled default
rosters use, and therefore what every existing assertion in this file already
implicitly relies on — never leaves a stray dialog node behind.

- [ ] **Step 1: Add a post-startup assertion**

Open `viewer/src/test/java/io/github/unofficialret3/cssim/viewer/ViewerSmokeCheck.java`.
Find this line (near the top of the `Platform.startup` lambda):

```java
                check(tick(stage) == 0, "initial tick");
```

Insert one new line immediately after it:

```java
                check(tick(stage) == 0, "initial tick");
                check(stage.getScene().lookup("#round-start-dialog-t") == null
                        && stage.getScene().lookup("#round-start-dialog-ct") == null,
                        "default no-IGL scenario starts with no round-start dialog node present");
```

This proves the bundled default rosters (which have no designated IGL, per Task 1's
`nonLabRoundWithNoDesignatedIglHasNoPendingRoundStartDecision`) never trigger a
dialog, keeping this whole existing smoke check's synchronous, non-blocking flow
intact and unchanged for every assertion after it.

- [ ] **Step 2: Compile the test sources**

Run: `./gradlew :viewer:compileTestJava`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Run the headless test suite once more as a final gate**

Run: `./gradlew :viewer:test`
Expected: BUILD SUCCESSFUL, all tests PASS. (`desktopSmokeCheck` itself is a separate
Gradle task — `./gradlew :viewer:desktopSmokeCheck` — that opens a real window; it is
not run as part of this step, and cannot be run in this environment. Note in your
report that this specific new assertion, and the rest of this file's existing
assertions, remain unexecuted by anyone until a human with a display runs that task.)

- [ ] **Step 4: Commit**

```bash
git add viewer/src/test/java/io/github/unofficialret3/cssim/viewer/ViewerSmokeCheck.java
git commit -m "$(cat <<'EOF'
Add a no-dialog regression guard to the desktop smoke check

Confirms the bundled default rosters' no-designated-IGL path never
leaves a round-start dialog node in the scene graph, keeping this
smoke check's existing synchronous flow safe now that ViewerApp can
show a blocking Dialog. Deliberately does not attempt to script an
actual dialog interaction - see the plan's Task 3 note for why.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```
