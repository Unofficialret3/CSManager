# Headless manager prototype — development, training, contracts and transfers (Steps 3A and 4)

The `manager` module owns career identities, an eight-club world, the four-week calendar,
knockout tournaments, official team ranking and (since Etappe D) club money. It depends on
`batch` and `engine`; the match engine still has no project dependencies. The playable
JavaFX shell lives in `viewer` (`ManagerApp`, `ManagerController`, `MatchPane`).

## Money, loans, training and views (Etappen D–F)

All money is `long` cents and every number below is an **unvalidated prototype proposal**
from `data/manager/prototype-v1.json` (rule schema version 2), not a balance decision.

- One cash balance per club (`ClubLedger`). The three pots Transfers/Salaries/Operations are
  only a planning split that always sums to `max(cash,0)`; moving money between pots books
  nothing. Income goes to Operations. Wages (5 × 1.000,00 € per club and week) are booked
  once when a week opens, keyed by `wage-w<week>-<player>`; an empty Salaries pot or an
  underfunded pot never blocks a wage, and cash may go negative.
- A human club below zero pauses the world in `DEBT_DECISION` with one concrete bank offer
  (10.000,00 € now, 10.500,00 € due four weeks later, at most 20.000,00 € of unrepaid
  disbursements). Accepting books a financing inflow and a separate repayment duty; declining,
  or having no eligible offer, ends in terminal `GAME_OVER`. AI clubs accept an eligible offer
  automatically; an AI club that cannot be financed stops the run instead of inventing money.
  Open loans stay visible in the season summary even if due after week 4.
- Prize money (regular 8.000/4.000/2×2.000 €, Major 16.000/8.000/2×4.000 €) is booked exactly
  once when a tournament's final is recorded, keyed by tournament and club. It never touches
  the ranking, which changes only per finished BO series.
- `SetTrainingOrder` allocates up to five club-wide slots and concrete per-player attribute,
  disposition and loaded-map targets before the week's first series. Recovery and unused
  slots reduce load. Legacy `SetTraining` resolves explicit defaults. TACTICS cannot be
  booked because it has no development effect.
- The final official result of each tournament atomically settles all 40 players' development,
  including week four. History retains raw training/practice gains, age decline, explicit
  zeros, map knowledge, load and morale. Training uses the frozen week-start inputs;
  changes affect future snapshots, preserving old results and replays. Map knowledge's
  engine effects now cover inference and utility target selection; load and morale affect
  training only. Enemy arrival-time estimation and physical grenade lineups remain deferred.
  See [map-knowledge verification](../docs/manager/map-knowledge/VERIFICATION.md);
  full Step 3 and human behavior acceptance remain outstanding.
- `SetLineup` reorders the human club's five players and caller before the next series snapshot.
- `DevGrant` is rejected unless the season was created in developer mode; accepted grants are
  marked `DEV_GRANT` ledger entries.
- `OfficeView`, `RosterView`, `TournamentReport` and `SeasonSummary` are read-only projections that use
  the same obligations the booking uses. Opponents are shown by name only.

The CLI month (`SeasonRunner`) now also writes a `finance` section to `summary.json` and extra
diagnostic keys to `timing.json` (engine versus world-logic wall time, per-series times).
The playable shell is started with `./gradlew :viewer:managerRun`; the opt-in real-window
acceptance is `./gradlew :viewer:managerDesktopSmokeCheck`.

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
loads a strict schema-version-2 manager rule card; `--config FILE` uses an explicit engine pool.
`--config diagnostic` selects the historical diagnostic pool. The BO format in the
rule card controls content loading. No independent manager match-outcome model is used.

The current prototype card starts clubs at rating 1000 and uses Elo expectation scale
400, K=24, integer zero-sum deltas and lexical club-ID tie-breaks. Generation version
`world-generation-v1` reads age, ten attribute values, three disposition values,
caller-tag shuffle, risk/adaptability/patience in fixed player-slot order. Personality
starts neutral at 50; controlled development harness profiles explicitly override it.
These distributions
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
headless CLI auto-accepts all engine recommendations. The existing UI, wages, budgets,
loans and weekly development share the same official coordinator transitions.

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

Step 4 adds `career/` (clock, `CareerCoordinator`, window lifecycle), `contracts/` (the only wage
source, player and coach contracts), `transfer/` (offers, reserve, club transfers, AI roster
planner) and market views. A multi-season headless career is started with

```sh
./gradlew :manager:run --args="--seed 42 --seasons 3 --rules <card.json> --out <fresh-directory>"
```

and writes one directory per finished season plus a canonical `career-summary.json`. With the
bundled money card the career ends early and says why; the clearly named funded test card
(`manager/src/test/resources/funded-test-card-v1.json`) is a fixture for roster/contract
invariants and says nothing about economic stability. Evidence:
[Step 4 acceptance](../docs/manager/STEP-4-ACCEPTANCE.md).

Step 5A adds the `persistence` module (SQLite savegames). The manager window offers saved
careers at start and autosaves every accepted revision at a stable boundary; headless:

```sh
./gradlew :persistence:run --args="--db careers.db --seed 42 --seasons 2 --out <fresh-directory>"
./gradlew :persistence:run --args="--db careers.db --list"
./gradlew :persistence:run --args="--db careers.db --resume <id> --seasons 3"
```

Evidence: [Step 5A acceptance](../docs/manager/STEP-5A-ACCEPTANCE.md).

Step 5B adds sponsors and AI insolvency handling (release, sale, reboot); Step 5C adds the
**large world**: 50 clubs in five rank-based tiers, a 26-week season (3-week transfer break,
20 tournament weeks, 3-week Major), standard/big/Major tournaments with Swiss stages,
invitations, prize tables, hidden potential, value-based sale fees and a played-history
database. The rule card is `data/manager/world-v1.json` (`PrototypeRulesJson.bundledWorld()`);
the manager window uses it by default (`-Dcssim.legacy=true` selects the old 8-team month).
Headless:

```sh
./gradlew :persistence:run --args="--db careers.db --rules data/manager/world-v1.json --seed 42 --seasons 2"
```

The background series of a week are simulated on several threads (`CareerCli --threads N`, the manager window uses cores−1) with a result identical to a sequential run; see [Step 6](../docs/manager/STEP-6-ACCEPTANCE.md).
Every series of the product runs on the real engine; tests use the deterministic stand-in
`FastSeries` (test sources only). Evidence: [Step 5B](../docs/manager/STEP-5B-ACCEPTANCE.md),
[Step 5C](../docs/manager/STEP-5C-ACCEPTANCE.md).

Step 3 technical evidence and remaining acceptance are recorded in
[Step 3 acceptance](../docs/manager/STEP-3-ACCEPTANCE.md). The separate development-only
harness uses actual pure calculators, with hypothetical practice inputs 0/1/3 and a
named hard-cap comparison confined to the harness. It creates no official matches or wins.
The ten profiles reuse one generated player per seed; the genuine season checks all 40 careers.

```sh
./gradlew :manager:installDist
java -Xmx768m -cp 'manager/build/install/manager/lib/*' \
  io.github.unofficialret3.cssim.manager.development.DevelopmentRunner \
  --seeds 7,42,99 --weeks 520 --out generated/manager-step-3/new-long-run
manager/build/install/manager/bin/manager --seed 42 \
  --out generated/manager-step-3/new-season --verify-replays true
```

`--verify-replays true` plays the retained first and last series files against their original
frozen `BeginMatch` inputs, checks final event hashes and scores, and writes `replay-checks.json`.
It never settles another official result. `timing.json` separates those playback costs from
the season simulation. Output directories must be fresh.
