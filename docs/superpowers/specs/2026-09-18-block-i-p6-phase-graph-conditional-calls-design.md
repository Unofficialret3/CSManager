# Block I — P6: Phase Graphs, Typed Predicates, Restricted Evidence, Call Delivery, Dead-IGL Policy, Utility Coordination — Design

Status: approved design for Block I's P6 slice, authored 2026-09-18 on branch
`worktree-block-i-p0-p1-round-construction` after P0-P5 landed on the same branch,
built to **full P6 scope** per the user's explicit choice (not a reduced vertical
slice). Temporary working document; fold outcomes into `roadmap.md`/`DECISIONS.md`
once P6 lands.

[roadmap.md](../../../roadmap.md) Block I and [IGL-prework.md](../../archive/IGL-prework.md)
(§7 "I2 — Conditional calls and knowledge", §7.4, §12's P6 row) remain authoritative.
This document is the concrete engineering translation, grounded against the actual
current codebase: `engine.core.Engine`/`RoundSimulator`/`RoundDriver`/
`KnowledgeBasedFacing`/`RoundDecisionView`, `engine.perception.BeliefState`/
`EnemyBelief`/`InfoSource`/`Comms`/`PendingComm`, `engine.tactics.GameplanDefinition`/
`GameplanAssignment`, and `engine.ai.TacticalAi`'s P4/P5 merge mechanism.

## 0. Scope

Full P6 as scoped in IGL-prework: a bounded phase graph, a typed-predicate
vocabulary, a restricted live evidence snapshot, typed call delivery with
revision/expiry semantics, dead-IGL policy, and the §7.4 utility-coordination
extensions.

**Explicitly not in scope:** the pre-round `Engine`/`Controller`/`Decision`/
`RoundDecisionView` protocol (see §1 — it stays exactly as P2 left it, still
dormant/stubbed; P6 does not activate it); I9 opponent-tendency memory (predicates
read only what `BeliefState` already tracks this round — no cross-round history);
viewer UI (P8); personal calling cost (P7, independent per §12: "P6 and P7 are
independent once their inputs exist, but implement/review them separately").

## 1. Key grounding facts that shape this design

- **The pre-round `Engine`/`Controller`/`Decision`/`RoundDecisionView` protocol was
  never activated.** `Decision` is still `sealed interface Decision permits
  Acknowledge`; `RoundStart` is still content-free; `Controller.decide(...)` is a
  stubbed default nobody overrides; `RoundDecisionView` is still `record
  RoundDecisionView(Side side, int roundIndex)`. P5's `TeamPlanEvaluator` runs
  entirely *before* `Engine` exists (inside `Scenario.toRoundSetup(Rng)`), bypassing
  this protocol completely — a real, already-shipped divergence from IGL-prework's
  own critical-review table ("Define its contract in P2 and consume it in P5; add
  live evidence in P6"). P6's own concerns (live in-round evidence,
  recipient-effective delivery) are fundamentally things that can only exist *while
  a round runs* — the pre-round protocol was never built to support that anyway.
  **Resolution:** P6 does not touch `Engine`/`Controller`/`Decision`/
  `RoundDecisionView` at all. It introduces a new, separate in-round mechanism
  instead (§4, §7). This divergence is recorded here and in `DECISIONS.md`, not
  silently papered over.
- **`engine.core` must never import `engine.tactics`** (established in P5,
  unchanged): `engine.tactics` already imports `engine.core`, so the reverse edge is
  a genuine two-node cycle. This constrains where every new phase-graph/predicate/
  call type can live and, critically, **where the per-tick evaluator that consumes
  them can live** — it cannot be `engine.core.RoundSimulator` itself.
- **The `RoundDriver` decorator pattern already solves this cleanly, proven by
  `KnowledgeBasedFacing`.** `RoundDriver` (`engine.core`) is a tiny interface —
  `advanceOneTick(RoundState)`, `facingDegrees(PlayerId)`, `attentionZone(PlayerId)`
  — implementable from *any* package (implementing an interface is not an import
  direction violation). `KnowledgeBasedFacing implements RoundDriver`, wraps another
  `RoundDriver` and delegates most of it unchanged. **`engine.ai` already legitimately
  depends on `engine.tactics`** (established: `TacticalAi` imports `UtilityObjective`;
  P4 formalized "ai → tactics, never reverse"). So a new `engine.ai.
  GameplanPhaseExecutor implements RoundDriver`, doing its own per-tick phase/call
  work before delegating to a wrapped driver, can freely use every `engine.tactics`
  type this slice introduces — **with zero changes to `engine.core`, including
  `RoundSetup`, `StandardRound`, and `RoundSimulator` itself.** The caller
  (`batch`/`viewer`) wires it in exactly where it already wires `KnowledgeBasedFacing`
  in today — an additive third decorator layer, not a protocol change.
- **`RoundSimulator.advanceOneTick()`'s existing call order already provides the
  fixed per-tick evaluation point** §7.1 asks for: `deliverPendingComms()` →
  `driver.advanceOneTick(round)` (where `driver` is whatever `RoundDriver` the round
  was built with) → movement/perception/combat. Since `GameplanPhaseExecutor`'s own
  `advanceOneTick` runs *as* that `driver.advanceOneTick` call, doing its phase-graph
  work first and delegating to the wrapped driver second gives "after comms
  delivery, before local action decisions" for free — no new engine.core call site.
- **P4's `TacticalAi.withCallMechanicRules`/`mergeWithGameplanZoneObjectives` merge
  mechanism is directly reusable, not something to reinvent.** P4 already built "take
  a player's existing F6 role, rebind its zone, ensure the three call-mechanic rules
  exist" as a pure, static, per-player function — currently invoked once at
  `TacticalAi`'s construction. P6 needs this callable *again, per player, at
  runtime* (on call delivery) — a small, low-risk extension: `roleAssignments`
  becomes a mutable field (matching a dozen sibling fields already mutable
  `LinkedHashMap`s in `TacticalAi`, e.g. `currentZone`/`lastSiteChoice`) instead of
  `Map.copyOf`'d once, and a new package-private mutator calls the *same* existing
  merge helper for one player.
- **`RoundSimulator.beliefStateOf(PlayerId)`/`currentTick()` are the exact evidence
  source §7.2 asks to reuse** — "reuse concepts, not an unrestricted reference to
  live world state." A designated IGL's own `BeliefState` is already comms-enriched
  (via the existing `Comms`/`PendingComm`/`InfoSource.COMM` pipeline), so "what the
  IGL knows about the enemy" needs no new team-wide aggregation — it's simply that
  one player's existing belief state, read (never mutated) by the new restricted
  view.
- **`BombState`'s exact sealed hierarchy**: `permits Carried, Dropped, Planting,
  Planted, Defusing, Defused, Exploded` (`engine.core.BombState`) — the map this
  slice's `BombStateSummary` reduces to.

## 2. `engine.tactics` — the phase graph (additive; `GameplanDefinition` untouched)

```java
public record GameplanPhase(String id, GameplanDefinition definition, List<PhaseTransition> transitions)
public record GameplanPlan(String id, String revision, MapId mapId, Side side, String displayName,
        List<GameplanPhase> phases, String startPhaseId)
public record PhaseTransition(String targetPhaseId, CallPredicate predicate, TransitionKind kind)
public enum TransitionKind { PRE_AGREED, CALLER_ISSUED }
```

`GameplanDefinition` (P3) is **not modified** — every existing single-phase caller
and test keeps compiling and behaving identically. `GameplanPlan` wraps unmodified
`GameplanDefinition`s as graph nodes.

`GameplanPlan`'s compact constructor validates: `id`/`revision`/`displayName`
non-blank; `phases` non-empty and at most `MAX_PHASES = 8` (bounded, unsourced
placeholder); every phase's own `id` unique within the plan; `startPhaseId`
references an existing phase; every `PhaseTransition.targetPhaseId` (in every
phase's `transitions`) references an existing phase (no dangling edges — validated
eagerly, not at evaluation time); every phase's `definition.mapId()`/`side()`
matches the plan's own `mapId`/`side`. Phases *may* cycle (a real graph, not a DAG)
— "push → fall back → re-push" is a realistic pattern and isn't forbidden; boundedness
comes from the phase-count cap plus §2.1's anti-oscillation floor, not acyclicity.

### 2.1 Anti-oscillation

`GameplanPhaseExecutor` (§7) tracks, per side, `currentPhaseId` and
`enteredPhaseTick`. A phase's *own* outgoing transitions are only evaluated once
`roundTick - enteredPhaseTick >= MIN_PHASE_DURATION_TICKS` (`= 50`, unsourced
placeholder, ~5s) has elapsed — directly implementing §7.1's "minimum phase
duration... to prevent oscillation."

## 3. `engine.tactics` — typed predicates, three-valued

```java
public enum TriState { TRUE, FALSE, UNKNOWN }
```

`TriState` gains static Kleene-logic combinators `and(TriState, TriState)`/
`or(TriState, TriState)` (`AND`: `FALSE` if either is `FALSE`, else `UNKNOWN` if
either is `UNKNOWN`, else `TRUE`; `OR`: `TRUE` if either is `TRUE`, else `UNKNOWN` if
either is `UNKNOWN`, else `FALSE`) — standard three-valued logic, used by `AllOf`/
`AnyOf` below.

```java
public sealed interface CallPredicate
        permits ElapsedRoundTicksAtLeast, OwnSurvivorCount, BombStateIs, TeammateReady,
        EnemyConfidenceInZoneAtLeast, EstimatedResistanceAtMost, AllOf, AnyOf {
    TriState evaluate(RestrictedRoundView view, GameplanAssignment activePhaseAssignment);
}
```

A closed, small vocabulary — "reject arbitrary expressions or executable strings"
(§7.1) is satisfied structurally: there is no way to express anything this sealed
interface doesn't permit. `activePhaseAssignment` (the current phase's own
`GameplanAssignment` — playerBySlot binding, already established by P3) is needed
alongside the view because own-team predicates (`TeammateReady`) are authored by
*slot index*, not `PlayerId` (a plan is authored before players are bound to it).

- **`ElapsedRoundTicksAtLeast(int ticks)`** — `view.roundTick() >= ticks ?
  TriState.TRUE : TriState.FALSE`. Own-team-timing fact: never `UNKNOWN`.
- **`OwnSurvivorCount(Comparison comparison, int threshold)`**, `enum Comparison {
  AT_LEAST, AT_MOST }` — counts `view.teammateStatuses()` where `alive()`, compares.
  Never `UNKNOWN` (own team is fully known, §7.2).
- **`BombStateIs(BombStateSummary state)`** — `view.bombState() == state ?
  TriState.TRUE : TriState.FALSE`. Never `UNKNOWN` (bomb plant/defuse are public
  events in this model).
- **`TeammateReady(int slotIndex)`** — resolves `activePhaseAssignment
  .playerBySlot().get(slotIndex)` to a `PlayerId`, finds that player's
  `TeammateStatus` in `view.teammateStatuses()`, and the target zone from
  `activePhaseAssignment.plan().slots().get(slotIndex).zoneObjective()`: `TRUE` if
  alive and currently in that zone, else `FALSE` (dead counts as not-ready). Never
  `UNKNOWN`.
- **`EnemyConfidenceInZoneAtLeast(ZoneId zone, double threshold)`** — scans
  `view.enemyBeliefs()`, decays each via the existing `BeliefState.decayedConfidence
  (belief, view.roundTick(), view.observerGameSense())`, takes the max among beliefs
  whose `lastKnownZone().equals(zone)`. `TRUE` if that max `>= threshold`, otherwise
  **`UNKNOWN`, never `FALSE`** — "lack of a sighting is not proof of emptiness"
  (§7.1) applies structurally: this predicate cannot assert absence.
- **`EstimatedResistanceAtMost(ZoneId zone, List<ZoneId> alternativeZones,
  ResistanceLevel level)`**, `enum ResistanceLevel { LOW, MEDIUM, HIGH }` (ordinal-
  comparable) — a genuinely *estimated* judgment, not a raw confidence read, built
  from **positive relative evidence**, never from silence: computes `ownConfidence`
  (max decayed confidence for `zone`, as above) and `bestAlternativeConfidence` (max
  decayed confidence across `alternativeZones`). Returns `HIGH` if `ownConfidence >=
  HIGH_THRESHOLD` (`=0.6`); `LOW` only if `ownConfidence < LOW_THRESHOLD` (`=0.3`)
  **and** `bestAlternativeConfidence >= HIGH_THRESHOLD` — i.e. only when there is
  *positive* fresh evidence the enemy is committed elsewhere, satisfying "positive
  evidence, coverage assumptions [the explicitly-authored `alternativeZones` list]
  and a freshness window [`decayedConfidence`'s own half-life], with those
  assumptions visible in the trace [both zone lists are plan data, inspectable]."
  Otherwise `MEDIUM`. `evaluate` returns `TRUE` iff the estimated level `<= level`
  (ordinal). Two zones with no evidence anywhere never falsely reads as `LOW`.
- **`AllOf(List<CallPredicate> predicates)` / `AnyOf(List<CallPredicate>
  predicates)`** — bounded: 2-4 children each (`IllegalArgumentException`
  otherwise), folding `TriState.and`/`TriState.or` left-to-right over each child's
  `evaluate(...)` result. "A small bounded `all`/`any` composition" (§7.1) — no
  nesting depth limit is added beyond the natural recursion, but the 2-4-child cap
  per node keeps any single composition small and inspectable.

A `PhaseTransition` fires this tick iff its predicate evaluates to `TriState.TRUE`
(never on `UNKNOWN` — matching "Unknown must not pass").

## 4. `engine.tactics` — the restricted live view

```java
public record RestrictedRoundView(Side side, int roundTick, double observerGameSense,
        BombStateSummary bombState, List<TeammateStatus> teammateStatuses, List<EnemyBelief> enemyBeliefs)
public record TeammateStatus(PlayerId id, boolean alive, Optional<ZoneId> zone)
public enum BombStateSummary { NOT_PLANTED, PLANTED, DEFUSING, DEFUSED, EXPLODED }
```

Built fresh every tick by `GameplanPhaseExecutor` (§7), never cached across ticks:
`roundTick` from `simulator.currentTick()`; `observerGameSense` from the designated
IGL's own `Attributes.gameSense()`; `bombState` from `round.bomb().state()`'s
exhaustive `switch` (a future 8th `BombState` subtype fails to compile here
unscored, same discipline as P5's `impliedRiskOf`); `teammateStatuses` from
`round.players()` filtered to `side`, each player's zone via the existing
`Perception.zoneOf(map, player)` (empty `Optional` if dead — a dead player's last
position isn't meaningful for readiness); `enemyBeliefs` from `simulator
.beliefStateOf(designatedIgl).allBeliefs()`-equivalent read-only accessor (exposing
the designated IGL's own `BeliefState` contents, never the mutable object itself —
see §9 for the accessor this requires adding to `BeliefState`, if one doesn't
already exist; this is read-only, no mutation capability crosses the boundary).
This is *the* immutable snapshot IGL-prework asks for: "an immutable snapshot
should make forbidden reads impossible through its API" — `RestrictedRoundView` has
no reference to `RoundState`, no mutable `Player`, no opponent decision, and no
accessor exists for anything beyond what's listed above.

## 5. `engine.tactics` — typed call payload and delivery

```java
public record Call(Side team, PlayerId issuer, int revision, List<PlayerId> recipients,
        int issueTick, int deliveryTick, int expiryTick, String targetPhaseId)
```

Mirrors `PendingComm`'s shape and validation discipline (non-null/non-blank checks,
`deliveryTick > issueTick`, `expiryTick > deliveryTick`, `recipients` non-empty and
distinct) but is its own type — **not a repurposed `PendingComm`** ("Do not reuse
sight `PendingComm` by disguising a tactic as an enemy belief," §7.3).

`GameplanPhaseExecutor` owns a `List<Call> pendingCalls` (plain `ArrayList`,
mirroring `RoundSimulator.pendingComms`'s own drain pattern exactly). When a
`PhaseTransition` fires: build one `Call` targeting every recipient bound in the
*current* phase's `GameplanAssignment` (`playerBySlot()`), with `issueTick = now`,
`deliveryTick = now + CALL_DELIVERY_DELAY_TICKS` (`= 5`, unsourced placeholder,
distinct from `Comms.CALLOUT_DELAY_TICKS = 3` — a tactical call carries more
information than a sighting callout), `expiryTick = deliveryTick +
CALL_EXPIRY_WINDOW_TICKS` (`= 200`, unsourced placeholder, ~20s), `revision`
incrementing per team per tick a call is issued.

**Delivery** (draining `pendingCalls`, mirroring `deliverPendingComms()`): for each
due call, for each recipient whose *personally* most-recent delivered revision for
this team is lower than this call's revision (§7.3: "An older call is superseded
only when the recipient receives a newer revision, not when an unseen newer call is
issued globally" — tracked per-recipient, not globally), if the call hasn't expired
(`now <= expiryTick`) and the target phase is still resolvable, apply it: call the
new `TacticalAi.applyGameplanZoneCall(recipient, targetPhase.definition()
.slots().get(theirSlotIndex).zoneObjective())` (and the utility-objective
equivalent) for *that one player only* — this is the "recipient-effective"
property: each recipient's role/goal constraints only change on delivery, not
speculatively before it, exactly as §7.1 requires. **As shipped, this delivery is
synchronized, not staggered:** a `Call` carries a single `deliveryTick`, applied to
every one of its recipients on that same tick (`deliverPendingCalls` walks
`call.recipients()` in one pass, once `deliveryTick <= now`) — so there is no window
in which two recipients of the *same* call are running different phases from each
other. Genuine per-recipient-staggered delivery (distinct delivery ticks for
different recipients of one call, so two teammates' deliveries could straddle a
few ticks apart) is real future design/feature work, deliberately deferred and out
of scope for this slice — not a defect in what's built here. (The per-recipient
revision-supersession check and the delivery-tick-based expiry check below are both
correct as written for that future case, but are currently inert: with synchronized
single-tick delivery and a monotonically increasing per-side revision counter,
neither branch can be reached by anything this slice ships.) An expired or
impossible-to-resolve call invokes a defined local fallback: the recipient keeps
their current effective phase unchanged (a safe, already-modeled state — no crash,
no undefined intermediate).

## 6. `engine.ai.TacticalAi` — the mutability extension

Two small, surgical changes, each reusing existing P4 machinery rather than adding
new merge logic:

1. `roleAssignments` becomes a mutable `LinkedHashMap<PlayerId, RoleAssignment>`
   field (currently `Map.copyOf`'d once at construction) — matching the shape of a
   dozen sibling fields already mutable (`currentZone`, `lastSiteChoice`, etc.). A
   new package-private method, `void applyGameplanZoneCall(PlayerId player, ZoneId
   newZone)`, calls the *existing* `withCallMechanicRules`/side-resolution helpers
   (P4) for that one player and `roleAssignments.put(...)`s the rebound result —
   the exact same merge P4 already does at construction, just invoked later, for one
   player, on delivery.
2. `gameplanUtilityObjectives` becomes a mutable `LinkedHashMap<PlayerId,
   UtilityObjective>` field (currently immutable). A new package-private method,
   `void applyGameplanUtilityCall(PlayerId player, Optional<UtilityObjective>
   newObjective)`, puts or removes that one player's entry (`Optional.empty()`
   clears it — a phase with no utility request for that slot).
`UtilityPlanner.Reservation(Side, UtilityKind, GridPosition target, int untilTick)`
tracks no thrower identity (it's side-wide, not per-player) and reserves a specific
`GridPosition`, not the `ZoneId` a `UtilityObjective`/gameplan call actually
specifies — matching one to clear early would be fragile, effectively guessing at
`UtilityPlanner`'s own internal target-selection logic from the outside. **This
slice does not add reservation early-clearing** — §8 relies on the reservation
system's own existing `untilTick` timeout for cleanup, and builds its
recipient-effective readiness tracking entirely independently of `Reservation`
(see §8). No further `TacticalAi` changes beyond the two mutators above.

No other `TacticalAi` behavior changes. Every existing caller that never invokes
these new mutators behaves byte-for-byte identically to before this slice.

## 7. `engine.ai.GameplanPhaseExecutor` — the `RoundDriver` decorator

```java
public final class GameplanPhaseExecutor implements RoundDriver {
    public GameplanPhaseExecutor(RoundDriver wrapped, TacticalAi tactical,
            Map<Side, GameplanPlan> plans, Map<Side, PlayerId> designatedIgls, GridMap map, List<Player> players)
    public void attachSimulator(RoundSimulator simulator)  // two-phase construction, matching KnowledgeBasedFacing's own pattern
    @Override public void advanceOneTick(RoundState round) { ... }
    @Override public double facingDegrees(PlayerId playerId) { return wrapped.facingDegrees(playerId); }
    @Override public Optional<ZoneId> attentionZone(PlayerId playerId) { return wrapped.attentionZone(playerId); }
}
```

`advanceOneTick`, per side with a `GameplanPlan`:
1. Build this tick's `RestrictedRoundView` (§4) for that side, from the designated
   IGL's own belief state — **skipped entirely if the plan has only one phase and no
   transitions** (a P3/P4/P5-style fixed single-phase plan wrapped as a trivial
   one-node `GameplanPlan`), so the common case costs nothing extra.
2. Determine dead-IGL status: `designatedIglAlive = round.players()` lookup
   `.alive()`. If dead, only `TransitionKind.PRE_AGREED` transitions are eligible
   this tick — `CALLER_ISSUED` ones are skipped entirely (§7.3, §5 above's dead-IGL
   policy).
3. If `roundTick - enteredPhaseTick >= MIN_PHASE_DURATION_TICKS` (§2.1), evaluate
   the current phase's eligible transitions in **authored order** (first
   `TriState.TRUE` wins — "explicit priority then stable ID," §7.1); at most one
   transition per team per tick. If one fires: update `currentPhaseId`/
   `enteredPhaseTick`, issue a `Call` (§5) to the *current* (about-to-be-superseded)
   phase's bound recipients.
4. Drain `pendingCalls` whose `deliveryTick` has arrived (§5), applying each via
   `tactical.applyGameplanZoneCall`/`applyGameplanUtilityCall`.
5. Delegate to `wrapped.advanceOneTick(round)` — the actual per-player decision pass
   (`TacticalAi`, via `KnowledgeBasedFacing`, unchanged).

**Wiring** (caller-side, additive — zero `engine.core` changes): exactly where
`batch.BatchRunner`/`viewer.LiveRound` already do "`StandardRound.assemble` → build
`RoundSimulator` → `attachSimulator` on `tactical`/`look`" (per `StandardRound
.assemble`'s own documented two-phase-construction contract), a caller that has
`GameplanPlan`s to run additionally wraps: `RoundDriver driver = new
GameplanPhaseExecutor(assembly.look(), assembly.tactical(), plans, designatedIgls,
map, players)`, builds `RoundSimulator` with `driver` instead of `assembly.look()`
directly, then calls `driver.attachSimulator(simulator)` in addition to the
existing two `attachSimulator` calls. A caller with no `GameplanPlan`s (every
existing caller today) is completely unaffected — this is a new, optional,
additive wiring path, not a change to the existing one.

## 8. Utility coordination extensions (§7.4)

```java
public enum ReadinessStage { CALLED, THROWN, BLOOMED_OR_DETONATED }
public record UtilityReadiness(PlayerId thrower, ReadinessStage stage, int tick)
```

`GameplanPhaseExecutor` owns a `List<UtilityReadiness>` per side, updated entirely
from tick arithmetic it already has, needing **no new `TacticalAi` accessor beyond
§6's two mutators**: a delivered `Call` whose target phase includes a utility
objective for a recipient adds a `CALLED` entry at the delivery tick; that entry
advances to `THROWN` after a fixed `THROW_DELAY_TICKS` (`= 10`, unsourced
placeholder, ~1s — approximating "the thrower reached position and threw"), then to
`BLOOMED_OR_DETONATED` after a further `BLOOM_DELAY_TICKS` (`= 15`, unsourced
placeholder, ~1.5s). **A deliberate, explicit simplification**: these are
tick-estimates, not observations of the real throw/bloom events (which would
require new read access into `UtilityPlanner`'s execution internals or
`GrenadeFlight`/`SmokeCloud`/`FlashBang`'s own physical state — surface this slice
doesn't otherwise need to touch). "Release conditions must distinguish throw
execution, smoke bloom and flash detonation" (§7.4) is satisfied at the
*readiness-stage* granularity this slice models; wiring these to the real physical
events is flagged as a follow-up, not silently dropped. The tick-based advance from
`CALLED` only continues while the thrower is alive (a cheap check against the
already-available `round.players()`, no new `TacticalAi` accessor needed) — a
thrower who dies before reaching `THROWN` stays frozen at `CALLED`, so "a dead
thrower... failed throws" (§7.4) can't fake readiness. Inventory exhaustion is not
separately modeled here (out of this slice's tick-estimate granularity); a genuinely
inventory-exhausted thrower is handled the same way any late/failed thrower is,
by the coordination-wait deadline fallback below, not by a distinct readiness check.

**Reservation handling** — deliberately minimal, per §6's finding: `Reservation`
already provides team-wide visibility ("recipients know about planned/executed
friendly utility" is already satisfied — reservations are visible across a whole
`TacticalAi` instance's player set today, not per-player-siloed) and already expires
via its own `untilTick`. This slice does not add early-clearing on death/call-
change/lost-inventory — those cases are already handled at the *candidate*
level by existing H4 logic (a dead player generates no throw candidates; a player
with zero `smokesRemaining`/`flashesRemaining` generates none either), so a
stale reservation simply times out unconsumed rather than blocking anything. "An
already thrown grenade continues its physical lifecycle; cancelling a call cannot
cancel its flight/effect" holds trivially, since nothing here touches in-flight
`GrenadeFlight`/detonation state at all.

**Coordination-wait deadline and fallback**: a `PhaseTransition` that gates an
execute on `TeammateReady`-style predicates for designated throwers/entry players
must, per this slice's authoring convention (documented in the plan's JSON schema
notes, enforced by `GameplanPlan`'s own loader validation — see the plan), always
be paired with a second, `PRE_AGREED`, `ElapsedRoundTicksAtLeast`-gated fallback
transition targeting the same or a degraded next phase, so a late, dead, or failed
thrower can never deadlock an execute — the fallback fires once
`COORDINATION_WAIT_DEADLINE_TICKS` (`= 100`, unsourced placeholder, ~10s) has
elapsed regardless of readiness. This is exactly the same "terminal fallback to
prevent oscillation" mechanism §2.1 already establishes at the phase-graph level,
applied to the coordination-wait case specifically.

## 9. New accessor needed on `BeliefState`

`RestrictedRoundView` (§4) needs a read-only way to list every tracked
`EnemyBelief` in one player's `BeliefState` — confirm during implementation whether
such an accessor already exists (the grounding pass did not confirm one); if not,
add a minimal `List<EnemyBelief> allBeliefs()` (defensive copy, `engine.perception`)
alongside the existing `beliefAbout(PlayerId)`. This is the only change outside
`engine.tactics`/`engine.ai` this slice makes, and it is purely additive (a new
read-only accessor, no change to `BeliefState`'s existing behavior).

## 10. Testing plan

Mapped directly to P6's own exit checks (§7.4, §12):

1. **Contracts**: `GameplanPlan` validation (phase-count cap, unknown
   `startPhaseId`/`targetPhaseId` rejection, side/map consistency); `TriState`
   Kleene-logic combinators (exhaustive truth table); each predicate type's
   TRUE/FALSE/UNKNOWN boundary cases, especially `EnemyConfidenceInZoneAtLeast`
   (never FALSE) and `EstimatedResistanceAtMost` (never LOW without positive
   alternative-zone evidence); `Call` validation mirroring `PendingComm`'s.
2. **Hidden-state independence**: two otherwise-identical worlds differing only in
   *hidden* enemy state (e.g. an enemy player's true position, never sighted by the
   observing side) must produce identical transition decisions — a property test
   comparing two `RestrictedRoundView`s built from belief states that never
   incorporated the differing hidden fact.
3. **Delivery timing**: a call issued at tick T, delivered at T+delay, must show
   zero effect on the recipient's `roleAssignments`/candidate generation before
   T+delay, and the correct effect at/after T+delay — directly testable via
   `TacticalAi.applyGameplanZoneCall`'s own observable effect on
   `candidatesForTesting` (P4's existing test seam).
4. **Recipient independence**: two recipients of the same call, given different
   individual delivery ticks (simulated directly, not through comms noise), show
   different effective phases during the straddle window.
5. **Dead-IGL policy**: a scenario where the designated IGL dies mid-round —
   `PRE_AGREED` transitions continue firing (a timer-based fallback fires on
   schedule), `CALLER_ISSUED` transitions never fire again for the rest of the
   round, proven via a fixed-seed comparison against a same-setup round where the
   IGL survives.
6. **Coordination deadlock freedom**: a phase whose only execute-gating
   `CALLER_ISSUED` transition depends on a thrower who is deliberately killed
   before readiness — the paired `PRE_AGREED` fallback must still fire within
   `COORDINATION_WAIT_DEADLINE_TICKS`, proven by asserting the round never exceeds
   that many ticks in the gated phase.
7. **Utility readiness tracking**: a delivered call with a utility objective
   produces a `CALLED` entry that advances to `THROWN` after `THROW_DELAY_TICKS`
   and then `BLOOMED_OR_DETONATED` after a further `BLOOM_DELAY_TICKS`, provided
   the thrower stays alive; a thrower killed before `THROW_DELAY_TICKS` elapses
   stays frozen at `CALLED` for the rest of the round.
8. **Anti-oscillation**: a pathological plan with a 2-phase mutual-transition cycle
   cannot transition more than once per `MIN_PHASE_DURATION_TICKS` window, proven
   by counting transitions over a fixed-length simulated round.
9. **Backward compatibility**: every existing P3-P5 single-phase-plan test and every
   existing `TacticalAi`/`RoundSimulator`/`StandardRound` test — none of which
   construct a `GameplanPhaseExecutor` or call the new `TacticalAi` mutators —
   stays green unmodified.
10. Full `./gradlew test` stays green throughout.

## 11. Self-review

- **Placeholder scan**: none — every new constant
  (`MAX_PHASES`, `MIN_PHASE_DURATION_TICKS`, `CALL_DELIVERY_DELAY_TICKS`,
  `CALL_EXPIRY_WINDOW_TICKS`, `COORDINATION_WAIT_DEADLINE_TICKS`, the two
  `ResistanceLevel` thresholds) is given a concrete value and explicitly marked
  unsourced/pending calibration, matching this codebase's own established
  convention for such constants (`CALLOUT_DELAY_TICKS`, `PRESSURE_SLOPE`,
  `DISOBEY_FLOOR`, `CALL_PREFER_BONUS`, `NOISE_MAGNITUDE`, …).
- **Internal consistency**: `GameplanPhaseExecutor`'s constructor inputs
  (`RoundDriver`, `TacticalAi`, `Map<Side, GameplanPlan>`,
  `Map<Side, PlayerId>`, `GridMap`, `List<Player>`) are all either pre-existing
  engine types or this slice's own new types defined earlier in this document —
  no forward reference to anything undefined here. `RestrictedRoundView`'s fields
  are exactly what `CallPredicate.evaluate`'s six implementations read, no more, no
  less.
- **Scope**: the largest slice attempted in Block I so far, by explicit user
  choice — every piece maps to an IGL-prework §7/§7.4 requirement; nothing here is
  invented beyond what those sections already commit to. The `Engine`/`Controller`/
  `Decision` divergence (§1) is the one place this design departs from the roadmap
  document's own stated sequencing, and it's departed from *because* that protocol
  was never actually built out in a way P6 could extend, not by choice — documented
  explicitly rather than silently worked around.
- **Ambiguity check**: "does P6 need to touch `RoundSetup`/`StandardRound`/
  `Engine`" was the one real architectural fork, resolved via the `RoundDriver`
  decorator pattern already proven by `KnowledgeBasedFacing` — not a judgment call
  so much as a discovered structural fact once the package-cycle constraint and the
  existing decorator precedent were both traced through fully.
