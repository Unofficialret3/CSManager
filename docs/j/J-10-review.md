# J-10 — shared full-match consumers and map validation

## Plan and critical review before implementation — 2026-09-25

1. Add `MatchInputs` and an explicit JSON match-pool configuration. Bundle a clearly
   labeled diagnostic seven-slot pool made from the existing control/Map1 geometry;
   do not pretend these aliases are seven authored/approved maps. Real configurations
   may supply seven distinct maps, tactics and rosters. Validate before starting.
2. Add a shared `MatchSession` consumer in batch (already a viewer dependency). It owns
   exactly one existing Engine.series, caches the pending barrier, and advances a bounded
   number of ticks. Live/fast/instant differ only by this tick budget. Team A is human;
   other-team decisions use cached recommendations. No engine AI/weights are retuned.
3. Add CLI full-series and replay modes, complete-match CSV statistics/economy and map
   diagnostics. Keep existing independent-round CLI behavior. Accepted-input replay is
   stepped by the same session driver, including overrides; validate contexts/actors,
   missing/extra inputs and final hash. Reset uses original setup and seed.
4. Add a dedicated full-match desktop window reachable from the existing viewer and
   directly launchable. Show score/sides, own money/loadouts, buy explanations, tactics,
   veto/side choices, final stats, save/load replay, pause/step/speed/auto/reset. Human
   decisions must block every playback speed. Explicit purchase editing uses validated
   item/payer/recipient controls, not an arbitrary text protocol.
5. Report real-loader geometry validity, spawn/site reachability, path travel/rotation
   times, an explicitly defined alternate-route probe and tactical coverage. Export
   actual per-round encounter timings from real matches. Preserve arena_01 unchanged.
6. Test shared-driver pacing, invalid-input atomicity, replay/reset, partial prefixes,
   opponent-data boundaries, and actual JavaFX dialogs. Run Java/Python/build/Javadocs
   and an opt-in desktop smoke check. Record gaps separately from implemented mechanics.

Critical checks:

- Engine.advanceToNextDecisionPoint can drain a running round and cannot be called twice
  at a pending barrier. The consumer must cache the point and tick running rounds itself.
- Cached engine recommendations contain both teams. Decision panels receive only the
  controlled team's projection. An optional omniscient map is explicitly labeled debug;
  opponent economic information never appears in the buy/tactic panel.
- Complete saves must verify the recorded hash; prefixes cannot quietly become truncated
  complete replays. Save only at complete barriers or completion, never mid-tick/half-buy.
- Existing full replay only drains immediately. A paced replay consumer must apply the
  recorded journals through real validators, without generating replacement decisions.
- Seven repeated geometry slots enable lifecycle/UI testing, not map-pool acceptance.
  Route diagnostics and encounter histograms do not certify play quality or balance.
- The old round renderer owns its own engine. Reusing that owner would reseed each round;
  the new window renders the existing session instead.

Disproof criteria: different event hash across budgets or reset; ticks advancing while
human input is pending; changed ledger/journal on invalid purchase; hidden enemy spend
shown before round start; ignored replay suffix/truncation; unreachable map accepted as
play-ready; desktop controls tested only as mocked handler calls.


## Implemented result

`MatchInputs` loads strict pool configuration and real catalogs/maps/tactics;
`MatchSession` owns the shared paced series lifecycle. `MatchCli` adds a separate
`match` command without changing independent-round semantics. `MatchExport` writes
final player/economy/round/encounter reports and accepted-input replay. `MapReadiness`
validates required connectivity and reports actual loaded routes/objectives.

`MatchApp` is launched by `:viewer:matchRun` or the old viewer's **Open full match**.
It offers BO1/3/5, seed/pool loading, persistent own-team ledger/equipment, series/map
score, sides/round/OT, veto/side/purchase/tactic dialogs, auto mode, four tick budgets,
pause/step/reset, replay save/load and prefix resume. Rejected purchases remain editable
without ledger/journal mutation. Own-team decision projections exclude opponent cash
and recommendations. The map defaults to own actors and a public planted-bomb marker;
optional omniscient rendering is explicitly debug. This is a minimal match map, not
all combat-inspector overlays from the independent-round debugger. Final aggregate
statistics show both teams after completion.

No new engine playback mode, reseeding, combat/AI tuning or match-parallel execution
was introduced for J-10. J-09 engine changes already present in the working tree remain
separate in purpose. CLI multi-series runs are sequential independent samples.

## Critical review and corrections

1. **Pacing can accidentally drain a whole round.** Cache pending decisions and tick
   active rounds directly. Tests compare budgets 1, 17, 1,000 and 100,000 across maps
   and reset; every human barrier stops even a large budget.
2. **Replay context equality can reject valid overrides.** A production-path override
   replay test exposed that schema-2 contexts serialize map/round indices but decode
   placeholder side/tick fields. Validate the serialized indices, actor, veto step and
   action; submit with the actual reconstructed engine context. Sides/time derive from
   lifecycle state. No new replay schema or invented serialized evidence is claimed.
3. **Valid prefix versus corrupted completion.** Complete saves carry a final hash;
   reject missing/extra journals, duplicates and mismatched hashes. A valid prefix ends
   only after all journals are consumed, then pauses for explicit resume. Manual input
   cannot replace choices during replay. Save only at a pending barrier or completion.
4. **GUI tests must exercise dialogs.** The first real-window smoke stalled with the
   blocking dialog lifecycle invoked from animation playback. Nonblocking dialog show
   plus completion handlers and explicit engine pause resolved the stall. Final tests
   click actual veto, side, invalid/valid buy and tactic controls, complete a series,
   replay accepted overrides and reset. They verify own-only account text as well.
5. **Map aliases are not authored maps.** The explicit diagnostic flag permits aliases;
   real configs require original IDs and seven distinct geometry hashes. Connectivity
   and midpoint-avoidance are necessary diagnostics, not proof of fun, balance or
   complete strategy coverage. Both existing geometries lack a T B-site execute.

## Validation — completed 2026-09-25

- `./gradlew test :engine:javadoc :batch:javadoc :viewer:javadoc :batch:installDist :viewer:installDist`
  succeeded: **886 Java tests**, zero failures (engine 756, batch 88, viewer 21, tools 21).
  Nine new batch tests exercise the real loader/session/CLI/export paths, including
  complete and prefix overrides, invalid-input atomicity, suffix/truncation rejection,
  reset and pacing parity. A missing return tag in Inputs.roles was then corrected.
- `./gradlew :viewer:matchDesktopSmokeCheck :viewer:desktopSmokeCheck :viewer:tacticsDesktopSmokeCheck -PmatchSnapshot=/tmp/csmanager-j10-desktop-final.png`
  succeeded for all three actual-window checks. Full-match manually overridden run
  and paced replay hash:
  `223a3fa0124047f153fbc9c54ff4eea23d058f4faba6d3f85c2ff322eb70f552`.
  Existing JavaFX unnamed-module startup warning remains; checks passed.
- `python3 -m unittest discover -s tools/refstats -t . -v`: 42 tests, 41 passed,
  one optional dependency skip. This is legacy-reference regression coverage, not the
  still-missing J-aware neutral export adapter.
- BO3 seed 42 and BO5 seed 43 completed 53/61 rounds without abort. Their one-tick
  replays reproduce every result/statistics/economy/round/encounter output byte for byte.
  Protocol, hashes, original replays, CSVs and map reports are retained in
  [2026-09-25-j10](../../data/calibration/2026-09-25-j10/README.md).
- A real CLI BO1 seed 101 is additionally exercised by MatchCliTest, including
  one-tick replay equality and overwrite rejection.

Local logs: `/tmp/csmanager-j10-full.log`, `/tmp/csmanager-j10-desktop-final.log`,
`/tmp/csmanager-j10-python.log`; snapshots/logs are disposable local diagnostics.
Retained evidence and automated tests are the reproducible record.

## Status and remaining gates

J-10 consumer integration and diagnostic tooling are implemented. **J6/whole-J
acceptance is not complete.** Seven real authored maps, T B-site tactical coverage,
human map/play-feel approval, the J-08 neutral reference adapter and broader J-11
acceptance/calibration remain explicit work. Composure coefficients are still
uncalibrated. The two series above are mechanical checks, not a balance campaign.
