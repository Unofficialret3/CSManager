# J-10 consumer integration evidence — 2026-09-25

Purpose: mechanical full-series, export and paced-replay smoke verification. The
protocol and source/content hashes were frozen in `manifest.json` before these runs.
The working tree includes uncommitted J-09 and J-10, so the base Git commit alone does
not identify the implementation. A later Inputs.roles Javadoc-only correction and
usage documentation do not affect the frozen executable. No parameters were tuned.

Commands, from repository root after `./gradlew :batch:installDist`:

```sh
batch/build/install/batch/bin/batch match --best-of 3 --seed 42 --out data/calibration/2026-09-25-j10/bo3
batch/build/install/batch/bin/batch match --best-of 5 --seed 43 --out data/calibration/2026-09-25-j10/bo5
batch/build/install/batch/bin/batch match --replay data/calibration/2026-09-25-j10/bo3/series-0001/replay.json --budget 1 --out /tmp/csmanager-j10-bo3-replay
batch/build/install/batch/bin/batch match --replay data/calibration/2026-09-25-j10/bo5/series-0001/replay.json --budget 1 --out /tmp/csmanager-j10-bo5-replay
```

Output directories must be fresh. Java 25, installed batch distribution, macOS.

| Run | Series score (A:B) | Completed rounds | Event SHA-256 |
|---|---|---|---|
| BO3 seed 42 | 2:0 | 53 | `858ce5511d5cee0b4368076a76327b0fe122cd630d6eb6fed088410e458fe4f8` |
| BO5 seed 43 | 3:0 | 61 | `9be0edb61783ea266038f1956a527d2d296b758d700ae77b7afb00403fc3a8d4` |

Neither run aborted. One-tick replay produced byte-identical `result.json`,
`players.csv`, `economy.csv`, `rounds.csv`, `encounters.csv` and `summary.txt` for both.
`verification.json` retains comparison outcomes and descriptive timing statistics.
Duplicate replay exports remain temporary; original accepted-input replays are retained.

## Loaded map diagnostics

Seven slots contain **two distinct geometries**. Both pass actual-loader spawn/site
connectivity. Each report includes 20 assigned-spawn→site routes and one representative
A→B rotation, using the first row-major cell of each site at 200 units/s. Both have
21/21 midpoint-avoidance probes available; this does not establish disjoint routes.

| Geometry | Spawn→site ETA range | A→B rotation | Midpoint-avoiding rotation |
|---|---|---|---|
| control_01 | 2.919–5.010 s | 4.807 s | 4.900 s |
| Map1 | 10.583–19.780 s | 16.123 s | 16.256 s |

Both supply T `default-a`, `hit-a`, `utility-a` and CT `cover-a`, `stack-a`, `stack-b`.
**Neither supplies an authored T B-site execute.** Site reachability does not resolve
that tactical coverage gap. Full route, objective and geometry hashes are in each
`map-readiness.json`; `arena_01` was not modified.

## Encounter descriptions, not independent-round inference

| Run | Duration median / p90 | First-contact median / p90 | Missing contact |
|---|---|---|---|
| BO3 | 63.6 / 98.3 s | 3.1 / 31.9 s | 7 of 53 rounds |
| BO5 | 63.6 / 78.6 s | 6.4 / 31.9 s | 7 of 61 rounds |

p90 uses nearest rank. First contact means the first emitted ACQUIRED combat activity;
first damage is separate, with 7/53 and 9/61 missing respectively. Missing observations
are excluded from timing quantiles and retained as blank CSV fields. Raw completed-round
rows and all descriptive values are retained. The rounds are dependent within maps and
series; only two series were sampled. These are integration diagnostics, with no
confidence intervals, balance/fun acceptance, professional-rating claim or J-11
calibration conclusion. No human map approval has occurred.
