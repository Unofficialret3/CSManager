# J-08 implementation review — 2026-09-24

## Plan before implementation

Two independent pieces, matching J-prework &#167;10's own split: full-series replay
(&#167;10.2) and event-derived statistics (&#167;10.1). Both are pure consumers of what J-01
through J-07 already produce — no new `Event` types, no exhaustive-switch/exporter
changes across the codebase, since the existing event contract (`RoundLifecycle` for
round/map boundaries, `EconomyAdjusted`'s embedded `LedgerEntry` for economy, `Kill`/
`Damage`/`FireKill`/`FireDamage`/`RoundEnded` for combat) already carries every stable
identity J-prework &#167;10.1 asks for.

**Replay** (`FullMatchReplay`, `engine.replay`): a genuinely new schema, distinct from
`ReplayWriter`/`ReplayLoader`'s single-round schema 2, which it does not extend, replace
or reinterpret. Scoped to `Engine.series`, the most complete J flow and the one the
roadmap's own definition of done names explicitly ("a full BO3 ... replaying the
accepted input sequence"). Content (map pool, weapon catalog, role catalog, AI weights,
economy rules, veto rules) is fingerprinted, never re-embedded; only the seed and the
four journals J-05/J-06/J-07 already built (`vetoJournal`, `sideChoiceJournal`,
`purchaseJournal`, `matchJournal`) are — each already records *resolved* content, so
replay never depends on recomputing a recommendation from a later planner
implementation, exactly matching J-05's and J-07's own accept-vs-override journal
contracts. Reuses `FullMatchManifest` (J-01/pre-J) for the team/map-pool/format portion
rather than re-encoding it.

**Statistics** (`MatchStatistics`, `batch`; `RatingRules`, `engine.core`): a new,
J-aware reducer, distinct from the pre-J `Statistics` (which explicitly rejects
`EconomyAdjusted`/`RoundLifecycle` — a J stream literally cannot be fed to it, and it
keeps its own 1–10 bare-`PlayerId` convention with no persistent-team concept). `Kill`/
`Damage`/`FireKill`/`FireDamage`/`RoundEnded`/`RoundLifecycle`/`EconomyAdjusted` are
folded directly; `RatingRules` is a strict typed loader for the frozen snapshot's
"rating" section, mirroring `VetoRules`'s own "each section validated by its future
consumer" precedent.

## Critical review (think/critique loop before implementation)

**Does `advanceToNextDecisionPoint()` tolerate being called right after the match's
very last round concludes?** No — found the hard way, again, the same bug *class* as
J-07's `isFinished()` fix, but in a different method this time. My first replay driver
submitted both `RoundStart` decisions, then unconditionally called
`advanceToNextDecisionPoint()` to let its own internal tick loop drive the round to
completion. For every *non-final* round this works — but for the match's absolute last
round, ticking drives `roundPhase` all the way to terminal `FINISHED`, and
`advanceToNextDecisionPoint()` has no next barrier to report for that phase: none of its
`if` branches match `FINISHED`, so it falls through to "no further decision points
defined yet" and throws, rather than reporting "now finished, nothing more to do."
Fixed by ticking manually after a `RoundStart` submission (`while (!isFinished() &&
!round().isOver()) advanceOneTick();`) and checking `isFinished()` immediately after —
the exact pattern `SeriesEngineTest`/`RegulationLifecycleEngineTest` already use, which
is precisely why their loops never hit this. `advanceToNextDecisionPoint()` itself is
unchanged; the fix is entirely in how the replay driver calls it.

**Does the record-keeping of `wasTrade` matter, or does the reducer need its own trade
logic?** `Kill.wasTrade()` already exists on the event itself, computed inside
`RoundSimulator` — but it means something different: "the victim of *this* kill had
themselves gotten a kill recently," with no team awareness, serving some internal
simulator purpose. The conventional CS trade stat — "a teammate avenged my death" — is
a *different*, team-aware computation the pre-J `Statistics` already implements via
`TRADE_WINDOW_TICKS`. Reading `wasTrade()` directly would have quietly reported the
wrong metric under the right name. `MatchStatistics` versions and reuses `Statistics`'s
own constant and team-aware definition instead, with the distinction called out
explicitly in the class javadoc so a future reader doesn't make the same substitution.

**Can a fixture used for round-outcome testing (J-06/J-07's forced-plant technique)
also be used to test replay?** No, and an early replay-test draft assumed it could.
That technique moves a player's `Mover` directly and calls `RoundState.startPlant`
outside the normal per-tick decision loop entirely — nothing about *how* a round's
winner was produced is ever journaled; only round-*level* decisions (buy, tactic) are.
Replaying the journal alone can only reproduce what the journaled decisions plus normal
ticking would naturally produce — which is not what a test using that out-of-band
technique actually ran. The replay-verification fixture uses plain `Acknowledge` on
both sides every round instead: which side wins is irrelevant to what replay testing
checks, only that two independently driven engines reach byte-identical results from
identical journals. One run of this fixture happened to hit the explicit safety
abort (a real, deterministic, legitimate outcome — see next point); the test asserts
replay reproduces *whichever* outcome actually happened, not a specific one.

**Should an aborted match's replay still carry a verifiable hash?** The first `write`
draft only recorded `finalEventHash` when `isFinished() && !isAborted()`, leaving an
aborted match's replay with no hash to verify against — treating "no winner" as if it
were invalid data rather than the legitimate, deterministic outcome J-prework &#167;13
already insists it is ("never fabricate a winner... normal rules do not gain a hidden
draw cap"). Fixed to record the hash whenever `isFinished()`, aborted or not; blank is
reserved for a genuine saved-while-waiting prefix that reached neither.

## Failure cases and checks

- `FullMatchReplay.read` rejects a schema mismatch, any recorded revision/hash that
  doesn't match the caller's supplied economy rules, veto rules, weapon catalog, role
  catalog or AI weights, and a map pool missing an entry the manifest references —
  all before any engine state is constructed.
- `FullMatchReplay.replay` drives a *real* `Engine.series`, so a tampered journal entry
  (checked directly against decoded records, not via fragile JSON-text splicing) is
  rejected by the engine's own live validation — here, a corrupted veto choice pointing
  at an already-eliminated map fails `MapVetoStart`'s own "still in the remaining pool"
  check, not a bespoke replay-side check.
- Each purchase/tactic journal entry's recorded `mapIndex`/`roundIndex` is cross-checked
  against the engine's actual current round context before submission, catching a
  reordered or context-corrupted journal.
- `MatchStatistics.reduceRounds` throws if a round's event slice never emitted
  `RoundEnded` (an internal-consistency guard: every `STARTED...COMPLETED` pair the real
  engine produces always has one) and if any event references a player absent from the
  supplied roster.
- Assists require the exact existing project threshold (`ASSIST_DAMAGE`, unchanged);
  trades require the exact existing project window (`TRADE_WINDOW_TICKS`, unchanged);
  both are asserted at, one tick inside, and one tick outside their boundary.
- Fire damage/kills are tracked but never mixed into `enemyFirearmDamage`/ADR/rating
  inputs, asserted directly (a `FireKill` still counts as an enemy kill; its damage
  does not appear in the firearm-only ADR total).
- All prior J-01–J-07 tests are unmodified and still pass — both replay and statistics
  are purely additive, read-only consumers of the existing event/journal contract.

## Implemented behavior

`FullMatchReplay.write` encodes a series-lifecycle engine's setup (via the existing
`FullMatchManifest`), seed, content revisions/hashes, and all four journals as JSON;
`read` decodes and content-verifies against caller-supplied, already-loaded content;
`replay` drives a fresh `Engine.series` through exactly the recorded journals in the
engine's own decision-point order — a complete replay reaches `isFinished()`; a
saved-while-waiting prefix stops once its journals run out, correctly left pending for
a live caller to resume, with no separate code path for the two cases.

`MatchStatistics.reduceRounds` segments an event stream into completed rounds via
`RoundLifecycle` boundaries and reduces each into per-player enemy/team kills, assists,
firearm damage (enemy/friendly), fire damage (enemy/friendly, tracked separately),
survival, traded deaths and clutch attempts/wins. `aggregate` rolls completed rounds
into per-player match totals — kept as separate numerators/denominators throughout, per
roadmap J5 &#167;10.1's "never average per-round percentages" — including a multi-kill
histogram and, when `RatingRules` is supplied, the published rating. `reduceEconomy`
folds `EconomyAdjusted` events into per-player spend/awards/end-balance. `RatingRules`
loads and validates the frozen snapshot's "rating" section (weights summing to 1,
positive references, the single supported `zeroRounds: UNAVAILABLE` policy) and exposes
`rating(...)` as a pure function of already-aggregated totals.

## Controlled examples and findings

- A complete BO3 series (real `Engine.series`, harmless-combat catalog, plain
  `Acknowledge` decisions) writes, reads and replays to a byte-identical canonical event
  hash and identical series score/winner/per-map results — verified across four seeds,
  not just the one committed, after the `advanceToNextDecisionPoint()` timing bug above
  was found and fixed.
- A veto choice decoded from a written replay, then hand-corrupted to name an
  already-banned map, is rejected by `Engine.submitVetoChoice`'s own validation when
  `replay` tries to submit it.
- A replay read against a *different* economy rules revision (`simulator-mr12-v1` vs.
  the one actually used) is rejected before any engine is constructed; so is a map pool
  missing one of the manifest's referenced entries.
- Eleven synthetic event-stream fixtures (no Engine run needed — `MatchStatistics` is a
  pure fold) cover: enemy/team kills and deaths counted separately; an assist exactly at
  and one point below the damage threshold; a traded death exactly at and one tick
  beyond the trade window; a three-kill round's multi-kill histogram entry; a won and a
  lost 1v2 clutch attempt; fire damage tracked separately from, and excluded from ADR
  alongside, firearm damage; economy spend/awards/end-balance separated correctly; and
  the rating formula's exact output at each component's reference value (1.0, by
  construction) against the real frozen rules file.

## Retained limits

**Follow-up:** J-11 now provides the independent J-aware Python reducer and raw-event
reconciliation tooling. The paragraph below records the gap as it stood at J-08;
see [J-11 review](J-11-review.md) for current acceptance evidence.

The neutral Python analysis-adapter reconciliation J-prework &#167;10.1 asks for
("reconcile Java output against the neutral analysis adapter on the same complete
streams") is not done in this slice — `tools/refstats` is a substantial (~3,100-line)
pre-J Python reducer ecosystem built around the *old* event/ID conventions
`MatchStatistics` deliberately does not share; building and reconciling an equivalent
J-aware Python reducer is a real, separately-scoped effort in its own right, not
something to silently fold into this slice or skip without saying so. Clutches use one
simple definition (first lone-survivor moment; win iff that player's team wins the
round) with no simultaneous-1v1 special case. Utility damage beyond fire is not tracked
(grenades deal no health damage in this engine yet) and fire itself stays excluded from
ADR/rating inputs, per J-prework &#167;10.1's own fire/HE readiness gate. Full-match replay
is scoped to `Engine.series`; the single-map diagnostic modes
(`regulationRounds`/`economyRounds`/`fixedLoadoutRounds`) could use the identical
journal-driven technique but aren't wired up here — J-04's own review already
established their in-memory reexecution contract as sufficient until this slice, and
this slice's job was the file-format/cross-reload case the roadmap's own DoD names.
Viewer/batch UI wiring for browsing statistics or replays remains J-10, matching every
prior J slice's own scope boundary.

## Validation

`./gradlew test :engine:javadoc :batch:javadoc :viewer:javadoc :batch:installDist`
passed on 2026-09-24: **867 tests**, zero failures, errors or skips (engine 748, batch
77, viewer 21, tools 21). Javadoc warning counts unchanged from J-07 (engine 46, batch
1) — no new warnings. Focused tests: `FullMatchReplayTest` (complete-series round-trip
hash identity regardless of decisive-or-aborted outcome, tampered-veto rejection,
mismatched-rules rejection, missing-map rejection) and `MatchStatisticsTest` (eleven
synthetic fixtures covering every metric above, plus a hand-verified rating computation
against the real frozen rules file).
