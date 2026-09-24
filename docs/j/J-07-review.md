# J-07 implementation review — 2026-09-24

## Plan before implementation

Add series veto and multi-map play on top of J-06's single-map regulation lifecycle:
a new `Engine.series(setup, rules, veto, preferences, seed)` factory that runs the
frozen BO1/BO3/BO5 script (roadmap J4 &#167;9), then plays each selected map's own
score-driven regulation lifecycle, all owned by this one Engine/RNG/global clock — no
nested Engine construction, matching J-prework &#167;4.1's explicit prohibition. `VetoRules`
independently loads and validates the same snapshot's "veto" section (poolSize, BO1/
BO3/BO5 scripts, `pickedMapSideChooser`, `remainingMapSideChooser`), mirroring
`EconomyRules`'s own "other sections validated by their future consumer" design.
`VetoPlanner` is a deterministic baseline controller: bans the least-preferred, picks
the most-preferred remaining map from a team's declared static ranking, with stable
`MapId` tie-breaks for anything unranked — no invented team training history. A new
`VetoDecision`/`AcceptVetoRecommendation`/`ExplicitMapChoice` protocol mirrors J-05's
buy-decision duality for the map-choice barrier; a side choice (binary, no preference
data to recommend from) is submitted directly as a `Side`.

**Map-pool gap, and the placeholder decision.** The frozen veto scripts assume a
7-map pool; the repository has four authored maps (`control_01`, `arena_01`,
`combat_lab`, `Map1`), not seven, and building three more is real map-design "S" work
(roadmap Teil 4), not something this slice can or should do. J-07's own scope is the
veto/series *mechanism*, not map content — the mechanism operates on whatever
`FullMatchSetup.mapPool()` it's given, choosing among entries by `MapId`, independent
of what's actually on each map. Per the user's explicit instruction, this slice
implements and tests the mechanism against a placeholder seven-entry pool (identical
harmless-combat geometry, distinct `MapId`s only) rather than blocking on real map
authorship; the gap itself is flagged in `roadmap.md` for the human map-design decision
that remains outstanding.

**Play-order convention.** Nothing in the frozen rules states whether a series plays
maps in veto-resolution order or some other declared sequence. This slice adopts veto
resolution order (each pick, then the automatic `REMAINING` map, in the order they
resolve) as an explicit, documented simulator convention — matching real BO3 practice
(pick order = play order, decider last) and requiring no separate "play order" input.
An alternative convention could replace this without changing the lifecycle code
structure, same as the veto scripts themselves.

## Critical review (think/critique loop before implementation)

**Does `roundSetup == null` still safely mean "not started yet"?** No — this was found
empirically, not reasoned out in advance, and is the one real bug this slice shipped
and then caught before calling it done. `isFinished()` used `roundSetup == null` to mean
"legacy engine, check `phase` instead of `roundPhase`". For a series engine, that
condition is *also* true for a few method calls right after the last veto submission
commits — the first map's `RoundSetup` doesn't exist until `startFirstSeriesMap()` runs,
which was originally wired to run lazily inside `advanceToNextDecisionPoint()`. A test
driving veto to completion and then immediately checking `isFinished()` (a fully
reasonable, no-op-should-be-required calling pattern) got back `true` — the engine
silently claimed the series was over before the first round of the first map had even
been prepared, only because `phase` happened to equal `RESOLVED` from the last
`submitSideChoice()` call, an unrelated coincidence of the older legacy-engine
convention being read in a context it was never meant to cover. Fixed two ways,
deliberately redundant rather than picking one: `isFinished()` now explicitly returns
`false` while `seriesLifecycle && !seriesMapReady`, and `submitSideChoice()` triggers
`startFirstSeriesMap()` *eagerly*, the instant veto fully resolves, rather than waiting
for the next `advanceToNextDecisionPoint()` call — so the observable gap this bug lived
in no longer exists at all, and the `isFinished()` guard is a backstop, not the only fix.

**Does the round-assembly driver factory need to exist before the first map is known?**
Yes, and an early draft didn't provide one. `Engine.series` originally built its base
engine through the existing `Engine(MatchSetup, long)` constructor — the one legacy,
non-round-aware callers use — which sets `driverFactory = null`, since a legacy engine
never assembles a round at all. The very first submitted `RoundStart` decision threw a
`NullPointerException` invoking it. A new package-private constructor
(`Engine(MatchSetup, long, BiFunction)`) fixes this: round-aware from construction, with
a real driver factory ready, but with no `RoundSetup` yet — the exact shape a series
engine actually needs, distinct from both existing constructors.

**Is per-map state actually reset, not carried over by accident?** `resetPerMapState`
is the single method both `startFirstSeriesMap` and `prepareNextMap` call, so the two
paths cannot silently diverge on what a "fresh map" means: score, overtime stage/block,
and every team's site-commitment tendency (roadmap J3 &#167;8's reset matrix: "New map
memory; no cross-map zone reuse") all reset together. Economy uses the existing
`Reset.MAP_START` (J-03/J-04), which already grants fresh start money and rejects a
reused `mapIndex` — this slice only had to call it at the map-transition boundary, not
add new ledger behavior.

**Could a decisive series stop mid-veto and never play the trailing bans/decider
correctly?** Checked directly: BO3 with a 2-0 sweep must stop after map two without
ever playing the third (already-selected) map, while the veto script itself must still
have resolved all three map identities and side choices before any round plays — these
are different completion conditions (`vetoResolved()` vs `seriesScore.wins(winner) >=
mapsToWin()`) that must not be conflated. Fixture asserts both independently:
`seriesMapOrder().size()==3` (veto fully resolved all three) but
`seriesMapWinners().size()==2` (only two were actually played).

**Same identity-bug class as J-06's tendency fix, still open.** `RoundTactics.profiles`
stays `Side`-keyed; a series map's initial side assignment is now entirely
veto-decided, not even matching a map template's own "default" T/CT convention, making
this pre-existing gap (recorded as a J-06 retained limit) more visible, not new. Left
open for the same reason: its type is used pervasively outside this slice.

## Failure cases and checks

- `Engine.series` rejects a map pool smaller than `veto.poolSize()` before any state exists.
- Every explicit veto step (ban or pick) validates the chosen map is still in the
  remaining pool; `REMAINING` itself is never a submittable step — resolved
  automatically once the six explicit actions commit, with no journal entry of its own
  (only its side choice is journaled), since there is no external actor to accept-or-
  override for it.
- A pick's side choice is owned by the non-picker; the automatic remaining map's side
  choice is owned by the frozen `remainingMapSideChooser` actor — both go through the
  same `SideChoiceStart`/`submitSideChoice` barrier.
- Accepting a veto recommendation vs. submitting an explicit override are journaled
  with different, independently asserted origins (`AcceptedVeto.origin()`).
- BO1 produces exactly six committed veto steps (all bans) and exactly one played map;
  BO3 produces exactly two picks among six committed steps and three resolved-but-not-
  necessarily-all-played maps.
- A fresh map's economy starts every player back at `rules.money().start()` regardless
  of the previous map's ending balances, and both teams' site-commitment tendencies
  report zero opportunities and `lastUpdatedRound() == -1`, asserted directly at the
  moment the second map's first `BuyStart` barrier opens.
- All prior J-01–J-06 tests, including `RegulationLifecycleEngineTest`, are unmodified
  and still pass — series mode is fully additive, built on the same `regulationLifecycle`
  machinery a single-map engine already exercises.

## Implemented behavior

`Engine.series` validates the pool and every template's tactics (no static tendency,
same guard as `regulationRounds`), then exposes the veto script as a sequence of
`MapVetoStart`/`SideChoiceStart` decision points via `advanceToNextDecisionPoint()`,
resolved through `submitVetoChoice`/`submitSideChoice`. `VetoPlanner.recommend` and the
new `Engine.vetoRecommendation` accessor expose the baseline controller's suggestion
for the pending step; unlike buy recommendations, this is computed fresh each call
rather than cached, since it is a pure function of already-committed pool/preference
state — a documented efficiency simplification, not a correctness gap. Once veto fully
resolves, `startFirstSeriesMap` initializes map zero exactly like `regulationRounds`
does at construction (deferred here because the first map isn't known until veto
decides it), and play proceeds through the existing J-06 regulation machinery
unchanged. `concludeMap` now branches: a non-series engine finishes outright; a series
engine scores the map, and either finishes the series or schedules
`prepareNextMap` (consumed by the existing `prepareNextRound` hook) for the next
selected map. New accessors: `vetoJournal()`, `sideChoiceJournal()`, `seriesMapOrder()`,
`isVetoResolved()`, `seriesScore()`, `seriesWinner()`, `seriesMapWinners()`,
`vetoRecommendation(TeamId)`.

## Controlled examples and findings

Five fixtures drive `Engine.series` through real veto scripts and real rounds
(harmless-combat catalog, real `StandardRound`/`RoundSimulator`/`EconomyLedger`,
J-06's proven forced-arrival/forced-restraint round-control technique — verified across
four seeds, not just the committed one), against the real frozen `simulator-mr12-v2.json`
veto rules and a seven-entry placeholder pool:

- **BO1:** six bans (alternating, both teams' preferences empty so recommendations fall
  back to stable `MapId` order) resolve to exactly one played map; its side choice is
  owned by team B, matching the frozen `remainingMapSideChooser`. The series concludes
  after that one map.
- **BO3 early termination:** six explicit steps include exactly two picks; all three
  maps resolve during veto, but the series stops the instant the second map is won
  2-0, never playing the third.
- **Fresh per-map state:** after map one accrues real economy history (non-800
  balances) and observed plants, map two's very first buy barrier shows every player
  back at exactly 800 and both teams' tendencies at zero opportunities.
- **Explicit override vs. accepted recommendation:** independently journaled with
  `OVERRIDE`/`RECOMMENDED` origins on adjacent steps of the same script.
- **Missing-map validation:** a six-map pool against a seven-map veto script's
  `poolSize()` is rejected before any engine state is constructed.

`VetoPlannerTest` covers the planner in isolation: ban picks the least-preferred
remaining map, pick the most-preferred; unranked maps sort last by stable `MapId`
order; `REMAINING` and an empty remaining pool are both rejected as invalid inputs to
recommend from.

## Retained limits

The map pool is a placeholder (identical harmless-combat geometry, distinct `MapId`s
only) — real seven-map authorship remains human "S" work, flagged in `roadmap.md`;
production acceptance needs a human-approved playable pool before any real BO1/3/5
series can be claimed complete, matching J-prework &#167;9's own explicit statement that
editor/veto-mechanism completion is not map completion. `RoundTactics.profiles` staying
`Side`-keyed (J-06's retained limit) is unchanged and now applies per series map too.
Play order is adopted as veto-resolution order by explicit convention, not derived
from any frozen rule; an alternative convention would need its own review but not a
lifecycle-code change. `VetoPlanner`'s recommendation is uncached (recomputed per
call) — a documented efficiency simplification since it is provably pure, unlike buy
recommendations which J-05 caches by barrier. Viewer/batch UI wiring for veto/series
decisions remains J-10, matching every prior J slice's own scope boundary.

## Validation

`./gradlew test :engine:javadoc :batch:javadoc :viewer:javadoc :batch:installDist`
passed on 2026-09-24: **852 tests**, zero failures, errors or skips (engine 744, batch
66, viewer 21, tools 21). Javadoc warning counts unchanged from J-06 (engine 46, batch
1) — no new warnings. Focused tests: `VetoPlannerTest` (baseline controller in
isolation) and `SeriesEngineTest` (BO1/BO3 scripts, side-choice ownership, early
termination, fresh per-map state, override journaling, missing-map validation) through
the production `Engine`.
