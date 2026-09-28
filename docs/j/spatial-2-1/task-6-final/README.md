# Spatial AI §2.1 — Task 6 closure evidence (final HEAD)

Measured on 2026-09-28 at `89799d9` (production code identical to `37e9620`/`d166a17`;
`89799d9` only changes the opt-in desktop smoke check). macOS aarch64, Java 25.0.1.
This evidence closes **implementation readiness** for gate 2 §2.1 only. It is not gate 4
behavioural/calibration acceptance, gate 5 technical sign-off or gate 6 human review.

## Contents

| Path | What it shows |
| --- | --- |
| `map-hashes.txt` | `shasum -a 256 data/maps/Map[1-7].json` — identical to the gate-1 freeze table |
| `perf/` | Frozen protocol re-run: 3 runs at final code, 3 same-session control runs at `47c89c7` (pre-behaviour source + Task-1 diagnostics), `runs.log` (load averages), `compare.py`, `comparison.txt` |
| `equivalence/cold-order.txt` | Fresh-JVM cold runs of the frozen fixtures in other orders (incl. reversed); every hash equals the protocol's warm hashes; atlas retained bytes after all seven maps |
| `equivalence/match-acceptance-active-6xBO3/` | `MatchAcceptance` on the **active** pool: 6 BO3s, serial vs one-tick replay vs 2-worker parallel signatures |
| `active-map/postplant-ct-*.txt` | CT reaction to every plant in the seven frozen BO1s, final code vs `47c89c7` |
| `active-map/spot-check-*.txt` | Readable per-player spatial state (start+120 ticks, plant+30 ticks) for Map1/Map4/Map6/Map7 |
| `active-map/facing-kill-bearing-7fixtures-final.txt` | Trace-2 tool on the seven frozen fixtures at final code |
| `*/*.java.txt` | The read-only scratch probes that produced the files above (public APIs only; compile against `batch/build/install/batch/lib/*` in package `io.github.unofficialret3.cssim.batch`) |

## Performance (budget: [design spec §Predeclared budget and acceptance](../../superpowers/specs/2026-09-27-spatial-ai-design.md#predeclared-budget-and-acceptance), metric per DECISIONS.md 2026-09-28 as amended 2026-09-29)

> **Superseded for the memory verdict (2026-09-29).** The readings below are the `89799d9`
> measurement. Against the **pooled** baseline median (272.9 MiB, 7 runs of `47c89c7`) that
> result **failed**: 404.9 MiB, +132.0 MiB, over the +128 MiB budget by 4.0 MiB. The
> "+125.1 MiB, passes by 2.9 MiB" reading against the 4-run rebaseline (279.8) is superseded
> because the same baseline code's sample medians differ by 7.4 MiB across sessions. The fix
> commits `a14f6e8` + `2c3dff0` bring the final median to 364.2 MiB (+91.3 MiB vs pooled,
> margin 36.7 MiB, every run passing); see
> [`../task-6-allocation/README.md`](../task-6-allocation/README.md) and
> [`comparison.txt`](../task-6-allocation/perf/comparison.txt). The literal max-RSS reading
> still exceeds the budget (final median 516.0 MiB, +160.9 vs pooled baseline 355.2) and is
> reported only. The "peak RSS" wording in the spec was interpreted as peak footprint. The
> CPU/wall, atlas and equivalence results below are unchanged.

Reproduce: `./gradlew :batch:installDist`, then per run
`/usr/bin/time -l java -Xms512m -Xmx2g -XX:+UseSerialGC -cp 'batch/build/install/batch/lib/*' io.github.unofficialret3.cssim.batch.SpatialAcceptance OUT 3`,
then `python3 docs/j/spatial-2-1/task-6-final/perf/compare.py`.

- CPU/wall per tick: **pass on every fixture**. Worst ratio 0.93 vs the frozen `9f78e2a`
  baseline, 0.95 vs `rebaseline-47c89c7`, 0.92 vs this session's control (budget 1.35).
- Atlas retained: **30.01 MiB** after all seven active maps (`equivalence/cold-order.txt`,
  `SpatialAtlasRepository.ACTIVE.retainedBytes()`), budget 32 MiB.
- Event hashes, round counts and completion: identical to `after-37e9620` for all 8 fixtures
  (no behaviour change since the performance fix), all fixtures complete.
- Peak footprint (operative memory metric): final runs 409.9 / 404.9 / 382.0 MiB, median
  **404.9 MiB** (37e9620 measured 404.2 — no regression).
  - vs the baseline the decision was taken against (`rebaseline-47c89c7` median 279.8):
    **+125.1 MiB, passes by 2.9 MiB**; run 1 alone is +130.1 MiB.
  - vs this session's three control runs of the same baseline code (272.4 / 272.9 / 270.4,
    median 272.4): **+132.5 MiB, over budget by 4.5 MiB**.
  - The pass/fail verdict therefore depends on which baseline sample is used; the two
    baseline medians of identical code differ by 7.4 MiB across sessions. *(Historical: this
    was flagged for an owner decision at the time; the owner decided on 2026-09-29 that the
    pooled baseline governs, see the note above.)*
- Max RSS (reported, not the operative metric): median 502.9 MiB, +171.4 MiB vs
  rebaseline median, +139.1 MiB vs this session's control median (363.8).
- Cold load (separate interval): 754–791 ms wall.

## Equivalence at final HEAD

- Full `./gradlew test` (1164 + 1 new test) green, including `DeterminismTest`,
  `FullMatchReplayTest`, `ReplayRoundTripTest`, `BatchRunnerTest` (serial == parallel),
  `PreJIntegrationTest`, `SpatialDiagnosticsTest` (now also on a frozen active-map BO1 with
  route/attention diagnostics populated), `RoutePolicyTest.readingRouteDiagnostics…`,
  `FacingAttentionTest.readingAttentionDiagnostics…`, `MatchAppSpatialOverlayTest`.
- Warm repeats: `SpatialAcceptance` itself throws if any warm repeat's hash differs from the
  fixture's first (cold-for-that-fixture) run; all 6 final/control runs completed.
- Cold vs warm across process-wide caches: `equivalence/cold-order.txt` — Map4 run first in a
  fresh JVM, orders `6 3 0`, `5 1 4 2` and fully reversed `7…0`; all 8 hashes equal the
  frozen-order hashes.
- Active pool serial/replay/parallel: 6 BO3s (seeds 210200–210205), all three signatures
  identical, no aborts (`verification.json`).

## Active-map post-plant CT reaction (seven frozen BO1s)

| code | planted rounds | exploded | CTs alive at plant | never came within 6 cells of the bomb | exploded rounds with ≥2 CTs alive and none approached |
| --- | --- | --- | --- | --- | --- |
| `47c89c7` (pre-behaviour) | 128 | 123 | 445 | 299 (67%) | 62 |
| final | 106 | 51 | 382 | 134 (35%) | 11 |

A large improvement, with a real residual: in 11 exploded rounds two or more living CTs
never approached. The first post-plant actions in those rows are mostly a kept pre-plant
call (`Hold(__derived:<other site>_T_ENTRY_0)`, `Hold(CT_MID)`, `Rotate` toward the other
site); in a few (`Rotate(A_SITE)` on Map4 round 3, Map6 round 9) the CTs were heading to
the bomb and did not get within 6 cells before dying or the fuse ran out — the probe does
not separate those. The kept-call cases are team-call/action-selection scope (as for
trace 4's zone choice), not spatial realization. Retained as an open observation for
gate 4; not root-caused or fixed here.
