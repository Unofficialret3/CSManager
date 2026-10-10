# Gate 5 — local macOS acceptance, 2026-10-10

Closed under the project owner's explicit scope revisions: accept real local macOS evidence, defer authenticated Linux/Windows CI verification, and retire the obsolete 10,000 full matches/five-minute claim. Gate 6 human review remains open. Gate 4's calibration, Leadership/AWPing, support/utility and retake limitations remain recorded and deferred.

Final production change: BO5's fourth picked-map side choice no longer consumes the remaining-map decider. Seed 4240010000 previously ended 2–2 after four maps; it now completes five maps at 3–2. The regression test failed before correction. All twenty existing BO3 signatures remain identical. Editor smoke shutdown was queued after its animation pulse; no product UI or combat policy changed.

Final verification: 1,182 Java tests (engine 1,028; batch 106; tools 25; viewer 23), zero failures/errors. Python ran 120 tests successfully with one optional pandas CSV dependency skip. Engine/batch/viewer Javadocs and installed batch distribution passed; 76 legacy engine Javadoc warnings remain. All five actual desktop checks passed, with JavaFX native-access/unnamed-module warnings retained. Twenty fresh active-pool BO3s, two BO5s and seven forced-map BO1s passed exact serial/parallel/replay identity and independent Python raw-event/statistic/score/signed-economy reconciliation. Controlled tests cover paced/automatic/override inputs, prefix/resume, legal buys/tactics, map resets, survivor carry, halftime, repeated OT and explicit aborts; the archived JUnit inventory identifies these fixtures. No lifecycle cohort silently aborted.

Hardware: Apple M4, ten CPU cores, 16 GiB RAM, macOS 15.7.3 (24G419), OpenJDK 25.0.1. Source baseline 0f20b05 plus the corrections committed as 0358a2c. Frozen producer/content/executable SHA-256 pins are retained. Across-match concurrency only; one RNG and no parallelism inside each match.

Three isolated JVMs used -Xms512m -Xmx2g -XX:+UseSerialGC. Each warmed all eight fixtures once, then measured three repetitions: 72 measured complete series. The table reports medians of nine warm observations per fixture. CPU/wall ratios use the historical pooled per-tick references; both limits remain 1.35.

| Fixture | CPU seconds | Wall seconds | CPU/tick ratio | Wall/tick ratio | Rounds |
|---|---:|---:|---:|---:|---:|
| Map1-BO1 | 2.375 | 1.738 | 0.700 | 0.531 | 24 |
| Map2-BO1 | 1.636 | 1.456 | 0.508 | 0.461 | 18 |
| Map3-BO1 | 2.263 | 2.139 | 0.561 | 0.537 | 35 |
| Map4-BO1 | 1.865 | 1.805 | 0.467 | 0.465 | 29 |
| Map5-BO1 | 1.444 | 1.427 | 0.539 | 0.536 | 19 |
| Map6-BO1 | 1.010 | 1.012 | 0.665 | 0.667 | 19 |
| Map7-BO1 | 1.252 | 1.237 | 0.536 | 0.530 | 20 |
| active-BO3 | 4.678 | 4.586 | 0.543 | 0.533 | 65 |

Every fixture passes its existing CPU/tick and wall/tick budget. The Map3 fixture includes 35 rounds (11 OT rounds); controlled repeated-OT tests supplement natural cases. Median peak footprint across three JVMs is 370.55 MiB, below 400.9 MiB. Literal maximum RSS is reported separately in the comparison JSON and is not substituted for the declared footprint statistic. Heap-pool peak is 250.98 MiB. Cold loading CPU seconds: [2.372813, 1.928151, 1.693134]; wall seconds: [0.956182833, 0.759858083, 0.842393791].

Fresh offline atlas generation took 0.680 seconds (limit 120 seconds); all seven active artifacts match frozen supplied bytes exactly, including schema/analyzer/geometry/movement/LOS identities. Retained active-atlas upper bound is 5.210 MiB (limit 32 MiB). Final tests cover stale/malformed/missing artifacts, deterministic fallback, cache isolation/eviction and read-only diagnostics identity. Cross-platform proof is explicitly deferred.

The bounded manager workload completed 20 BO1s plus 10 BO3s at two independent CLI workers in 50.880 wall seconds, including all exported outputs; summed process CPU was 143.52 seconds. This finite mixed workload achieved 2123 series/hour, an observation for this hardware/content/output mode, not a universal throughput promise. Per-process footprint and CPU are retained in FINAL-COMPARISON.json. Its 30 exact recorded replays were independently reduced and every original result/replay/CSV/summary reproduced byte-for-byte. The original orchestration incorrectly sent regular CLI exports to the raw-event reducer; regular CLI intentionally omits neutral raw events. That verification failure is preserved. A replay-only evidence helper corrected the acceptance procedure without changing measured outputs or timing. Earlier overlapping/sandbox-restricted measurements are excluded from the budget verdict.

A separate JFR profile recorded 9744 allocation samples; weighted sample bytes estimate allocation, not exact allocated bytes. Profiled fixture event hashes equal the unprofiled fixture hashes. Its sampled class/stack summary and allocation-only event export are archived; raw JFR stays local. Profiling time is excluded from performance budgets.

The real-window smoke observed 69 non-dialog pulse intervals, p95 316.700 ms and maximum 1,067.349 ms. These include startup/manual/replay gaps; they do not isolate automatic simulation latency or establish a general interactive responsiveness guarantee. Coarse Instant processing remains a documented viewer responsiveness limitation for Gate 6 human review. No separate UI-latency threshold was declared by this gate.

Reproduction and evidence: [protocol](evidence/PROTOCOL.json), [comparison](evidence/FINAL-COMPARISON.json), [source/content pins](evidence/final-source-content.json), [JUnit inventory](evidence/final-junit-inventory.json), [manager replay reconciliation](evidence/manager-evidence-verification.json), [allocation summary](evidence/allocation-summary.json) and [artifact hashes](evidence/SHA256.json). The archive retains commands, orchestration/helper sources, test logs, cohort signatures/results and performance observations. Raw neutral events/replays remain in generated/gate5-20261010. Local macOS closure makes no Linux/Windows or 10,000-full-match claim.
