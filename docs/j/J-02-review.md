# J-02 pre-implementation review — 2026-09-24

Implement a named fixed-loadout repeated-round mode on the existing Engine. It selects
one FullMatchSetup pool entry, runs a declared count on the same RNG/state/clock, and
reassembles all transient round objects. It is a lifecycle diagnostic, not regulation,
economy or a series; no score/halftime rules are implied. FullMatchSetup remains the
identity/content owner. Legacy one-round constructors and event hashes stay unchanged.

Add explicit round context (pool map index, round index, global start tick, sides),
team-keyed accepted inputs and STARTED/COMPLETED/ABORTED boundary events. Contextual
submission rejects stale rounds before buffering; direct side-only submission is
unavailable in this mode. Record team inputs in A/B order, retaining existing T/CT RNG
recommendation order. Invalid inputs must not advance RNG/ticks/journal/events.

Critical clock review found a real defect masked by one-round execution: the phase
executor initializes entry time at zero, and RestrictedRoundView uses one tick for
both elapsed-round predicates and absolute-timestamp evidence decay. Give the view
both clocks, preserve old constructors, and initialize phase entry at attachment.
Bomb timers are already fresh RoundState counters; combat/utility timestamps stay
absolute and each new simulator drops old cooldowns, projectiles and pending comms.

Learning reads only the current round's public BombPlanted fact, never prior rounds
or intent. Seeded tendency indices continue after the supplied prior. Unsupported
CT-observed priors are rejected; fixed-side diagnostic memory does not pretend to
implement halftime learning. A tick safety limit emits ABORTED, not a fake round win.

Tests must exercise two real rounds, reset identity, continuous RNG/tick ownership,
barrier pauses, reversed input order, stale/invalid input atomicity, global-vs-local
predicate clocks, actual observed memory, and explicit abort. Round-only statistics
and neutral export must reject multi-round boundary streams instead of merging them.

## Implemented contract

`Engine.fixedLoadoutRounds(setup, mapIndex, rounds, seed)` selects one map and runs
that many dependent fixed-side rounds. Submit MatchStart as before. Each RoundStart
has a fresh `roundContext()`; submit through `submit(context, teamId, decision)`.
Side-only submission and the old side-keyed journal accessor reject this mode.
`matchJournal()` exposes resolved tactic inputs in persistent team A/B order.

At a live round's end, the engine emits COMPLETED after the existing RoundEnded,
updates public-plant memory once, and pauses. `advanceToNextDecisionPoint()` prepares
the next round; if called while a repeated round is running, it drains that round
first. As with the existing protocol, requesting a decision after final completion
throws because no next barrier exists. Stepping an ended round is inert until the
next barrier is explicitly requested. Human waiting consumes no time or draws.

The shared stream carries RoundLifecycle boundaries with global ticks, pool map
index, round index and persistent side assignment. Round-only neutral export and
Statistics deliberately reject this stream; full-match reducers remain J5 work.
RoundLogFormatter handles boundaries. No viewer match mode is claimed by making its
exhaustive switch compile.

New actors, simulator, tactical/facing drivers, phase executors, utility state and
belief stores are assembled each round against the existing owning Engine. The
phase executor's initial dwell origin now starts at attachment. RestrictedRoundView
has separate elapsed-round and global ticks; confidence/utility evidence ages against
the latter, while elapsed predicates use the former. Historical constructors retain
zero-origin semantics.

The initial mode does not change sides, buy equipment, award money or implement
regulation. Its observed memory is consequently scoped to this fixed CT observer,
T opponent and map; halftime and cross-map memory remain J-06. Reexecuting accepted
inputs is tested, but serialization as a self-contained full-match replay remains
J-08. No child engine, second RNG or seed+i path is used.

## Validation — 2026-09-24

- Focused repeated-round, phase-executor and utility-evidence tests passed.
- `./gradlew test :engine:javadoc :batch:javadoc :viewer:javadoc`: passed.
- 802 Java tests (engine 694, batch 66, viewer 21, tools 21), no failures or skips.
- Seven new lifecycle tests cover two actual rounds, fresh actors, phase timing,
  shared state/RNG, arrival-order parity, invalid/stale inputs, replaying the accepted
  journal with bulk advance, abort, actual plant learning and no-plant non-learning.
- Javadocs build; existing warnings remain (46 engine, one batch).
- `git diff --check`: clean. Logs: `/tmp/csmanager-j02-focused.log` and
  `/tmp/csmanager-j02-validation.log`.

Next slice: J-03 typed economy rules and pure ledger/purchase validation. Full-match
viewer dialogs and desktop acceptance remain J-10, so no new desktop capability is
claimed from the ordinary viewer tests here.
