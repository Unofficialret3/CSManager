# Block I P8b: Typed decision content + barrier wiring — design

## 0. Scope

The second of four ordered sub-slices decomposing IGL-prework.md §10 ("I8 —
Viewer override and replay"): P8a catalog discovery (done) → **P8b: give
the P2 two-team barrier real decision content, and connect
`TeamPlanEvaluator` (P5) to it** → P8c replay persistence → P8d the actual
viewer pause/decision UI.

P2's `Engine.submit(Side, Decision)` two-team barrier is genuine,
production-quality machinery (buffering, atomic T-then-CT commit, journal),
but `Decision` carries no content — only `Acknowledge`. `TeamPlanEvaluator`
is fully built, tested, and stateless, but has zero production callers; the
one place it's wired (`Scenario.toRoundSetup(Rng)`) bypasses `Engine`
entirely, running before it exists, with its own caller-supplied `Rng` —
never `Engine`'s own single RNG instance. This slice connects the two: a
typed `Decision` that carries a chosen gameplan, `Engine.submit` resolving
it into the round it assembles, and a small headless orchestration piece
that calls `TeamPlanEvaluator` in the stable team order §3.2 requires,
reusing `Engine`'s own `Rng` — never a second instance.

**Out of scope for this slice** (deferred to P8d, or beyond):
- Any UI. Entirely headless, proven via tests, no production `batch`/
  `viewer` caller changed.
- Migrating `LiveRound`/`RoundDemo`'s existing `DummyController` usage to
  the new mechanism — they keep submitting `Acknowledge()`, and this
  slice's whole design goal is that this keeps behaving identically.
- `RoundDecisionView`. Expanding it to carry `Recommendation`/
  `GameplanDefinition` content would violate the same package boundary this
  whole design works around (§1) — a future UI-facing controller gets that
  data via its own constructor, not through the view.

## 1. Key grounding facts

- **The package boundary is the whole shape of this design.** `RoundSetup`'s
  own Javadoc: `gameplanZoneObjectives` is "a `Map<PlayerId, ZoneId>`,
  deliberately not the typed assignment itself, since `engine.core` must
  never import `engine.tactics`." `Engine`/`Decision`/`RoundDecisionView`
  all live in `engine.core`; `GameplanDefinition`/`GameplanAssignment`/
  `Recommendation`/`TeamPlanEvaluator` live in `engine.tactics`/`engine.igl`.
  Every new `engine.core` type in this slice is therefore restricted to
  `engine.core`/`engine.map` types only (`PlayerId`, `ZoneId`, `Side`) — no
  exception, checked explicitly in §5's self-review.

- **`Engine.submit(Side, Decision)`'s exact current body**
  (`engine/src/main/java/.../engine/core/Engine.java:243-282`) uses the
  `roundSetup` *field*, fixed at construction time, verbatim:
  `StandardRound.Assembly assembly = StandardRound.assemble(roundSetup, this);`
  — nothing today re-derives or augments it from the just-committed
  `bufferedRoundDecisions`. This is the one piece of genuinely shared
  machinery this slice must change, not just extend.

- **`Decision`** (`engine/src/main/java/.../engine/core/Decision.java`):
  `public sealed interface Decision permits Acknowledge {}`. `Acknowledge`
  is `public record Acknowledge() implements Decision {}` — zero
  components.

- **`RoundSetup.PlayerSetup`** already carries `side` per player
  (`engine/src/main/java/.../engine/core/RoundSetup.java:106-118`) — enough
  to resolve, for any `PlayerId` in `roundSetup.players()`, which `Side`
  it belongs to, without needing any new lookup type.

- **`TeamPlanEvaluator.recommend(IglProfile, double leadership,
  List<GameplanDefinition> candidates, List<PlayerId> orderedPlayers, Side
  side, Rng rng): Recommendation`** (`engine/src/main/java/.../engine/igl/
  TeamPlanEvaluator.java`) consumes exactly one `rng` draw per candidate,
  **in `candidates`' list order** — matches `GameplanCatalog.load`'s (P8a)
  sorted-by-`id` output directly. `Recommendation(GameplanDefinition
  selected, GameplanAssignment assignment, List<CandidateScore>
  candidateScores, List<ReasonCode> reasons)`.

- **`GameplanAssignment.zoneObjectivesByPlayer(): Map<PlayerId, ZoneId>`**
  (`engine/src/main/java/.../engine/tactics/GameplanAssignment.java`) is
  the exact, already-existing flattening method this slice needs — no new
  flattening logic required, only a new place to call it from.

- **`Rng` accessor**: `Engine.state()` → `MatchState.rng(): Rng` — the
  single instance created in `Engine`'s own constructor, before
  `advanceToNextDecisionPoint()` is ever called. A caller building this
  slice's `Decision` content therefore has legitimate access to `Engine`'s
  one RNG instance (via `engine.state().rng()`) at exactly the point it's
  needed — no second `Rng` instance required, unlike `Scenario.
  toRoundSetup(Rng)`'s current pre-`Engine` bypass which takes its own
  caller-supplied one.

- **`IglProfile`** (`engine/src/main/java/.../engine/igl/IglProfile.java`)
  has no `engine`-owned loader — it lives in `batch.Roster.Member` today,
  loaded from roster JSON. Every `engine`-side consumer (including this
  slice's own tests and the new orchestration helper below) receives it as
  a caller-supplied parameter, exactly like `recommend`'s own
  `designatedIglProfile` parameter already does — nothing new needed here,
  just confirming the pattern this slice follows is already established.

- **§3.2's exact requirement this slice satisfies**: "The recommendation is
  generated exactly once per decision point, in stable team order." This
  needs to be a *structural* guarantee (one function that iterates
  `T`-then-`CT` internally), not a caller-discipline convention — matching
  this project's consistent preference (P0-P8a) for type/structure-enforced
  determinism over documented-but-unenforced ordering.

## 2. `engine.core.GameplanChoice` — the new `Decision`

```java
package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.Map;
import java.util.Objects;

/**
 * A team's chosen gameplan, flattened to per-player zone objectives (roadmap I,
 * P8b) — deliberately not a typed {@code GameplanAssignment}: {@code engine.core}
 * must never import {@code engine.tactics}, so the caller (outside {@code
 * engine.core}) flattens via {@code GameplanAssignment#zoneObjectivesByPlayer()}
 * before constructing this. Need not cover every player on the submitting side,
 * matching {@link RoundSetup#gameplanZoneObjectives()}'s own "need not cover every
 * player" contract — {@link Engine#submit(Side, Decision)} validates every key
 * belongs to the submitting side, nothing more.
 *
 * @param zoneObjectives this side's chosen per-player zone objectives
 */
public record GameplanChoice(Map<PlayerId, ZoneId> zoneObjectives) implements Decision {

    /**
     * Validates and defensively copies a gameplan choice.
     *
     * @throws NullPointerException if {@code zoneObjectives}, or any of its keys or
     *                              values, is null
     */
    public GameplanChoice {
        Objects.requireNonNull(zoneObjectives, "zoneObjectives");
        for (Map.Entry<PlayerId, ZoneId> entry : zoneObjectives.entrySet()) {
            Objects.requireNonNull(entry.getKey(), "zoneObjectives key");
            Objects.requireNonNull(entry.getValue(), "zoneObjectives value");
        }
        zoneObjectives = Map.copyOf(zoneObjectives);
    }
}
```

`Decision.java`'s sealed interface gains `GameplanChoice` in its `permits`
clause. Its class Javadoc's "Only `Acknowledge` exists today" line is
updated — this is the exact "real decision content... arrives once there's
something to decide between" moment its own Javadoc already anticipated.

## 3. `Engine.submit(Side, Decision)` — resolving choices into the assembled round

Exact current body (`Engine.java:243-282`) reproduced in full in the plan's
own Find block; the change is entirely inside the post-barrier commit
section. New private helper:

```java
/** Builds the effective RoundSetup this barrier's committed decisions produce
 *  (roadmap I, P8b): a side that submitted a GameplanChoice contributes exactly
 *  that map for its own players (already validated to contain only that side's
 *  PlayerIds, see submit()); a side that acknowledged contributes exactly its
 *  slice of the original roundSetup's gameplanZoneObjectives, unchanged — so an
 *  all-Acknowledge round (every pre-P8b production caller) produces a
 *  content-identical merged map to what roundSetup already carried, preserving
 *  full backward compatibility. */
private RoundSetup withCommittedGameplanChoices() {
    Map<PlayerId, ZoneId> merged = new LinkedHashMap<>();
    for (RoundSetup.PlayerSetup player : roundSetup.players()) {
        Decision decision = bufferedRoundDecisions.get(player.side());
        if (decision instanceof GameplanChoice choice && choice.zoneObjectives().containsKey(player.id())) {
            merged.put(player.id(), choice.zoneObjectives().get(player.id()));
        } else if (roundSetup.gameplanZoneObjectives().containsKey(player.id())) {
            merged.put(player.id(), roundSetup.gameplanZoneObjectives().get(player.id()));
        }
    }
    return new RoundSetup(roundSetup.map(), roundSetup.weapon(), roundSetup.players(),
            roundSetup.roleAssignments(), roundSetup.aiWeights(), merged);
}
```

`submit`'s own body gains, right after the existing "already submitted"
check and **before** `bufferedRoundDecisions.put(side, decision)`, a
validation block for a freshly-submitted `GameplanChoice` (rejecting any
`PlayerId` not on the submitting side — a caller bug, not a normal case).
Validating before buffering matters: a rejected choice must never enter
`bufferedRoundDecisions`, or the submitting side would be permanently
locked out by the existing "already submitted" check on every subsequent
attempt, with no way to resubmit correctly. Its post-barrier commit swaps
`StandardRound.assemble(roundSetup, this)` for
`StandardRound.assemble(withCommittedGameplanChoices(), this)`. The journal
still records exactly the *submitted* `Decision` objects
(`bufferedRoundDecisions.get(committed)`), unchanged — replay stays "seed +
raw input sequence," never a derived value (§3.2).

**Why `Acknowledge` staying byte-identical matters**: `withCommittedGameplan
Choices()` for an all-`Acknowledge` round produces a `merged` map whose
content exactly equals `roundSetup.gameplanZoneObjectives()` (every player
falls into the `else` branch, contributing precisely their original entry
if present). The freshly-built `RoundSetup` is a new object but
content-identical — indistinguishable in behavior from reusing the field
directly. `LiveRound`/`RoundDemo`'s existing `DummyController`-only usage
is therefore provably unaffected, not just assumed unaffected.

## 4. `engine.igl.RoundStartRecommender` — the stable-order orchestration piece

```java
package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Rng;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.tactics.GameplanDefinition;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Generates each side's {@link Recommendation} exactly once per {@code RoundStart}
 * decision point, in the stable {@link Side#T}-then-{@link Side#CT} order roadmap
 * I §3.2 requires — structurally enforced by iterating a fixed order internally,
 * not left to caller discipline. Callers reuse the match's own single {@link Rng}
 * instance (typically {@code engine.state().rng()}), never a second one — unlike
 * {@code batch.Scenario#toRoundSetup(Rng)}'s pre-{@code Engine} bypass, which this
 * slice does not touch or replace, only supersede as the production wiring point a
 * later slice migrates to.
 */
public final class RoundStartRecommender {

    private RoundStartRecommender() {
    }

    /**
     * One side's recommendation inputs — absent for a side with no designated IGL
     * or no compatible candidates, in which case that side gets no recommendation
     * (see {@link #recommend}).
     *
     * @param designatedIglProfile the designated IGL's profile
     * @param leadership           the designated IGL's Leadership attribute, {@code [0, 100]}
     * @param candidates           every compatible {@link GameplanDefinition}, in the
     *                             exact order RNG is consumed (never re-sorted) —
     *                             typically {@code GameplanCatalog.load(...)}'s output
     * @param orderedPlayers       this side's five players, slot order
     */
    public record SideInput(IglProfile designatedIglProfile, double leadership,
            List<GameplanDefinition> candidates, List<PlayerId> orderedPlayers) {

        /**
         * Validates a side input.
         *
         * @throws NullPointerException if any argument, or any element of {@code
         *                              candidates}/{@code orderedPlayers}, is null
         */
        public SideInput {
            Objects.requireNonNull(designatedIglProfile, "designatedIglProfile");
            candidates = List.copyOf(Objects.requireNonNull(candidates, "candidates"));
            orderedPlayers = List.copyOf(Objects.requireNonNull(orderedPlayers, "orderedPlayers"));
        }
    }

    /**
     * Recommends a gameplan for every side present in {@code perSide}, T then CT.
     *
     * @param perSide inputs for each side that has a designated IGL and candidates;
     *                a side absent from this map is skipped entirely — zero RNG
     *                draws consumed for it, and it is absent from the result too
     * @param rng     the match's single RNG instance
     * @return one {@link Recommendation} per side present in {@code perSide}
     * @throws NullPointerException     if {@code perSide} or {@code rng} is null
     * @throws IllegalArgumentException if {@link TeamPlanEvaluator#recommend}
     *                                  rejects any present side's inputs (empty
     *                                  candidates, mismatched side, out-of-range
     *                                  leadership, etc.)
     */
    public static Map<Side, Recommendation> recommend(Map<Side, SideInput> perSide, Rng rng) {
        Objects.requireNonNull(perSide, "perSide");
        Objects.requireNonNull(rng, "rng");
        Map<Side, Recommendation> results = new EnumMap<>(Side.class);
        for (Side side : List.of(Side.T, Side.CT)) {
            SideInput input = perSide.get(side);
            if (input == null) {
                continue;
            }
            results.put(side, TeamPlanEvaluator.recommend(input.designatedIglProfile(), input.leadership(),
                    input.candidates(), input.orderedPlayers(), side, rng));
        }
        return results;
    }
}
```

A caller turns a `Recommendation` into a submittable `Decision` with one
line: `new GameplanChoice(recommendation.assignment().zoneObjectivesByPlayer())`.
This conversion is deliberately not itself a method on `RoundStartRecommender`
(it would need to import `engine.core.GameplanChoice` from `engine.igl`,
which is fine dependency-direction-wise, but keeping it a one-line caller
responsibility avoids `RoundStartRecommender` needing to know about
`Decision`/`Engine` at all — it stays a pure recommendation-generation
utility, nothing about barrier submission).

## 5. Testing plan

**`GameplanChoiceTest`** (new): null/null-entry rejection; defensive
copying (a caller's mutable source map can't be mutated afterward to affect
the record).

**`Decision`/`DecisionPoint` sealed-interface exhaustiveness**: no new test
needed — the compiler enforces `permits` exhaustiveness at every existing
`switch` over `Decision` (there are none today, confirmed by grep during
grounding — the first will arrive with P8d's controller logic).

**`EngineSubmitGameplanChoiceTest`** (new, mirrors P5's
`StandardRoundGameplanWiringTest`'s exact "average zone presence over many
seeds" proof technique — already an established, working pattern for
proving a zone objective genuinely reached `TacticalAi`, not a new
methodology):

1. Both sides submit a `GameplanChoice` binding every player to `MID` →
   average MID-presence ticks over many seeds is measurably higher than an
   all-`Acknowledge` baseline (same technique, same statistical
   comparison style as the P5 precedent test).
2. One side submits `GameplanChoice`, the other `Acknowledge` → only the
   choosing side's behavior shifts; the acknowledging side's behavior
   matches the all-`Acknowledge` baseline.
3. All-`Acknowledge` round (mirroring `LiveRound`/`RoundDemo`'s exact
   existing usage) → behavior is statistically indistinguishable from
   before this slice (same baseline both ways, since the merge logic is
   content-identical for this case, per §3's own argument — this test
   exists to prove it empirically too, not just structurally).
4. A `GameplanChoice` containing a `PlayerId` not on the submitting side →
   `submit` throws `IllegalArgumentException`, and the barrier is left
   unresolved (the other side, if already submitted, is unaffected and can
   still have its own decision re-attempted — confirm `bufferedRoundDecisions`
   doesn't retain the rejected entry).
5. `journal()` after a `GameplanChoice`-driven round contains the exact
   `GameplanChoice`/`Acknowledge` objects submitted, not any derived value
   — confirms replay-input-sequence semantics.
6. Existing `Engine`/`RoundLifecycleTest`/`RoundTickOwnershipTest`-style
   tests (unchanged) continue to pass unmodified — full regression is the
   actual backward-compatibility proof for every prior caller.

**`RoundStartRecommenderTest`** (new):
1. Both sides present with distinct candidate sets → both recommendations
   returned; re-running with a fresh `Rng` of the same seed produces
   identical recommendations (determinism).
2. Only one side present → only that side's recommendation is returned,
   zero RNG draws consumed for the absent side (verified by confirming a
   *second*, independent call using an `Rng` seeded identically, but
   varying only the absent side's hypothetical inputs, produces the exact
   same present side's recommendation — proving the absent side's would-be
   inputs never touch the shared `Rng` at all).
3. Neither side present → empty result map.
4. T is recommended before CT — verified via candidate-count asymmetry: T
   given N candidates and CT given M ≠ N candidates against a fixed-seed
   `Rng`; swap which side gets which candidate list and confirm the
   resulting recommendations change in the way only a T-first draw order
   explains (mirrors `TeamPlanEvaluator`'s own existing list-order-matters
   test philosophy).

## 6. Self-review

- **Package-boundary check** (the load-bearing constraint this whole
  design exists to respect): `GameplanChoice` (`engine.core`) imports only
  `PlayerId` (same package) and `ZoneId` (`engine.map`) — confirmed zero
  `engine.tactics`/`engine.igl` import. `Engine.withCommittedGameplanChoices`
  reads only `engine.core` types. `RoundStartRecommender` lives in
  `engine.igl`, which already legitimately imports `engine.tactics`/
  `engine.core` (matches `TeamPlanEvaluator`'s own existing import set) —
  no new dependency direction introduced anywhere.
- **Placeholder scan**: no TBD/TODO; every type given in full.
- **Backward compatibility**: argued structurally in §3 (content-identical
  merged map for all-`Acknowledge`) and proven empirically in §5's testing
  item 3 and the full-regression item 6 — both, not either.
- **Scope check**: touches `Decision.java` (permits clause), adds
  `GameplanChoice.java`, modifies `Engine.java` (one new private method,
  `submit`'s post-barrier commit line, one new validation block), adds
  `RoundStartRecommender.java`. No `RoundSetup`/`RoundDecisionView`/
  `Controller`/`DummyController`/`StandardRound` change. No `batch`/
  `viewer` file touched.
