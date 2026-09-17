# Local utility before Block I — 2026-09-17

## Decision

Retain the local smoke/flash repair. It removes unsupported spawn dumping and demonstrates useful flash effects without hidden enemy positions. Team coordination remains in Block I; full realism acceptance remains open.

The completed H5 measurement pass was committed as `1c4228a`. Final policy: `H5-v3-local-utility`. No combat, grenade-effect, attribute or JSON weight constants were changed.

## Fresh paired comparison

500 rounds per policy/map, all attributes 80, A=T, default weights. Seeds 1000042–1000541. Counts below cover both teams; exposures can overlap and are not flash assists or effective blind uptime.

| Map / policy | Flashes | Enemy exposures | Friendly + self exposures | Flash median / p90 (s) | Smokes | A wins |
|---|---:|---:|---:|---|---:|---:|
| arena_01 / before | 9000 | 10085 | 9513 | 0.0 / 0.1 | 32 | 140/500 |
| control_01 / before | 9147 | 9956 | 9152 | 0.1 / 0.1 | 17 | 189/500 |
| Map1 / before | 9420 | 0 | 0 | 0.1 / 0.1 | 221 | 365/500 |
| arena_01 / after | 635 | 878 | 343 | 1.0 / 2.3 | 60 | 217/500 |
| control_01 / after | 444 | 400 | 111 | 2.4 / 6.8 | 26 | 201/500 |
| Map1 / after | 168 | 103 | 48 | 22.7 / 44.1 | 69 | 395/500 |


## Consistency interaction

Arena T, only A Consistency changes 50→90; all other attributes remain 80. Fresh seed pairs 1050042–1050541 within each policy. Pointwise paired 95% intervals:

| Policy | Win-rate change (pp) | 95% interval (pp) |
|---|---:|---|
| before | -13.60 | [-18.29, -8.91] |
| after | +5.00 | [-0.66, +10.66] |

The large negative baseline endpoint is no longer observed, but the repaired-policy interval includes zero. This is not proof of a universal positive skill effect. Keep the mechanic and repeat broader curves at I acceptance.

## Remaining timing gaps

| Map / policy | Mean opening (s) | Median trade delay (s) | Traded within 5 s (%) |
|---|---:|---:|---:|
| arena_01 / before | 1.033 | 1.000 | 28.81 |
| control_01 / before | 2.506 | 0.400 | 36.33 |
| Map1 / before | 17.339 | 0.400 | 25.12 |
| arena_01 / after | 0.747 | 1.200 | 47.18 |
| control_01 / after | 2.012 | 0.400 | 36.60 |
| Map1 / after | 17.191 | 0.400 | 20.41 |

Map1 still opens around 17 seconds, versus 40.49 seconds in the eligible H5 demos, and its median trade delay remains 0.400 seconds versus 1.516 seconds. Arena trades increase substantially. These are material behavior changes and unresolved calibration limits; aggregate similarity on one map is not an acceptance criterion for this repair.

## Development result and scope

The first 5,000-round comparison (seeds 900042/950042) used a direct product of bounded preference/resource scores. It nearly suppressed utility completely. `development.json` retains that result; it was rejected as the final composition. The final independent comparison uses the revised geometric composition, preserves the generic score-floor semantics, applies friendly cost after opportunity saturation, and uses flash effect range for overlap. Total experiments: 10,000 rounds across development and final comparison.

Local usefulness, feasible targets, friendly risk and overlapping friendly commitments are implemented before I. Received calls, readiness, designated throwers and synchronized executes belong in I P3–P6. Controlled grenade-effect extraction remains separate; Java/neutral fire statistics are required before Molotov AI. Full G/H5 calibration follows I P10 and J.

Five samples approximate each believed zone. Enemy facing is uncertain; friendly facing is current, not a guarantee at detonation. The search only models direct visible throws, not arcs or bank shots. Local reservations are not a team execute scheduler. Costs and normalization are explicit design placeholders.

## Validation and reproduction

479 Java tests passed; engine/batch Javadocs passed. Python: 37 passed, one optional skip. All 5,000 final parallel-summary rounds match their serial neutral-export seed, winner, duration ticks and scenario hash. Existing batch regression tests cover serial/parallel event-hash equality.

Exact commands, raw-file hashes, frozen runtime hashes, inputs and paired intervals are in `evidence.json`; raw exports and runtimes remain under `generated/utility-policy-confirmation`. Run from the repository root using a new output directory:

```sh
./gradlew test :engine:javadoc :batch:javadoc :batch:installDist
python3 -m tools.refstats.utility_policy_check --baseline-runtime generated/h5-calibration/sweeps/runtime --out generated/utility-policy-confirmation --n 500 --seed 1000042 --consistency-seed 1050042
python3 -m unittest discover -s tools/refstats -t .
```

See [the sequencing review](../2026-09-16-utility/FOLLOW-UP.md) for the full placement decision.
