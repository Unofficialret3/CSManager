# Gate 4 Behavioral Acceptance Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Produce reproducible, capability-honest post-J behavioral evidence and promote only root-caused, independently confirmed improvements.

**Architecture:** Freeze the active content and executable before measurement; use the existing full-match event/replay export and independent Python reducer for match-level facts. Add read-only spatial observation only for questions the event stream cannot answer. Keep exploratory, training, validation and confirmation seeds separate; link every candidate to its frozen control.

**Tech Stack:** Java 25/Gradle engine and batch, Python 3 `unittest` and `tools/refstats`, JSON/CSV evidence.

**Spec:** `docs/superpowers/specs/2026-09-29-gate4-behavioral-acceptance-design.md`

## Global Constraints

- Same `(MatchSetup, Seed, input sequence)` must produce byte-identical events; diagnostics consume no RNG or route budget.
- Keep Map1–Map7 and their spatial artifacts frozen; do not fit custom-map absolute outcomes to Mirage.
- No `engine/combat`, `engine/perception` or `engine/ai` production edit without explicit go-ahead under `AGENTS.md`.
- Preserve `N/A` for unavailable observations; fire kills do not count as firearm trades.
- One complete match or series is the uncertainty unit; aborted runs remain visible.

## Review Focus

1. A pool JSON changes after the jar freeze: Task 1 fingerprints every `data/**/*.json` file and verifies it remains unchanged after the pilot.
2. A pilot run aborts after writing partial evidence: Task 1 preserves the directory and reports failure, never replaces it or treats missing series as success.
3. A no-plant round is counted as a failed defuse: Task 2 tests denominator eligibility explicitly.
4. A later flash or repeated smoke inflates distinct useful utility: Task 2 tests unique victim/effect attribution and reports ambiguous observations as unavailable.
5. A spatial observer changes replay hashes or calls a second route search: Task 3 pairs observer-on/off hashes and checks the shared route-budget counter.

---

### Task 1: Freeze active-pool inputs and run a pipeline pilot

**Files:** Modify `tools/refstats/run_match_acceptance.py`, `tools/refstats/test_full_match.py`, `batch/README.md`; create `data/calibration/2026-09-29-gate4/PROTOCOL.md` and `PILOT.md`.

**Interfaces:** `frozen_content(root: Path) -> dict[str, str]` hashes all regular `data/**/*.json`; wrapper CLI gains `--pool data/match-pools/active-v1.json`. It passes the pool to `MatchAcceptance` and stores its path, SHA-256, content hashes and pilot-only seed range in `manifest.json`.

- [x] Write an integration test proving the selected active pool is run, content-addressed and independently reconciled; verify a missing pool is rejected before output creation.
- [x] Run the focused test and observe failure on the formerly unrecognized `--pool` argument.
- [x] Implement the wrapper and fail closed if frozen content or jar hashes change; keep fresh-output-directory semantics.
- [x] Run the focused test, full Python suite and `./gradlew :batch:installDist test`.
- [x] Predeclare `4204000000`–`4204000002` as pilot-only before running; execute three active-pool BO3s and record hashes/aborts in `PILOT.md`.
- [x] Commit the compact pilot report; leave large raw events in ignored `generated/`.

### Task 2: Build a full-match behavior reducer

**Files:** Create `tools/refstats/gate4_match_metrics.py`, `tools/refstats/test_gate4_match_metrics.py`, `data/calibration/2026-09-29-gate4/METRICS.md`; reuse `tools/refstats/full_match.py` and `j_reference_compare.py` without changing their metric definitions.

**Interfaces:** `measure_series(series_dir: Path) -> dict` takes one verified series and emits numerator, denominator, eligibility and missing-reason fields by map/side/gear; `aggregate_series(rows: list[dict]) -> dict` resamples complete series only.

- [x] Write hand-authored no-plant, OT, score/loss-recovery, spending, gear and flash-overlap fixtures; keep CT approach, exact pressure, survivor inventory and effective smoke visibility `N/A` until an observer supplies them.
- [x] Watch the focused tests fail, then implement event-derived metrics by joining verified events, `round-loadouts.json` and round context.
- [x] Run focused and full Python checks; write `METRICS.md` with source, unit and limits for every field.
- [x] Commit reducer, tests and metric dictionary.

### Task 3: Add read-only spatial and decision observations

**Files:** Batch-side observer under `batch/src/main/java/io/github/unofficialret3/cssim/batch/` plus focused tests there; `tools/refstats/gate4_spatial_metrics.py` and tests. The observer runs as a separate opt-in CLI on the same seed/pool and prints the event hash for comparison with `MatchAcceptance`; the event/replay schema remains unchanged.

**Interfaces:** A versioned per-tick sidecar keyed by map/round/tick/player records observed position, facing, action, cached route-budget usage and policy-reported destination. Python reduces cached-plan detour and CT post-plant movement. Dynamic visibility, coverage, exposed stopping time and other unexposed signals remain `N/A` until a safe public observer exists.

- [x] Write observer-on/off fixed-seed tests proving identical events, statistics and replay hashes; test no second path search/RNG consumption.
- [x] Write hand-authored Python rows for a clear approach, a retained wrong-site call and a death en route; assert their separate post-plant classifications.
- [x] Implement only observables exposed by public read-only APIs. Mark inaccessible signals `N/A` rather than crossing `engine/ai` or `engine/perception` boundaries silently.
- [x] Run focused Java/Python and determinism tests, then commit observer and reducer.

### Task 4: Predeclare and execute the frozen control campaign

**Files:** Add `data/calibration/2026-09-29-gate4/CONTROL.md`, `CONTROL.json` and a deterministic report builder under `tools/refstats/`; update `BALANCE.md` with links, not selected favorable rows.

**Interfaces:** One declared campaign manifest maps disjoint seed ranges to active map, initial side, role/equipment context and BO1/BO3 unit. The report consumes Task 2/3 schemas and emits all map/side cells, whole-match intervals, missingness and adverse cases.

- [x] Review pilot cost and precision *before* viewing any treatment result; lock 500 BO1/map/arm and 200 BO3 or document a pre-outcome budget change.
- [x] Test manifest duplicate/overlapping-seed rejection and missing-series failure; run the frozen control campaign.
- [x] Reconcile full events/gear and spatial sidecars; report the retained two-defuse, trace-2 and 11-round CT non-approach questions on current code with appropriate denominators. The diagnostic two-defuse and trace-2 evidence remains historical; the current control's seven-map no-six distribution is reported separately.
- [x] Commit compact protocol, manifest, signatures and report; keep large evidence generated but content-addressed (`8feb096`).

### Task 5: Investigate candidates and confirm one at a time

**Files:** Per-candidate dated notes under `data/calibration/2026-09-29-gate4/candidates/`, corresponding focused tests, and `BALANCE.md`; production files only after a root cause is demonstrated and folder authorization is satisfied.

**Interfaces:** Candidate card names one mechanism, exact changed inputs, primary metric, 5-percentage-point rate and 5-second timing nonregression margins, training/validation/confirmation seeds and rollback criterion before any treatment output.

- [ ] Repeat J-equipment attribute, role, IGL and utility sweeps; separate Composure from Consistency and preserve adverse contexts. The 2026-10-02 [input/replay pilot](../../../data/calibration/2026-09-29-gate4/SWEEP-PILOT.md) establishes one-axis full-match execution; full curves and controlled-pressure/style comparisons remain open.
- [ ] Root-cause buy recovery, retake non-approach, opening visibility and sparse defuses with event/spatial traces; reject changes justified solely by aggregate win rate. The [rifle/armor budget diagnostic](../../j/gate4-buy/PROTOCOL.md) now has seven passing focused tests, exact original-content binding, two verified pilot units and clean fresh review; its [full 3,700-unit report](../../../data/calibration/2026-09-29-gate4/BUY-BUDGET-REPORT.md) is verified and retained. C2 is predeclared; policy superiority is unproven.
- [ ] For each candidate, write a failing mechanism test, make the smallest authorized change, run paired training and independent validation, then either reject or freeze it for held-out confirmation.
- [ ] Retain every candidate, interval and rejection in `BALANCE.md`; any later policy change invalidates its old confirmation.

### Task 6: Human-readable traces and Gate 4 decision

**Files:** Add `data/calibration/2026-09-29-gate4/ACCEPTANCE.md`; update `BALANCE.md`, `docs/j/THROUGH-J-COMPLETION.md` §4 and `roadmap.md` only for evidence-backed decisions.

**Interfaces:** A fixed sampling rule selects at least 20 complete round logs across maps/sides/outcomes/failure modes. Acceptance lists each §4 checkbox, evidence link, adverse/null result and remaining limit.

- [ ] Sample and read at least 20 traces; record support, crossfire, rotation, attention, passivity, monopolies and style legibility with links to exact seeds/rounds.
- [ ] Run held-out confirmation on the frozen accepted candidate and re-run all affected sweeps; preserve zero and adverse findings.
- [ ] Verify tests, hashes and checklist line by line; sign off only passing criteria or record the owner's explicit revised scope.
- [ ] Commit compact final evidence and decision.
