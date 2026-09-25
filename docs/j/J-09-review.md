# J-09 — pressure and Composure

## Plan before implementation (2026-09-24)

Add Composure (finite 0–100, neutral 50) to `Attributes`, preserving all older Java
constructors and roster defaults. Version new roster/replay serialization. Preserve
Consistency/GameSense baseline noise and the existing single Gaussian draw per scored
candidate. Composure changes only the pressure slope: `0.15 * (2 - composure / 50)`.
At 50 the old 0.15 slope is exact; at zero pressure all Composure values are identical.
No duel noise, damage, leadership, experience, tournament or career effects are added.

Attach an immutable `RoundPressureContext` when StandardRound assembles a round. Engine
supplies side-mapped cumulative scores, regulation/OT-block scores, current win target
and OT flag. Legacy and fixed-count modes get a neutral context. OT uses block-local
scores for matchpoint, never cumulative scores. Rebuild after halftime, OT and map reset.

Decision pressure combines the old living-count deficit `n` and a bounded public
score context `m` as `n + (1-n)*m`. Context is `0.25 * progress * closeness +
0.35 * mapPoint + 0.20 * overtime`, with progress = max active-stage wins / target,
closeness = 1 - abs(score difference) / target. This is a declared uncalibrated
simulator policy, not a claim about human psychology. Stakes/experience stay neutral.

Touched areas: core Attributes/context/assembly/Engine; AI noise only; batch roster and
skill copying; content fingerprints and replay codecs; focused mechanism, lifecycle,
serialization and actual replay tests; a reproducible bounded pressure experiment.

## Critical review before implementation

- `pressureOf` also feeds role discipline and utility preferences. Replacing it globally
  would couple several mechanics. Keep that numeric tactical signal unchanged; combine
  match context only at decision-noise evaluation. No extra random draws.
- A high cumulative OT score is not perpetual map point. Use the current OT block score
  and target. Capture before the round, then keep it immutable through settlement.
- Merely adding a record field changes content hashes, and the full-series codec lacks
  a behavior policy identifier. Version schemas and fingerprint the actual pressure
  constants/formula; reject older replay schemas with an explicit pinned-engine message
  rather than silently reinterpret them. Old roster files still default to Composure 50.
- A noise ordering test cannot prove stronger players win more. Test baseline/slope
  independence first, then report paired match outcomes including null/adverse results.
- No manager history exists. Do not infer experience or tournament stakes.

Failure criteria: nonzero Composure effect at zero pressure; changed neutral legacy
noise/RNG; stale side/map/OT context; silent attribute loss in sweeps; same-revision
Composure/policy tampering accepted by replay; extra random draws in the formula.

## Predeclared experiment

Freeze code/content hashes before measurement. Use the real regulation Engine, MR12/MR3,
actual catalog, automatic accepted buy recommendations and default tactic decisions.
Maps: `control_01` and `Map1`; defaults and map limitations are reported, not tuned.
Compare team A Composure 20 versus 80, B at 50; every other attribute fixed. Alternate
A's initial side by seed parity. Unit: independent complete match; pair arms by seed.
Retain aborted matches separately; never turn them into losses or drop their accounting.

Validation: seeds 909000–909003 per map (4 pairs each). Held-out: 910000–910063 per map
(64 pairs each, 128 pairs total). No coefficient changes after outcomes are inspected.
This reduces the plan's proposed 1,000-pair performance campaign to a bounded mechanism
pilot: worst-case normal 95% paired win-difference half-width is about 17.3 percentage
points pooled (24.5 per map), insufficient for modest superiority claims. Report that
limit and raw per-match rows, pressure exposure and match outcomes. Broader calibration
belongs to J-11; mechanical correctness does not require a favorable win-rate shift.

## Implemented behavior and review findings

`RoundPressureContext` records side-mapped map and stage scores, win target and OT.
StandardRound captures it from the existing owning Engine when actors are assembled.
Tests follow real halftime/OT transitions, a tied OT-block reset and fresh series maps.
No persistent team score is keyed by side, and no second lifecycle loop was introduced.

The old numeric pressure helper still feeds role/utility behavior. Only score noise
uses `decisionPressureOf`; Composure 50 preserves the numeric-only slope exactly,
including zero-pressure bit equality across Composure values. Tests also exercise
actual action selection under nonzero importance and verify no additional RNG draw.
The first draft of that action test compared event hashes after one tick: chosen
movement targets need not have emitted different events yet. Comparing actual selected
actions establishes the intended observation without tuning a fixture's weights.

Roster schema 1/old constructors default Composure to 50. Schema 2 requires explicit
Composure. Skill sweeps preserve it when changing another axis. New round replay schema
3 serializes it; series replay and setup manifests are schema 2. Pressure formula and
constants participate in content identity. Older replay schemas are explicitly rejected
with a pinned-engine instruction. Both non-neutral round and series replay reproduce
canonical events; changed policy and changed Composure content are rejected.

The public importance context describes map-clinching points, not an invented separate
series-final/tournament-stakes bonus. Cumulative score is diagnostic; the active stage
supplies importance so a fresh OT block is not permanently at map point. All coefficients
remain simulator choices; no duel noise, damage, role weights or utility weights changed.

## Experiment and limits

See [raw evidence, protocol and reduction](../../data/calibration/2026-09-24-j09/README.md).
Validation completed 16 matches; held-out completed 256 matches, zero aborts. Control's
paired difference was +3.13 percentage points (approx. 95% interval −14.32 to +20.57);
Map1's was +31.25 (+14.99 to +47.51). The paired pooled estimate, clustered over the 64
seeds shared by both maps, was +17.19 (+3.69 to +30.68). This is a bounded integration
pilot, not a universal monotonicity or calibration result. No coefficient changed after
outcome inspection. Control's null/adverse-compatible interval remains visible.

The proposed larger J-11 campaign, approved map pool, human review and cross-platform
hash campaign remain open. J-08's separate neutral Python-adapter reconciliation gap
is unchanged. No J-10 viewer/full-match UI completion is claimed here.

## Final validation

`./gradlew test :engine:javadoc :batch:javadoc :viewer:javadoc :batch:installDist`
passed: **877 Java tests**, zero failures/errors/skips (engine 756, batch 79, viewer 21,
tools 21). Engine Javadocs retain 46 existing warnings; batch retains its existing
warning. No new public-API warning was introduced. Log: `/tmp/csmanager-j09-final.log`.
Python reference checks: 42 tests run, 41 passed and one existing optional dependency
skip (`/tmp/csmanager-j09-python.log`).

Final-build verification reran the 16 validation matches with different independent-
match scheduling (`common.parallelism=1` versus 4). Both CSVs, every event hash and the
manifest are byte-identical to the frozen measurement build. This establishes local
reexecution/scheduling parity, not a cross-OS claim. See `verification-build.json` in the
evidence directory. Only documentation and redundant schema-check cleanup followed the
measurement freeze; no pressure coefficients or gameplay logic changed.

Roadmap/plan/decisions and roster/replay compatibility documentation are updated. J-09
is mechanically implemented with bounded pilot evidence; J-10 and J-11 remain open.
