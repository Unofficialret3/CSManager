# Pre-J rerun protocol

Started 2026-09-22; completion/review 2026-09-23. The implementation and critical
review were recorded before edits in `docs/pre-j-completion-plan.md`. This is a
repeat of the historical G/H5 protocol plus separate active-IGL experiments; it is
not a full-match or professional-realism certificate.

## Frozen inputs and sample units

- No-plan controls: `generated/pre-j-calibration/control-runtime`, hash manifest
  `control-runtime-hashes.json`. The final IGL runtime matches its event hashes on
  120 paired no-plan rounds (40 per map), comparing serial with parallel execution.
- G curves: 32 × 9 × 2,000 = 576,000 independent rounds, seeds 3,000,000–3,001,999
  paired across points. Eight attributes, both sides, arena_01/control_01. Role
  probes: two × nine × 5,000 = 90,000 rounds, same base seed, explicit role fixtures.
- Weight training: ten candidates × two maps × 500, first seed 4,000,000.
  Validation: baseline and the once-selected trade-belief-low, two maps × 500,
  first seed 4,100,000. Confirmation: two arms × three maps × 2,000, first seed
  4,200,000. Keep timing and J-gated metrics out of the loss. Failed validation
  blocks promotion even if a later diagnostic appears favorable.
- Reference: re-audited existing 12-match Mirage cohort, 96 eligible rounds; no new
  demo download, no duplicate v1 addition. Cluster intervals use match-map units.
- Consistency diagnostic: four × 500 rounds, seed 6,001,000; flash-score ablation is
  exploratory and cannot be promoted as useful utility timing.
- Encounter audit: Map1, 200 rounds, first seed 6,000,000; distinguish sampled LOS,
  directed visibility, first acquisition, damage and death. Retain 2/3/5s trades.
- Active IGL: frozen runtime/content in `igl-runtime-manifest.json`; 47,500 rounds.
  Two control maps have 1,000 samples per arm; Map1 has 500. Nineteen arms per map.
  Base seeds 5,500,000 / 5,600,000 / 5,700,000; family offsets 0 style, 10,000 cost,
  20,000 utility/Consistency, 30,000 Discipline, 40,000 Leadership. Pair only within
  family. All timing denominators are explicit; absent events are never zero seconds.
- Learning: 100 independent 12-round sequence replicates per adaptation arm (0/0.8)
  and stationary/switching pattern, 4,800 rounds. Bases 5,800,000 / 5,900,000, stride
  100 per replicate. Uncertainty is measured across sequences, not pooled rounds.

Pointwise intervals are not simultaneous across all comparisons. Zero-variance
paired samples may produce a zero-width normal interval; that describes these
samples, not proof of universal equality. Leadership's win effect includes both
selection and its existing reduction in personal caller burden; selection frequency
separately identifies the plan-quality mechanism. Good/poor utility labels were
chosen on the control-map pilot and do not assert universal quality on every map.
Blind event counts may overlap and do not measure assists or effective blind uptime.

## Reproduction

Run from the repository root with Java 25 and Python 3.9+. Use fresh output paths;
long runs must use a copied runtime, never an installDist directory being rebuilt.

```sh
./gradlew :batch:installDist
python3 -m tools.refstats.calibration_sweeps --out RUN/sweeps --runtime FROZEN_RUNTIME --n 2000 --seed 3000000
python3 -m tools.refstats.calibration_sweeps --out RUN/roles --runtime FROZEN_RUNTIME --role-probes --n 5000 --seed 3000000
python3 -m tools.refstats.calibration_weights --h5 --out RUN/weight-trials --runtime FROZEN_RUNTIME --reference RUN/reference.json --rosters RUN/sweeps --n 500 --training-seed 4000000 --validation-seed 4100000
python3 -m tools.refstats.calibration_weights --h5 --candidate trade-belief-low --out RUN/confirmation --runtime FROZEN_RUNTIME --reference RUN/reference.json --rosters RUN/sweeps --n 2000 --confirmation-seed 4200000 --maps arena_01 control_01 data/maps/Map1.json
python3 -m tools.refstats.calibration_confirmation --confirmation RUN/confirmation --reference RUN/reference.json --selection RUN/weight-trials/selection.json
python3 -m tools.refstats.calibration_consistency_probe --run RUN --seed 6001000
python3 -m tools.refstats.calibration_report --pre-j --sweeps RUN/sweeps --reference RUN/reference.json --weights RUN/weight-trials --confirmation RUN/confirmation --roles RUN/roles --out NEW_REPORT
python3 -m tools.refstats.calibration_utility_report --run RUN --out NEW_REPORT
python3 -m tools.refstats.pre_j_igl --out NEW_IGL_RUN --runtime FROZEN_RUNTIME
python3 -m tools.refstats.pre_j_igl_report --run NEW_IGL_RUN --out NEW_REPORT
```

`reference.json` records exact manifest, accepted rounds and archive/neutral hashes;
reuse only after the existing `calibration_reference` integrity checks. Encounter
and sequence commands plus their manifests are retained with their report artifacts.
The full raw runs remain under `generated/`; compact reviewable evidence is versioned
here. Runtime manifests identify an uncommitted workspace build, not just HEAD.

## Retained unsuccessful/pre-correction evidence

`pre-plant-correction/` contains the first active-IGL/sequence measurements. The
sequence report revealed that commanded B hits still produced A plants: Plant
preparation bypassed the received destination. It motivated the documented routing
correction and a fresh final run on the ranges above. These earlier results are not
final acceptance. Pilot 1/2 smoke plans frequently timed out; pilot 2 additionally
ended with a mutable-runtime ZipException. Raw development outputs remain under
`generated/pre-j-pilot-*`. None were used to promote AI weights.
