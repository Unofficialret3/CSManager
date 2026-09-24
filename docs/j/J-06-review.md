# J-06 implementation review — 2026-09-24

## Plan before implementation

Add a score-driven regulation/halftime/overtime lifecycle on top of J-01–J-05's
fixed-side economic rounds: a new `Engine.regulationRounds(setup, mapIndex, rules, seed)`
factory that runs until the score decides the map, instead of a caller-supplied round
count. Track cumulative map score and, separately, one overtime block's own local score,
both keyed by persistent `TeamId` (never `Side`). Swap sides at the regulation halftime
and at every overtime half boundary; never swap between overtime blocks (frozen policy:
`overtimeFirstSide: RETAIN_REGULATION_SECOND_HALF`, `nextOvertimeFirstSide:
RETAIN_PREVIOUS_BLOCK_SECOND_HALF`). Reset economy via the existing `EconomyLedger.Reset
.HALFTIME`/`.OVERTIME` at those same boundaries (already implemented in J-03/J-04; this
slice only had to call it at the right points). Abort explicitly, never fabricate a
winner, if the score never resolves before `MatchFormat.maxRoundsPerMap()`.

Move the observed opponent site-commitment tendency from Engine's single fixed-side
field to a per-team map, updated for whichever persistent team is currently T and read
back for whichever team is currently T next round — otherwise a side swap would blend
two different teams' habits into one belief, exactly the bug roadmap J3 &#167;8 and
J-prework &#167;4.2's Pass-1 table ("Key teams by T/CT? Halftime transfers... tendencies to
the opponent") warn against.

## Critical review (think/critique loop before implementation)

**Does swapping `SideAssignment` alone make a side swap real?** No — this was the
central risk, caught before writing the state machine. `RoundSetup.players()` is a
flat, order-fixed list built once from the map template, with each entry's `side()` and
`spawn` baked in at authoring time; `StandardRound.assemble` reads `spec.spawn()` and
`spec.side()` directly, with no dynamic re-derivation from a zone. Simply changing
`context.sides()` would leave the *simulated* players still spawning and labeled by
their original round-zero side. `Engine.currentSidePlayers` fixes this: each round, the
ten `PlayerSetup`s are rebuilt from the current `SideAssignment`, pairing each team's own
stable roster order with whichever *slot's* spawn/side the template originally assigned
to that side — so a side swap physically relocates and relabels the right players, while
each player's own identity, attributes, disposition and IGL designation stay with their
team. Round one is a no-op transformation (verified: reconstructing with the template's
own original assignment reproduces `template.players()` exactly), so no existing
fixed-side test could have caught this by accident — it also could not have been caught
by testing regulation logic against a mock/stubbed round, only against the real
`StandardRound`/`RoundSimulator` path, which is why the fixtures below run real rounds.

**Is "unrestrained T autonomously pushes and plants" a safe way to script a winner?**
No — this was found the hard way, not reasoned out in advance. An early fixture design
assumed an unassigned T would reliably push and plant against a harmless-combat catalog
(confirmed once, in isolation, at seed 42: `BOMB_EXPLODED` in 512 ticks). Once wired
into a multi-round regulation sequence sharing one continuously-consumed RNG, the same
"unrestrained" scripting produced `TIME_EXPIRED` on a later round instead — the
underlying scoring is a genuine per-tick probabilistic choice among several
considerations, not a committed plan, and it can lose to other considerations for
hundreds of ticks. A revised attempt gave T an explicit `A_SITE` zone objective and
waited for arrival — checked across several seeds, not just the one first tried — and
that also stalled indefinitely on some seeds (a zone objective is only a scoring bias,
not a guaranteed path commitment either). The fixture that finally holds up: force the
chosen planter's own arrival directly through `Mover.followPath`/`advanceOneTick` (the
same deterministic path arithmetic a driver would run, just invoked directly instead of
re-decided every tick), then call `startPlant` explicitly. This was verified across
seven distinct seeds (42, 7, 999, 123456, 2, 100000, 5555), not just the committed one,
specifically because the first two approaches had each looked reliable on a single seed
before failing on others.

**Could a restrained "hold T_SPAWN" round secretly still let T reach a site?** No —
`RoundState.startPlant` itself requires the planter to be standing on a configured bomb
site, so even if scoring drift ever let a restrained T wander, planting would throw
rather than silently succeed; the fixtures never rely on this as their sole guard, but
it is a real backstop.

**Does the map need to make CT physically unable to interfere?** Yes, and an early
40-cell-wide fixture did not: CT's spawn was only 8 cells (~13 ticks) from the site,
comfortably within the ~400-tick fuse window, so CT's own autonomous behavior could
plausibly reach and interrupt a "T should win" round. The fixture map was widened to
400 cells specifically so CT_SPAWN sits far enough from A_SITE that the round's own
fuse/timer resolves before CT could possibly arrive, removing the need to reason about
CT's behavior at all for these rounds.

**Should `IglProfile`/role assignments also become team-keyed in this slice?**
`RoundTactics.profiles` is `Map<Side, IglProfile>` and static `roleAssignments`/
`gameplanZoneObjectives` are authored once per template — both implicitly assume "the
CT profile/role" is meaningful regardless of which team currently holds that side,
which is the *same* identity bug the tendency fix addresses, just not fixed here.
`RoundTactics.profiles`'s type is used pervasively across existing tests, batch fixtures
and `BuyPlanner`; retyping it to `Map<TeamId, IglProfile>` is a much larger, separately
reviewable change with real blast radius outside J-06's regulation/halftime/OT mandate.
Left as an explicit, documented gap rather than silently patched or silently ignored —
see Retained limits.

## Failure cases and checks

- Regulation stops the instant a team reaches `regulationWinTarget()` (13 for MR12),
  even mid-half, never playing out remaining scheduled rounds.
- A regulation half boundary with the target unmet swaps sides and resets economy via
  `Reset.HALFTIME`; the second half's boundary with the target still unmet enters
  overtime with **no** side swap (`RETAIN_REGULATION_SECOND_HALF`) but still a fresh
  `Reset.OVERTIME` grant.
- Every overtime half boundary (including within a still-open block) swaps sides and
  grants `Reset.OVERTIME`; a block ending tied at `overtimeWinTarget()-1` each starts a
  new block with **no** side swap (`RETAIN_PREVIOUS_BLOCK_SECOND_HALF`) but still a
  fresh reset.
- A perpetually tied sequence aborts explicitly at `maxRoundsPerMap()` — `isFinished()`
  is `true` but `isAborted()` is also `true` and `mapWinner()` is empty, matching the
  existing tick-based abort's established contract, not a new draw concept.
- A team's site-commitment tendency only accumulates opportunities from rounds it
  actually played as T; the other team's tendency is provably untouched across the same
  rounds (asserted directly, not just inferred from final scores).
- `AiWeightsLoader`/`RoleCatalog`/other existing tests, `BuyPlannerTest`/
  `BuyPlannerEngineTest` (J-05) and all prior fixed-side/economic-round tests are
  unmodified and still pass — regulation mode is fully additive.

## Implemented behavior

`Engine.regulationRounds` opens an economic ledger exactly like `economyRounds`, but
tracks `MatchScore mapScore` (cumulative, per team) and a separate `MatchScore
otBlockScore` (local to the current overtime block, reset every new block) instead of a
caller-supplied round count. After each round settles, `advanceRegulationLifecycle`
increments the map score for the actual round winner, checks the appropriate win
target, and — if unmet — schedules the next round's `SideAssignment` and
`EconomyLedger.Reset` kind at the exact boundaries above. `prepareNextRound` consumes
that schedule: `currentSidePlayers` rebuilds all ten `PlayerSetup`s for the scheduled
sides, and the economy either carries actual survivor loadouts (`Reset.NONE`, ordinary
round-to-round) or applies the scheduled reset grant (`Reset.HALFTIME`/`.OVERTIME`,
emitting the resulting `EconomyAdjusted` events). `tendencyByTeam` replaces the single
fixed-side `tendency` field for this mode only; `observedTendency()` now throws for a
regulation engine, directing callers to the new `observedTendencies()` map. New
accessors: `mapScore()`, `mapWinner()`, `isOvertime()`, `overtimeBlockIndex()`.

## Controlled examples and findings

Four truth-table fixtures, each driving `Engine.regulationRounds` through real rounds
(harmless-combat catalog, real `StandardRound`/`RoundSimulator`/`EconomyLedger`) with a
small format (`regulationRoundsPerHalf=2`, `overtimeRoundsPerHalf=1`; win targets 3 and
2) that exercises the identical state-machine code paths as the real MR12 numbers in far
fewer rounds:

- **Early regulation stop across halftime:** team A wins T-half unanimously (2-0),
  halftime swaps A onto CT, A clinches at 3-0 on the very next round (a timeout win as
  CT) without playing the rest of the second half. Confirms the win-target check runs
  before the half-boundary check, and that score survives the swap attributed to the
  right team.
- **Regulation tie into overtime, resolved, tendency isolation:** 2-2 after both full
  halves enters overtime with sides retained from the second half (no extra swap);
  overtime swaps once more within its own half boundary and A clinches 4-2. Each
  team's `observedTendencies()` entry is asserted after every one of its own T rounds
  and shown unchanged by the other team's plants throughout — the concrete regression
  test for the tendency-blending bug this slice fixes.
- **Tied overtime block starts a fresh block without an extra swap:** after a 2-2
  regulation tie, the first overtime block itself ends tied (1-1) and a second block
  starts with sides exactly as they were at the end of the first block's second half
  (`RETAIN_PREVIOUS_BLOCK_SECOND_HALF` — no swap at the block boundary, confirmed via
  `playRound`'s own returned, freshly-read side, not a stale post-hoc query), then
  resolves 5-3 in the second block.
- **Perpetual tie aborts explicitly:** a symmetric "whoever holds CT wins" script
  ties every half and every overtime block indefinitely; the map aborts exactly at
  `maxRoundsPerMap()` with `mapWinner()` empty, never fabricating a result.

## Retained limits

`RoundTactics.profiles` (and static `roleAssignments`/`gameplanZoneObjectives`) stay
keyed by `Side`, not team — after a swap, "the CT profile"/"the CT plan" applies to
whichever team now holds CT, which is not necessarily the team it was authored to
describe. This is the same identity class of bug the tendency fix addresses, left open
here because `RoundTactics.profiles`'s type is used pervasively outside this slice
(batch fixtures, `BuyPlanner`, many existing tests) and retyping it needs its own
reviewed slice, not a J-06 side effect. `BuyPlanner`'s IGL risk-tolerance nudge
(J-05) inherits this same gap when regulation mode swaps sides.

Regulation stays single-map: there is no series/veto, no map-to-map transition, and
`FullMatchSetup`'s "validate every selected map's tactics before running the series"
requirement is out of scope until J-07 actually selects multiple maps. Halftime/OT/map
transitions are not yet separate typed events in the stream (only the existing
`RoundLifecycle` STARTED/COMPLETED/ABORTED per round) — a deliberate scope cut to avoid
touching batch/viewer exporters in this slice; a consumer can still derive
halftime/OT boundaries from `mapScore()`/`isOvertime()`/`overtimeBlockIndex()`. Viewer/
batch UI wiring remains J-10, matching every prior J slice's own scope boundary.

## Validation

`./gradlew test :engine:javadoc :batch:javadoc :viewer:javadoc :batch:installDist`
passed on 2026-09-24: **841 tests**, zero failures, errors or skips (engine 733, batch
66, viewer 21, tools 21). Javadoc warning counts unchanged from J-05 (engine 46, batch
1) — no new warnings. Focused tests: `RegulationLifecycleEngineTest` (four score
truth-table fixtures above, each verified deterministic across seven distinct seeds
during development, not just the one committed).
