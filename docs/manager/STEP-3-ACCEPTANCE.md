# Manager Step 3 acceptance — technical evidence / human acceptance outstanding

Status on 2026-10-13: 3A's focused checks, full suite, automated real-window scenario,
genuine full active-pool season, retained replays and approved native memory measurement
passed. **3A's technical acceptance checks and Task 9 independent review passed.**
The owner separately approved the limited 3B scope, now implemented with frozen map
knowledge, supported replay transport, bounded inference counts and utility target
selection. Local verification passed 1340 tests and all four Javadoc checks, as recorded in
[Map-knowledge VERIFICATION](map-knowledge/VERIFICATION.md). Independent implementation
review is tracked separately. Human behavior acceptance,
full Step 3 / K completion, Gate 6, calibrated balance and cross-platform equivalence
remain outstanding. Enemy arrival-time estimation and physical lineups remain deferred;
Step 4 has not started.

The historical 3A evidence below remains unchanged. The production calculators remain
`AttributeDevelopment.apply` and `PreferenceDevelopment.apply`; manager-only seed domains
and immutable frozen weekly inputs are unchanged. The final official series commits all
40 careers' development before publishing each report, including the week-four Major.
Map knowledge now affects inference and utility target selection. Load and morale affect
training only.

## Long-run evidence

`DevelopmentRunner --seeds 7,42,99 --weeks 520 --out <fresh-directory>` exports ten
controlled profiles per seed through those actual pure calculators. It reuses the first
generated career identity and the actual `development-target-v1` soft targets. Personality
0/100, coach factor 1.25, age 29 and a target initially equal to Aim are explicit harness
overrides. A named hard-cap comparison clamps calculator output only inside this harness.
Practice 0/1/3 are hypothetical input profiles; no official results, wins, losses, money
or ranking are created. Map dimensions are explicitly named `harness-map-1` through 7.

Two independent Java 25 JVMs wrote byte-identical files for every seed. After native
measurement approval, a third JVM produced exactly the same bytes and original hashes.
The original first output is retained as `long-run-a-unmeasured`; `long-run-b` retains
the second, and `long-run-a` is the approved native measurement. Canonical output excludes
timing. Trajectories, comparison and observations remain under ignored
`generated/manager-step-3/`; `long-run-native-comparison.json` checks all three outputs.
`long-run-a-time.txt` records the approved harness run: 0.46 seconds real, native peak RSS
283508736 bytes (270.375 MiB), peak memory footprint 243172240 bytes. These are local
observations, with no predeclared memory or throughput pass threshold.
Rule SHA-256: `c6b5f720e49a12d278ac06f27cddfff1d596a185c4ba7d9eb38a7bcb5dab9f1c`.

| Seed | SHA-256 of complete JSON file including final newline | Bytes |
|---|---|---:|
| 7 | `7dcbfac7a251052294b6610950582a08401ad0096f7cb72f33e3042d8a27c415` | 7079453 |
| 42 | `d4303f4af6b936907c214e31b727b1c226bc7ea620727421783c4b84e5871f1a` | 7410380 |
| 99 | `3b543b9307f5de597f943d032e10daa0f9f6908ebf69e1409cf41c3a26f79ce4` | 7251490 |

All 15,600 profile-weeks passed finite/range and 52-week birthday checks. Values are
unrounded in artifacts. Seed 42 starts at age 23 / Aim 61 and ends at age 33. Final Aim:

| Profile | Final Aim |
|---|---:|
| practice 0 | 61.80196421910884 |
| practice 1 | 61.61781984016167 |
| practice 3 | 62.75100572214975 |
| untrained | 58.09999999999971 |
| personality low / high | 59.996307337505876 / 63.52129523231064 |
| coach boost | 62.67215829876384 |
| soft target / hard-cap comparison | 59.14304389785951 / 58.72553396620706 |
| old-age decline (29→39) | 51.21475383000369 |

The soft-target trajectory reaches Aim 61.544079974773176 above its 61 reference, then declines;
a target is not a promised end value. Practice 1 ends below practice 0 in this particular
profile because practice also raises load and reduces subsequent training. This adverse
comparison is retained. Seed 42 practice 0 has 113 weeks with no attribute training/practice
gain and 119 weeks with no disposition coaching movement. The old-age profile reports
11.749999999999961 total raw Aim decline. These are diagnostic observations, not a
balance decision or guaranteed individual weekly growth.

## Genuine season and memory measurement

The scoped replay regression uses a genuine shortened Seed 42 month: 28 BO3 outcomes,
40 careers and four development reports. It reads retained first/last replay files using
their original `BeginMatch` snapshots, checks event hashes and scores, and rejects a
changed retained file. It does not rebuild historical inputs from the final world.

The fresh Seed 42 production-length Map1–Map7 season completed with 28 genuine BO3s,
40 careers, 28 ranking events, 28 retained replays and four weekly reports containing
160 player rows. Every week contains eight frozen orders, 70 player-series participations,
35 wins and 35 losses. Raw original stdout, `summary.json`, `timing.json`, replay files,
`replay-checks.json` and independent checks are retained under ignored
`generated/manager-step-3/season-42*` and `season-verification.json`. After native
measurement approval, a second full season completed under `/usr/bin/time -l`, with
output in `season-42-native` and raw process metrics in `season-42-native-time.txt`.
No suite or desktop workload overlapped either season run.

| Java 25.0.1 / macOS aarch64 / `-Xmx768m`, seconds | Original plain run | Approved native run |
|---|---:|---:|
| Content load | 0.696554 | 0.750198458 |
| Complete official season simulation | 95.782719417 | 101.655089875 |
| Engine series total | 94.685882039 | 100.546311794 |
| World logic | 1.078726291 | 1.09215633 |
| Per-series minimum / median / maximum | 2.027785625 / 3.423554459 / 5.249944708 | 2.155310417 / 3.588643375 / 5.566039375 |
| Artifact write | 0.019922375 | 0.02273775 |
| Separate first/last retained replay playback | 5.388791542 | 5.688611084 |
| Whole process real / user / system | Not measured | 108.22 / 119.69 / 1.11 |

The approved native run measured peak RSS **443645952 bytes (423.09375 MiB)** and
peak memory footprint 414762136 bytes (395.5479965209961 MiB). Those process measurements
include the full season and two replay checks. Heap pool peaks, a separate metric, are
322702640 bytes for the original run and 329716400 for the native run. These local
observations establish actual workload cost; no predeclared throughput or memory budget
is asserted, and two measurements do not establish a stable performance distribution.

Independent comparison confirms **60 byte-identical JSON files**, excluding only
`timing.json`: summary, world, rules, 28 results, 28 replays and the replay-check file.
`season-native-verification.json` retains every file hash and the native run's independent
28-series / 40-career / four-week assertions. Both runs have the same summary and
first/last event identities below. Each run actually played those two retained replays.

Summary file SHA-256: `cfa7e75de5474f2bc5f3e074502cb5d71842454edc750fd2d71531aa53300814`.
The retained `season-1-week-1-qf-1` replay matches original event hash
`4e527c060e57336f8e1dff961cbd10c8d0d41460eb5b723737033e44f3e91605`;
`season-1-week-4-final` matches
`ea9a70e424be7f9de5a662e8109a0b6e52610995ec00aa3654f68538f506e5e5`.
Only these two retained production-length replays were played; all 28 files are retained.

Earlier, the sandbox calculator attempt completed but `/usr/bin/time -l` exited 1 with
`sysctl kern.clockrate: Operation not permitted`; its partial timing output is diagnostic
only. Two escalation requests remained pending and were interrupted before execution.
Approval subsequently allowed the successful native commands; no sandbox timing or heap
reading is substituted for native RSS. The exact native season command was:

```sh
/usr/bin/time -l -o generated/manager-step-3/season-42-native-time.txt \
  /Users/marius/Library/Java/JavaVirtualMachines/openjdk-25.0.1/Contents/Home/bin/java \
  -Xmx768m -cp 'manager/build/install/manager/lib/*' \
  io.github.unofficialret3.cssim.manager.season.SeasonRunner --seed 42 \
  --out generated/manager-step-3/season-42-native --verify-replays true
```

## Real JavaFX display

`./gradlew :viewer:managerDesktopSmokeCheck
-PmanagerSnapshot=<worktree>/generated/manager-step-3/desktop-training.png`
ran on the actual display, exit 0, `BUILD SUCCESSFUL in 42s`. The scenario books 2
attribute / 1 disposition / 1 map / 1 recovery slots for all four weeks, choosing 15
concrete career-identified targets per week. It verifies visible overbooking and NaN
rejection with unchanged state; disabled TACTICS, freeze after the first series, next-week
unlocking, slot summary, raw training/practice/decline reasons, roster/history through
week four and the final 28 genuine shortened series. Control/Watch/Instant, Major seeding,
loan/game-over and one full-length diagnostic Instant series also passed. That last
series took 3206 ms including the check's completion delay; it is not the full active-pool
season cost. Observed Instant UI round trips during the month reached 2 ms.

The screenshot shows the actual final training pane and was inspected. Dense history
uses horizontal scrolling; long explanatory text is truncated at this window width.
This is automated display evidence, not a manual mouse/keyboard or human acceptance.
The existing JavaFX native-access warning and unchecked smoke compilation note remain.

The first new desktop run failed because the smoke script assumed rejected drafts survive
the host's refresh. The host correctly rebuilds accepted state; the script now re-enters
the complete draft before each rejection check. This fixture failure is not production RED.

## Verification

- RED: `./gradlew :manager:test --tests '*DevelopmentLongRunTest' :manager:javadoc
  :viewer:test`, exit 1, 12 missing `DevelopmentRunner` symbols, `BUILD FAILED in 895ms`.
- Replay RED: `./gradlew :manager:compileTestJava`, exit 1, two missing
  `SeasonRunner.verifyBoundaryReplays` method errors, `BUILD FAILED in 394ms`.
- GREEN: original focused command, exit 0, `BUILD SUCCESSFUL in 56s`; five new tests
  passed with zero failures/errors. Existing viewer tests passed. Manager Javadoc passed.
- `./gradlew :manager:installDist`, exit 0, `BUILD SUCCESSFUL in 549ms`.
- Final full command `./gradlew test :manager:javadoc :viewer:javadoc`, exit 0,
  `BUILD SUCCESSFUL in 5m 8s`; 25 actionable tasks / 3 executed / 22 up-to-date.
  Manager: 28 suites / 107 tests; viewer: 5 suites / 34 tests, all passing with zero
  failures, errors or skipped tests. Both public Javadocs passed; unchanged engine,
  batch and tools test tasks were up-to-date. Existing native-access warnings remain.

The Task 9 work above changed no engine code, dependency, map geometry, spatial
artifact, economic rule, transfer or Step 4 behavior. Its independent review subsequently
passed. Later limited 3B engine changes have separate evidence in
[Map-knowledge VERIFICATION](map-knowledge/VERIFICATION.md). Main-checkout user documentation
was not copied; this branch's documentation index still needs integration with those
separate user edits.
