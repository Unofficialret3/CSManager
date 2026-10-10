# Headless manager prototype — Etappen A–F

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
- `SetTraining` fixes at most five training slots for the current week before its first series.
  Training is **planning and history only**: it changes no player until Step 3.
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
