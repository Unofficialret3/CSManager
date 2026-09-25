# J-09 pressure/Composure mechanism pilot — 2026-09-24

The mechanic reaches actual decision noise, regulation and overtime; it is **not
calibrated psychological or CS2 evidence**. The coefficient policy was declared before
measurement and was not tuned after viewing outcomes.

## Inputs and reproduction

- [PROTOCOL.md](PROTOCOL.md): frozen implementation critique and experiment declaration.
- [ANALYSIS-NOTE.md](ANALYSIS-NOTE.md): conservative seed-cluster correction before
  held-out reduction; supersedes the protocol's pooled independence assumption.
- `build-freeze.json`, `source-freeze.json`: measured runtime/source hashes and base commit.
- `validation/manifest.json`, `held-out/manifest.json`: actual setup/content identities,
  pressure formula, economy hash, buy-policy hash, sides and arms.
- CSVs preserve every match's score, completion/abort status, pressure exposure and
  canonical event hash. `results.json` is reproduced by `python3 analyze.py` from here.

From repository root after `./gradlew :batch:installDist`:

```sh
java -Xmx2g -Djava.util.concurrent.ForkJoinPool.common.parallelism=4 \
  -cp 'batch/build/install/batch/lib/*' \
  io.github.unofficialret3.cssim.batch.PressureExperiment NEW_VALIDATION_DIR 4 909000
java -Xmx2g -Djava.util.concurrent.ForkJoinPool.common.parallelism=4 \
  -cp 'batch/build/install/batch/lib/*' \
  io.github.unofficialret3.cssim.batch.PressureExperiment NEW_HELD_OUT_DIR 64 910000
python3 data/calibration/2026-09-24-j09/analyze.py
```

The runner requires a new output directory. It uses the real MR12/MR3 Engine with
120-round/200,000-tick safety aborts, actual catalog/economy, accepted cached buy
recommendations, default rosters and Acknowledge tactic choices (no authored IGL plans).
Team A has Composure 20 or 80; B remains 50. Every other skill is 50 in these bundled
rosters. Initial side alternates by seed parity; each match has one RNG. Parallelism is
across independent matches only. `Map1.json` has the existing internal ID `untitled`,
which is retained in its CSV rather than renamed. This is a two-map fixture cohort,
not the approved seven-map product pool.

An initial runner setup used uppercase team IDs, rejected before any match ran. Fixed
before validation. No pressure coefficient, seed range or sample size changed after
measurement began. A failed action test initially compared first-tick event hashes;
those do not encode every chosen movement target. It now compares actual selected
actions and separately verifies equal remaining RNG, without changing scoring weights.

## Held-out results

128 pairs / **256 completed matches**, zero aborts or missing pairs. Both maps reuse
64 seeds, so pooled uncertainty uses 64 seed clusters, not 128 independent map pairs.
Each interval is approximate mean ± 1.96 SE of paired differences. Validation's 8 pairs
are excluded from these estimates.

| Map | A wins, Composure 20 | A wins, Composure 80 | Paired difference, percentage points | Approx. 95% interval |
|---|---:|---:|---:|---:|
| control_01 | 31/64 (48.44%) | 33/64 (51.56%) | +3.13 | −14.32 to +20.57 |
| Map1 (`untitled`) | 24/64 (37.50%) | 44/64 (68.75%) | +31.25 | +14.99 to +47.51 |
| Equal-map pooled, seed-clustered | | | +17.19 | +3.69 to +30.68 |

Control is compatible with a null or adverse effect; Map1's large observed effect is
not evidence of a universal win-rate bonus or a calibrated attribute magnitude. The
map-specific contrast is retained, not hidden by the pooled estimate. No further seed
search or coefficient selection followed these outcomes.

OT occurred in 41/256 matches. Mean match pressure exposure for A was 0.186/0.184 on
control and 0.177/0.176 on Map1 (20/80 arms respectively); maximum observed exposure was
0.938. Mean map-point round counts were 2.28/1.72 on control and 2.05/2.31 on Map1.
Exposure averages cover alive player-ticks, including ticks with no decision review;
they do not count Gaussian draws. Changed actions/encounters alter later RNG consumption,
so paired seeds do not promise identical downstream situations across arms.

These results support production integration and retain a clear null on control. They
do not replace the larger J-11 calibration campaign, cross-platform hash verification,
custom-map approval or human play-feel review. Career history and tournament stakes
remain neutral; only tactical decision noise receives this Composure mechanic.

## Final build verification

`verification/` reruns the same 16 validation matches with independent-match parallelism
set to 1 instead of 4. Both CSVs (including all event hashes) and the manifest are
byte-identical. They are repeated verification, **not additional independent samples**.
`verification-build.json` records the final runtime and verified artifact hashes. Only
Javadocs and redundant replay-schema-check cleanup followed the measurement freeze;
pressure coefficients/gameplay code were not tuned. The final build passed 877 Java
tests, Javadocs and distribution assembly; Python checks passed 41 with one optional skip.
