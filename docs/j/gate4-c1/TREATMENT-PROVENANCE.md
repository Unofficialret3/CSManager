# C1 training execution record

Status: all event and spatial arms verified; C1 rejected at the paired training target gate and rolled back.

The untreated baseline uses the exact [training manifest](training.json), SHA-256
`1b5e69c362323af0d6d42efc232d431969c1f03af827dcd2775f95509e0c389c`.
Its complete eight-arm report has SHA-256
`4d9bb65cfa3bea2f93878372787b3dffeacc18e3237533950165da53a87a4236`.
All seven 500-match BO1 arms and the 200-series active BO3 arm passed the
original event, replay, parallel, Python, and same-seed spatial checks before
the template patch was applied.

The [C1 patch](c1-template.patch) changed only `ct-heavy.json`,
`ct-heavy-mid.json`, and `ct-explore.json`. Their applied SHA-256 values are,
respectively, `20e1f1ea26c96444ed15c89dd4a67f61fa82d5122e5c5e3645d118062b2c6915`,
`f76942f908ebb42764ab96adbe435e1e0a2109f6572d9f6a40d4c2c762611a55`,
and `06ff07fa8914a65d1b7752445e9b9779180aafad390dfcbe7e4ab43f9c347042`.
The treatment arm manifests retain the baseline executable-jar hashes,
source hashes, and protocol byte for byte; their JSON hash maps differ in
exactly those three entries.

The normal Gradle wrapper could not create its lock under the sandbox's
read-only user cache. A second sandboxed attempt with a copied writable cache
could not create Gradle's local lock socket. The same offline test suite then
ran with an approved process-sandbox exception and writable cache:

```sh
GRADLE_USER_HOME=/tmp/gate4-gradle /Users/marius/.gradle/wrapper/dists/gradle-9.7.1-bin/1w1c7tv4s851m17nbqdsro2tv/gradle-9.7.1/bin/gradle test --offline --no-daemon
```

Gradle reported `BUILD SUCCESSFUL in 2m 9s`; the four modules' XML reports
contain 1,177 tests, zero failures, zero errors, and zero skips. The installed
batch/engine jars still matched the frozen baseline after the test run. The
[training launcher](run-c1-training.py) resumed with `--resume-tested` only
after those checks.

All treatment event arms have now completed: seven 500-match BO1 arms and 200
active BO3 series, with zero aborts and identical serial, one-tick replay,
parallel, and independent Python signatures. The first five arms were run by
the training launcher; Map6, Map7, and active BO3 were started concurrently
with the same manifest to use available cores. The launcher's expected
duplicate-directory stop did not affect those three completed arms. The
[completion watcher](finish-c1-treatment.py) verified all eight arm
manifests before starting read-only spatial capture. All seven 500-match
BO1 arms and the 200-series BO3 arm completed with sidecar hashes matching
their frozen event signatures. The full treatment report has SHA-256
`24b98856bc29a541fbf88651c662d85e207bf9d1d779cfdd856e21f6038c4cc4`.
Its Map4/Map6 aggregate no-six rates are descriptive only; the paired
complete-series uncertainty and rejection decision are linked below.
The [paired analysis](run-c1-pair.py) now schedules independent series across
workers and resolves the two target maps before nonregression arms. Its
one-series identical-control smoke produced an exact zero delta, and three
hand-authored endpoint tests pass. The [decision](../../../data/calibration/2026-09-29-gate4/C1-TRAINING-DECISION.md)
retains the exact Map4 and Map6 paired intervals. Map4 did not resolve an
improvement, so the runner stopped before unreduced nonregression arms and
the three templates were restored to their frozen baseline bytes. No C1
change was promoted.
