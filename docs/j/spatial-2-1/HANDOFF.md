> **Historical working note (2026-09-27), from an interrupted session.** Its statements such as "no task is complete" describe that moment only. They are superseded by [`THROUGH-J-COMPLETION.md` §2.1](../THROUGH-J-COMPLETION.md#21-required-spatial-follow-up--revaluatingpathfindingfacing) and its linked evidence; do not read this file as the current state.

# Spatial §2.1 handoff — 2026-09-27

## Latest checkpoint (supersedes earlier next-step notes below)

User briefly resumed, then requested readiness to hand off again. Builder is now
stopping new work and updating `task-1-checkpoint.md`. **No task is complete.**

- Independent plan review findings have ALL been resolved at specification level;
  see final scoped verdict in `plan-review.md` and spec's review clarifications.
  Do not repeat that review. Concrete atlas API proposal is now recorded in
  `atlas-interface-proposal.md` and adopted with constraints in Task 2 of the plan.
- Original source/content/hardware freeze is captured in
  `baseline-source-content.json`.
- First complete cohort: all 24 measured matches finished normally with repeated
  hashes identical. Retained as `baseline-rss-unavailable/` and associated logs:
  `/usr/bin/time -l` hit sandbox `sysctl kern.clockrate` denial, so RSS is absent.
  It is invalid for complete budget acceptance, not silently discarded.
- Identical escalated rerun **still running at checkpoint**, exec session **21403**,
  outputs `baseline/`, `baseline-stdout.log`, `baseline-time.log` in this directory.
  At last report it had finished Map2 of eight fixtures, roughly 90 seconds left.
  It uses unchanged installed baseline engine. Let it finish; do not rebuild jars,
  start competing heavy jobs, or delete/overwrite output. Poll session/logs first.
- NEW TEST-FIRST PARTIAL FILES: batch `SpatialDiagnosticsTest.java`, engine
  `SpatialSnapshotTest.java`, modified engine `MoverTest.java`. These have NOT been
  compiled; corresponding diagnostic production APIs do NOT yet exist. The working
  tree may therefore fail compilation until Task 1 is resumed. This is an intentional
  incomplete checkpoint, not a passing state. Preserve the tests.
- Earlier preliminary `SpatialAcceptanceTest` alone passed with the harness.
  No diagnostic production implementation, trace capture, viewer seed repair,
  task code review or commit has occurred. Tasks 2–6 remain unstarted.

Resume by reading the updated builder checkpoint/report, waiting for baseline
session 21403, then completing Task 1 and its separate review. Do not run the old
'refine protocol before baseline' instructions: that has now been completed.

## User request and stop point

User: read docs/j/THROUGH-J-COMPLETION.md and implement all §2.1 thoroughly;
controller plans, subagent builds, a different subagent reviews; parallelize
independent work where useful. Then user requested handoff ASAP because of the
session limit. Do not restart discovery or mistake this checkpoint for completion.

## Workspace

- Repo `/Users/marius/IdeaProjects/CSManager`, local branch `spatial-ai-2-1`.
- Starting HEAD `9f78e2a23a0dd91382e5f3fc8d1406b2187e6264`; clean before work.
- No merge/push requested. New branch created successfully after sandbox escalation.
- Current work is uncommitted. Preserve it; inspect status before any mutation.
- Plan: `docs/superpowers/plans/2026-09-27-spatial-ai.md`.
- Design: `docs/superpowers/specs/2026-09-27-spatial-ai-design.md`.
- Execution ledger/brief/report: `.superpowers/sdd/2026-09-27-spatial-ai/` (ignored).
- Only Task 1 has been dispatched. Tasks 2–6 NOT STARTED. No §2.1 box is closed.

## Agents and partial implementation

- `/root/build_baseline`: Task 1 builder, explicitly told to checkpoint immediately
  and write `.superpowers/sdd/2026-09-27-spatial-ai/task-1-report.md` including
  unfinished work and running commands. Read this report before resuming. At the
  checkpoint, it reports preliminary `SpatialAcceptance.java` in batch main and
  `SpatialAcceptanceTest.java` in batch tests. No engine/viewer behavior changes,
  benchmarks or commits. A copy of its report is requested at
  `docs/j/spatial-2-1/task-1-checkpoint.md`.
  Gradle focused test/installDist (exec session **90925**) finished successfully:
  `/tmp/spatial-task1-harness.log` ends `BUILD SUCCESSFUL in 1s`, verified by
  controller. This is only preliminary harness validation, not Task 1 acceptance.
- `/root/spatial_audit`: finished read-only architecture and baseline-failure work.
- `/root/review_plan`: finished read-only independent plan review.
- Builder must not review its own changes as the only review. No code review has
  happened yet. Do not dispatch another writer until builder has checkpointed/stopped.
- Agents may not survive a new session: reports, not agent availability, are truth.

## Verified baseline and known pre-existing failure

`./gradlew test :batch:installDist > /tmp/csmanager-spatial-baseline-tests.log 2>&1`
completed: engine and batch tests passed; viewer failed one existing test,
`LiveRoundTest.nextSessionTendencyStartsFreshAndFoldsARealObservation`.
Seed 31 expected one real plant observation but produced zero. Production source
was unchanged. See [investigation](baseline-test-investigation.md): prior dead-IGL
RNG change retuned the equivalent batch fixture to 122 but omitted viewer.
Direct exact-fixture probe confirms 122 produces A_SITE / 1 opportunity / estimate
0.8, while 41 remains the valid negative control. Fix seed/comment/message only,
preserving assertions, then run focused LiveRoundTest. Do not weaken the test.

No full-match CPU/wall/memory baseline has yet been reported. Capture it BEFORE
behavior changes. The installed baseline distribution exists from the build.

## Critical next work

1. Read builder checkpoint report and inspect diff/status; ensure no old process
   is still changing files or competing with measurements.
2. Resolve [independent plan review](plan-review.md) BEFORE dependent implementation.
   Task 1 can proceed, but benchmark protocol must be pinned before recording:
   fixed seeds/fixtures, warmups/repetitions, per-fixture aggregation, JVM/environment,
   CPU definition, peak RSS/retained atlas measurement, retry rule and per-slice costs.
3. Before Tasks 3–4, explicitly settle retake approach → entry → Defuse action
   ownership while preserving the existing noise mechanism; spatial movement alone
   cannot guarantee Defuse is selected. Bound aggregate route calls across position
   and route selection, fallback and repeated urgency invalidations.
4. Before Tasks 2–5, settle stable approach identity/shortlist quality acceptance and
   observation/expiry contract for hazard preferences. See review for exact concerns.
5. Resume Task 1 implementation only. Capture source/content, real poor traces,
   cold/warm benchmark, observational snapshots/text/viewer diagnostics and tests.
6. Obtain distinct task review using brief + report + a saved full diff. Fix findings
   through builder; then advance through Tasks 2–6 with the same review discipline.

## Architecture findings already established

See [planning audit](planning-audit.md) for integration points/test anchors.
TacticalAi stops zone movement on mere membership, chooses nearest-edge/farthest
reposition cells, and defuse/pickup bypass `pathTo`. Keep one Reposition action
candidate to avoid multiplying Gaussian draws. GeometryFacingPlanner resets
attention across observer cells and discounts globally supplied unseen hazards.
Keep physical LOS truth separate from knowledge-limited tactical preferences.

## Constraints and controller decisions

Frozen Map1–Map7 must remain byte-identical. One match RNG; fixed order; no engine
wall clock or parallelism, no decision-relevant HashMap/HashSet, zero engine project
dependencies. Preserve planner/beliefs/roles/disposition/noise/combat/turning and
objective interaction locks. Public APIs need complete Javadoc.

Controller rulings so far (ledger has same entries):
- Work on a local feature branch in the existing clean checkout, one writer and
  independent read-only reviewers. Cost: checkout is now on the feature branch.
- Predeclare warm CPU/wall per tick <=1.35× baseline, atlas <=32 MiB total,
  peak RSS <=baseline+128 MiB, seven-map offline generation <=120 seconds.
  Cost if unrealistic: optimization/rework; do not silently enlarge after measuring.

These budget bounds are proposals chosen before behavior changes, not measured
success. Plan review correctly demands a more precise measurement protocol.
No human/calibration acceptance in gates 4–6 can be granted by this work.

## Tools / permissions

Gradle initially failed under sandbox due external cache access; rerun with escalation.
Git metadata writes also require escalation; `git switch -c` was approved.
Approved baseline Gradle invocation is listed above. Do not bypass sandbox approvals.
Subagent workflow skill was read; use task-brief/review-package helpers under
`/Users/marius/.codex/plugins/cache/openai-curated-remote/superpowers/6.4.2/skills/subagent-driven-development/scripts/`.
User explicitly authorized autonomous planning/execution, so do not impose repeated
spec/plan approval stops. Still report actual unresolved evidence honestly.
