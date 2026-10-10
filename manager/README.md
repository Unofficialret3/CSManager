# Headless manager prototype — Etappen A–C

The `manager` module owns career identities, an eight-club world, the four-week calendar,
knockout tournaments and official team ranking. It depends on `batch` and `engine`;
the match engine still has no project dependencies.

```sh
./gradlew :manager:installDist
manager/build/install/manager/bin/manager --seed 42 --out generated/manager/seed-42
```

The installed CLI uses the packaged active Map1–Map7 pool and runs 28 real BO3 series
serially: one eight-team knockout tournament in each week. Weeks 1–3 use reproducible
random draws. Week 4 uses the official ranking after the first 21 series, frozen as
#1–#8, #4–#5, #2–#7, #3–#6. Ranking changes once per BO, not once per map.

For Gradle execution use an absolute output path; Gradle's application working directory
is the module directory:

```sh
./gradlew :manager:run --args='--seed 42 --out /tmp/csmanager-month-42'
```

Existing output directories are rejected before simulation. Optional `--rules FILE`
loads a strict version-1 manager rule card; `--config FILE` uses an explicit engine pool.
`--config diagnostic` selects the historical diagnostic pool. The BO format in the
rule card controls content loading. No independent manager match-outcome model is used.

The current prototype card starts clubs at rating 1000 and uses Elo expectation scale
400, K=24, integer zero-sum deltas and lexical club-ID tie-breaks. Generation version
`world-generation-v1` reads age, ten attribute values, three disposition values,
caller-tag shuffle, risk/adaptability/patience in fixed player-slot order. Personality
is neutral at 50 until career-development mechanics are introduced. These distributions
are prototype content, not a calibrated fictional scene.

Output contains `summary.json`, `world.json`, `rules.json`, separate `timing.json`,
and a `series/<fixture-id>/` directory for every BO with `result.json` and `replay.json`.
The summary contains player statistics, seeds, snapshot/event identities, brackets and
ranking history. Wall-clock diagnostics are excluded from canonical deterministic data.
Replay content is hash-checked against the original prepared input, which can be rebuilt
from the recorded world, fixture and unchanged engine catalogs. Changed or missing
content must fail replay loading; this is not a self-contained savegame format.

One match-local `manager_a`/`manager_b` pair represents two explicitly mapped career
clubs. Local player IDs retain template slot ownership; career IDs remain separate.
For human control, the adapter places the participating human club at Team A. This
headless CLI auto-accepts all engine recommendations. UI, wages, budgets, loans,
training and development are later Etappen D–F and are not implemented here.

An aborted series stops the run without publishing a month report, winner, ranking or
bracket advancement for that series. A fresh run repeats the same fixture seeds; it
does not invent a replacement result. The implementation does not claim Gate 6 human
sign-off or cross-platform acceptance.

```sh
./gradlew :manager:test :manager:javadoc
./gradlew test
```

Manager integration tests use the existing engine with shortened regulation/OT halves
and production safety bounds. Full active-pool acceptance evidence is recorded separately
in [Etappen A–C acceptance](../docs/manager/STEP-1-ABC-ACCEPTANCE.md).
