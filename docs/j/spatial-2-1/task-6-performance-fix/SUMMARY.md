# Task 6 performance fix — evidence summary (corrected)

Covers the Task-6 performance-acceptance pass for spatial AI section 2.1: root-causing
and fixing the CPU/RSS/footprint budget breach measured at the end of Task 3 (commit
`428a30b`, see `docs/j/spatial-2-1/task-3-acceptance-post-task3/SUMMARY.md`). Two
code changes were made and independently reviewed as Approved:

- `c6fb239` - compile `JsonParser` validation regex patterns once instead of
  per-call, to cut cold-load peak RSS.
- `37e9620` - share one `String` per distinct JSON object key within a parse,
  instead of allocating a fresh `String` per occurrence.

This file corrects the written narrative that originally accompanied that fix. No
code, measurement, or already-committed raw evidence file (`measurements.json`,
`time.log`, `profiling/*`) was changed to produce this correction - only the
interpretation of data that was already gathered and committed under
`docs/j/spatial-2-1/task-6-performance-fix/`. All figures below were recomputed
directly from those files.

Protocol (frozen, same as Task 1/3): fixtures Map1-BO1..Map7-BO1 + active-BO3,
seeds 210100-210107, 1 warmup + 3 measured repeats per fixture, single JVM per
run (`-Xms512m -Xmx2g -XX:+UseSerialGC`, Java 25.0.1+8-27, macOS aarch64),
`/usr/bin/time -l` for peak RSS / peak memory footprint. Budget: CPU/wall per
tick <=1.35x baseline median per fixture; peak RSS/footprint delta <=+128 MiB
over baseline; atlas retained bytes <=32 MiB.

## Evidence inventory

| label | commit | runs | role |
| --- | --- | --- | --- |
| `before-692413b` | 692413b | 1 | early informal pre-fix snapshot (single-run, superseded as *the* baseline by `rebaseline-47c89c7`) |
| `rebaseline-47c89c7` | 47c89c7 | 4 | current baseline used for the corrected before/after comparison |
| `after-c6fb239` | c6fb239 | 2 | intermediate fix (regex compile-once only) |
| `after-37e9620` | 37e9620 | 3 | final fix (regex compile-once + key-string sharing) - used as "after" for headline numbers |
| `after-worktree-run0` | c6fb239 (see below) | 1 | supplementary - provenance resolved, folded in as c6fb239-state evidence, not pooled into the final-code median |
| `recheck-428a30b` | 428a30b (pre-fix) | 1 | re-verification of the Task-3 CPU/wall breach under the frozen protocol |
| `profiling/` | mixed | - | NMT, JFR alloc, GC logs, heap histograms |

## Correction 1 - footprint margin was overstated

The original report used a baseline-footprint figure of 283.0 MiB (one run) and
claimed "+121.2 MiB, passes" with an implied ~7 MiB margin. The retained
rebaseline evidence is four runs, not one:

| run | peak memory footprint |
| --- | --- |
| `rebaseline-47c89c7-run1` | 283.0 MiB |
| `rebaseline-47c89c7-run2` | 289.2 MiB |
| `rebaseline-47c89c7-run3` | 266.1 MiB |
| `rebaseline-47c89c7-run4` | 276.6 MiB |
| median | 279.8 MiB |

Final-code (`37e9620`) footprint:

| run | peak memory footprint |
| --- | --- |
| `after-37e9620-run1` | 404.2 MiB |
| `after-37e9620-run2` | 410.2 MiB |
| `after-37e9620-run3` | 389.0 MiB |
| median | 404.2 MiB |

Corrected delta: 404.2 - 279.8 = +124.4 MiB, against the +128 MiB budget.
This passes, but by 3.6 MiB, not the ~7 MiB implied originally.

Critically: `after-37e9620-run2` alone is 410.2 MiB, i.e. +130.4 MiB
against the corrected 279.8 MiB baseline median - individually over budget.
So "footprint passes" is true only as a statement about the median of 3 runs;
1 of those 3 individual runs fails. The original write-up rounded this away.

## Correction 2 - the remaining gap is not primarily JIT/C2 attribution

The original report attributed most of the remaining RSS/footprint gap to
JIT/C2 compiler memory. The NMT and per-tick heap-pool-peak evidence do not
support that as the primary driver.

NMT Compiler arena (`profiling/nmt-baseline-47c89c7.txt` vs
`profiling/nmt-c6fb239-run1.txt`, `Compiler` tag, arena peak):

- baseline: peak=39,625,504 bytes (~39.6 MB)
- c6fb239: peak=58,407,072 bytes (~58.4 MB)
- difference: ~+18.8 MB (~19-20 MiB) - real, but small next to the overall gap.

Java heap-pool peak (`heapPoolPeakBytes`, sampled every repeat in each
fixture's `measurements.json`, cumulative within the single-JVM run - so the
value climbs across fixtures and the run's own max is the relevant figure):

| state | min (early fixture) | max (end of active-BO3) |
| --- | --- | --- |
| `rebaseline-47c89c7` (baseline) | ~148.3 MiB | ~203.5 MiB |
| `after-37e9620` (final fix) | ~196.0 MiB | ~290.8 MiB |

That's roughly +48 to +87 MiB of extra Java heap retained at peak, i.e.
2.5-4.5x larger than the ~19 MiB JIT-arena difference. The heap-pool peak
is the larger contributor to the RSS/footprint gap, not the compiler arena.

This is consistent with genuinely higher per-tick allocation in the AI code
Tasks 3-5 added - `SpatialEvaluator.score`, `GeometryFacingPlanner.desiredFacing`,
and `TacticalAi.reviewDestination` are the large/hot methods in that path (see
`docs/j/spatial-2-1/task-1-checkpoint.md` and `planning-audit.md` for where
these sit in the design) - retained under `-XX:+UseSerialGC -Xms512m` until a
full GC reclaims it. This is not something JIT tuning would fix. It is a
real allocation-rate increase in application code, and the only lever that
would meaningfully close the remaining gap is reducing per-tick allocation in
those hot paths - `engine/ai` / `engine/core` work, which per `CLAUDE.md`
needs the same explicit go-ahead as any other change to `combat/`,
`perception/`, or `ai/`.

## Correction 3 - `after-worktree-run0` provenance

This run was measured (11:25, before the in-place `after-c6fb239-run1` run at
11:33) but left out of the headline numbers without explanation. Its
`measurements.json` event hashes are identical across `c6fb239` and `37e9620`
(both are output-preserving perf fixes, so this alone doesn't discriminate),
but its `heapPoolPeakBytes` values are a near-exact match for
`after-c6fb239-run1` and diverge ~8-9% from `after-37e9620-run1`:

| fixture (repeat 0) | `after-worktree-run0` | `after-c6fb239-run1` | `after-37e9620-run1` |
| --- | --- | --- | --- |
| Map1-BO1 | 227,032,640 | 226,546,408 | 205,406,904 |
| Map4-BO1 | 269,558,056 | 269,076,480 | 247,935,192 |
| active-BO3 | 317,783,976 | 317,302,424 | 296,164,960 |

`after-worktree-run0` tracks `after-c6fb239-run1` to within ~0.2% at every
fixture, and is ~8-9% above the corresponding `after-37e9620` values - i.e.
it is missing the string-sharing reduction that `37e9620` provides. This
run measured the `c6fb239` code state (before `37e9620`), not the final code.
Its RSS/footprint numbers (max RSS 409.5 MiB, footprint 413.3 MiB - footprint
exceeding RSS in the same run, itself a sign of measurement noise at this
scale) are therefore not pooled into the final-code (`37e9620`) headline
median above. It is retained here as supplementary evidence of run-to-run RSS
variance on the fixed code: observed max RSS across all `c6fb239`/`37e9620`/
`after-worktree-run0` runs ranges from ~410 MiB to ~573 MiB.

## Current state (for owner decision)

- CPU/wall per tick: PASS on every fixture. Recomputed per-fixture
  cpu-per-tick and wall-per-tick ratios, `rebaseline-47c89c7` vs
  `after-37e9620`, are all in the 0.66-0.95x range (well under the 1.35x
  budget) - the fix did not just avoid a new regression, current per-tick cost
  is lower than the rebaselined comparison. The original Task-3-era breach
  (Map4-BO1 1.58x CPU / 1.96x wall, measured at `428a30b`) does not
  reproduce: `recheck-428a30b`, re-run under the same frozen protocol later in
  this investigation, shows ratios of 0.82-1.08x against `rebaseline-47c89c7`
  on every fixture - no fixture near the 1.35x line. Peak-RSS growth at that
  commit was real and is addressed below, but the CPU/wall-per-tick breach
  itself reads as timing measurement contention, not a stable regression.
- Atlas retained memory: PASS - 30.0 MiB vs the 32 MiB cap
  (`SpatialAtlasRepository.ACTIVE.retainedBytes()`, unaffected by this fix).
- Peak RSS (literal max-RSS reading): FAILS the +128 MiB budget. Baseline
  median (`rebaseline-47c89c7`, 4 runs) is 331.5 MiB. Final-code median is
  527.1 MiB pooling `c6fb239`+`37e9620` (5 runs) or 556.8 MiB using
  `37e9620` alone (3 runs) - a delta of +195.6 to +225.3 MiB, against a
  +128 MiB budget. This is a real, substantial improvement over the
  pre-fix state (`428a30b`: +495.3 MiB over its contemporaneous baseline,
  per `task-3-acceptance-post-task3/SUMMARY.md`) but does not clear the
  literal max-RSS bar.
- Peak footprint (steadier alternative metric): passes on the median of 3
  runs by a thin +124.4/+128 MiB margin (3.6 MiB), but 1 of those 3 runs
  (`after-37e9620-run2`, +130.4 MiB) individually exceeds budget.
- Remaining gap's real driver: mostly genuine higher per-tick heap
  allocation in Tasks 3-5's AI code (+48 to +87 MiB heap-pool peak), not
  primarily JIT/C2 compiler overhead (+~19 MiB) as originally attributed.

### Options for the owner

1. Accept footprint-on-median as the operative metric. Passes today, but
   with a 3.6 MiB margin and one individual run over budget - thin enough
   that normal machine variance could flip the median result on a re-run.
2. Keep max-RSS as the metric. Still fails, by roughly +200 MiB over the
   +128 MiB budget (down from ~+495 MiB pre-fix - real progress, not enough).
3. Further reduce per-tick allocation in the Task 3-5 hot paths
   (`SpatialEvaluator.score`, `GeometryFacingPlanner.desiredFacing`,
   `TacticalAi.reviewDestination`). This is the most promising remaining
   lever - it's the actual source of the +48-87 MiB heap-pool growth - but
   it is `engine/ai`-scoped work and needs its own explicit go-ahead per
   `CLAUDE.md`, not a quick follow-up to this fix.
