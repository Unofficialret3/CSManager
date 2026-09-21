# Block I P9b: Tendency sequence harness — design

## 0. Scope

Second of four ordered sub-slices decomposing IGL-prework.md §11 (I9 — opponent
tendencies across rounds): P9a (complete, merged) → **P9b: the sequence harness that
produces real observations from played rounds** → P9c: wiring the learned estimate
into `TeamPlanEvaluator`'s recommendation scoring → P9d: a multi-round viewer session.

P9a proved the update math in isolation, fed synthetic `ZoneId` observations directly.
P9b's job is everything between "a round finished" and "here is a clean observation":
running several *dependent* rounds (fixed rosters/map for the whole run, tendency
memory carried forward round to round) against a fixed `Scenario`, deriving a real
per-round site-commitment observation from that round's own `EventStream`, and folding
it into a running `SiteCommitmentTendency`.

**Grounding that shaped this design** (researched before writing this spec):
- **Site commitment from real AI is statistical, not deterministic per round** — the
  only existing gameplan-wiring proof (`StandardRoundGameplanWiringTest`) verifies
  *average* zone presence across many seeds, not "this gameplan reliably produces a
  plant at this site." P9b therefore does not attempt to script a guaranteed site
  outcome; it only has to correctly observe and fold whatever really happened. Proving
  the *learning math* converges/recovers is P9a's job and already done — P9b's own
  tests prove *plumbing* (a real round → a real observation → a correctly-folded
  tendency), not the math a second time.
- **`BombPlanted(tickIndex, player, site: ZoneId)`** is the one unambiguous public fact
  revealing committed site. No `BombPlanted` event in a round's `EventStream` means no
  observation that round — matching P9a's existing "no-opportunity round, no call to
  `observe`" convention exactly; nothing new to invent here.
- **`Engine` has no Rng-injection seam** — every constructor builds its own `Rng` from
  a `long seed` internally, with no way to hand it a live `Rng` instance from a prior
  round. IGL-prework §11.3's "one session RNG, dependent rounds" is therefore
  implemented the same way `BatchRunner.sweep` already handles a run of related
  samples: one session `seed`, each round gets `seed + i`. The "dependent" part that
  actually matters — and the part `BatchRunner`'s independent `seed+i` sampling does
  *not* give you — is the **tendency carrying forward** round to round, not a shared
  `Rng` object. This reframing avoids inventing a new `Engine` constructor.
- **`Scenario`/`Roster` already carry everything needed** to find "us" (the side with
  a designated IGL) and that IGL's `adaptability()` — the exact same lookup P8d's
  `LiveRound.computeRecommendations`/`rosterFor` already established. No new input type.
- **`BatchRunner`'s shape is the precedent to match**: static entry point(s) on a
  `final` utility class, an immutable report record. `SequenceRunner` (this slice)
  follows the same shape, same `batch` package.

## 1. Package split

- **`engine.igl.SiteCommitmentObserver`** (new, engine-layer, pure): derives an
  observation from a finished round's `EventStream`. Zero `batch` dependency — this is
  decision-relevant extraction logic, and `engine` never depends on `batch` anyway.
- **`batch.SequenceRunner`** (new, batch-layer, orchestration only): drives N fresh
  rounds against one fixed `Scenario`, calling into `SiteCommitmentObserver` and
  `SiteCommitmentTracker` (both already `engine.igl`, both unmodified by this slice).
  Thin — it does no decision logic itself, exactly like `BatchRunner` doesn't.

## 2. `SiteCommitmentObserver`

```java
public final class SiteCommitmentObserver {
    private SiteCommitmentObserver() { }

    /**
     * Reads which site, if any, was committed to during a finished round - the one
     * unambiguous public fact available (roadmap I, §11.1): a round with no {@link
     * BombPlanted} event produced no observable commitment, and this returns empty
     * rather than guessing from partial information.
     *
     * @param events a finished round's event stream
     * @return the planted site, or empty if no plant occurred this round
     * @throws NullPointerException if events is null
     */
    public static Optional<ZoneId> deriveObservedSite(EventStream events) {
        for (Event event : events.events()) {
            if (event instanceof BombPlanted planted) {
                return Optional.of(planted.site());
            }
        }
        return Optional.empty();
    }
}
```

Fully unit-testable with hand-built `EventStream`s — no `Engine`/simulation needed.
(Exact `EventStream`/`Event` construction idiom to be confirmed against existing
engine tests during planning; this class only reads, never constructs, an
`EventStream`.)

## 3. `SequenceRunner`

```java
public final class SequenceRunner {
    private SequenceRunner() { }

    /** One round's contribution to a sequence: its own seed, what was observed (if
     *  anything), and the tendency immediately after folding that observation in
     *  (unchanged from the prior entry's tendency when this round had no observation). */
    public record RoundOutcome(int roundIndex, long seed, Optional<ZoneId> observedSite,
            SiteCommitmentTendency tendencyAfter) { }

    /** A full sequence run's result. {@code finalTendency} is always {@code
     *  rounds.getLast().tendencyAfter()} - kept as its own field purely for caller
     *  convenience (matches {@code BatchReport}'s own multiple-derived-views shape). */
    public record SequenceReport(List<RoundOutcome> rounds, SiteCommitmentTendency finalTendency) { }

    /**
     * Runs {@code roundCount} fresh, dependent rounds against one fixed scenario
     * (roadmap I, §11.3): fixed rosters/map for the whole run, fresh round state each
     * round, tendency memory carried forward. Round indices for {@link
     * SiteCommitmentTracker#observe} continue from {@code
     * startingTendency.lastUpdatedRound() + 1} (0 for a fresh {@link
     * SiteCommitmentTendency#initial}), so resuming a sequence with a different
     * observed pattern - the mechanism this slice's own "recovers from a change" test
     * uses - never trips {@code observe}'s strictly-increasing validation.
     *
     * @param scenario         fixed rosters/map/weapon/weights for every round in this
     *                         run; the side opposite {@code startingTendency.observedSide()}
     *                         must have a non-blank designated IGL (its {@code
     *                         IglProfile#adaptability()} drives every fold)
     * @param startingTendency the tendency to continue from - {@link
     *                         SiteCommitmentTendency#initial} for a fresh sequence, or
     *                         a prior run's {@code finalTendency} to resume one
     * @param roundCount       how many rounds to run, at least 1
     * @param seed             this run's own seed; round {@code i} (0-based within
     *                         this call) uses {@code seed + i}, matching {@code
     *                         BatchRunner}'s established per-sample derivation
     * @return one report entry per round, in order, plus the resulting tendency
     * @throws NullPointerException     if {@code scenario} or {@code startingTendency}
     *                                  is null
     * @throws IllegalArgumentException if {@code roundCount} is less than 1, if the
     *                                  side opposite {@code startingTendency.observedSide()}
     *                                  has no designated IGL, or if {@code scenario.map().mapId()}
     *                                  does not equal {@code startingTendency.map()}
     */
    public static SequenceReport run(Scenario scenario, SiteCommitmentTendency startingTendency,
            int roundCount, long seed) {
        // resolve observingSide = the Side opposite startingTendency.observedSide();
        // look up that side's roster (scenario.a()/b() by aSide()), require a non-blank
        // iglName, resolve the IGL member's IglProfile.adaptability();
        // loop i in [0, roundCount): construct a fresh RoundSetup/Engine from scenario
        // with seed+i, resolve MatchStart/RoundStart via bare Acknowledge (this slice
        // does not use P8b's GameplanChoice barrier - that's the viewer's decision
        // surface, not a batch harness's), run to completion, derive the observation,
        // fold it into the running tendency if present, record a RoundOutcome, continue
    }
}
```

## 4. What this slice explicitly does not do

- Does not attempt to guarantee or script which site a round's AI actually commits to
  — see the grounding note above. Its own tests prove the observe→fold *pipeline* is
  correct, reusing P9a's already-proven convergence/recovery math via a decoupled
  synthetic-observation-sequence test (§5.2 below), not by trying to force real AI
  into a specific pattern.
- Does not touch `TeamPlanEvaluator`/`estimatedTacticalValue` (P9c).
- Does not touch the viewer (P9d).
- Does not add a `GameplanChoice`/decision-barrier path to the rounds it runs — P8b's
  barrier is a human-decision surface; a batch sequence harness resolves both sides
  with a bare `Acknowledge`, exactly like `LiveRound`'s own auto-resume path does when
  nothing needs deciding.
- Does not persist a `SequenceReport`/tendency to disk. IGL-prework §11.2 is explicit
  that cross-match persistence "belongs to a later scouting design, not an implicit
  static cache" — this stays in-memory, one JVM call's return value.

## 5. Testing plan

### 5.1 `SiteCommitmentObserver` (pure, no simulation)
- An `EventStream` containing a `BombPlanted(tick, player, A_SITE)` → returns
  `Optional.of(A_SITE)`.
- An `EventStream` with no `BombPlanted` at all → returns `Optional.empty()`.
- An `EventStream` with other event types mixed in (ticks, damage, kills) but no
  plant → still empty (proves it's not accidentally matching on anything else).

### 5.2 The observe→fold pipeline, decoupled from real rounds
A sequence of hand-built `EventStream`s (some with `BombPlanted` at a chosen site,
some without) run through `SiteCommitmentObserver.deriveObservedSite` then
`SiteCommitmentTracker.observe` in a loop — proving the *derivation step* (which P9a
never tested, since P9a took a `ZoneId` directly) composes correctly with the
*update step* (which P9a already proved converges/recovers), without needing a real
`Engine` or fighting AI nondeterminism. This is the test that actually proves "learns
observable patterns, recovers from changes" for the full derive-then-fold path this
slice adds.

### 5.3 `SequenceRunner.run`, real rounds, plumbing invariants only
- A small real sequence (e.g. 3-5 rounds) against the bundled `arena_01` scenario with
  a real designated IGL on one side: runs without throwing; returns exactly
  `roundCount` `RoundOutcome` entries in round order; each entry's `tendencyAfter`
  equals the previous entry's `tendencyAfter` when `observedSite` is empty, and is the
  {@code SiteCommitmentTracker.observe} result when it's present (recomputed
  independently in the test, not just trusted); `finalTendency` equals the last
  entry's `tendencyAfter`.
- Resuming: two `run` calls back to back, second one seeded with the first's
  `finalTendency` — the second run's first `RoundOutcome`'s `roundIndex` sequencing
  never throws (proves the `lastUpdatedRound() + 1` continuation is wired correctly
  end to end, not just unit-tested against `SiteCommitmentTracker` directly as P9a
  already did).
- Validation: `roundCount < 1` rejected; the side opposite `startingTendency.observedSide()`
  having a blank `iglName` rejected; a `scenario.map().mapId()` mismatched against
  `startingTendency.map()` rejected.

## 6. Self-review

- **Placeholder scan**: `SequenceRunner.run`'s body is left as an outline (not literal
  code) because it composes several already-existing, already-proven pieces
  (`Scenario.toRoundSetup()`, `Engine`, `DummyController`/`Acknowledge`,
  `SiteCommitmentObserver`, `SiteCommitmentTracker`) in a way the implementation plan
  will spell out precisely — this mirrors how P8d's spec described `LiveRound`'s
  prepare/resume split in prose before the plan gave exact code, not an unresolved gap.
- **Internal consistency**: `RoundOutcome.roundIndex`/`seed` match `run`'s own
  per-round loop variables exactly as described; `SequenceReport.finalTendency`'s
  claimed equivalence to `rounds.getLast().tendencyAfter()` is asserted directly in
  §5.3's test plan, not just claimed in prose.
- **Scope check**: two new files (`engine.igl.SiteCommitmentObserver`,
  `batch.SequenceRunner`), no existing file touched. `SiteCommitmentTendency`/
  `SiteCommitmentTracker` (P9a) are consumed, not modified — the two `public` `A_SITE`/
  `B_SITE` constants P9a's own final-review fix wave exposed are exactly what
  `SiteCommitmentObserver` would otherwise have had to re-mint a third time.
- **Ambiguity check**: "the side opposite `startingTendency.observedSide()`" is stated
  precisely as the mechanism for finding "us" — this project only ever has two sides,
  so there's no ambiguity in "opposite," and it avoids a redundant `observingSide`
  parameter that could disagree with `startingTendency` itself.
