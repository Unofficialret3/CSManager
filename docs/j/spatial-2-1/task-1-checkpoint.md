> **Historical working note (2026-09-27), from an interrupted session.** Its statements such as "no task is complete" describe that moment only. They are superseded by [`THROUGH-J-COMPLETION.md` §2.1](../THROUGH-J-COMPLETION.md#21-required-spatial-follow-up--revaluatingpathfindingfacing) and its linked evidence; do not read this file as the current state.

# Task 1 checkpoint — incomplete (second handoff)

Stopped new work immediately at controller/user request. No commit made. No engine,
AI, map content or viewer production behavior changed. Current tests include unfinished
RED specifications and therefore the workspace is not expected to compile all tests yet.

## Current running command — inspect before resuming

Escalated unchanged baseline measurement remains active at checkpoint:
- unified exec session `21403`
- `/usr/bin/time` PID `84725`, Java PID `84726` (observed elapsed 42 seconds)
- output: `docs/j/spatial-2-1/baseline/`, `baseline-stdout.log`, `baseline-time.log`
- Last observed progress: Map3-BO1 repeat1. Expected total duration about 120 seconds.
- Do not launch concurrent heavy work; let finish, then inspect exit and RSS output.
- Poll session21403 if still accessible, otherwise inspect logs/processes. Do not
  automatically rerun an existing output directory or assume completion from files alone.

Command (already running with required escalation):
```
/usr/bin/time -l java -Xms512m -Xmx2g -XX:+UseSerialGC -cp 'batch/build/install/batch/lib/*' io.github.unofficialret3.cssim.batch.SpatialAcceptance docs/j/spatial-2-1/baseline 3 > docs/j/spatial-2-1/baseline-stdout.log 2> docs/j/spatial-2-1/baseline-time.log
```

## Files added/modified by this implementer

- Added `batch/src/main/java/io/github/unofficialret3/cssim/batch/SpatialAcceptance.java`
- Added `batch/src/test/java/io/github/unofficialret3/cssim/batch/SpatialAcceptanceTest.java`
- Added `batch/src/test/java/io/github/unofficialret3/cssim/batch/SpatialDiagnosticsTest.java`
- Added `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/SpatialSnapshotTest.java`
- Modified `engine/src/test/java/io/github/unofficialret3/cssim/engine/map/MoverTest.java`
  (one new bounded route-read test only)
- Added baseline source/content manifest, measurement directories/logs described below.
- This report, copied to `docs/j/spatial-2-1/task-1-checkpoint.md`.

Controller owns other plan/spec/review/handoff files; do not stage them accidentally.

## Implemented harness and tested state

Harness loads active bundled content once, records cold load CPU/wall, uses one
unmeasured full-match warmup per fixture, then defaults to three repeats of seven
Map1–Map7 full BO1 fixtures (seeds 210100–210106) plus active BO3 (210107).
Shared team veto preferences retain named BO1 map; passing test validates seven
selections without simulating rounds. BO3 uses default veto. Timings include session
construction and simulation, exclude hash/export. Reports raw process CPU/wall,
ticks, completed rounds, selected map IDs, event hash, abort/completion and JVM heap
pool peaks (explicitly not RSS). Retains first-repeat full replay per fixture.
Repeated event hashes checked against warmup. Requires fresh output, 1..20 repeats.
Protocol now frozen in design spec: fixed JVM options above, separate per-fixture
median CPU/tick and wall/tick <=1.35 baseline, external RSS, quiet single worker.
Harness still needs independent review; candidate/trace/diagnostic APIs not implemented.

## Commands and evidence

1. Harness test-first command:
   `./gradlew :batch:test --tests '*SpatialAcceptanceTest' > /tmp/spatial-task1-red.log 2>&1`
   Sandbox failed Gradle lock; escalated rerun failed compilation because harness
   class did not yet exist (expected missing-feature RED).
2. `./gradlew :batch:test --tests '*SpatialAcceptanceTest' :batch:installDist > /tmp/spatial-task1-harness.log 2>&1`
   Escalated execution passed, BUILD SUCCESSFUL in1s. Session90925 completed.
3. Source/content freeze before any engine behavior changes:
   `docs/j/spatial-2-1/baseline-source-content.json` records source HEAD9f78e2a,
   SHA256 for tracked engine/batch/viewer/data/build inputs, OS and hardware metadata.
   At freeze, only new untracked harness/test code existed; installed benchmark uses
   unchanged original engine. Hardware read required escalation after sandbox error.
4. First benchmark completed all24 measurements and8 warmups; all repeated event
   hashes identical, all fixtures completed. However `/usr/bin/time -l` failed:
   `time: sysctl kern.clockrate: Operation not permitted`, overall exit1. Retained as
   `baseline-rss-unavailable/` with INVALID.md and sibling `baseline-rss-unavailable-stdout.log`
   and `baseline-rss-unavailable-time.log`. Not valid complete budget evidence (RSS
   absent); not discarded or silently retried. CPU/wall/hash measurements remain.
5. Escalated identical rerun active as documented at top. No implementation changes
   between first and second measurement. No further expensive tasks started.

## Prepared but not yet run tests / proposed APIs

These were written while baseline ran, with no Gradle execution to avoid load:
- SpatialDiagnosticsTest expects `Engine.spatialSnapshots()`, `SpatialSnapshot`,
  `SpatialDiagnostics.text(snapshot)` and MAX_ROUTE_CELLS/MAX_CANDIDATES. It compares
  entire short diagnostic match, replay and next RNG draw to untouched twin, exercises
  repeated reads and immutable retained routes. NOT yet observed failing or implemented.
- SpatialSnapshotTest expects bounded immutable Candidate/ScoreTerm records with
  finite values and MAX_DETAILS. NOT yet run.
- MoverTest expects `remainingRoute(limit)`, `remainingWaypointCount()`, `destination()`;
  asserts actual remaining waypoint progress, immutable snapshot, negative bound rejection
  and empty route/destination after completion. NOT yet run.

Proposed implementation (not committed contract; review before coding): demand-only
immutable per-player SpatialSnapshot, max128 route preview, max32 candidates, max16
score/evidence details; include tick/player/side/alive/position/action/destination/full
remaining-count/facing/coarse-zone/geometry-attention-anchor. Preserve no-history default.
Mover read accessors copy current path slice and never advance it. RoundDriver diagnostic
methods delegate through KnowledgeBasedFacing; TacticalAi currentActionFor already exists.
GeometryFacingPlanner has private per-player Attention.target readable without rescoring.
Its anchor may be dormant during visible-target tracking; label that honestly.
Engine aggregates snapshots on request; viewer debug-only overlay and batch text consume
snapshots without scoring. No diagnostic runtime toggle should influence decision code.

## Next steps

1. Finish/inspect active baseline; verify24 rows/all completion/repeat hashes and actual
   external peak RSS. Generate retained per-fixture median summary and exact command docs.
2. Run prepared RED tests after quiet measurement finishes. Implement diagnostic contracts,
   text and viewer overlay preserving behavior. Fill later-slice candidate details as
   unavailable/empty now; do not fabricate scores/evidence.
3. Capture compact baseline retake/postplant/exposed-route/poor-facing traces on active
   maps with replay/seed/tick/player references, matching original baseline hashes.
   No failure traces or snapshots have been captured yet. Generic hashes do not prove
   behavioral quality or coverage. Test text/viewer consumption and diagnostics equality.
4. Authorized viewer test repair AFTER baseline capture: see
   `docs/j/spatial-2-1/baseline-test-investigation.md`; change only stale real-observation
   fixture seed31→122/comment/assertion message, preserving hard opportunity assertions.
   Not yet changed. Pre-existing viewer test remains failing on untouched baseline.
5. Run full suite/Javadocs/focused tests, self-review, report and commit task files only.
   Independent reviewer required; Task1 remains incomplete and not accepted.
