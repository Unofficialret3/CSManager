# Gate 5 final acceptance progress — 2026-10-10

Base: Gate 4 closure 0f20b05, merged into local main. Gate 5 branch: gate5/final-technical-acceptance.

- Gate 4: owner explicitly accepted unchanged baseline with recorded limitations; reviewed and merged; merged tests pass.
- Owner Gate 5 revisions: macOS technical acceptance, real cross-OS CI deferred due unavailable authenticated access. Retire obsolete 10,000 full matches / five minutes claim; measured full-match costs and existing spatial budgets apply.
- Regression: active BO5 seed 4240010000 ended 2–2 because the fourth picked-map side choice skipped REMAINING. New SeriesEngineTest failed before the fix. Require membership in remaining pool before consuming that veto step. Full suite: 1,182 tests, zero failures.
- Desktop regression: editor smoke assertions passed but Platform.exit during animation pulse caused toolkit failure. Reproduced independently; queue exit on next event turn. Exact failing check now passes. No product/UI policy changes.
- Final original-source tests and lifecycle evidence remain retained, including rejected BO5 output. Final frozen BO1/BO3/BO5 cohorts run against rebuilt jars, with Python event/ledger/score reconciliation.
- Performance protocol: generated/gate5-20261010/PROTOCOL.json. Three isolated JVM runs, existing CPU/tick and footprint budgets. Manager batch: 20 BO1 + 10 BO3 at two workers; exported-output overhead included. Initial overlapping benchmark excluded from final verdict.
- Real-window pulse observations are test-only and read-only; report measured responsiveness without claiming all workload/hardware coverage.
- Final source/content/executable pins: generated/gate5-20261010/final-source-content.json.
- Final orchestrator: generated/gate5-20261010/run_final.py. Completion marker required before acceptance.

Gate 5 is closed locally under the owner-revised scope. No cross-platform or 10,000-full-match result is claimed.

Final lifecycle cohorts now pass: 20 BO3, two BO5 and one forced BO1 per active map, each serial/parallel/replay identical and independently reconciled. All 20 BO3 signatures remain equal to the pre-BO5-fix cohort. Final Python: 120 tests OK, one optional pandas-dependent CSV skip. Final five real-window checks pass. Pulse observations include startup/manual/replay gaps outside decision dialogs; they are not a workload-specific latency guarantee. Isolated performance comparisons pass; final report and portable evidence are archived.

Final closure: [REPORT.md](REPORT.md). All 30 timed manager outputs independently reconciled through their exact recorded replays; every original export is byte-identical. The CLI/raw-evidence verification mismatch and its corrected continuation are preserved. All original CPU/wall/footprint/atlas-generation budgets pass. Separate sampled allocation profile preserves eight fixture event hashes. Actual cross-OS verification remains deferred; Gate 6 human review remains open.
