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
