# Block I P9a: Site-Commitment Tendency Model Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add `SiteCommitmentTendency` (immutable data) and `SiteCommitmentTracker`
(stateless updater) to `engine.igl`, implementing the exponential update rule
IGL-prework.md §11.2 requires for opponent bombsite-commitment tendencies, with full
test coverage of the required endpoint/recovery/sparse-observation behaviors.

**Architecture:** Two new files, no existing file touched. `SiteCommitmentTendency` is
dumb immutable data (mirrors `EnemyBelief`); `SiteCommitmentTracker.observe` is a
stateless updater (mirrors `BeliefState.decayedConfidence`) that folds one observed
round's site commitment into a tendency via `estimate += adaptability * (observed -
estimate)`.

**Tech Stack:** Java 21, JUnit 5.

**Spec:** `docs/superpowers/specs/2026-09-21-block-i-p9a-site-commitment-tendency-design.md`

## Global Constraints

- No `HashMap`/`HashSet` in decision-relevant code (not directly relevant to this
  slice's two files, since neither holds a collection, but any test fixtures must
  follow the same rule if they do).
- Every public class, method, and record component gets a Javadoc comment: what it
  does, `@param` for every parameter, `@return` for non-void methods, `@throws` for
  every exception a caller could reasonably hit.
- `EVIDENCE_WINDOW = 20` and `NEUTRAL_PRIOR = 0.5` are this slice's own chosen
  constants (not derived from the spec document) — both need a one-line comment saying
  so, exactly as the spec states.

---

### Task 1: `SiteCommitmentTendency` + `SiteCommitmentTracker`

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/SiteCommitmentTendency.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/SiteCommitmentTracker.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/igl/SiteCommitmentTrackerTest.java`

**Interfaces:**
- Consumes: `io.github.unofficialret3.cssim.engine.core.Side` (enum, existing),
  `io.github.unofficialret3.cssim.engine.map.MapId` (record, existing, single
  `String value` component), `io.github.unofficialret3.cssim.engine.map.ZoneId`
  (record, existing, single `String value` component). This project's established
  convention (enforced by `batch.Scenario`'s own constructor) is that every map has
  exactly two site zones named literally `"A_SITE"` and `"B_SITE"` — this slice hard-codes
  those two `ZoneId` values as the only valid `committedSite` inputs.
- Produces: `SiteCommitmentTendency(Side observedSide, MapId map, int opportunities,
  double aSiteEstimate, int lastUpdatedRound)`, `SiteCommitmentTendency.initial(Side,
  MapId): SiteCommitmentTendency`, `SiteCommitmentTracker.observe(SiteCommitmentTendency,
  ZoneId, double adaptability, int roundIndex): SiteCommitmentTendency` — all three
  consumed by a later slice (P9b), not by anything in this plan.

- [ ] **Step 1: Write `SiteCommitmentTendency.java`**

```java
package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.MapId;

import java.util.Objects;

/**
 * One opponent side's observed bombsite-commitment tendency on one map (roadmap I,
 * P9/§11): a running estimate of how likely that side is to commit to A_SITE versus
 * B_SITE, learned from observed rounds. Immutable; {@link SiteCommitmentTracker#observe}
 * returns an updated copy rather than mutating in place, matching {@code
 * EnemyBelief}'s replace-not-mutate convention.
 *
 * @param observedSide     the side this tendency describes - always the opponent's
 *                         side from the observing IGL's perspective; this type itself
 *                         does not enforce that, it simply stores whichever side its
 *                         caller supplies
 * @param map              the map this tendency is scoped to; a tendency on one map
 *                         says nothing about another
 * @param opportunities    how many observed rounds have contributed evidence, capped
 *                         at {@link #EVIDENCE_WINDOW} - a reporting/confidence signal
 *                         only, it does not gate or scale the update formula itself
 * @param aSiteEstimate    current belief that this side commits to A_SITE, {@code [0,
 *                         1]}; the B_SITE estimate is implicitly {@code 1 -
 *                         aSiteEstimate}, since exactly one site is committed to per
 *                         observed round
 * @param lastUpdatedRound the round index this tendency last received an observation,
 *                         or {@code -1} if it has never been updated
 */
public record SiteCommitmentTendency(Side observedSide, MapId map, int opportunities,
        double aSiteEstimate, int lastUpdatedRound) {

    /** How many observed rounds a tendency's {@link #opportunities} can report at
     *  most - a chosen constant (not derived from the roadmap document), fixed across
     *  every tendency regardless of that tendency's own adaptability so two players'
     *  learning speed stays comparable (roadmap I, §11.2's "keep window size fixed
     *  across profile comparisons"). Roughly one half's worth of rounds: long enough
     *  to support an opinion, short enough that a real change stays recoverable. */
    public static final int EVIDENCE_WINDOW = 20;

    /** An unobserved tendency assumes no site lean - a chosen constant, matching
     *  {@code IglProfile#NEUTRAL}'s own "no information, no opinion" convention. */
    public static final double NEUTRAL_PRIOR = 0.5;

    /**
     * Validates and defensively copies a tendency.
     *
     * @throws NullPointerException     if {@code observedSide} or {@code map} is null
     * @throws IllegalArgumentException if {@code opportunities} is outside {@code [0,
     *                                  EVIDENCE_WINDOW]}, if {@code aSiteEstimate} is
     *                                  non-finite or outside {@code [0, 1]}, or if
     *                                  {@code lastUpdatedRound} is less than {@code -1}
     */
    public SiteCommitmentTendency {
        Objects.requireNonNull(observedSide, "observedSide");
        Objects.requireNonNull(map, "map");
        if (opportunities < 0 || opportunities > EVIDENCE_WINDOW) {
            throw new IllegalArgumentException(
                    "opportunities must be in [0, " + EVIDENCE_WINDOW + "], was " + opportunities);
        }
        if (!Double.isFinite(aSiteEstimate) || aSiteEstimate < 0 || aSiteEstimate > 1) {
            throw new IllegalArgumentException("aSiteEstimate must be in [0, 1], was " + aSiteEstimate);
        }
        if (lastUpdatedRound < -1) {
            throw new IllegalArgumentException("lastUpdatedRound must be -1 or nonnegative, was " + lastUpdatedRound);
        }
    }

    /**
     * Creates a fresh, unobserved tendency.
     *
     * @param observedSide the side this tendency will describe
     * @param map          the map this tendency is scoped to
     * @return a tendency with zero opportunities, {@link #NEUTRAL_PRIOR}, and no last
     *         updated round
     * @throws NullPointerException if either argument is null
     */
    public static SiteCommitmentTendency initial(Side observedSide, MapId map) {
        return new SiteCommitmentTendency(observedSide, map, 0, NEUTRAL_PRIOR, -1);
    }
}
```

- [ ] **Step 2: Write `SiteCommitmentTracker.java`**

```java
package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.Objects;

/**
 * Folds observed rounds into a {@link SiteCommitmentTendency} (roadmap I, P9/§11.2).
 * Stateless: mirrors {@code BeliefState}'s split between dumb data ({@code
 * EnemyBelief}) and the static computation that derives behavior from it.
 */
public final class SiteCommitmentTracker {

    private static final ZoneId A_SITE = new ZoneId("A_SITE");
    private static final ZoneId B_SITE = new ZoneId("B_SITE");

    private SiteCommitmentTracker() {
    }

    /**
     * Folds one observed round's site commitment into a tendency. A round with no
     * observation is simply never passed here - the caller decides whether a round
     * produced an observation at all; this method only ever sees clean, real ones,
     * which is how roadmap I §11.2's "in a no-opportunity round, add no negative
     * evidence" is implemented: there is no code path here that could add one.
     *
     * @param current       the tendency before this round's observation
     * @param committedSite the site the opponent committed to this round - must be
     *                      A_SITE or B_SITE
     * @param adaptability  this IGL's {@link IglProfile#adaptability()}, {@code [0, 1]}
     * @param roundIndex    the round this observation came from; must be strictly
     *                      greater than {@code current.lastUpdatedRound()}
     * @return an updated tendency; {@code current} is unchanged
     * @throws NullPointerException     if {@code current} or {@code committedSite} is null
     * @throws IllegalArgumentException if {@code committedSite} is neither A_SITE nor
     *                                  B_SITE, if {@code adaptability} is outside
     *                                  {@code [0, 1]}, or if {@code roundIndex} does not
     *                                  strictly exceed {@code current.lastUpdatedRound()}
     */
    public static SiteCommitmentTendency observe(SiteCommitmentTendency current,
            ZoneId committedSite, double adaptability, int roundIndex) {
        Objects.requireNonNull(current, "current");
        Objects.requireNonNull(committedSite, "committedSite");
        if (!committedSite.equals(A_SITE) && !committedSite.equals(B_SITE)) {
            throw new IllegalArgumentException("committedSite must be A_SITE or B_SITE, was " + committedSite);
        }
        if (!Double.isFinite(adaptability) || adaptability < 0 || adaptability > 1) {
            throw new IllegalArgumentException("adaptability must be in [0, 1], was " + adaptability);
        }
        if (roundIndex <= current.lastUpdatedRound()) {
            throw new IllegalArgumentException("roundIndex must strictly exceed lastUpdatedRound ("
                    + current.lastUpdatedRound() + "), was " + roundIndex);
        }
        double observedOutcome = committedSite.equals(A_SITE) ? 1.0 : 0.0;
        double updatedEstimate = current.aSiteEstimate() + adaptability * (observedOutcome - current.aSiteEstimate());
        int updatedOpportunities = Math.min(current.opportunities() + 1, SiteCommitmentTendency.EVIDENCE_WINDOW);
        return new SiteCommitmentTendency(current.observedSide(), current.map(), updatedOpportunities,
                updatedEstimate, roundIndex);
    }
}
```

- [ ] **Step 3: Run the existing engine test suite to confirm nothing broke**

Run: `./gradlew :engine:compileJava`
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Write `SiteCommitmentTrackerTest.java`**

```java
package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SiteCommitmentTrackerTest {

    private static final MapId MAP = new MapId("arena_01");
    private static final ZoneId A_SITE = new ZoneId("A_SITE");
    private static final ZoneId B_SITE = new ZoneId("B_SITE");

    @Test
    void initialTendencyStartsAtNeutralPriorWithNoHistory() {
        var tendency = SiteCommitmentTendency.initial(Side.T, MAP);

        assertEquals(Side.T, tendency.observedSide());
        assertEquals(MAP, tendency.map());
        assertEquals(0, tendency.opportunities());
        assertEquals(SiteCommitmentTendency.NEUTRAL_PRIOR, tendency.aSiteEstimate());
        assertEquals(-1, tendency.lastUpdatedRound());
    }

    @Test
    void zeroAdaptabilityNeverMovesTheEstimateButStillAdvancesHistory() {
        var tendency = SiteCommitmentTendency.initial(Side.T, MAP);

        var afterA = SiteCommitmentTracker.observe(tendency, A_SITE, 0.0, 0);
        assertEquals(SiteCommitmentTendency.NEUTRAL_PRIOR, afterA.aSiteEstimate());
        assertEquals(1, afterA.opportunities());
        assertEquals(0, afterA.lastUpdatedRound());

        var afterB = SiteCommitmentTracker.observe(afterA, B_SITE, 0.0, 1);
        assertEquals(SiteCommitmentTendency.NEUTRAL_PRIOR, afterB.aSiteEstimate());
        assertEquals(2, afterB.opportunities());
        assertEquals(1, afterB.lastUpdatedRound());
    }

    @Test
    void fullAdaptabilityJumpsStraightToTheLatestObservation() {
        var tendency = SiteCommitmentTendency.initial(Side.T, MAP);

        var afterB = SiteCommitmentTracker.observe(tendency, B_SITE, 1.0, 0);
        assertEquals(0.0, afterB.aSiteEstimate());

        var afterA = SiteCommitmentTracker.observe(afterB, A_SITE, 1.0, 1);
        assertEquals(1.0, afterA.aSiteEstimate());
    }

    @Test
    void higherAdaptabilityRecoversFasterAfterARealChange() {
        var low = SiteCommitmentTendency.initial(Side.T, MAP);
        var high = SiteCommitmentTendency.initial(Side.T, MAP);
        int round = 0;
        // Converge both fully onto A_SITE first.
        for (int i = 0; i < 10; i++) {
            low = SiteCommitmentTracker.observe(low, A_SITE, 0.3, round);
            high = SiteCommitmentTracker.observe(high, A_SITE, 0.9, round);
            round++;
        }
        assertTrue(low.aSiteEstimate() > 0.5);
        assertTrue(high.aSiteEstimate() > 0.5);

        // Now the opponent genuinely switches to B_SITE every round.
        int lowFlipRound = -1;
        int highFlipRound = -1;
        for (int i = 0; i < 20; i++) {
            low = SiteCommitmentTracker.observe(low, B_SITE, 0.3, round);
            high = SiteCommitmentTracker.observe(high, B_SITE, 0.9, round);
            if (lowFlipRound < 0 && low.aSiteEstimate() < 0.5) lowFlipRound = i;
            if (highFlipRound < 0 && high.aSiteEstimate() < 0.5) highFlipRound = i;
            round++;
        }

        assertTrue(highFlipRound >= 0, "high-adaptability tendency must recover within the window");
        assertTrue(lowFlipRound < 0 || highFlipRound < lowFlipRound,
                "higher adaptability must flip its lean no slower than lower adaptability");
    }

    @Test
    void gapsBetweenObservedRoundsCarryNoInformation() {
        var tendency = SiteCommitmentTendency.initial(Side.T, MAP);

        var noGap = SiteCommitmentTracker.observe(
                SiteCommitmentTracker.observe(tendency, A_SITE, 0.4, 0), B_SITE, 0.4, 1);
        var withGap = SiteCommitmentTracker.observe(
                SiteCommitmentTracker.observe(tendency, A_SITE, 0.4, 0), B_SITE, 0.4, 50);

        assertEquals(noGap.aSiteEstimate(), withGap.aSiteEstimate(), 1e-12);
        assertEquals(noGap.opportunities(), withGap.opportunities());
    }

    @Test
    void opportunitiesCapsAtTheEvidenceWindow() {
        var tendency = SiteCommitmentTendency.initial(Side.T, MAP);
        for (int round = 0; round < SiteCommitmentTendency.EVIDENCE_WINDOW + 10; round++) {
            tendency = SiteCommitmentTracker.observe(tendency, A_SITE, 0.5, round);
        }

        assertEquals(SiteCommitmentTendency.EVIDENCE_WINDOW, tendency.opportunities());
    }

    @Test
    void rejectsANonSiteZone() {
        var tendency = SiteCommitmentTendency.initial(Side.T, MAP);
        assertThrows(IllegalArgumentException.class,
                () -> SiteCommitmentTracker.observe(tendency, new ZoneId("MID"), 0.5, 0));
    }

    @Test
    void rejectsOutOfRangeAdaptability() {
        var tendency = SiteCommitmentTendency.initial(Side.T, MAP);
        assertThrows(IllegalArgumentException.class,
                () -> SiteCommitmentTracker.observe(tendency, A_SITE, -0.1, 0));
        assertThrows(IllegalArgumentException.class,
                () -> SiteCommitmentTracker.observe(tendency, A_SITE, 1.1, 0));
    }

    @Test
    void rejectsARoundIndexThatDoesNotStrictlyIncrease() {
        var tendency = SiteCommitmentTracker.observe(SiteCommitmentTendency.initial(Side.T, MAP), A_SITE, 0.5, 5);

        assertThrows(IllegalArgumentException.class,
                () -> SiteCommitmentTracker.observe(tendency, A_SITE, 0.5, 5), "equal to lastUpdatedRound");
        assertThrows(IllegalArgumentException.class,
                () -> SiteCommitmentTracker.observe(tendency, A_SITE, 0.5, 3), "less than lastUpdatedRound");
    }

    @Test
    void rejectsInvalidTendencyConstruction() {
        assertThrows(IllegalArgumentException.class, () -> new SiteCommitmentTendency(Side.T, MAP, -1, 0.5, -1));
        assertThrows(IllegalArgumentException.class,
                () -> new SiteCommitmentTendency(Side.T, MAP, SiteCommitmentTendency.EVIDENCE_WINDOW + 1, 0.5, -1));
        assertThrows(IllegalArgumentException.class, () -> new SiteCommitmentTendency(Side.T, MAP, 0, -0.1, -1));
        assertThrows(IllegalArgumentException.class, () -> new SiteCommitmentTendency(Side.T, MAP, 0, 1.1, -1));
        assertThrows(IllegalArgumentException.class, () -> new SiteCommitmentTendency(Side.T, MAP, 0, 0.5, -2));
    }
}
```

- [ ] **Step 5: Run the new test class**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTrackerTest"`
Expected: BUILD SUCCESSFUL, all tests PASS.

- [ ] **Step 6: Run the full engine test suite**

Run: `./gradlew :engine:test`
Expected: BUILD SUCCESSFUL, all tests PASS (this slice adds two new files and touches
nothing existing, so no pre-existing test should be affected).

- [ ] **Step 7: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/SiteCommitmentTendency.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/SiteCommitmentTracker.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/igl/SiteCommitmentTrackerTest.java
git commit -m "$(cat <<'EOF'
Add SiteCommitmentTendency model and its exponential updater

First of four ordered sub-slices for Block I P9 (I9 - opponent
tendencies across rounds, roadmap IGL-prework.md §11). Pure
engine-layer model: an immutable tendency record plus a stateless
tracker implementing estimate += adaptability * (observed -
estimate), satisfying §11.2's required endpoint behaviors (fixed at
adaptability=0, fully tracking at adaptability=1, faster recovery
at higher adaptability) in one formula. No dependency on round
simulation - a later slice supplies real observations from played
rounds.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```
