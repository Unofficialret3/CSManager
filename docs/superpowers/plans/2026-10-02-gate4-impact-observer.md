# Gate 4 Firearm-Impact Observer Implementation Plan

> **For agentic workers:** Use superpowers:executing-plans inline. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Measure physical armor and directed victim visibility at firearm impact without changing simulation behavior.

**Architecture:** An opt-in latest-tick immutable observer in `RoundSimulator` reads the existing scheduler state. A batch-only consumer exports hash-linked sidecars, and Python joins them to independently verified events at complete-match/series level.

**Tech Stack:** Java 25, Gradle/JUnit, Python `unittest`, gzip JSON lines.

**Spec:** `docs/superpowers/specs/2026-10-02-gate4-impact-observer.md`

## Global constraints

- No RNG, route-budget, belief or decision changes; observation disabled by default.
- Latest-tick observations only; immutable copies, no stored replay frames.
- No production edits in `engine/combat`, `engine/perception` or `engine/ai`.
- Frozen Map1–Map7 geometry and spatial atlas hashes remain unchanged.
- Missing economic gear and non-firearm openings remain explicitly unavailable.

## Review focus

- Multiple impacts in one tick must read each target's updated armor in firing order.
- Lethal hits must read victim visibility before death changes eligibility.
- A completed round's final-tick observations must be drained before session barriers.
- Observer state must reset per tick and per new simulator; no stale impact reuse.
- Overlapping or same-tick kills must match ordered damage, never nearest timestamps.

## Task 1: Exact impact-boundary observer

Files: create `engine/core/CombatImpactObservation.java` and its focused core test;
modify `engine/core/RoundSimulator.java` only.

- [x] Write failing fixtures for impact armor, one-sided visibility and observer identity.
- [x] Run focused tests and confirm failure due to the missing observer API.
- [x] Add `enableCombatImpactObservations()` and `combatImpactObservations()`;
  capture immutable tick/offset/player/gear/damage/visibility/support records.
- [x] Verify latest-tick clearing, absent gear, immutability, ordered armor depletion,
  observation-on/off events and a downstream RNG draw.
- [x] Run core/full Java tests and Javadoc checks; commit the observer.

Validation: `./gradlew test :engine:javadoc :batch:installDist --offline`
passed on 2026-10-02. Javadoc emitted 76 existing warnings; none name the new
observer or `RoundSimulator`. Log: `/tmp/csmanager-gate4-impact-check.log`.

## Task 2: Exact-hash pilot and independently checked reduction

Files: a standalone helper and protocol under `docs/j/gate4-impact/`;
`tools/refstats/gate4_impact_metrics.py` and focused tests.

- [x] Export one observation per firearm impact by directly stepping each round.
- [x] Write hand-authored joins for lethal/nonlethal hits, fire-first openings,
  same-tick impacts, depletion and missing observations; confirm failure first.
- [x] Require exact one-to-one ordered `Damage`/impact matching and canonical
  event hashes; reject missing, orphan or ambiguous records.
- [x] Replay frozen BO1 and active BO3 pilots; reconcile events, statistics,
  round counts and impact counts before interpreting metrics.
- [x] Run Python checks and retain pilot signatures and limitations.

The [pipeline pilot](../../../data/calibration/2026-09-29-gate4/IMPACT-PILOT.md)
reconciled 611 impacts/29 BO1 rounds and 750 impacts/36 BO3 rounds; events,
statistics and replay hashes exactly match untreated control. It also
verified completed-ledger resume and final report revalidation. The pilots
remain excluded from population acceptance estimates.

Code review found that pooled BO3 output omitted map cells and two executed
validation dependencies were absent from the source freeze. Both were
fixed before population capture, with a failing map-cell fixture, pool-index
identity test and fresh pipeline pilot. The reviewed delta has no remaining
findings. Full Python verification now passes 113 tests with one existing
optional-dependency skip. Cross-platform identity and performance remain
Gate 5 work; causal effects and population acceptance are not pilot claims.

## Task 3: Complete control capture and report

- [x] Freeze source/executable hashes and run all 3,700 existing control series.
- [x] Retain sidecar signatures and all map/side/armor cells with whole-series
  2,000-draw intervals; report fire-first opening missingness explicitly.
- [x] Update the metric dictionary, acceptance ledger and `BALANCE.md`.
- [x] Verify exact source/report hashes, tests and checklist; commit evidence.

Complete report SHA-256: `a1835a68eb2d9ac4c00a14cca0b8e8a7b6b95152064135e4fc9436e72574912b`. All 3,700 units independently reconciled; evidence committed in `b921f89`. See [complete report](../../../data/calibration/2026-09-29-gate4/IMPACT-REPORT.md). This finishes this observer plan, not Gate 4 acceptance.
