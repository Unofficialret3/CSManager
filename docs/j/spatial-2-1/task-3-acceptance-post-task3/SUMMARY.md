> **Superseded (historical).** This is a measurement at commit `428a30b`. Its CPU/wall breach was later shown to be measurement contention, and its memory finding was resolved. For the current state see `docs/j/spatial-2-1/task-6-performance-fix/SUMMARY.md` and `docs/j/spatial-2-1/task-6-allocation/README.md`.

# Post-Task-3 performance/budget measurement — 2026-09-27

Measured by the controller (not a subagent) at commit `428a30b` (end of Task 3, before
Task 4), in an isolated `git worktree` at `/tmp/csmanager-perf-428a30b` — separate from
the live working tree, which had Task 4's implementer actively editing files at the time.
Machine was quiet (load average ~4-5, no runaway foreground process, unlike the earlier
invalid run during a Wine/Windows game at 100%+ CPU). Same frozen protocol as Task 1's
baseline: seeds 210100-210107, one warmup + three measured repeats per fixture,
`-Xms512m -Xmx2g -XX:+UseSerialGC`, `/usr/bin/time -l` for peak RSS.

All 24/24 measurements completed; every fixture's three repeat event hashes were
identical. This is a valid measurement, not noise — unlike the earlier
`baseline-rss-unavailable`/contended run.

## Result: real budget breach

| fixture | CPU/tick ratio vs. baseline | wall/tick ratio vs. baseline |
| --- | --- | --- |
| Map1-BO1 | 1.03 | 0.87 |
| Map2-BO1 | 1.42 | **1.70** |
| Map3-BO1 | 1.29 | 1.32 |
| Map4-BO1 | **1.58** | **1.96** |
| Map5-BO1 | 1.20 | 0.98 |
| Map6-BO1 | 1.33 | 1.32 |
| Map7-BO1 | 1.29 | 1.28 |
| active-BO3 | 1.02 | 1.01 |

Budget: every fixture must individually stay <=1.35x baseline median CPU/tick and
wall/tick. **Map2-BO1 and Map4-BO1 breach this** (Map4 nearly 2x on wall/tick).

- Peak RSS: baseline 321,552,384 bytes (306.7 MiB) -> current 840,941,568 bytes
  (802.0 MiB). Delta +495.3 MiB against a budget of <=+128 MiB. **~4x over budget.**
  This is not attributable to system noise: RSS is not sensitive to concurrent CPU
  contention the way timing is, and the machine was quiet for this run.
- Cold load also roughly doubled: CPU 1101ms -> 2483ms, wall 507ms -> 1335ms (no
  explicit numeric budget existed for cold load specifically, but this is a real,
  large increase worth investigating alongside the RSS growth — likely the same
  root cause, e.g. atlas/objectives resolution at `MatchInputs` load).
- Round/tick counts changed per fixture (expected — Task 3 changed AI behavior,
  e.g. Map5 went into a 41-round OT vs. 23 originally). The CPU/tick and wall/tick
  ratios above are already per-tick normalized, so this alone does not explain the
  breach; Map2's fixture actually had FEWER ticks than baseline (9295 vs 12741) and
  still shows a 1.70x wall/tick ratio, meaning real per-tick work increased.

## Disposition

Per user decision (2026-09-27, asked via AskUserQuestion after this measurement):
continue Tasks 4-6, root-cause and fix this as part of Task 6's controlled-integration
/ performance-acceptance pass, once the design is otherwise complete and stable. This
is NOT a silently-accepted regression — it is a real, measured, tracked open finding
that must be resolved (optimized, or an explicit owner scope decision on the budget)
before §2.1 can be called closed. Root cause has NOT yet been investigated (would
require heap/allocation profiling, e.g. JFR or an async-profiler run) — do not assume
a specific cause (atlas caching, diagnostic snapshot retention, replay retention, or
something else) without profiling data.
