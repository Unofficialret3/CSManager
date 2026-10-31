# Block I — P2: Round Lifecycle, Decision Barrier and Input Journal — Design

Status: approved design for Block I's P2 slice (combined P2a+P2b per IGL-prework.md
§12's P2 row), reviewed 2026-09-17 on branch `worktree-block-i-p0-p1-round-construction`
after P0/P1 landed on the same branch. Temporary working document; once implemented,
fold outcomes into `roadmap.md`/`DECISIONS.md` per this repo's own convention (see
`IGL-prework.md`'s own header).

The [roadmap](../../../roadmap.md) (1.9, Teil 2) and
[IGL-prework.md](../../archive/IGL-prework.md) (§3.2, §3.3, §12's P2 row, §15, §16) remain
authoritative. This document is the concrete engineering translation of their
already-settled recommendations into real types and call sequences, grounded against
the actual current code (P0/P1's `RoundSetup`/`StandardRound`, and every existing
`Engine`/`MatchSetup` call site — see §1).

## 0. Scope

This is Block I's **P2** slice: the round decision barrier, its lifecycle, its input
journal/replay contract, and (per this session's explicit scope decision) the tick
ownership inversion IGL-prework §3.3 describes (elsewhere called "P2b"). It does **not**
add any tactic content — no gameplan, no IGL, no Leadership, no calling cost. The
`RoundStart` decision introduced here is still content-free (a per-team acknowledgment),
exactly as `MatchStart` is today. P3 is the first slice where a decision changes what a
player actually does.

**DoD, quoted from IGL-prework §12's P2 row:** "No ticks while pending; invalid inputs
are atomic; fixed-controller replay matches."

## 1. Non-negotiable constraint: backward compatibility for ~50 existing call sites

`grep`-verified: every file under `engine/src/test` outside this feature, plus
`ArenaDemo.java` and `RoundDemo.java`, constructs `new Engine(new MatchSetup(mapId),
seed)` purely as a clock/RNG/event-stream provider for unrelated combat, AI and
perception fixtures — they build their own throw-away `RoundState`/`RoundSimulator`
directly and never touch a round-aware decision point. None of them may change.

**Rule:** the existing `Engine(MatchSetup, long)` constructor, `MatchSetup`'s shape,
`MatchStart`, `Acknowledge`, and `advanceOneTick()`'s legacy behavior stay byte-for-byte
identical. Round-awareness is **additive**: a second, new `Engine(RoundSetup, long)`
constructor. `EngineTest`/`DecisionPointTest`'s existing assertions (first decision
point is `MatchStart`; `isFinished()` becomes true right after `Acknowledge`;
`advanceToNextDecisionPoint()` after finished throws; `submit()` without a pending
decision throws) must keep passing unmodified against the legacy constructor.

## 2. Lifecycle

```java
enum MatchPhase { CREATED, AWAITING_ROUND_DECISIONS, RUNNING, ROUND_ENDED, FINISHED }
```

Package-private on `Engine`, mirroring today's private `Phase` enum in shape but
richer. A **legacy** engine (built via `Engine(MatchSetup, long)`) never leaves the
`MatchStart`/`Acknowledge` two-state dance it has today — internally it can reuse the
same enum, entering `FINISHED` the instant `Acknowledge` is submitted, exactly as
`isFinished()` means today. A **round-aware** engine (built via `Engine(RoundSetup,
long)`) proceeds `CREATED → AWAITING_ROUND_DECISIONS →` (once `MatchStart` resolves,
immediately followed by the `RoundStart` decision point) `→ RUNNING →` (once the round
ends) `→ ROUND_ENDED`. P2 stops there: `ROUND_ENDED` transitions to `FINISHED` rather
than looping back to `AWAITING_ROUND_DECISIONS`, since IGL-prework §3.3 explicitly scopes
P2 to "one real round" — P9 is the slice that exercises the loop-back edge for real.
The enum already has the shape for it; only P2's own tests don't exercise the second
round.

Public tick advancement (`advanceOneTick()`) is forbidden while `AWAITING_ROUND_DECISIONS`
— throws `IllegalStateException`, mirroring the existing `advanceToNextDecisionPoint()`
double-call guard.

## 3. New types

```java
/** engine.core — a new recurring decision point, content-free in P2. */
public record RoundStart(int roundIndex) implements DecisionPoint { }
```

`DecisionPoint`'s `permits` list grows to `MatchStart, RoundStart` (roadmap: "every new
kind must be added to `permits`, forcing every `Controller` implementation's exhaustive
switch to handle it" — `DummyController`'s switch, if it becomes exhaustive-typed
rather than ignoring its argument, still just returns `Acknowledge` for both; today it
already ignores the argument entirely, so no change needed there).

`Decision` stays `sealed ... permits Acknowledge` for P2 — `RoundStart` is resolved with
the same content-free `Acknowledge`, submitted **twice**, once per `Side`. No new
`Decision` implementation is needed until P3 introduces real tactic content.

```java
/** engine.core — one round's construction input, keyed by RoundSetup (already exists, P0/P1). */
public record RoundSetup(...) { ... }  // unchanged, from P0/P1
```

## 4. Team-scoped submission and the barrier

```java
public void submit(Side side, Decision decision)
```

New overload, used only for `RoundStart` (the legacy no-arg `submit(Decision)` stays for
`MatchStart`, unchanged). Internally:

- Reject with `IllegalStateException` if no `RoundStart` is pending, or if `side` has
  already submitted a valid decision for the current `RoundStart` revision (duplicate).
- Buffer the decision keyed by `side`. Consume no RNG, append nothing to the input
  journal, mutate no round state — a rejected or buffered-but-incomplete submission is
  fully inert, satisfying "invalid inputs are atomic."
- Once **both** sides have a buffered decision: commit both in stable team order (`T`
  then `CT`, regardless of submission arrival order — "UI arrival order must not affect
  hashes," IGL-prework §3.2), append both to the canonical input journal (§6) in that
  order, assemble the round (§5), and transition to `RUNNING`. This is the one place
  P2's tests must prove: submit `T` then `CT`, and `CT` then `T`, across otherwise
  identical setups, and assert the resulting event/journal hashes are equal.
- Second team must not be able to inspect the first team's already-buffered decision —
  enforced by `submit`'s own API (it never returns or exposes the other side's pending
  state) and tested via a hidden-state-invariance case, same pattern P0/P1's engine
  tests already use elsewhere in this codebase.

## 5. Round assembly and tick ownership inversion

On barrier completion, `Engine` internally does what `StandardRound.assemble` already
does — literally calls it, since P0/P1 built it as exactly this input→output function.
`Engine` now holds the resulting `StandardRound.Assembly`'s `RoundSimulator` (built
internally by `Engine`, not returned to the caller) and transitions to `RUNNING`.

**The recursion fix.** Today, external code calls `RoundSimulator.advanceOneTick()`,
which calls `round.advanceOneTick(); engine.advanceOneTick();` — the public entry point,
called from inside the round's own tick. `Engine`'s public `advanceOneTick()` becomes
phase-aware:

```java
public MatchState advanceOneTick() {
    if (phase == MatchPhase.RUNNING) {
        activeRound.advanceOneTick();  // RoundSimulator; internally calls advanceInternalTick(), not this method
        if (activeRound.round().isOver()) { phase = MatchPhase.ROUND_ENDED; /* ...FINISHED for P2 */ }
        return state;
    }
    return advanceInternalTick(); // exactly today's body, extracted
}

/** Package-private: the actual clock bump + Tick event, reused by the public entry
 * above and by RoundSimulator's tick — never re-entrant through the public method,
 * which is what made the old call graph recursive. */
MatchState advanceInternalTick() {
    state.advanceTick();
    state.eventStream().add(new Tick(state.tickIndex()));
    return state;
}
```

`RoundSimulator`'s own tick changes its one line from `engine.advanceOneTick()` to
`engine.advanceInternalTick()` (package-private, both classes are `engine.core`) —
its only change. A **legacy** engine never enters `RUNNING` (it only ever knows
`MatchStart`), so `advanceOneTick()` for it is exactly today's single-branch body,
unconditionally.

## 6. Input journal and replay

```java
public record AcceptedInput(int decisionPointRevision, Side side, Decision decision) { }
```

Appended only at the moment described in §4 (both-sides-committed, canonical team
order) — never on a rejected/duplicate/stale submission. `Engine` exposes the
accumulated, immutable journal for a round-aware match. Replay = `RoundSetup` (P0/P1) +
seed + this journal, fed back through a `Controller` that returns the journal's
recorded decisions in order instead of computing new ones — exactly the "fixed
controller" `DummyController` already models, generalized to replay a **recorded**
sequence rather than always acknowledging. `RoundDecisionReplayController` (new,
`engine.core`) is this generalization: constructed from an `AcceptedInput` list, returns
each recorded `Decision` in order, throws if the live protocol ever asks for more
decisions than were recorded (a version/content mismatch, per IGL-prework §3.2: "a
replay version mismatch fails clearly").

P2's replay test: run a round twice — once live with a fixed controller, once by
replaying its own journal — and assert `EventStream.contentHash()` matches. This reuses
the exact `contentHash()` mechanism `DeterminismTest`/P0/P1's parity tests already use.

## 7. Restricted decision-view contract (stub)

IGL-prework §16's own review explicitly corrects a first-draft mistake: "Restricted
knowledge view appeared after the selector | Define its contract in P2 and consume it
in P5." P2 defines the type; nothing populates it with real content yet.

```java
/** engine.core — the information a Controller may read at a decision point. Content-free
 * in P2 (nothing beyond identity); grows real per-team knowledge starting Block I's P5. */
public record RoundDecisionView(Side side, int roundIndex) { }
```

`Controller.decide` grows an overload taking this view alongside the `DecisionPoint`
(the existing `decide(DecisionPoint)` stays for `MatchStart`/legacy use).
`RoundDecisionView` is constructed fresh per side at barrier-open time from **nothing
but** publicly-derivable identity in P2 — it must not expose `RoundState`, mutable
`Player` references, or the other side's pending decision. This is the seam P5's real
IGL selector attaches its restricted own-team/opponent-memory view to, without an
interface break.

## 8. EncounterTrace and driver decoration

Batch's optional diagnostic `EncounterTrace` wraps the round's `RoundDriver` before
`RoundSimulator` is built — today possible only because `StandardRound.assemble` stops
short of building `RoundSimulator` itself, letting `BatchRunner.play()` wrap the driver
by hand. Once `Engine` builds `RoundSimulator` internally (§5), that seam moves inside
`Engine`.

**Resolution:** the round-aware constructor takes an optional decorator:

```java
public Engine(RoundSetup roundSetup, long seed, UnaryOperator<RoundDriver> driverDecorator)
public Engine(RoundSetup roundSetup, long seed) // convenience, decorator = UnaryOperator.identity()
```

`Engine` applies `driverDecorator` to the driver `StandardRound`'s internals would
otherwise hand straight to `RoundSimulator`, immediately before constructing it — the
exact point `BatchRunner.play()` does the same wrapping today. `BatchRunner.play()`'s
`trace != null` branch becomes `engine = new Engine(setup, seed, driver -> trace-wrapping-of(driver))`
instead of hand-building the wrap after `StandardRound.assemble()` returns.

## 9. Migration: `StandardRound`, `BatchRunner`, `LiveRound`

`StandardRound.assemble` stops being a caller-facing factory and becomes `Engine`-internal
machinery (moved onto `Engine`, or called by `Engine` — implementation task decides the
exact seam; its logic is unchanged either way, already proven correct by P0/P1's clean
review). `StandardRound.Assembly`'s public record stays as the engine-internal transport
between "barrier resolved" and "`RoundSimulator` built," but is no longer returned to
callers outside `engine.core`.

`BatchRunner.play()` and `LiveRound`'s standard-round constructor branch both move from
manually calling `scenario.toRoundSetup()` + `StandardRound.assemble()` + building their
own `RoundSimulator` + two-phase `attachSimulator`, to:

```java
var setup = scenario.toRoundSetup();
var engine = new Engine(setup, seed /*, driverDecorator for batch's trace case */);
var controller = new DummyController(); // content-free RoundStart, same as today's MatchStart
engine.submit(controller.decide(engine.advanceToNextDecisionPoint())); // MatchStart
var roundStart = engine.advanceToNextDecisionPoint(); // RoundStart
engine.submit(Side.T, controller.decide(roundStart));
engine.submit(Side.CT, controller.decide(roundStart));
while (!engine.isFinished()) engine.advanceOneTick(); // or a new runRoundToCompletion() convenience
```

Both callers' **behavior** does not change (same construction, same driver, same tick
sequence) — only **who** performs the construction changes, from the caller to `Engine`.
This is provable the same way P0/P1 proved its own refactors: the existing
`BatchRunnerTest`/`CalibrationInputsTest`/`LiveRoundTest` suites must stay green with
unchanged event hashes.

`CombatLab`/lab mode is explicitly untouched — it never derived from a `RoundSetup` and
has no `RoundStart` barrier to go through; it keeps constructing its own
`Engine(MatchSetup, ...)` legacy-style instance directly, exactly as it does after P0/P1.

## 10. Explicitly out of scope

No gameplan/tactic content (P3). No IGL designation, profile, or Leadership (P5). No
conditional calls or phase graph (P6). No personal calling cost (P7). No viewer tactic
picker UI (P8). No multi-round sequencing, opponent memory, or the
`AWAITING_ROUND_DECISIONS` loop-back actually being exercised by a second round (P9). No
economy, halftime, or BO-series scheduling (Block J). `RoundDecisionView` stays
content-free; only its contract (type + hidden-state-invariance guarantee) is P2's job.

## 11. Testing plan

Layered per IGL-prework §13.2's own categories, scoped to P2's surface:

1. **Contracts:** `RoundStart`/`RoundDecisionView`/`AcceptedInput` construction,
   immutability, `Side` exhaustiveness.
2. **Lifecycle:** legacy `Engine(MatchSetup, ...)` behavior is provably unchanged
   (existing `EngineTest`/`DecisionPointTest` pass unmodified); round-aware engine's
   phase sequence `CREATED → AWAITING_ROUND_DECISIONS → RUNNING → ROUND_ENDED →
   FINISHED`; `advanceOneTick()` throws while `AWAITING_ROUND_DECISIONS`;
   `advanceToNextDecisionPoint()`/`submit` double-call guards extend correctly to
   `RoundStart`.
3. **Barrier:** submit `T` then `CT` and `CT` then `T` produce identical journals/event
   hashes; a duplicate submission for an already-committed side is rejected without
   consuming RNG or mutating the journal; a stale (superseded) submission is rejected
   the same way.
4. **Information:** the second side cannot observe the first side's buffered decision
   before commit (hidden-state-invariance test, same pattern used elsewhere in this
   codebase); `RoundDecisionView` exposes nothing beyond `Side`/`roundIndex` in P2.
5. **Recursion/tick ownership:** a round-aware engine's `advanceOneTick()` count matches
   `RoundSimulator`'s own tick count 1:1 (no double ticks); `Tick` events are emitted
   exactly once per external `advanceOneTick()` call, matching `EngineTest`'s existing
   assertion style.
6. **Replay:** live run vs. journal replay produces an identical `contentHash()`, for
   both `BatchRunner`'s and `LiveRound`'s migrated paths, across several seeds.
7. **Integration:** `BatchRunnerTest`, `CalibrationInputsTest`, `LiveRoundTest` (existing
   suites, from P0/P1) all stay green with unchanged event hashes after the migration in
   §9 — the same "same default events" proof P0/P1 used.

## 12. Self-review

- **Placeholder scan:** no TBD/TODO; §9 leaves one explicit implementation-task decision
  (exact seam for where `StandardRound`'s logic physically lives once it's
  engine-internal) rather than a placeholder — it's a genuine "either works, pick one
  during implementation" note, not missing design.
- **Internal consistency:** §2's phase enum, §4's barrier, §5's tick delegation, and §9's
  migration all reference the same `RoundSetup`/`StandardRound.Assembly` types from
  P0/P1 with no renamed fields introduced.
- **Scope:** single implementation plan's worth of work (P2a+P2b combined, per this
  session's explicit decision) — large, but one coherent slice with a single DoD.
- **Ambiguity check:** the "which side commits first" question (§4) is resolved
  explicitly (stable `T`-then-`CT` order, independent of arrival); the "does P2 exercise
  round 2" question (§2) is resolved explicitly (no, P9's job, enum shape supports it).
