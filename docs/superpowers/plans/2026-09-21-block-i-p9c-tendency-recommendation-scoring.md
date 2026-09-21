# Block I P9c: Tendency-Driven Recommendation Scoring Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Wire `SiteCommitmentTendency`'s learned estimate into `TeamPlanEvaluator.recommend`'s
`estimatedTacticalValue` (hardcoded `0.0` since Block I's P5), and thread an optional
tendency through `RoundStartRecommender.SideInput` to its two existing callers.

**Architecture:** `TeamPlanEvaluator.recommend` gains a 7th parameter,
`Optional<SiteCommitmentTendency> opponentTendency`, contributing a real
`estimatedTacticalValue` only when present and valid. `RoundStartRecommender.SideInput`
gains a matching field, threaded straight through. The two existing callers
(`Scenario.toRoundSetup(Rng)`, `LiveRound.computeRecommendations`) pass
`Optional.empty()` — neither has real tendency data yet.

**Tech Stack:** Java 21, JUnit 5.

**Spec:** `docs/superpowers/specs/2026-09-21-block-i-p9c-tendency-recommendation-scoring-design.md`

## Global Constraints

- No `HashMap`/`HashSet` in decision-relevant code.
- Every public class, method, and record component gets a Javadoc comment.
- No overload of `TeamPlanEvaluator.recommend`/`RoundStartRecommender.SideInput` that
  drops the new parameter — every caller, including every existing test, passes it
  explicitly. This is deliberate (see spec §2) — do not "simplify" by adding a
  6-arg/4-arg overload.
- **Migrating existing test call sites**: every pre-existing call to
  `TeamPlanEvaluator.recommend(...)` and every pre-existing construction of
  `RoundStartRecommender.SideInput(...)` in already-existing test files gets exactly
  one new trailing argument, `Optional.empty()` — this represents "no tendency data,"
  identical to that test's behavior before this plan. Do not change any existing
  test's assertions, only add the one new argument. Use the compiler to find every
  site: run the relevant `compileTestJava` task, fix each "method/constructor not
  applicable" error by adding the trailing argument, repeat until clean.

---

### Task 1: `TeamPlanEvaluator` scoring + validation

**Files:**
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/TeamPlanEvaluator.java`
- Modify: `engine/src/test/java/io/github/unofficialret3/cssim/engine/igl/TeamPlanEvaluatorTest.java`

**Interfaces:**
- Consumes: `io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTendency` (existing,
  P9a: `observedSide(): Side`, `map(): MapId`, `opportunities(): int`,
  `aSiteEstimate(): double`, `EVIDENCE_WINDOW: int` — all public), `io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTracker.A_SITE`/`B_SITE`
  (existing, public `ZoneId` constants), `io.github.unofficialret3.cssim.engine.tactics.GameplanSlot.zoneObjective(): ZoneId`
  (existing).
- Produces: `TeamPlanEvaluator.recommend(IglProfile, double, List<GameplanDefinition>,
  List<PlayerId>, Side, Rng, Optional<SiteCommitmentTendency>): Recommendation` —
  consumed by Task 2.

- [ ] **Step 1: Add the two new private helpers and update `recommend`'s signature/body**

Open `engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/TeamPlanEvaluator.java`.

Add this import alongside the existing ones (after `import io.github.unofficialret3.cssim.engine.tactics.GameplanDefinition;`):

```java
import io.github.unofficialret3.cssim.engine.tactics.GameplanSlot;
```

Add this import alongside the existing `java.util.*` imports:

```java
import java.util.Optional;
```

Find the method signature:

```java
    public static Recommendation recommend(IglProfile designatedIglProfile, double leadership,
            List<GameplanDefinition> candidates, List<PlayerId> orderedPlayers, Side side, Rng rng) {
```

Replace with:

```java
    public static Recommendation recommend(IglProfile designatedIglProfile, double leadership,
            List<GameplanDefinition> candidates, List<PlayerId> orderedPlayers, Side side, Rng rng,
            Optional<SiteCommitmentTendency> opponentTendency) {
```

Find the Javadoc directly above that signature (starts with `/**\n     * Recommends one gameplan for one side...`) and add these two `@param`/`@throws` entries — insert the new `@param` right after the existing `@param rng` line, and add the two new bullet points to the existing `@throws IllegalArgumentException` list (which currently ends with `...or if {@code leadership} is non-finite or outside [0, 100]`):

```java
     * @param opponentTendency    the opponent's learned site-commitment tendency, if
     *                             any - contributes a real {@code estimatedTacticalValue}
     *                             only when present; must describe the opponent, not
     *                             {@code side} itself, and must match the candidates'
     *                             map
```

and extend the `@throws IllegalArgumentException` Javadoc line to also read (append
after the existing leadership clause, before the closing `*/`):

```java
     *                                  , if {@code opponentTendency} is present and
     *                                  its {@code observedSide()} equals {@code side},
     *                                  or if its {@code map()} does not equal {@code
     *                                  candidates.get(0).mapId()}
```

Find this block (right after the existing per-candidate side-check loop, before the
`List<CandidateScore> scores = new ArrayList<>(candidates.size());` line):

```java
        for (GameplanDefinition candidate : candidates) {
            if (candidate.side() != side) {
                throw new IllegalArgumentException(
                        "candidate " + candidate.id() + " is for " + candidate.side() + ", expected " + side);
            }
        }

        List<CandidateScore> scores = new ArrayList<>(candidates.size());
```

Insert new validation between the two, so it reads:

```java
        for (GameplanDefinition candidate : candidates) {
            if (candidate.side() != side) {
                throw new IllegalArgumentException(
                        "candidate " + candidate.id() + " is for " + candidate.side() + ", expected " + side);
            }
        }
        if (opponentTendency.isPresent()) {
            SiteCommitmentTendency tendency = opponentTendency.get();
            if (tendency.observedSide() == side) {
                throw new IllegalArgumentException("opponentTendency observes " + side
                        + " - it must describe the opponent, not the side being scored");
            }
            if (!tendency.map().equals(candidates.get(0).mapId())) {
                throw new IllegalArgumentException("opponentTendency's map " + tendency.map()
                        + " does not match candidates' map " + candidates.get(0).mapId());
            }
        }

        List<CandidateScore> scores = new ArrayList<>(candidates.size());
```

Find this line inside the scoring loop:

```java
            double estimatedTacticalValue = 0.0;
```

Replace with:

```java
            double estimatedTacticalValue = opponentTendency.map(tendency -> tacticalValue(candidate, tendency)).orElse(0.0);
```

- [ ] **Step 2: Add the two new private helper methods**

Add these two methods right after the existing `impliedRisk` method (before
`impliedRiskOf`):

```java
    /** {@code signedLean * candidateSiteLean(candidate) * support} (roadmap I,
     *  P9/§11): a centered opponent site-lean, times how strongly {@code candidate}
     *  anchors that same site, times a confidence scale from how much evidence backs
     *  the tendency - see the design spec's §1 worked example. */
    private static double tacticalValue(GameplanDefinition candidate, SiteCommitmentTendency tendency) {
        double signedLean = 2 * tendency.aSiteEstimate() - 1;
        double support = Math.min(1.0, tendency.opportunities() / (double) SiteCommitmentTendency.EVIDENCE_WINDOW);
        return signedLean * candidateSiteLean(candidate) * support;
    }

    /** How strongly a candidate's slots anchor A_SITE versus B_SITE, {@code [-1, 1]} -
     *  {@code 0.0} for a candidate with no site-targeting slots at all (e.g. every
     *  slot targets MID). Slots targeting neither site are excluded from both the
     *  numerator and denominator. */
    private static double candidateSiteLean(GameplanDefinition candidate) {
        int aCount = 0;
        int bCount = 0;
        for (GameplanSlot slot : candidate.slots()) {
            if (slot.zoneObjective().equals(SiteCommitmentTracker.A_SITE)) {
                aCount++;
            } else if (slot.zoneObjective().equals(SiteCommitmentTracker.B_SITE)) {
                bCount++;
            }
        }
        int total = aCount + bCount;
        return total == 0 ? 0.0 : (aCount - bCount) / (double) total;
    }
```

- [ ] **Step 3: Fix compilation by migrating existing call sites in `TeamPlanEvaluatorTest.java`**

Run: `./gradlew :engine:compileTestJava`

This will fail with a series of "method recommend in class TeamPlanEvaluator cannot
be applied to given types" errors, one per existing call site in
`TeamPlanEvaluatorTest.java` (there are 18 of them). For **every** one, add
`Optional.empty()` as a new trailing argument to that specific `TeamPlanEvaluator.recommend(...)`
call — do not change anything else about that call or its surrounding test. Add
`import java.util.Optional;` to the test file's imports if it isn't already present
(check first; this file may already import `java.util.*` or similar).

Repeat `./gradlew :engine:compileTestJava` until it succeeds with zero errors.

- [ ] **Step 4: Run the existing test suite to confirm the migration changed nothing observable**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.igl.TeamPlanEvaluatorTest"`
Expected: BUILD SUCCESSFUL, all 18 (pre-existing, now migrated) tests PASS with their
original assertions unchanged — every one is implicitly asserting
`estimatedTacticalValue == 0.0` behavior stays the same as before, since
`Optional.empty()` reproduces exactly what happened before this task.

- [ ] **Step 5: Add new tests for the tendency-driven scoring behavior**

Append these test methods to `TeamPlanEvaluatorTest.java` (add whatever imports they
need alongside the existing ones - `SiteCommitmentTendency`, `SiteCommitmentTracker`,
`MapId`, `ZoneId`, `GameplanSlot` if not already imported):

```java
    private static GameplanDefinition fiveSlotPlanForSide(String id, MapId map, Side side, String zone) {
        List<GameplanSlot> slots = new java.util.ArrayList<>();
        for (int i = 0; i < 5; i++) slots.add(new GameplanSlot("", new ZoneId(zone), java.util.Optional.empty()));
        return new GameplanDefinition(id, "rev-1", map, side, id, java.util.Set.of(TacticArchetype.DEFAULT), slots);
    }

    @Test
    void anEmptyOpponentTendencyLeavesEstimatedTacticalValueAtZero() {
        MapId map = new MapId("arena_01");
        GameplanDefinition candidate = fiveSlotPlanForSide("a-anchor", map, Side.CT, "A_SITE");
        var recommendation = TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 50,
                List.of(candidate), List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5)),
                Side.CT, new Rng(1L), java.util.Optional.empty());

        assertEquals(0.0, recommendation.candidateScores().get(0).estimatedTacticalValue());
    }

    @Test
    void aStrongOpponentASiteLeanProducesAPositiveValueForAnASiteAnchoringCandidate() {
        MapId map = new MapId("arena_01");
        GameplanDefinition anchorsA = fiveSlotPlanForSide("a-anchor", map, Side.CT, "A_SITE");
        var tendency = new SiteCommitmentTendency(Side.T, map, 20, 0.9, 5);

        var recommendation = TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 50,
                List.of(anchorsA), List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5)),
                Side.CT, new Rng(1L), java.util.Optional.of(tendency));

        assertTrue(recommendation.candidateScores().get(0).estimatedTacticalValue() > 0);
    }

    @Test
    void theSameOpponentLeanProducesANegativeValueForABSiteAnchoringCandidate() {
        MapId map = new MapId("arena_01");
        GameplanDefinition anchorsB = fiveSlotPlanForSide("b-anchor", map, Side.CT, "B_SITE");
        var tendency = new SiteCommitmentTendency(Side.T, map, 20, 0.9, 5);

        var recommendation = TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 50,
                List.of(anchorsB), List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5)),
                Side.CT, new Rng(1L), java.util.Optional.of(tendency));

        assertTrue(recommendation.candidateScores().get(0).estimatedTacticalValue() < 0);
    }

    @Test
    void lowerSupportProducesASmallerMagnitudeThanHigherSupport() {
        MapId map = new MapId("arena_01");
        GameplanDefinition anchorsA = fiveSlotPlanForSide("a-anchor", map, Side.CT, "A_SITE");
        var lowSupport = new SiteCommitmentTendency(Side.T, map, 2, 0.9, 1);
        var highSupport = new SiteCommitmentTendency(Side.T, map, 18, 0.9, 17);

        var lowResult = TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 50,
                List.of(anchorsA), List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5)),
                Side.CT, new Rng(1L), java.util.Optional.of(lowSupport));
        var highResult = TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 50,
                List.of(anchorsA), List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5)),
                Side.CT, new Rng(1L), java.util.Optional.of(highSupport));

        assertTrue(lowResult.candidateScores().get(0).estimatedTacticalValue()
                < highResult.candidateScores().get(0).estimatedTacticalValue());
    }

    @Test
    void aCandidateWithNoSiteTargetingSlotsGetsZeroRegardlessOfTendency() {
        MapId map = new MapId("arena_01");
        GameplanDefinition midOnly = fiveSlotPlanForSide("mid-only", map, Side.CT, "MID");
        var tendency = new SiteCommitmentTendency(Side.T, map, 20, 0.9, 5);

        var recommendation = TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 50,
                List.of(midOnly), List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5)),
                Side.CT, new Rng(1L), java.util.Optional.of(tendency));

        assertEquals(0.0, recommendation.candidateScores().get(0).estimatedTacticalValue());
    }

    @Test
    void rejectsATendencyThatObservesTheSideBeingScored() {
        MapId map = new MapId("arena_01");
        GameplanDefinition candidate = fiveSlotPlanForSide("a-anchor", map, Side.T, "A_SITE");
        var tendency = new SiteCommitmentTendency(Side.T, map, 20, 0.9, 5);

        assertThrows(IllegalArgumentException.class, () -> TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 50,
                List.of(candidate), List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5)),
                Side.T, new Rng(1L), java.util.Optional.of(tendency)));
    }

    @Test
    void rejectsATendencyFromADifferentMap() {
        MapId map = new MapId("arena_01");
        GameplanDefinition candidate = fiveSlotPlanForSide("a-anchor", map, Side.CT, "A_SITE");
        var tendency = new SiteCommitmentTendency(Side.T, new MapId("control_01"), 20, 0.9, 5);

        assertThrows(IllegalArgumentException.class, () -> TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 50,
                List.of(candidate), List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5)),
                Side.CT, new Rng(1L), java.util.Optional.of(tendency)));
    }
```

Note: `fiveSlotPlanForSide`'s use of `Side.T` in `rejectsATendencyThatObservesTheSideBeingScored`
is deliberate - it constructs a T-side candidate specifically to exercise the
`side == Side.T` validation path in isolation, matching the spec's own note that this
is "the only reachable violation of that rule in practice, but the check itself is
written generally."

- [ ] **Step 6: Run the new tests, then the full engine suite**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.igl.TeamPlanEvaluatorTest"`
Expected: BUILD SUCCESSFUL, all tests (18 migrated + 7 new = 25) PASS.

Run: `./gradlew :engine:test`
Expected: BUILD SUCCESSFUL, all tests PASS.

- [ ] **Step 7: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/TeamPlanEvaluator.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/igl/TeamPlanEvaluatorTest.java
git commit -m "$(cat <<'EOF'
Wire SiteCommitmentTendency into TeamPlanEvaluator's tactical scoring

Third of four ordered sub-slices for Block I P9 (I9 - opponent
tendencies, roadmap IGL-prework.md §11). estimatedTacticalValue was
hardcoded 0.0 since P5; now computed as signedLean * candidateSiteLean
* support when a valid opponent tendency is present. Since only
Side.T can ever plant (P9b's final-review finding), a tendency can
only ever describe the T side, so recommend() rejects a tendency
whose observedSide() equals the side being scored - structurally
this means only Side.CT calls can ever supply one. Every existing
call site migrated to pass Optional.empty(), unchanged behavior.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

### Task 2: `RoundStartRecommender` threading + the two existing callers

**Files:**
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/RoundStartRecommender.java`
- Modify: `engine/src/test/java/io/github/unofficialret3/cssim/engine/igl/RoundStartRecommenderTest.java`
- Modify: `batch/src/main/java/io/github/unofficialret3/cssim/batch/Scenario.java`
- Modify: `viewer/src/main/java/io/github/unofficialret3/cssim/viewer/LiveRound.java`

**Interfaces:**
- Consumes: `TeamPlanEvaluator.recommend(..., Optional<SiteCommitmentTendency>)` (Task 1).
- Produces: `RoundStartRecommender.SideInput(IglProfile, double, List<GameplanDefinition>,
  List<PlayerId>, Optional<SiteCommitmentTendency>)` — no consumer in this plan; P9d
  is the first real production caller that will populate the new field with a live
  tendency instead of `Optional.empty()`.

- [ ] **Step 1: Add the new field to `SideInput` and thread it through `recommend`**

Open `engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/RoundStartRecommender.java`.

Add this import alongside the existing ones:

```java
import java.util.Optional;
```

Find:

```java
    public record SideInput(IglProfile designatedIglProfile, double leadership,
            List<GameplanDefinition> candidates, List<PlayerId> orderedPlayers) {
```

Replace with:

```java
    public record SideInput(IglProfile designatedIglProfile, double leadership,
            List<GameplanDefinition> candidates, List<PlayerId> orderedPlayers,
            Optional<SiteCommitmentTendency> opponentTendency) {
```

Find the Javadoc directly above it (ends with `* @param orderedPlayers       this side's five players, slot order`)
and add one more `@param` line right after it:

```java
     * @param opponentTendency      the opponent's learned site-commitment tendency,
     *                              if any - see {@link TeamPlanEvaluator#recommend}
     *                              for how it's used and validated
```

Find the compact constructor:

```java
        public SideInput {
            Objects.requireNonNull(designatedIglProfile, "designatedIglProfile");
            candidates = List.copyOf(Objects.requireNonNull(candidates, "candidates"));
            orderedPlayers = List.copyOf(Objects.requireNonNull(orderedPlayers, "orderedPlayers"));
        }
```

Replace with:

```java
        public SideInput {
            Objects.requireNonNull(designatedIglProfile, "designatedIglProfile");
            candidates = List.copyOf(Objects.requireNonNull(candidates, "candidates"));
            orderedPlayers = List.copyOf(Objects.requireNonNull(orderedPlayers, "orderedPlayers"));
            Objects.requireNonNull(opponentTendency, "opponentTendency");
        }
```

Find:

```java
            results.put(side, TeamPlanEvaluator.recommend(input.designatedIglProfile(), input.leadership(),
                    input.candidates(), input.orderedPlayers(), side, rng));
```

Replace with:

```java
            results.put(side, TeamPlanEvaluator.recommend(input.designatedIglProfile(), input.leadership(),
                    input.candidates(), input.orderedPlayers(), side, rng, input.opponentTendency()));
```

- [ ] **Step 2: Fix compilation by migrating existing call sites**

Run: `./gradlew :engine:compileTestJava :batch:compileJava :viewer:compileJava`

Fix every resulting "constructor SideInput cannot be applied" error in
`RoundStartRecommenderTest.java` by adding `Optional.empty()` as a new trailing
argument to that specific `SideInput(...)` construction (there are 6 of them) - add
`import java.util.Optional;` to the test file if not already present. Do not change
any other part of any existing test.

Then fix the two production call sites:

In `batch/src/main/java/io/github/unofficialret3/cssim/batch/Scenario.java`, find:

```java
            Recommendation recommendation = TeamPlanEvaluator.recommend(iglMember.iglProfile(),
                    iglMember.attributes().leadership(), compatiblePlans, orderedPlayerIds, side, rng);
```

Replace with:

```java
            Recommendation recommendation = TeamPlanEvaluator.recommend(iglMember.iglProfile(),
                    iglMember.attributes().leadership(), compatiblePlans, orderedPlayerIds, side, rng,
                    java.util.Optional.empty());
```

In `viewer/src/main/java/io/github/unofficialret3/cssim/viewer/LiveRound.java`, find:

```java
            perSide.put(side, new RoundStartRecommender.SideInput(iglMember.iglProfile(),
                    iglMember.attributes().leadership(), candidates, orderedPlayers));
```

Replace with:

```java
            perSide.put(side, new RoundStartRecommender.SideInput(iglMember.iglProfile(),
                    iglMember.attributes().leadership(), candidates, orderedPlayers, java.util.Optional.empty()));
```

Repeat the three `compileJava`/`compileTestJava` commands above until all three
modules compile with zero errors.

- [ ] **Step 3: Run the existing test suites to confirm the migration changed nothing observable**

Run: `./gradlew :engine:test :batch:test :viewer:test`
Expected: BUILD SUCCESSFUL, every pre-existing test in all three modules PASSES with
its original assertions unchanged.

- [ ] **Step 4: Add one integration test proving the threading is wired correctly**

Append this test method to `RoundStartRecommenderTest.java` (add whatever imports it
needs - `SiteCommitmentTendency`, `MapId` if not already present):

```java
    @Test
    void anOpponentTendencyPassedThroughSideInputReachesTheRecommendation() {
        MapId map = new MapId("arena_01");
        var midPush = new GameplanDefinition("mid-push", "rev-1", map, Side.CT,
                "Mid Push", java.util.Set.of(TacticArchetype.DEFAULT),
                java.util.List.of(
                        new GameplanSlot("", new ZoneId("A_SITE"), java.util.Optional.empty()),
                        new GameplanSlot("", new ZoneId("A_SITE"), java.util.Optional.empty()),
                        new GameplanSlot("", new ZoneId("A_SITE"), java.util.Optional.empty()),
                        new GameplanSlot("", new ZoneId("A_SITE"), java.util.Optional.empty()),
                        new GameplanSlot("", new ZoneId("A_SITE"), java.util.Optional.empty())));
        var tendency = new SiteCommitmentTendency(Side.T, map, 20, 0.95, 5);
        var input = new RoundStartRecommender.SideInput(IglProfile.NEUTRAL, 50,
                List.of(midPush), List.of(new PlayerId(6), new PlayerId(7), new PlayerId(8), new PlayerId(9), new PlayerId(10)),
                java.util.Optional.of(tendency));

        var result = RoundStartRecommender.recommend(java.util.Map.of(Side.CT, input), new Rng(1L));

        assertTrue(result.get(Side.CT).candidateScores().get(0).estimatedTacticalValue() > 0,
                "the tendency passed through SideInput must reach TeamPlanEvaluator.recommend and produce a real (nonzero) contribution");
    }
```

Adjust import statements/exact type references (`GameplanDefinition`, `GameplanSlot`,
`ZoneId`, `TacticArchetype`, `PlayerId`, `Rng`) to match whatever this test file
already imports - check the top of `RoundStartRecommenderTest.java` first and reuse
its existing import style rather than introducing a different one.

- [ ] **Step 5: Run the new test, then the full suites once more**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.igl.RoundStartRecommenderTest"`
Expected: BUILD SUCCESSFUL, all tests (6 migrated + 1 new = 7) PASS.

Run: `./gradlew :engine:test :batch:test :viewer:test`
Expected: BUILD SUCCESSFUL, all tests PASS.

- [ ] **Step 6: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/RoundStartRecommender.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/igl/RoundStartRecommenderTest.java \
        batch/src/main/java/io/github/unofficialret3/cssim/batch/Scenario.java \
        viewer/src/main/java/io/github/unofficialret3/cssim/viewer/LiveRound.java
git commit -m "$(cat <<'EOF'
Thread an optional opponent tendency through RoundStartRecommender

Third of four ordered sub-slices for Block I P9. SideInput gains an
Optional<SiteCommitmentTendency> field, passed straight through to
TeamPlanEvaluator.recommend. Scenario.toRoundSetup(Rng) and
LiveRound.computeRecommendations - the two existing production
callers - pass Optional.empty(), unchanged behavior, since neither
has real tendency data yet. Wiring a live tendency into a real
recommendation is P9d's job.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```
