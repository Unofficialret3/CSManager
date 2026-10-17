# SDD ledger — plan: docs/superpowers/plans/2026-10-16-manager-step-5-persistence-economy-world.md
Branch: manager/step5a  Worktree: .worktrees/step5a  Base: 5fd8b56
Scope: Part A (Tasks 1-10) only, per user 2026-10-16. Pre-flight: Tasks 2-5 codecs consumed sequentially by 6; no conflicts found.
Task 1: complete (commit 75ea8b0, tests: DatabaseTest 4/4, engine tests pass; sqlite-jdbc pinned 3.47.1.0, verified on Maven Central)
Task 2: complete (commit bde7d48, tests: WorldCodecTest 4/4)
Task 3: complete (commit 1466297, tests: StateCodecsTest 6/6 on real 2-season funded states; note: codec code was written before its tests in one batch, tests then proved round-trip and tamper rejection)
Task 4: complete (commit d2ab782, tests: SeriesCodecsTest 5/5, adapter tests pass)
- Task 4: Ruling: ManagerMatchAdapter refactored into shared assemble(...) with public Slot/KnowledgeSource/restore(...); the snapshot is stored as its career inputs (slot attributes/disposition, caller styles, knowledge) and rebuilt against loaded content, verified by snapshotHash. CompletedSeries.restore(...) is public but demands its PreparedMatch and checks hash/winner/score/roster links; replay-based proof is the optional DEEP verifier (Task 7). MatchInputs/MapData have identity equality, so loaded-state equality is asserted on hashes and per-round career content, never on MatchInputs.
Task 5: complete (commit 39e02d4, tests: CareerCodecTest 4/4 incl. identical canonical evidence for 7 states; 2-season window: hot 349 KB vs history 5.2 MB)
- Task 5: Ruling: archived seasons are stored as their own hot document plus counts into the shared append-only history (ledger/ranking/reports prefixes verified at split) — avoids duplicating state; equality asserted via CareerReport canonical JSON because MatchInputs/MapData have identity equality.
Task 6: complete (commit b433aac, tests: SqliteCareerStoreTest 7/7 + DatabaseTest 4/4)
- Task 6: Ruling: ledger_entry gained a payload column in schema v1 (unreleased); connections use transaction_mode=IMMEDIATE so a second writer waits (busy_timeout 5s); save re-splits the whole career each time (measure in Task 10, incremental split if slow); snapshot retention keeps last 8 plus all WINDOW snapshots; older snapshots load only via the lenient CareerCodec.join(...,false) (not yet exposed by the store).
Task 7: complete (commit 2dd72c3, tests: CareerVerifierTest 4/4 incl. DEEP replay catching a forged replay with a forged digest; Migrations.migrate(conn,steps) rehearsal test)
Task 8: complete (commit faa8aa7, tests: CareerQueriesTest 4/4, store tests still 7/7)
- Task 8: Ruling: contracts and retirements get derived projection tables (contract_row, retired_player) rewritten per revision; plan's transfersOfPlayer/offersHistory became movesOfPlayer (fee-bearing moves via the seller's transfer-in booking), signingsOfClub and marketOutcomes, because decided offers keep only outcome data (no buyer/player) — richer offer history needs OfferOutcome to carry the offer (later change).
Task 9: complete (commit a9c3219, tests: ResumeDeterminismTest 1/1 — 3 child JVMs resumed from mid-season, window-start and window-after-hook, each byte-identical to the uninterrupted 2-season run; CareerRunner.resume/Checkpoint added)
Task 10: complete (commits up to eec9f41; full suite 1477/0 failures, javadoc clean, both desktop checks pass; real full-pool resume SHA equals uninterrupted run cd00a3c4…)
- Task 10: Ruling: no incremental split (save 20-40 ms at 2 seasons); CareerCli lives in persistence (manager cannot depend on JDBC); manager window autosaves every accepted stable revision. Part A done; B/C untouched.

## Part B started on branch manager/step5b (base eec9f41); Tasks 11-12 only, Task 13 is an owner gate.
Task 12: complete (commit a4dae61, tests: EconomyHarnessTest 2/2). Ruling: harness uses the REAL engine with a caller-chosen shortened format and parallelises across seeds only, instead of a simplified result source — nothing is fabricated and rules/AI/finance paths are the production ones.
- Part B: finding: EconomyHarness parallelism across seeds inside one JVM gave ~2x CPU and no speed-up (baseline 16 seeds >30 min); calibration sweeps now run one variant per process (parallel=1). Cause not investigated (engine-global contention suspected).
Task 11: complete (commit 02eadfe); measured baseline in docs/manager/evidence/step5-economy; Task 13 awaits owner decision.
