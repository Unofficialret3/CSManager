# Spatial AI §2.1 — Task 6 allocation reduction (footprint budget)

Measured 2026-09-29, macOS aarch64, Java 25.0.1+8-27. Code: `a14f6e8` (incremental LOS
stepping) + `2c3dff0` (release an ended round's static-geometry memo caches), both
behavior-neutral. Goal: median peak footprint under the frozen protocol at most pooled
baseline median (272.9 MiB, 7 runs of `47c89c7`) + 128 MiB = 400.9 MiB. Previous final
code (`89799d9`) was 404.9 MiB (+132.0, FAIL).

## Result

| state | footprint per run (MiB) | median | vs pooled 272.9 | max RSS median |
| --- | --- | --- | --- | --- |
| previous final `89799d9` | 409.9 / 404.9 / 382.0 | 404.9 | +132.0 (FAIL) | 502.9 |
| **final `2c3dff0`** | 368.1 / 364.2 / 363.0 | **364.2** | **+91.3 (PASS, margin 36.7)** | 516.0 |
| same-session control `47c89c7` | 290.8 / 288.4 / 270.5 | 288.4 | — | 301.4 |

- vs this session's control median 288.4: +75.8 MiB (per run +79.7/+75.8/+74.6).
- vs pooled 10 baseline runs (7 earlier + 3 here), median 274.7: +89.5 MiB.
- Per-run deltas vs pooled: +95.2, +91.3, +90.0; every single run passes.
- Java heap-pool peak (max per run): 291 MiB (`89799d9`) → ~250 MiB; baseline 203.5 MiB.
- CPU/wall per tick: worst ratio 0.70 vs pooled baseline, 0.67 vs same-session control
  (budget 1.35); 0.93 vs `89799d9` (all fixtures faster).
- Max RSS (reported, not the operative metric) is noisy and did **not** improve:
  median 516.0 MiB (runs 516.0/422.9/549.6), +160.9 vs pooled baseline median 355.2.
- Event hashes, ticks, rounds, completion: identical to `89799d9` on all 8 fixtures
  (`perf/comparison.txt`); `SpatialAcceptance` also asserts warm repeats equal.
- Machine: a browser renderer held ~40% of one core; 1-minute load 2.1–2.7 at run starts
  (`perf/runs.log`, which also holds the jar SHA-256s). Final and control runs were
  interleaved so both saw the same conditions.

Reproduce: `./gradlew :batch:installDist` at `2c3dff0`; control built from
`git archive 47c89c7` in a temp directory; `perf/run_protocol.sh FINAL_LIB CONTROL_LIB`;
`python3 docs/j/spatial-2-1/task-6-allocation/perf/compare.py`.

## Method and root cause (profile first)

1. **The footprint gap is promotion, not per-tick allocation volume.** `-Xlog:gc*` over the
   protocol: HEAD allocated *less* per tick than baseline (roughly 575 vs 735 KiB/tick — **estimate, no retained source**: no GC log or baseline JFR for the baseline figure is committed, so do not cite it as measured), but its
   tenured generation ended at ~137 MiB vs ~62 MiB. No full GC ever runs, so every promoted
   byte stays in the footprint. The tenuring threshold stays 15 (survivor never overflows
   after cold load), so promoted objects genuinely outlived ~15 young GCs.
2. **Exact attribution by heap dump of unreachable objects** (`tools/PromotionProbe.java.txt`
   runs cold load + Map1×4 + Map2×4, flushes eden with 1-tick filler, then
   `jcmd GC.heap_dump -all`; `tools/hprof_dead.py` computes "dead roots" and the dead bytes
   each owns). Before (`profiling/heap-dead-head-e7f70fe.txt`): the 8 dead `MatchSession`
   roots owned 19.5 MiB, via
   `MatchSession.engine → Engine.activeAssembly → Assembly.look → KnowledgeBasedFacing.planner`
   (8.15 MiB: candidate cache, per-zone distance fields), `TacticalAi.routePolicy` risk
   fields (3.03) and `TacticalAi.spatialEvaluator` zone indexes (0.74).
   **Mechanism:** a finished match's `Engine` keeps its final round's assembly (so `round()`,
   `spatialSnapshots()` stay readable). The Engine is old-generation; once the session is
   dropped it is dead but uncollected, and its card-marked reference keeps the final round's
   young objects alive until they are tenured ("nepotism"). About 1.5 MiB per session is
   HEAD-specific; the protocol runs 32 sessions.
3. **Fix 1 (`2c3dff0`):** when the engine observes a round end it clears exactly those memo
   caches (pure functions of immutable map/atlas data; the evaluator/route caches were already
   LRU-bounded so hit/miss was already unobservable). Decisions, route plans, attention state
   and all diagnostics are kept; the ended round never ticks again; no RNG. After
   (`profiling/heap-dead-final-2c3dff0.txt`): dead `MatchSession`-owned bytes 19.5 → 8.3 MiB;
   planner 8.15 → 0.74, route policy 3.03 → 0, evaluator 0.74 → 0. Tenured growth per repeat
   session ~2.4 → ~1.0 MiB (`profiling/probe-tenured-*.txt`).
4. **Fix 2 (`a14f6e8`), from the JFR allocation profile** (`profiling/jfr-alloc-*.txt`, full
   protocol run with `jdk.ObjectAllocationSample`): `LineOfSight` built a fresh
   `ArrayList<GridPosition>` per ray plus blocker-list iterators, ~62% of all allocation.
   Rays are now stepped in place with identical cell/blocker-call order (new test compares
   results and the full blocker call sequence with the original list-based walk). This mostly
   cuts GC count and CPU; its footprint effect alone is small.

Single diagnostic runs isolating each change (`profiling/attribution-single-runs.txt`):

| state | young GCs | final tenured | footprint | CPU/tick |
| --- | --- | --- | --- | --- |
| before `e7f70fe` | 2304 | 137.2 MiB | 406.9 MiB | 167 µs |
| + LOS stepping `a14f6e8` | 929 | 127.7 | 393.2 | 124 |
| + cache release `2c3dff0` | 923 | 95.9 | 347.3 | 122 |

### Allocation profile, hot paths (JFR sampled weight, full 3-repeat protocol, 549,252 ticks)

| method (inclusive) | before `e7f70fe` | after `2c3dff0` |
| --- | --- | --- |
| total | 308.1 GiB (~588 KiB/tick) | 127.3 GiB (~243 KiB/tick) |
| `LineOfSight.isVisible` | 212.4 GiB | 48.1 GiB |
| `GeometryFacingPlanner.desiredFacing` | 207.8 GiB | 74.1 GiB |
| `GeometryFacingPlanner.generateCandidates` | 92.4 GiB | 35.4 GiB |
| `GeometryFacingPlanner.score` | 74.4 GiB | 26.1 GiB |
| `GeometryFacingPlanner.teammateCovers` | 63.4 GiB | 18.9 GiB |
| `TacticalAi.reviewDestination` | 32.6 GiB | 26.7 GiB |
| `SpatialEvaluator.score` | 6.6 GiB | 3.1 GiB |
| `SpatialEvaluator$ZoneIndex.buildRepresentatives` | below top-60 (<1%) | below top-60 |

`SpatialEvaluator.score`, `buildRepresentatives` and `reviewDestination` were named as
suspects beforehand; the profile shows they are neither large allocators nor the promotion
source, so they were not changed.

## Not addressed (remaining HEAD-specific promotion)

- Cold content load promotes ~17 MiB of garbage (atlas JSON parse trees, decode `int[]`
  temporaries, a map cell list), because the tenuring threshold drops to 1 during load.
  Fixing it needs a streaming atlas decoder; not needed for the budget.
- Retained atlas + objectives (30 MiB) are by design and untouched.
- Max RSS remains well above baseline and is noisy run to run.

## Contents

- `perf/` — 3 final + 3 same-session control runs (`measurements.json`, `protocol.json`,
  replays, `*-stdout.log`, `*-time.log`), `runs.log`, `run_protocol.sh`, `compare.py`,
  `comparison.txt`.
- `profiling/` — JFR recordings and summaries (before/after), dead-heap attribution
  (before/after), per-session tenured probe output, old-object samples, single-run attribution.
- `tools/` — `jfr_sim_alloc.py`, `jfr_old_objects.py`, `hprof_dead.py`, `histo_diff.py`,
  `quick.sh.txt`, and the scratch probes `PromotionProbe.java.txt` / `HoldProbe.java.txt`
  (package `io.github.unofficialret3.cssim.batch`, compile against
  `batch/build/install/batch/lib/*`; read-only use of existing APIs).
