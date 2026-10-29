# Manager Step 6 acceptance — performance after measurement (technical evidence)

Status on 2026-10-29: the cost of a large-world week was measured with the real, full-length engine, and
background series now run on several threads with a result that is **byte-identical** to the sequential run.
The owner delegated the open questions of the plan (“you decide”); the decisions are listed below.
Plan: [Plan Schritt 6](../../roadmap2manager.md). No engine rule was touched.

## Measurements (real engine, full-length format 12/3 rounds, bundled world card, one machine with 10 cores under memory pressure)

| Quantity | Result |
|---|---|
| One tournament week (week 4: 4 tournaments, **92 series**: 72 × BO1, 16 × BO3, 4 × BO5) | **139 s** sequentially: engine 137.8 s, manager 1.2 s (**0.9 %**) |
| Engine time per series | BO1 0.92 s, BO3 3.1 s, BO5 5.4 s |
| Same week on 4 threads | 80 s |
| Same week on 8 threads | 58–72 s; 85 of 92 series were simulated ahead |
| 24 independent ready series, 1 / 2 / 4 / 8 threads | 21.0 / 17.7 / 13.4 / 4.9 s (the engine itself scales about 4.3× on 8 threads) |
| Estimated season (20 tournament weeks + Major) | about 50–55 min sequentially, about 22–25 min on 8 threads |
| Manager overhead per series | 9–17 ms (snapshot assembly and hash); not worth optimising |
| Memory of a career | 36 MB after season 1, +27 MB per later season (118 MB after four seasons) |
| Save / load at season end (1,811 series) | 0.4 s / 3.5 s; file 64 MB per season (development reports 28 MB, journal 11 MB, results 4.6 MB, snapshots 3 MB) |
| Snapshot restore | 8 ms each; most of it is the engine's replay hash, which dumps every map cell |

The parallel speed-up is bounded by dependencies, not by the machine: a tournament's next round exists only after the
previous one is decided and each tournament ends in a BO3, BO3, BO5 chain; an ideal pipeline needs about 21 s for this week.

## What was built

* `ParallelSeries` (manager): series that are ready at the same time are prepared and simulated on a pool; the career takes the results strictly in the
  canonical order and only when the snapshot hash at that moment equals the simulated one (otherwise it simulates again). The next rounds of a tournament are found
  on private copies of the tournament that already contain the finished results, so all four tournaments of a week progress at once. The human club's series are
  never simulated ahead. `CareerRunner.parallel(n)`, `CareerCli --threads N`, and `ManagerController.playBackground(progress, cancelled)` use it.
* The manager window shows the progress of “Play other matches” and has a Stop button; stopping leaves every recorded series official and the rest playable later.
  The pool uses one thread fewer than the cores (at most eight; `-Dcssim.threads` overrides).
* `PerfProbe` (opt-in, `PERF=true`, `THREADS=n`) reproduces the table above.

## Verification

* `ParallelSeriesTest` — a whole season on the stand-in is identical sequentially and on four threads (evidence hash, revision, ranking); 24 real-engine series of week 4
  are identical on one and four threads (event hashes, winners, statistics, tournaments, ranking); a result simulated for another snapshot is never used;
  the human's series are not simulated ahead.
* Full run: see the last line of this file.

## Decisions taken for the owner (“you decide”)

* **Target:** the background part of a week should take under 60 s on a machine like this one; measured 58–72 s under memory pressure. Accepted.
* **No LOD.** The full engine stays the only result source; parallelism is the speed-up. A quick model would have to match the engine on every statistic, and the engine is fast
  enough (a season in about 25 minutes of background time) for the first playable version.
* **Hardware:** 8 cores, 16 GB; a career needs about 150 MB.
* **History:** every series stays in the database; the in-memory state of finished seasons stays complete (measured small).
* **Not built:** snapshot restore on demand and condensed older reports. The load time of 3.5 s and 64 MB per season are accepted; the cost sits in the engine's replay hash,
  which this step does not change.

## Open

* The real-window check of the progress/stop controls needs a desktop session.
* Human acceptance of the screens and of the feel.
