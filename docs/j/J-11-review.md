# J-11 — map-independent technical acceptance

## Plan before implementation — 2026-09-25

Scope approved by the user: perform acceptance work that can run without their new
maps. Do not edit maps/tactics or promote diagnostic-pool results to final map,
balance, calibration or human play-feel acceptance. Preserve existing J-09/J-10 work.

1. Add an opt-in, versioned neutral full-event export and Java reducer results. Keep
   this separate from normal match output: raw streams can be large. Export every
   emitted event in order, stable identities, real contexts, rating inputs and final
   ledger/score truth. Include canonical event text so Python independently verifies
   that the exported stream hashes to the engine's reported event hash.
2. Implement an independent Python reducer for completed-round/player/economy totals.
   Reconcile every Java per-round/aggregate field, including firearm versus fire,
   assists, team kills, trades, clutch attempts, multikills and project rating. Validate
   ledger arithmetic across debits/caps/resets against final engine balances. Add
   hand-worked edge cases and live Java→Python parity; do not import Java totals as
   Python inputs or merely translate a precomputed CSV.
3. Add a reusable acceptance runner. Each independent series gets its own session;
   compare serial execution, parallel execution across seeds only, and one-tick replay.
   Retain deterministic ordered signatures, accepted replays and neutral reconciliation
   inputs. Bound parallelism to avoid exhausting memory with many full event streams.
4. Strengthen invalid-input tests with untouched twins and downstream hashes/journals
   (implicit RNG progression check), and compare opposite team submission order.
   Reuse existing real lifecycle/OT fixtures rather than fabricate acceptance through
   direct score edits. Cover production rules in the cohort.
5. Extend the existing Linux/Windows/macOS CI matrix to emit and compare full-series
   canonical signatures and run the Python reconciliation. Local macOS success is
   not cross-platform evidence; remote execution remains pending until CI runs.
6. Freeze executable/data hashes and a protocol before the 20-series diagnostic smoke
   cohort. Fresh seeds 1101100000–1101100019, BO3, current bundled diagnostic pool,
   real MR12/MR3 rules, default policies, no tuning. Replays use budget 1; original
   runs budget 2,000. Report failures/aborts, lengths, OT, side/outcome counts, ledger
   summaries and limitations. This is not a precision-powered behavioral experiment.
7. Run Java/Python/Javadocs and relevant actual desktop checks; document passed,
   failed and deferred gates. Larger policy/pressure/G/H5 calibration and final
   custom-pool review remain deferred until representative maps are available.

## Critical review before implementation

- A reducer reading Java aggregates can agree with itself. Python must read raw events
  and have independent, hand-calculated boundary fixtures; compare all raw counts and
  denominators, not just rounded ratings.
- A neutral projection could drop the very event exposing a bug. Export every event,
  preserve canonical text and verify count/hash. Reject unknown event types/schema.
- Reset may reduce cash: awards minus purchases alone cannot reconcile final balance.
  Check every signed applied delta, including negative resets and team-kill debits.
- Rounds/maps in a series are dependent. Retain per-series outcomes; descriptive round
  distributions are not independent samples or confidence intervals.
- Parallel results must preserve input-seed ordering and never share an engine/RNG.
  Use bounded parallelism across independent series; keep canonical signatures free
  of wall-clock timing, paths and OS line endings.
- Working maps may change concurrently. Freeze actual built jars before running, hash
  those jars and source inputs, and never rebuild during the cohort. Do not write any
  map/tactic content. CI should compare same-commit artifacts, not assume a local hash
  proves Windows/Linux identity.

Disproof criteria: a rejected input changes a twin's downstream stream; reversed team
submission order changes events/journals; serial/parallel/replay mismatch; raw export
hash differs; any Python metric or ledger balance disagrees; abort silently reported
as acceptance; cross-platform success claimed without observing all OS results.

## Implemented work and review findings

- `MatchEvidence` emits an opt-in, versioned gzip JSONL header and **every** event's
  structured record and canonical text, plus separate Java reducer expectations.
  The existing compact match export is unchanged except for correct zero-round abort
  reporting. No map or tactic file was edited.
- `tools/refstats/full_match.py` independently computes every per-round/player/economy
  field, then reconciles against Java. It verifies raw event count/hash, signed ledger
  continuity and final engine balances, map winners and series score. Hand-worked
  fixtures cover assist/trade boundaries, team damage/kills, fire distinctions, side
  swaps, clutch/multikill aggregation, negative resets, capped rewards and an aborted
  tail. A live BO3 test deliberately corrupts Java totals and raw ledger data and
  requires rejection. This closes the J-08 neutral-reducer gap; it is not a
  professional-demo calibration adapter or a realism claim.
- `MatchAcceptance` uses one engine per series, serial budget 2,000, parallel budget
  37 and replay budget 1. Two parallel workers operate across seeds only. Ordered
  signatures include canonical events, every Java metric and **the full serialized
  accepted-input replay**, not only outcomes. The Python wrapper freezes installed
  jars, source hashes, Java version and protocol before running, then verifies the
  executable remained unchanged.
- The strengthened untouched-twin fixture checks state/hash/journals immediately after
  rejected veto, buy, recorded-buy and tactic inputs, then compares the complete run,
  accounts, score, journals and final RNG draw against a twin with reversed team input
  arrival. Existing regulation/OT, carry/reset, timer/readiness and override replay
  fixtures remain in the full regression suite.

### Finding 1: zero-round safety abort could not be exported

`MatchExport` called the aggregate reducer even when no round had completed; that
reducer correctly rejects an empty input. The consumer now writes empty player rows,
an aborted status and real ledger/replay/event evidence. A one-tick safety-limit
production fixture verifies this path. No winner or completed round is invented.

### Finding 2: event equality concealed replay provenance loss

The first predeclared cohort attempt stopped on its first series: a strict full replay
hash comparison failed despite equal events/statistics. A field-by-field comparison
found **134 differences, all origin fields**, changing RECOMMENDED to OVERRIDE. Both
replay consumers re-submitted resolved inputs using the public explicit-input APIs,
which correctly label ordinary live submissions as overrides.

Fix: recorded-purchase and recorded-veto entry points retain recorded provenance while
reusing the same validation/atomic commit. Origins remain reporting metadata and never
influence legality; replay still uses resolved recorded actions and never recomputes
recommendations. Invalid origin-key sets and invalid purchases reject without partial
mutation. Both immediate and paced replay use the fix; their journals and serialized
replays now retain origins. A resumed prefix consequently preserves its original
provenance too. The full replay hash check was **not** weakened.

The failed attempt's manifest, failure log and diagnosis are retained with the evidence.
The same declared seeds were rerun using freshly frozen corrected jars. No seed was
replaced and no simulation/policy parameter was tuned. Event semantics, RNG draw order
and replay schema are unchanged.

### Finding 3: immediate replay validation lagged behind paced replay

The final public-API audit found that `FullMatchReplay.replay` returned on a missing
journal even when the recording declared a completed final hash, did not reject an
unused suffix, and did not check the recorded map on a side choice. The paced
consumer already rejected these cases. Immediate replay now requires either complete
journal consumption plus the final hash, or a truly exhausted hashless prefix; it also
validates the side-choice map. Regression tests exercise truncated completion, extra
input, wrong side-map and a valid prefix through the immediate API.

This validation-only correction was made **after** the frozen 20-series cohort. That
cohort's exact manifest/evidence is preserved unchanged; its runner uses the already
strict paced consumer, so the corrected immediate method was not on its execution
path. A separately frozen three-seed post-audit run checks the final executable against
the retained same-seed CI-profile signatures: **all event/statistics/full-replay
hashes remain identical**, and Python reconciliation passes. The final full Java suite
and Python suite also pass (same 888 and 49+1 counts). Logs:
`/tmp/csmanager-j11-api-final.log`, `/tmp/csmanager-j11-python-post-audit.log`,
`/tmp/csmanager-j11-post-audit.log`. The open cross-OS gate remains open.

## Cross-platform gate

The existing CI matrix now runs three BO3 seeds (1101101000–1101101002) on each of
Linux/Windows/macOS, including parallel/replay and independent Python reconciliation.
A dependent job downloads only that workflow's artifacts and requires all three OS
signatures to match. Tests verify that missing or mismatched artifacts fail closed.

**Remote cross-OS execution is pending.** These uncommitted changes have not been
pushed or run on GitHub Actions. Local macOS execution of the same three-seed profile
passed, with retained signatures; that is evidence for one OS only. Nothing here marks
the Windows/Linux/macOS acceptance gate complete before those real results exist.

## Completed local verification

- **888 Java tests**, zero failures: engine 756, batch 90, viewer 21, tools 21.
  `./gradlew test :engine:javadoc :batch:javadoc :viewer:javadoc :viewer:matchDesktopSmokeCheck :viewer:desktopSmokeCheck :viewer:tacticsDesktopSmokeCheck`
  passed after the provenance fix, including the immediate replay API's full-journal
  round trip. Engine's 46 pre-existing Javadoc warnings remain; batch/viewer add none.
- `python3 -m unittest discover -s tools/refstats -t . -v`: **50 tests, 49 passed,
  one optional skip** (`test_archive` CSV integration needs demo requirements).
  The new live full-match golden test is mandatory and passed, not skipped.
- All three real desktop tasks passed, including manual veto/side, rejected purchase,
  tactic override, automatic play, replay and reset. The desktop event hash remains
  `223a3fa0124047f153fbc9c54ff4eea23d058f4faba6d3f85c2ff322eb70f552`.
  JavaFX's existing unnamed-module startup warning remains.
- **20 independent BO3s**, seeds 1101100000–1101100019, frozen diagnostic content:
  **1,289 completed rounds, 105 OT rounds in 14 series, zero aborts**. Every serial,
  parallel and one-tick replay event/statistics/full-replay signature matches. Python
  reconciles every series, all Java fields, signed ledger continuity, final balances
  and scores. Frozen jars were rehashed unchanged at completion.
- The separate local three-seed CI profile also passed all comparisons and Python
  reconciliation. This does not close the remote cross-OS gate.

The cohort is a mechanical smoke, not a new calibration fit. There were only **two
BOMB_DEFUSED** endings among 467 plants (465 explosions), and no capped awards.
These sparse/absent observed cases remain visible. Defuse/cap correctness also has
controlled regression coverage; that does not make this distribution representative.
Detailed series/round counts, spending, utility and outcome descriptions are in
[the retained evidence](../../data/calibration/2026-09-25-j11/README.md).

Local logs: `/tmp/csmanager-j11-final.log`, `/tmp/csmanager-j11-python-final.log`,
`/tmp/csmanager-j11-cohort-final.log`, `/tmp/csmanager-j11-ci-macos.log`. Large raw
streams and frozen executable copies remain local; one raw OT-containing series,
all accepted replays, compact reports, signatures and exact artifact hashes are retained.

## Acceptance gate ledger

| Gate | Observed status |
|---|---|
| Real lifecycle, legal/invalid inputs, carry/reset, OT, global/local clocks | Local Java regression suite passed; existing controlled lifecycle fixtures retained. |
| Failed inputs preserve state/journal/RNG; reverse team arrival | Untouched real-series twin passed, including final RNG draw and accounts. |
| Paced/automatic/reset/override/prefix replay | Session regressions and actual desktop smoke passed; provenance retained. |
| Independent statistics/economy/score reconciliation | Completed for all 20 cohort series, plus independent boundary fixtures and live golden test. |
| Serial versus parallel independent series and one-tick replay | All 20 event/statistics/full-replay signatures identical. |
| Twenty-series crash/hang/abort smoke | Completed; zero aborts. |
| Linux/Windows/macOS identity | CI implemented; local Mac profile passed; remote OS comparison **pending**. |
| Seven authored maps, B-site tactic coverage, human play review | Deferred to the user's map work and final review. Diagnostic aliases do not count. |
| Large economy-policy/pressure/G/H5 confirmation campaigns | Deferred to representative maps and a separately frozen protocol; no coefficients tuned here. |
| Final approved-pool batch/viewer BO3 and whole-J sign-off | Open until the preceding map/calibration/human and cross-OS gates are resolved. |

**Handoff:** finish authored map/tactic coverage, freeze that pool, run the same
mechanical tooling against it, observe the real CI OS comparison, predeclare the
map-appropriate behavioral/reference cohorts and perform the human play review.
Do not start manager work automatically. J-11's local technical work is complete;
this is deliberately not a whole-J or professional-realism sign-off.
