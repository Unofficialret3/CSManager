# Block I P9a: Site-commitment tendency model — design

## 0. Scope

First of four ordered sub-slices decomposing IGL-prework.md §11 (I9 — opponent
tendencies across rounds): **P9a: the tendency model itself** → P9b: the sequence
harness that produces real observations from played rounds → P9c: wiring the learned
estimate into `TeamPlanEvaluator`'s recommendation scoring → P9d: a multi-round viewer
session.

This slice is deliberately narrow and has no dependency on round simulation at all: a
small immutable data type plus a pure update function, fully specified and tested
against the endpoint/recovery/sparse-observation behaviors IGL-prework.md §11.2
requires explicitly. Later slices supply the real observations (P9b) and consume the
estimate (P9c/P9d) — this slice only has to prove the *math* is right.

**Decided with the user before this spec was written**:
- **Observation unit**: bombsite commitment (which site — A or B — the opponent side
  committed to in an observed round), not early-round zone-presence. Simpler
  denominator (every round that reaches a resolved commitment gives one clean binary
  observation) than a zone-presence rate.
- **Update model**: a single exponential update,
  `estimate ← estimate + adaptability × (observedOutcome − estimate)`, computed only on
  rounds with an actual observation. This satisfies every endpoint §11.2 requires in one
  formula: adaptability = 0 → the read never moves from its prior; adaptability = 1 → it
  fully tracks the latest observation; intermediate values recover from a real change
  faster the higher adaptability is, without needing a second mechanism.
- **Slice boundaries**: this slice (P9a) is pure engine-layer model math only; deriving
  a real observation from a played round (P9b), consuming the estimate in
  `estimatedTacticalValue` (P9c), and viewer multi-round session wiring (P9d) are all
  separate, later slices — approved by the user as an ordered decomposition, mirroring
  how P8 was split.

## 1. The type

New file, `engine.igl` package (alongside `IglProfile`/`TeamPlanEvaluator`/
`CandidateScore` — this is squarely part of the same recommendation-input domain, not
a new subsystem boundary):

```java
public record SiteCommitmentTendency(Side observedSide, MapId map, int opportunities,
        double aSiteEstimate, int lastUpdatedRound) {
```

- `observedSide`: the side this tendency describes — always the *opponent's* side from
  the observing IGL's perspective, never the observing IGL's own side. (This slice
  doesn't enforce "opponent" as a semantic — that's a P9b concern, since only the
  harness knows which side is "us" vs "them". This type just stores whichever `Side` its
  caller gives it.)
- `map`: a tendency is scoped to one map; nothing here says anything about a different
  map. Matches §11.2's "Separate memories by opponent identity, map and opponent side."
- `opportunities`: how many observed rounds have contributed evidence, capped at a
  fixed constant `EVIDENCE_WINDOW = 20` (roughly one half's worth of rounds — long
  enough to have a supported opinion, short enough that a real change is still
  recoverable; this is a chosen constant, not derived from anything in the doc, and
  gets a comment saying so). `opportunities` is a *reporting/confidence* signal only —
  it does not gate or scale the update formula itself, which already self-limits via
  the adaptability coefficient. Fixed across every tendency regardless of that
  tendency's own adaptability, so two players' learning speed stays comparable — this
  is the direct implementation of §11.2's "keep window size fixed across profile
  comparisons."
- `aSiteEstimate`: current belief that this side commits to A_SITE, in `[0, 1]`.
  `bSiteEstimate` is implicitly `1 - aSiteEstimate` — exactly one site is committed to
  per observed round, so this is not independently tracked (two independent estimates
  could sum to something other than 1, which would be meaningless).
- `lastUpdatedRound`: the round index this tendency last received an observation, or
  `-1` if it has never been updated (a fresh tendency has had zero opportunities and
  no meaningful "last round").

Validation (record compact constructor): `observedSide`/`map` non-null;
`opportunities` in `[0, EVIDENCE_WINDOW]`; `aSiteEstimate` finite and in `[0, 1]`;
`lastUpdatedRound` is `-1` or non-negative.

```java
public static SiteCommitmentTendency initial(Side observedSide, MapId map) {
    return new SiteCommitmentTendency(observedSide, map, 0, NEUTRAL_PRIOR, -1);
}
```

`NEUTRAL_PRIOR = 0.5` — an unobserved tendency assumes no site lean, matching
`IglProfile.NEUTRAL`'s own "no information, no opinion" convention.

## 2. The updater

A separate stateless class, not a method on the record — mirrors this codebase's
existing convention exactly: `EnemyBelief` is dumb immutable data, and
`BeliefState.decayedConfidence(belief, tick, gameSense)` is a static method elsewhere
that computes derived behavior from it. Same split here:

```java
public final class SiteCommitmentTracker {
    private SiteCommitmentTracker() { }

    /**
     * Folds one observed round's site commitment into a tendency (roadmap I, P9/§11.2).
     *
     * @param current       the tendency before this round's observation
     * @param committedSite the site the opponent committed to this round — must be
     *                      {@code A_SITE} or {@code B_SITE}
     * @param adaptability  this IGL's {@link IglProfile#adaptability()}, {@code [0, 1]}
     * @param roundIndex    the round this observation came from; must be greater than
     *                      {@code current.lastUpdatedRound()}
     * @return an updated tendency; {@code current} is unchanged
     * @throws NullPointerException     if {@code current} or {@code committedSite} is null
     * @throws IllegalArgumentException if {@code committedSite} is neither A_SITE nor
     *                                  B_SITE, if {@code adaptability} is outside
     *                                  {@code [0, 1]}, or if {@code roundIndex} does not
     *                                  strictly increase
     */
    public static SiteCommitmentTendency observe(SiteCommitmentTendency current,
            ZoneId committedSite, double adaptability, int roundIndex) {
        // validate, compute observedOutcome (1.0 for A_SITE, 0.0 for B_SITE),
        // updated = current.aSiteEstimate() + adaptability * (observedOutcome - current.aSiteEstimate()),
        // newOpportunities = Math.min(current.opportunities() + 1, EVIDENCE_WINDOW),
        // return new SiteCommitmentTendency(current.observedSide(), current.map(), newOpportunities, updated, roundIndex);
    }
}
```

A round with **no** observation is simply never passed to `observe` — the caller (a
later slice) decides whether a round produced an observation at all; this class only
ever sees clean, real ones. This directly implements §11.2's "in a no-opportunity round,
add no negative evidence": there is no code path here that could add one, by
construction.

## 3. What this slice explicitly does not do

- Does not derive an observation from a real round's events/beliefs (P9b).
- Does not consume `aSiteEstimate` anywhere (P9c wires it into
  `TeamPlanEvaluator`'s `estimatedTacticalValue`, currently hardcoded `0.0`).
- Does not manage a collection of tendencies keyed by side/map across a sequence, or
  handle "reset for a new opponent" (P9b — that's session lifecycle, not model math).
- Does not touch "quality" (attribute-scaled interpretation confidence) — that affects
  how noisy/confident an *observation* is before it reaches this updater, which is a
  P9b concern once real round data exists to be noisy about.

## 4. Testing plan

All headless, `engine` module, no round simulation needed:
1. `initial` returns `NEUTRAL_PRIOR`/0 opportunities/-1 last round.
2. At `adaptability = 0.0`, repeated `observe` calls never change `aSiteEstimate` from
   whatever it started at (regardless of observed site), but do advance `opportunities`
   and `lastUpdatedRound`.
3. At `adaptability = 1.0`, one `observe(B_SITE)` call from a fresh tendency jumps
   `aSiteEstimate` straight to `0.0` (or `1.0` for `A_SITE`) — no partial tracking.
4. **Recovery after a real change**: starting fully converged on A_SITE (many A_SITE
   observations), feed a run of B_SITE observations; assert a higher-adaptability
   tendency's `aSiteEstimate` crosses `0.5` (flips its lean) in fewer observations than
   a lower-adaptability tendency fed the identical observation sequence.
5. **Sparse observations**: interleaving calls to `observe` with large `roundIndex`
   gaps (simulating rounds with no opportunity in between, which are simply never
   passed in) produces the same result as the same observations with no gaps — gaps
   between observed rounds carry no information by construction, only observed rounds
   do.
6. `opportunities` caps at `EVIDENCE_WINDOW` and never exceeds it no matter how many
   observations are folded in.
7. Validation: rejects a non-site `ZoneId`, an out-of-range `adaptability`, and a
   `roundIndex` that doesn't strictly increase (with a table test covering equal-to and
   less-than the current `lastUpdatedRound`).

## 5. Self-review

- **Placeholder scan**: none — the updater's method body above is described precisely
  enough for the plan to write real code from it directly (exact formula, exact field
  names, exact validation rules).
- **Internal consistency**: `SiteCommitmentTracker.observe`'s five parameters exactly
  match `SiteCommitmentTendency`'s five record components plus the two new update
  inputs (`committedSite`, `adaptability`) — no naming drift between the record and its
  updater.
- **Scope check**: one new record, one new stateless updater class, both in
  `engine.igl`. No existing file touched. Genuinely additive, zero risk to anything
  already merged.
- **Ambiguity check**: "must strictly increase" for `roundIndex` is stated precisely
  (not just "must be valid") specifically because a later slice's sequence harness will
  call this once per round in round order — this constructor-level check catches a
  caller bug (double-observing a round, or observing out of order) immediately rather
  than silently producing a wrong estimate.
