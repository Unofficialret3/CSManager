# Manager Step 5A acceptance — savegame database (technical evidence)

Status on 2026-10-16: careers can be saved to and loaded from a SQLite file, queried, verified
and resumed byte-identically. This is technical evidence only: no human acceptance of the
save/load screens, no cross-OS check, and Parts B (economy) and C (large world) of the
[Step 5 plan](../superpowers/plans/2026-10-16-manager-step-5-persistence-economy-world.md)
have **not** started.

## What exists

* New Gradle module `persistence` — the only module with a JDBC dependency
  (`org.xerial:sqlite-jdbc:3.47.1.0`, see [DECISIONS](../../DECISIONS.md)). `engine` and `manager`
  stay free of it.
* `manager/.../persistence/` — pure codecs. A career is split into a **hot document**
  (current and archived seasons without history) and **append-only history rows**
  (ledger, results with replay journals, ranking, development reports, season journals,
  market decisions). Archived seasons store only counts into the shared history.
* `SqliteCareerStore` — one transaction per accepted revision, never an older revision over a
  newer one, idempotent for the same revision, running series refused, content fingerprint and
  digests checked on load. `CareerVerifier` (QUICK/DEEP with engine replays) and
  `CareerQueries` (contracts, fee-bearing moves, signings, ledger window, season results,
  market decisions, retirements). `CareerCli` runs a headless career with `--db`/`--resume`.
* `ManagerController` autosaves every accepted revision at a stable boundary and shows a save
  failure instead of hiding it; the manager window starts with a saved-careers dialog.

## Verification

* Full `./gradlew test :manager:javadoc :persistence:javadoc :viewer:javadoc` — see the result
  line at the end of this file; both desktop smoke checks were run (the manager check now
  also saves, loads and compares a finished month).
* Codec round trips run on **real** states of a scripted funded two-season career, including
  debt and game over, with byte-identical re-encoding and identical canonical career evidence.
* `ResumeDeterminismTest`: three separate JVMs resumed from a mid-season save, a
  window-start save and a post-market-actions save; each produced the same
  `career-summary.json` bytes as the uninterrupted two-season run.
* Tamper tests: a changed digest, ledger amount, event hash, report, deleted ranking row, other
  engine content, newer schema version, injected failure at three points of a save, a second
  writer, and a replay forged together with its digest (caught by the DEEP check only).

## Real full-pool evidence (funded test card, seed 42, `-Xmx768m`, nothing else running)

`CareerCli --seasons 2` saved at every window and at the end (206.51 s, peak RSS 622,084,096 B);
a **new process** then ran `--resume <id> --seasons 3` (118.79 s, peak RSS 664,076,288 B).
The resumed `career-summary.json` has SHA-256
`cd00a3c4904da8edf04458bd560896bf6e18af40e56f3c894f1888a1aa0e400f` — identical to the
uninterrupted three-season run recorded in [Step 4 acceptance](STEP-4-ACCEPTANCE.md).
The savegame after three seasons (84 series with replay journals) is 14,958,592 bytes.

## Cost measured on the two-season test career (shortened series)

| Season | Save | Unchanged save | Load | Hot document |
|---|---:|---:|---:|---:|
| 1 | 40 ms | 8 ms | 373 ms | 162,410 chars |
| 2 | 20 ms | 15 ms | 680 ms | 348,683 chars |

The hot document stays at about 7 % of the history (349 KB vs 5.2 MB of history payload after two
seasons). Every save currently re-encodes the whole career; an incremental split is not needed
at this size but will be at 50 teams (Step 5C).

## Known limits

* Saving is refused while a series runs; closing the window mid-series loses that series.
* Only the latest snapshot is loadable through the store (older ones are kept as restore points;
  `CareerCodec.join(..., false)` reads them, but no rollback command exists).
* Decided offers keep outcome data only; the plan's `offersHistory` became `marketOutcomes`,
  `signingsOfClub` and `movesOfPlayer` (fee-bearing moves).
* `MatchInputs`/map objects have identity equality, so "equal" is proved through hashes and the
  canonical evidence, not `equals`.
* No human acceptance of the continue/delete dialog; the delete confirmation and the content-
  mismatch message are untested UI.

## Result line

`./gradlew test :manager:javadoc :persistence:javadoc :viewer:javadoc`: BUILD SUCCESSFUL in 14 m 2 s, **1,477 tests, 0 failures**, javadoc without warnings.
`:viewer:managerDesktopSmokeCheck` (including the save/load round trip) and `:viewer:matchDesktopSmokeCheck` passed (automated, no human acceptance).
