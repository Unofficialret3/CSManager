# Block I P9c: Wiring tendency into recommendation scoring — design

## 0. Scope

Third of four ordered sub-slices decomposing IGL-prework.md §11 (I9 — opponent
tendencies across rounds): P9a (tendency model, complete) → P9b (sequence harness,
complete) → **P9c: consume the learned estimate in recommendation scoring** → P9d: a
multi-round viewer session.

`TeamPlanEvaluator.recommend` has carried a hardcoded `estimatedTacticalValue = 0.0`
since Block I's P5, with `CandidateScore`'s own Javadoc explicitly documenting it as
"a pre-I9 prior... `0.0` until Block I's P9 supplies real evidence." This slice
supplies it.

**A structural fact settled with the user before writing this spec, not a design
choice**: P9b's final review established that `RoundState.startPlant` hard-requires a
`Side.T` planter, so `SiteCommitmentTendency.observedSide()` can only ever be
`Side.T`. A tendency therefore can only ever be useful to a **CT-side** IGL scoring
CT candidate plans (predicting where the T opponent attacks, to weight defensive
plans that anchor the right site) — there is no corresponding "opponent's defensive
tendency" a T-side IGL could consume in this model. `TeamPlanEvaluator.recommend`
enforces this as a validation rule (§2 below), not a silent no-op, so a caller
mistake is caught immediately rather than producing a quietly-wrong score.

**Scope boundary, also settled with the user**: this slice only touches
`TeamPlanEvaluator`, `RoundStartRecommender`, and the two existing callers of the
signatures it changes (`Scenario.toRoundSetup(Rng)`, `LiveRound.computeRecommendations`)
— both of which get a trivial `Optional.empty()` to keep compiling, since neither has
real tendency data yet (no session tracks one until P9d exists). Wiring a *live*
tendency into a real recommendation is P9d's job, matching how P8a shipped
`GameplanCatalog` with zero production callers before P8d wired it up.

## 1. The scoring formula

For a candidate `GameplanDefinition`, given a present `opponentTendency`:

```
signedLean      = 2 * tendency.aSiteEstimate() - 1          // [-1, 1]; + means opponent leans A_SITE
support         = min(1.0, tendency.opportunities() / SiteCommitmentTendency.EVIDENCE_WINDOW)  // [0, 1] confidence scaling
candidateLean   = (aSiteSlotCount - bSiteSlotCount) / (aSiteSlotCount + bSiteSlotCount)         // [-1, 1]; + means this plan anchors A_SITE; 0.0 if the plan has no site-targeting slots at all
estimatedTacticalValue = signedLean * candidateLean * support
```

`candidateLean` counts a candidate's slots whose `zoneObjective()` equals
`SiteCommitmentTracker.A_SITE`/`B_SITE` exactly (reusing those two `public` constants
directly, rather than re-minting the string literals a third time — the same
duplication P9a's own final review already flagged and fixed once). Slots targeting
neither (e.g. `MID`) are excluded from both the numerator and denominator.

Result range is `[-1, 1]`, the same order of magnitude as `styleAffinity` (max `1.0`
for a single top-ranked tag) and the noise term's `NOISE_MAGNITUDE = 1.0` — chosen to
stay comparable to the other terms already summed into `totalScore`, not independently
calibrated (matching every other constant in this file's own documented "pending
Block D6/G3 calibration" disclaimer).

Worked example: opponent tendency `aSiteEstimate = 0.9` (strong A lean), `opportunities
= 15` (window 20, so `support = 0.75`), candidate plan anchors A_SITE with 4 of 5 slots
and B_SITE with 1 (`candidateLean = 0.6`): `estimatedTacticalValue = 0.8 * 0.6 * 0.75 =
0.36` — a meaningful positive contribution, not dominating the total score outright.

## 2. `TeamPlanEvaluator.recommend`'s new parameter

```java
public static Recommendation recommend(IglProfile designatedIglProfile, double leadership,
        List<GameplanDefinition> candidates, List<PlayerId> orderedPlayers, Side side, Rng rng,
        Optional<SiteCommitmentTendency> opponentTendency) {
```

New validation, alongside the existing checks: if `opponentTendency` is present and
its `observedSide()` equals `side` (the side being scored), throw
`IllegalArgumentException` — a tendency must describe the *opponent*, never the side
it's being used to score. Given `observedSide()` can only ever be `Side.T` (§0), this
means a `side == Side.T` call can never legally receive a present tendency; only
`side == Side.CT` calls can. Also validate, when present, that
`opponentTendency.get().map()` equals `candidates.get(0).mapId()` (candidates are
already validated non-empty and same-side by this point) — a tendency from a
different map contributes nothing meaningful and is almost certainly a caller bug.

Every existing call site gains a 7th argument. There is no overload dropping it —
this project's established convention (`RoundSetup`'s two constructors, `Scenario`'s
6-arg-vs-8-arg pair) reserves an overload for a *behaviorally distinct* default, and
"no tendency yet" is better expressed as an explicit `Optional.empty()` at each of the
two call sites than as an implicit overload that could be reached for the wrong
reason later. Both call sites need a one-line change, not a new code path.

## 3. `RoundStartRecommender.SideInput`'s new field

```java
public record SideInput(IglProfile designatedIglProfile, double leadership,
        List<GameplanDefinition> candidates, List<PlayerId> orderedPlayers,
        Optional<SiteCommitmentTendency> opponentTendency) {
```

Threaded straight through to `TeamPlanEvaluator.recommend` in `recommend`'s existing
per-side loop. No other change to `RoundStartRecommender`'s own logic — the T-then-CT
fixed order, the "absent side consumes zero RNG draws" contract, and the RNG-sharing
convention are all untouched.

## 4. The two existing callers

- **`batch.Scenario.toRoundSetup(Rng)`** calls `TeamPlanEvaluator.recommend` directly
  (not through `RoundStartRecommender`). Gains `Optional.empty()` as the 7th argument.
  No behavior change — this method predates P9 entirely and has no tendency data to
  offer.
- **`viewer.LiveRound.computeRecommendations`** constructs `RoundStartRecommender.SideInput`.
  Gains `Optional.empty()` as the 5th constructor argument. No behavior change — P9d
  is what will replace this `Optional.empty()` with a real, session-carried tendency.

## 5. What this slice explicitly does not do

- Does not give `LiveRound`/`ViewerApp` any multi-round session concept, or any way to
  actually accumulate a real tendency across rounds (P9d).
- Does not change `RoundStartRecommender`'s T-then-CT fixed order, RNG contract, or
  per-side gating (non-blank `iglName` + compatible candidates) in any way.
- Does not add T-side tactical scoring of any kind — per §0, there is structurally
  nothing for it to consume.
- Does not persist or cache a tendency anywhere — callers own whatever `Optional<SiteCommitmentTendency>`
  they pass in, exactly as they already own the `IglProfile`/`candidates`/etc. they
  pass to every other parameter.

## 6. Testing plan

1. **`TeamPlanEvaluator`**: `estimatedTacticalValue` is `0.0` for every candidate when
   `opponentTendency` is empty (regression: matches every pre-P9c test's existing
   expectation, since every existing `TeamPlanEvaluatorTest` call site will need the
   new empty-optional argument added but should assert unchanged scores).
2. A present, valid tendency (side = CT, matching map) with a clear A-lean and a
   candidate anchoring A_SITE produces a positive `estimatedTacticalValue`; the same
   tendency against a candidate anchoring B_SITE produces a negative one of the same
   magnitude (sign flip, verifying `candidateLean`'s sign convention).
3. `support` scaling: two calls differing only in `opportunities` (e.g. 2 vs 18, same
   `aSiteEstimate`) produce proportionally different `estimatedTacticalValue`
   magnitudes — the lower-opportunity call's contribution must be smaller.
4. A candidate with no site-targeting slots at all (every slot targets `MID` or
   similar) gets `estimatedTacticalValue = 0.0` regardless of the tendency, since
   `candidateLean` is `0.0` by definition when both site counts are zero.
5. Validation: a `side == Side.T` call with a present `opponentTendency` throws
   `IllegalArgumentException` (exercising the "tendency observes the side being
   scored" rejection — since `observedSide()` can only be `T`, this is the only
   reachable violation of that rule in practice, but the check itself is written
   generally). A present tendency whose `map()` doesn't match the candidates' map
   throws.
6. `RoundStartRecommenderTest`: `SideInput` with a present `opponentTendency` reaches
   `TeamPlanEvaluator.recommend` with it intact (an integration-level proof that the
   threading, not just the isolated formula, is wired correctly) — reusing the
   existing "many-seeds statistical proof" idiom this test file already established
   for the RNG-order contract, not re-deriving it.
7. `Scenario`/`LiveRound` call-site updates: existing tests for both continue passing
   unchanged (they're passing `Optional.empty()`, so behavior is identical to before
   this slice) — no new test needed here beyond confirming the existing suites still
   compile and pass, since nothing about their observable behavior changes.

## 7. Self-review

- **Placeholder scan**: the formula, validation, and every call site's exact change
  are given precisely enough for the plan to transcribe directly; no "TBD"/"add
  appropriate scoring" language anywhere above.
- **Internal consistency**: `SideInput`'s new field name (`opponentTendency`) matches
  `TeamPlanEvaluator.recommend`'s new parameter name exactly, and both are `Optional<SiteCommitmentTendency>`
  — no type or naming drift between the two layers.
- **Scope check**: four files touched (`TeamPlanEvaluator.java`, `RoundStartRecommender.java`,
  `Scenario.java`, `LiveRound.java`), each with a narrowly bounded, previously-decided
  change — no new files, no new subsystem.
- **Ambiguity check**: "must describe the opponent, never the side it's being used to
  score" is stated as an exact equality check (`observedSide() == side` is rejected)
  rather than left as prose — a future reader implementing a hypothetical T-side
  tendency later would find this check, not a silent zero, telling them explicitly
  why their input was rejected.
