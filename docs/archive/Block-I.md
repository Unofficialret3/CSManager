# Block I — implementation plan

**Documentation location (2026-10-10):** Archived engine implementation/design document. Historical status below is retained; current manager work follows [roadmap2manager.md](../../roadmap2manager.md), and remaining A–J acceptance is tracked in [THROUGH-J-COMPLETION.md](../j/THROUGH-J-COMPLETION.md).

Status: agreed conceptual plan (2026-09-16), not yet implemented. Temporary working
document, mirroring `FACING-prework.md`'s role for F1: read before touching anything in
`engine.tactics` or the round lifecycle. `IGL-prework.md` (2026-09-15) remains the full
engineering review this plan is derived from; `roadmap.md` remains authoritative for
scope/order. Once P0/P1 actually lands, fold outcomes back into `roadmap.md`/
`DECISIONS.md` the same way every other block does, and delete or archive this file.

**Scope gate, restated:** the roadmap wants H5 (post-Block-H recalibration) resolved
before Block I is accepted as complete. H1–H4 landed this session; H5 itself is still
open. Nothing here is permission to skip that — if an early I slice ships before H5,
label it exactly that (a bounded early slice), never "Block I done."

## 1. What Block I is

A small **typed gameplan layer above the existing player AI** — not a replacement for
`TacticalAi`. A plan expresses objectives with priorities ("hold A", "contest MID",
"attack B"), never walking paths; local AI still turns that into legal candidates,
pathfinding and combat exactly as today. One designated **IGL** per team picks which
plan runs, at a quality set by attributes and a style set by a separate profile.

Two splits that must not blur, per the roadmap's own I-A/I-B:

- **Quality vs. style.** `Leadership`/`GameSense` decide how *good* a call is;
  `IglProfile` decides which calls he even *likes*. Same shape as `Disposition` vs.
  attributes elsewhere in this project — mixing them collapses "aggressive" into a
  synonym for "bad."
- **Tags, not IDs.** Plans carry archetype tags (`RUSH`, `EXECUTE`, `SLOW_TEMPO`,
  `LURK_HEAVY`, ...); the IGL's preference vector runs over tags so it generalizes to a
  future player-authored tactic automatically. A tactic's tags must be cross-checked
  against what it actually does — an `EXECUTE` label can't substitute for an executable
  commit phase.

## 2. Full P0–P10 sequence

Each slice must leave a working program; structural refactors stay separate from
behavior changes so an event-hash difference always has one plausible cause.

| Slice | What it does | Why it has to come at this point | Exit criterion |
|---|---|---|---|
| P0 | Settle ownership (Engine owns round progression; `RoundSimulator` becomes an internal mechanic), canonical input order, restricted-view contract; capture parity fixtures | Every later slice assumes these; deciding them late means re-deriving them under pressure | P1/P2 prerequisites agreed; nothing here blocks the P1 refactor |
| P1 | Engine-owned immutable setup/runtime factory; `BatchRunner` and standard `LiveRound` both build from it; `CombatLab` stays a separate explicit path | Batch and viewer currently construct rounds differently (viewer skips dispositions/weights/roles) — build tactics on that mismatch and every comparison is comparing different scenarios | Same default event stream; configured live and batch now agree on weights/dispositions/roles; engine still has zero project dependencies |
| P2 | Real `Engine` lifecycle (`CREATED → AWAITING_ROUND_DECISIONS → RUNNING → ROUND_ENDED → ...`), two-team decision barrier, restricted team-decision view, canonical input journal | `Engine`'s decision protocol today is a placeholder; without a real barrier there's no clean point to ask "which plan," replay is undefined, and a naive UI could leak the opponent's pick | No ticks while pending; invalid/stale input is atomic and consumes no RNG; fixed-controller replay matches |
| P3 | Typed single-phase plan + loader/validation, fixed assignments, **two contrasting hand-authored plans — one fast/hit, one measured/default-tempo** (amended, §5.3) | Prove one goal moves one player before investing in phase-graph machinery; guards against "plan selection works but actions stay A/B-only" | A plan visibly changes goals and movement; no path-scripting; fallbacks terminate waits |
| P4 | Received intent → existing F6 `RoleRule`/Discipline machinery, no second obedience roll | An earlier draft proposed a combined obedience roll; withdrawn — Discipline's per-rule disobedience must stay the single mechanism | Discipline changes compliance; a bad call can still hurt; conflict table (§4) resolved |
| P5 | IGL designation, `IglProfile`, Leadership, inspectable scored evaluator over the restricted view | Only once plans have measured consequences does "who picks, how well" mean anything | Same-style-different-quality and different-style comparisons are measurable; recommendation reads are pure (no RNG) |
| P6 | Bounded phase graph, typed predicates (true/false/**unknown**), recipient-effective call delivery, **dead-IGL continued calling** and **observed-utility-commitment predicate** (amended, §5.1/§5.2) | Branching/timing added to a proven single-phase base | Hidden-state mutation can't change a call; stale/unknown reports and dead participants handled per spec |
| P7 | Explicit personal IGL calling cost (GameSense-only reduction inside `tReact`, isolated context) | Isolate the cost with fixed plans before combining with the selector, or a stronger decision can mask the personal cost | Measured with fixed plans only; no change to stored attributes or non-IGL players |
| P8 | Viewer round-start pause, tactic cards, cached suggestion pre-selected, override, replay | Uses the already-tested P2/P5 protocol; can start once P5 exists, final acceptance still needs P6/P7 | Live/instant/replay hashes agree for identical accepted inputs |
| P9 | Bounded fixed-loadout round-sequence harness, opponent-tendency memory, **built future-proof for later cross-match scouting** (amended, §5.4) | Cross-round learning needs persistent session state; explicitly not full Block J match rules | Learns observable patterns, recovers from a scripted change, no cross-session leakage |
| P10 | Metrics/exports, adversarial tests, held-out experiments, docs | Nothing here is meaningful until execution, style, quality, cost and learning all exist | Every DoD claim has a defined metric; open H5/F7/G3 gates named, not papered over |

## 3. Invariants carried through every slice

- One RNG per session, passed explicitly; document draw order at each new site.
- Replay = `setup + seed + accepted-input-sequence + content version`. A version
  mismatch fails clearly rather than silently producing a different match.
- A restricted, immutable team-decision view feeds recommendations and predicates —
  never `RoundState`, mutable `Player` references, or the full `EventStream`.
- Two-team submission barrier: buffer both responses, commit in canonical team order.
  UI arrival order must never affect event hashes. Team B never sees team A's pick
  before both commit.
- `engine` stays dependency-free Java; `engine.tactics` has no JavaFX/batch dependency.
- Tags/tempo/risk/structure describe actual plan behavior and must have a real
  downstream consumer — never a performance multiplier, never flavor text.

## 4. Conflict table (P4, unchanged from the prework except where noted)

| Conflict | Behavior |
|---|---|
| Dead/immobilized player receives call | Store/expire per delivery rules; never break engine action locks |
| Mandatory bomb survival task vs. stale staging call | Emergency objective fallback wins; log why |
| Anchor hold vs. valid delivered rotation call | Call explicitly releases/rebinds the role's zone; no mutually exclusive rules left standing |
| Entry before release | Stage/cover preference plus existing disposition-driven disobedience chance; release lifts the tactical restriction, not a physical hard gate |
| Low Discipline | Can select legal local alternatives; cannot teleport, ignore a defuse lock, or see hidden enemies |
| Disconnected destination / dead required participant | Degraded plan fallback; no infinite wait |
| **IGL dies mid-round (amended, §5.1)** | **Own direct-observation feed stops; delivered teammate Comms reports keep arriving; live evidence-based calls continue from that reduced stream; pre-agreed timed/objective transitions unaffected; no redesignation** |

## 5. Amendments agreed this session

### 5.1 IGL death does not stop calling

Replaces the prework's §7.3 default ("new live evidence-based choices stop when the
designated IGL dies"). Recommended instead: the dead IGL's own further direct
observation stops (no body, no sensors), but he keeps receiving delayed `Comms`
reports from living teammates exactly as before, and keeps issuing new evidence-based
calls from that continuing, now report-only information stream. No new "spectator"
channel, no free-cam omniscience — he's simply permanently in the position any living
teammate is already in when they can't personally see something. No mid-round
redesignation is still correct: the original IGL keeps functioning, so there's nothing
to hand off.

Concrete code implication, checked against the current source:
`engine.perception.Comms.relay` currently has `if (!teammate.alive()) return;` — dead
players are unconditionally excluded from receiving any relay today. P6 needs a narrow,
explicit carve-out: the designated IGL specifically stays a valid relay recipient after
death; ordinary dead teammates still receive nothing. This is a deliberate exception,
not a blanket "dead players get comms" change.

### 5.2 Observed enemy utility commitment as a P6 predicate

§7.1's predicate vocabulary (elapsed time, survivor count, bomb state, teammate
readiness, enemy zone confidence, "estimated resistance") doesn't name utility usage as
its own signal. Since Block H's `UtilityThrown`/`UtilityActive` events (and their viewer
visualization) now exist, add "observed enemy utility commitment" as a named evidence
input feeding the resistance/redirect predicates — e.g. seeing multiple smokes/flashes
committed at A is exactly the kind of mid-round read ("maybe too many are over there,
let's go B") the roadmap wants I2 to support. Same `unknown ≠ false` discipline applies:
no observed utility is not evidence of an empty site.

### 5.3 P3's fixture pair must include a non-rush plan

I-C's tempo axis (slow/default ↔ fast/hit) needs something to prove itself against from
the very first slice. P3's two hand-authored plans should be one fast/hit plan and one
**measured/default** plan — hold, gather information, time-bounded decision — not two
rushes. This also sets up the "proper mid-rounds" requirement (hold sites, gather info,
rotate) as a first-class starting behavior rather than something bolted on later. CT-side
plans get their own defense/rotation/retake phases rather than reusing T assumptions,
per §4.2.

### 5.4 P9's opponent-tendency memory must be future-proof for later scouting

Flagged as an open design question in `roadmap.md` Teil 6, item 5: whether the IGL's
read should also weigh the team's own track record (which of *our* tactics has worked),
not only observed opponent tendencies. The prework's I9 design deliberately models only
opponent tendencies — an aggregate, evidence-based, denominator-tracked belief per
opponent/map/side (§11.1) — specifically because a naive "which of our tactics won more
often" counter conflates tactic quality with duel/execution luck. Whether a separate
own-track-record signal should be added later remains open; do not silently fold it in
during P9.

Independent of that question: the `OpponentTendency` record must be built as a
standalone, independently serializable/versioned aggregate (observed opportunities,
positive observations, confidence/support, side/map context, last update — already
what §11.1 specifies). v1's policy resets it per session/opponent (§11.2), but a later
Block K+ manager feature — "scout your opponent's tendencies before the match" — should
be able to persist and display the exact same structure across matches by changing
*when* it resets, not by redesigning *what* it stores.

## 6. Deep plan: P0/P1 (the actual next slice)

### 6.1 P0 — decisions to record as settled

- Engine owns round progression. `RoundSimulator`'s existing call into
  `Engine.advanceOneTick()` becomes an internal clock seam: Engine's public step
  delegates *to* the simulator, not the reverse, avoiding recursive/double ticking.
- Setup becomes an engine-owned immutable value, not the batch `Scenario` DTO. Engine
  cannot depend on batch; batch adapts its `Scenario` into the engine-owned shape.
- Canonical input order and the restricted-view contract are agreed in principle here
  (per prework §3.2/§7.2) but not implemented until P2/P6 respectively — P0 just makes
  sure P1's refactor doesn't paint against a contract that changes shape later.

### 6.2 P1 — shared round construction

**Touchpoints:**

- New engine-owned immutable setup/runtime factory in `engine.core`, producing
  everything a round needs: players with roster dispositions, `ai_weights.json`-sourced
  weights, and role assignments — the same inputs `BatchRunner.play()` already builds,
  factored out to one place.
- `BatchRunner.play()` sources construction from this factory instead of its own
  inline logic.
- `viewer.LiveRound`'s standard-round constructor sources from the same factory instead
  of building players without dispositions/weights/roles as it does today — this is the
  actual bug this slice fixes.
- `CombatLab` stays an explicit, separate, untouched path — it is a deliberate
  mechanics-only test fixture, not a production round.
- New parity fixture/test: identical scenario inputs through the batch path and the
  viewer path produce identical initial state and event hash.

**Exit bar:**

- Default event stream is unchanged — this is a refactor, not a behavior change; no
  fingerprint bump.
- A configured live session now actually gets dispositions/weights/roles, matching
  batch.
- `engine` still has zero external/project dependencies.

**Explicitly not in this patch:** tactics, designation, Leadership, calling cost, call
noise. Keep the diff scoped to construction parity, per the prework's own instruction
("Do not add tactics, Leadership or combat costs in the same patch").

## 7. Next steps

Once P0/P1 lands and its parity fixture is green, return to this plan for P2 (real
two-team decision lifecycle) before touching anything gameplay-visible. Do not begin P3
plan content or P5 designation/profile work until P2's barrier and restricted-view
contract exist and are tested — selection depends on executable plans, and executable
plans depend on a real decision point to attach to.
