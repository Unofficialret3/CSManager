# H5 protocol — post-utility rerun of G

Simulation baseline: `2a1641f` with H1–H4 and the subsequent smoke/flash/fire-aware
facing integration. H5 adds measurement output and a scenario-policy fingerprint;
it initially changes no decision or combat formula. Frozen JAR hashes are retained
with the results. Older G results include intervening spacing/facing changes and
therefore are historical comparisons, not a controlled estimate of utility's effect.

## Experiments and decision rule

- G1: all eight implemented attributes, 50–90 in steps of five, 2,000 seeds
  42–2041 per point, both sides on arena_01 and control_01: 576,000 rounds.
  AWPING uses AWP; all other sweeps use AK. Non-swept attributes are 80 on both
  teams. Discipline uses identical Support roles and conflicting dispositions.
- G2 probes: Control CT Anchor and Control T Entry, 5,000 seeds per point,
  50–90 in steps of five: 90,000 additional rounds. Negative effects can be valid
  role adherence; an interval crossing zero is not evidence that a skill is inert.
- G3: revalidate the existing 12-match Mirage cohort's extraction integrity and
  exact freeze-end loadout filter. Retain 2,000 whole-match bootstrap resamples
  and the existing T1/J gates. No demo download or reparsing is needed.
- Weight search: the previous eight candidates plus smoke pressure 0.5 and 3.0,
  with all other weights fixed. 500 training seeds starting at 42 on Arena and
  Control; select lowest mean T1 loss, then 500 held-out seeds starting at 100042.
  The T1 loss includes KAST, survival, five-second trades and multi-kills only.
- Confirmation: baseline and selected candidate, 2,000 fresh seeds starting at
  200042 on Arena, Control and Map1. Promote only if held-out directional validation
  passes both training geometries AND the upper bound of the seed-paired 95% loss
  difference is below zero on all three confirmation geometries. Otherwise retain
  current weights. No refitting after viewing confirmation outcomes.
- G4: retain every result, exact command, input, scenario hash and selected-candidate
  decision; record outcomes and unresolved limitations in BALANCE and roadmap.

Flash's sole positive consideration weight cancels in the normalized geometric
mean, so changing that weight is not an identifiable tuning experiment. Smoke's
two-factor ratio is identifiable. Grenade effect constants are not fit to aggregate
win rates: validated conditional effect targets are still missing.

## Additional checks

`utility.csv` contains raw throw, activation and flash-exposure events. Report
enemy/friendly/self exposures separately. Exposures can overlap and do not establish
flash assists or effective blind uptime. The fixed inventory is one smoke and two
flashes per player; Molotov AI remains deferred by H4's explicit decision.

Compute opening-time, first-enemy-damage and traded-death-delay distributions using
the same reducer on the eligible demos and simulation. First damage is not first
contact. Contact-stage diagnostics require a separate read-only simulator audit;
spatial timing is excluded from coefficient fitting. Use nearest-rank quantiles and
explicit denominators; retain two/three/five-second trade sensitivity.

A separate 200-round Map1 encounter audit uses seeds 700042–700241 and the same
all-80 rosters. This retains the previous facing audit's seed range for historical
comparison; it is not a training/validation/confirmation sample. Its static LOS
column excludes smoke, while directed visibility consults the live smoke/blindness
state. First kill exact time uses within-tick combat event time; neutral export
distributions retain the tick timestamps shared by the demo/sim reducer.
Audit frames are sampled before `advanceUtility()`: utility activation/expiry or
flash detonation can change combat visibility later in that same tick. Frame-based
visibility/exposure fields must not be treated as exact fire-time observations.

Require identical all-80 event hashes across all same-weapon, same-role sweep
fixtures, exporter/parallel-run equality, raw-export versus Java metric agreement,
and the Java/Python regression suites. No RNG draws or engine dependencies are added.

Exploratory follow-up, outside weight selection: after the Arena T Consistency
curve inverted, run a 2×2 diagnostic at Consistency 50/90 with the default policy
and a zero flash base score, 500 seed pairs starting at 800042. The latter is not
an inventory-off switch (noise can still select the candidate) and is not eligible
for promotion. Keep the inputs and both endpoints; no further ablation search.

## Reproduction

Run from the repository root with the existing extracted data present:

```sh
./gradlew test :engine:javadoc :batch:javadoc :batch:installDist
python3 -m tools.refstats.calibration_reference --out generated/h5-calibration/reference.json
python3 -m tools.refstats.calibration_sweeps --out generated/h5-calibration/sweeps --n 2000
python3 -m tools.refstats.calibration_sweeps --out generated/h5-calibration/roles --role-probes --n 5000
python3 -m tools.refstats.calibration_weights --h5 --out generated/h5-calibration/weight-trials --reference generated/h5-calibration/reference.json --rosters generated/h5-calibration/sweeps --n 500
# Read selection.json and replace SELECTED with its selected candidate:
python3 -m tools.refstats.calibration_weights --h5 --out generated/h5-calibration/confirmation --reference generated/h5-calibration/reference.json --rosters generated/h5-calibration/sweeps --n 2000 --candidate SELECTED --maps arena_01 control_01 data/maps/Map1.json
python3 -m tools.refstats.calibration_confirmation --confirmation generated/h5-calibration/confirmation --reference generated/h5-calibration/reference.json --selection generated/h5-calibration/weight-trials/selection.json
python3 -m tools.refstats.calibration_consistency_probe --run generated/h5-calibration
python3 -m tools.refstats.calibration_report --h5 --sweeps generated/h5-calibration/sweeps --reference generated/h5-calibration/reference.json --weights generated/h5-calibration/weight-trials --confirmation generated/h5-calibration/confirmation --roles generated/h5-calibration/roles --out generated/h5-report
python3 -m tools.refstats.calibration_utility_report --run generated/h5-calibration --out generated/h5-report
generated/h5-calibration/sweeps/runtime/bin/batch --a generated/h5-calibration/sweeps/a.json --b generated/h5-calibration/sweeps/b.json --map data/maps/Map1.json --n 200 --seed 700042 --audit-out generated/h5-calibration/map1-audit --out generated/h5-calibration/map1-audit-rounds.csv
python3 -m tools.refstats.encounter_report --audit generated/h5-calibration/map1-audit --out generated/h5-calibration/map1-audit-report
python3 -m unittest discover -s tools/refstats -t .
```

Use new output directories when reproducing; completed runs are preserved.
