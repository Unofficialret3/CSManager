# Batch runner and measurement workbench (D1–D5)

**Current H5 measurement policy (2026-09-16):** rounds include the H1–H4 smoke/flash
AI and geometry/belief-based facing with live utility awareness. Each player receives
one smoke and two flashes; Molotov has an engine API but no AI caller. The scenario
fingerprint begins with `H5-v1-utility`. Historical C5/F0 descriptions below record
earlier stages; the [H5 protocol](../data/calibration/2026-09-16-utility/PROTOCOL.md)
defines the current calibration setup.

One sample is **one independent 5v5 round** driven by the existing C5 round simulator.
Without the `match` subcommand this remains a fixed-loadout round runner.
Full series, economy, halves and overtime use the separate mode below. Defaults here are ten rounds,
seed 42, average rosters, Team A on T, and the same AK-47 for every player.

From the repository root:

```sh
./gradlew :batch:run --args='--a data/rosters/team_a.json --b data/rosters/team_b.json --map arena_01 --n 10 --seed 42 --out generated/rounds.csv'
./gradlew :batch:run --args='--sweep AIM --from 50 --to 90 --step 5 --n 1 --seed 42 --out generated/aim.csv'
./gradlew :viewer:batchRun
```

The second example runs nine rounds total (one at each of nine attribute values).
Batch size is adjustable with `--n` or **Rounds / point** in the workbench, from 1 to
100,000. `--n` is per sweep point: a nine-point sweep with `--n 10` runs 90 rounds.
Larger diagnostic batches are now authorized. Side-bias measurements and their limits
are recorded in [BALANCE.md](../docs/balance/BALANCE.md); full-match performance remains a Block J dependency.

Use `--help` for all options. `--serial` disables the default parallel execution;
`--parallel` is also explicit. `--seed` accepts signed 64-bit seeds, using seed+i
for index i; ranges that overflow are rejected. `--a-side CT` swaps team sides.
`--weapon awp` is useful for an AWPING sweep (that skill cannot affect AK duels).
`--weapons path.json` replaces the catalog. `--demo` retains C5's one-round text log.

`./gradlew :batch:installDist` builds a portable CLI under
`batch/build/install/batch/bin/` (use `batch.bat` on Windows). Bundled default rosters,
weapons and arena load independently of the working directory. An external map JSON
must supply T_SPAWN and CT_SPAWN with at least five walkable cells each, plus walkable
A_SITE and B_SITE cells. Spawn slots are spread evenly through each spawn zone's
row-major walkable cells; site targets use the first walkable cell of each site.

## Input rosters

`data/rosters/team_a.json` and `team_b.json` are editable examples. Each roster has
`schemaVersion: 1`, a nonblank team `name`, and five `players` in fixed slot order.
Each member has a distinct nonblank `name` and `attributes` with finite fractional `aim`,
`rifling`, `awping`, `reaction`, `gameSense`, `consistency`, `communication` values in
[0,100]. Missing or unknown fields fail before simulation. IDs 1–5 belong to A, 6–10 to B even when
sides switch. The batch runner gives C5 the T roster first, then CT, preserving
within-side slot order. Commands therefore stay fixed by side when A/B labels change.

Every round receives new mutable players, AI, round state and exactly one engine/RNG.
Only immutable scenario inputs are shared. `parallelStream` runs across seeds;
results return in index order and all floating-point aggregates are reduced serially.
No combat formula, RNG draw count, or AI decision rule is changed by this runner.

## Reports and metric definitions

A run writes three UTF-8 CSV files, replacing those selected output paths:

- The chosen file: one row per round, with actual seed, outcome, ticks, duration,
  plant flag and event hash. These rows are also the full duration distribution.
- `<stem>-summary.csv`: team A/B aggregates per batch or sweep point, including
  win-rate confidence bounds and duration mean/min/p50/p90/max.
- `<stem>-players.csv`: per-player K/D/A per round, ADR, KAST and opening statistics.

All files include skill/value (blank for a plain batch), a setup-content hash, map ID,
weapon revision/ID, team names and A's side. Quotes/newlines/commas in names are escaped;
numbers always use a decimal point. Empty rate cells mean **undefined**, not zero.
Keep the source JSON and code revision for replay; hashes verify identity but cannot
reconstruct missing inputs. The setup hash covers geometry, attributes, ordering,
weapon definition and the documented fixed scenario policy. Event hashes intentionally
change with the newly emitted Damage/BombPlanted events.

- **Win rate:** team round wins / sampled rounds. 95% **Wilson score interval**, using
  z=1.959963984540054; see [NIST](https://www.itl.nist.gov/div898/handbook/prc/section2/prc241.htm).
  These are round-trial intervals, not claims about a full-match win probability.
- **Kills/round:** team total kills / rounds; player rows use the individual kills.
- **ADR:** actual enemy health removed, capped at remaining health, divided by rounds
  for a player or by five × rounds for a team. No overkill, armor damage or imaginary
  damage inferred from weapon base damage is counted.
- **Assist:** at least 20 accumulated damage to an enemy before a teammate kills
  them; killer excluded. No flash assists or time decay before those mechanics exist.
- **KAST:** fraction of player-rounds with at least one kill, assist, survival, or a
  traded death (logical OR, never a sum). Team KAST averages all five player-rounds.
- **Traded death:** a teammate kills your killer within 50 ticks (5 seconds), inclusive.
  This is derived independently from chronological kills. F0 also sets `Kill.wasTrade`
  for an actual kill of a recent teammate's killer; historical C5 flags described
  automatic trade chains instead. Same-tick ties follow event order.
- **Opening:** the first Kill in event order represents the opening duel. Team opening
  rate = rounds with any opening / all rounds; opening win rate excludes no-kill rounds.
  Player attempt rate = opening kills + deaths / rounds; player success excludes rounds
  without their participation. Undefined success rates display N/A and export blank.
- **Plant rate:** completed BombPlanted events / rounds for the planting team (T).
  Attempts or interrupted plants do not count. CT's plant rate is structurally zero.
- **Duration:** engine ticks × 0.1 seconds. Median/p90 use nearest rank in sorted values.

Assist/trade thresholds are explicit project definitions, not asserted HLTV formulas.
The sweep changes one selected skill for **all five A players**; everything else,
including B's attributes and the seed list, remains fixed. All ten implemented
skills are supported, including `DISCIPLINE` and `COMPOSURE`. Composure changes only
pressure-sensitive decision noise; Consistency remains its baseline. Legacy roster
schema 1 defaults Composure to 50. Roster schema 2 requires `composure` in every
player’s attributes (finite 0–100); other fields retain their existing defaults.
Discipline requires assigned roles to have an effect; neutral unassigned fixtures deliberately leave it inert.

## D6 neutral event export

```sh
./gradlew :batch:run --args='--n 200 --seed 42 --out generated/rounds.csv --events-out generated/events'
```

`--events-out DIR` additionally writes the neutral event schema that `tools/refstats`
is planned to produce from real demo files: `rounds.csv`, `kills.csv`, `damages.csv`,
`players.csv`, a header-only `shots.csv`, and a `source.json` provenance sidecar.
It does not replace the three reports above; both are written.

H5 additionally writes `utility.csv`: raw `THROWN`, `ACTIVE` and `BLINDED` events with
their original cross-table `event_index`. Throw targets are grid cells. Activations
carry a zone and remaining duration; flash exposures carry thrower/victim IDs and
full/fade durations. Empty cells are inapplicable. This optional diagnostic table
does not change the five-table neutral schema or infer flash assists. Exposure
durations may overlap, so their sum is not blind uptime. `source.json` records the
fixed utility policy. Fire damage/deaths are rejected before writing that round,
pending a complete fire metric/export integration; H4's AI cannot generate them.

**Raw facts only.** The export contains no derived quantity — no opening flag, no
traded-death flag, no survival flag, no per-player totals. Those definitions live in one
place, `tools/refstats/metrics.py`, which computes them for the simulated and the real
side alike; the golden test then requires that its results reproduce this module's
independent Java reduction of the same rounds. Exporting the derived values here would
make that test compare a number against itself.

**Empty means not applicable, never zero.** `headshot` is always empty because
`DuelModel` scales the expected magnitude of a landed hit instead of rolling a hit
region, so no headshot event exists. `distance` and positions are empty because `Kill`
and `Damage` do not carry them. `eq_value_*`, `buy_type_*` and `equipment_value` are
empty because there is no economy. `shots.csv` has its header and no rows, stating
that physical shot counts are unavailable. F0's `CombatActivity.FIRED` denotes an
expected landed-hit quantum (miss cost is folded into its interval), so exporting
those as actual shots would fabricate accuracy statistics. A missing file would be
indistinguishable from a failed export. `is_utility` and `has_armor` are written as
`false` rather than empty: those are true statements about the current scenario, not
missing data.

The mode runs **serially** and streams one round at a time, because collecting event
streams from parallel workers would have to buffer all of them. Rounds are independent
and seeds are unchanged, so the report is identical to a parallel run — a test asserts
exactly that. `--events-out` cannot be combined with `--sweep` or `--compare-a`, since
round IDs would collide across points or arms.

## Current simulation limitations

Rounds now use F0 ongoing combat: one shared weapon, no armor, fixed 200-unit
movement speed, placeholder command cycling and movement-derived facing. E1–E4
belief state supplies expectation. Reaction and aim deadlines advance on the round
clock; effective hit intervals and hit damage reuse C3's analytic curves. Movement
penalties now use actual movement rather than always assuming standing.

Players have one target and a shared weapon cooldown. Sight loss cancels pending
direct fire, wounds persist, and additional attackers may join before anyone dies.
Fire actions are ordered by simulated within-tick time and then player ID on exact
ties. Geometry is still sampled once per 100-ms tick. Existing damage/kill CSV times
remain tick-granular; `event_index` preserves ordered facts across those tables.
Combat activity is ignored by metric reduction and neutral export. There is no
instant trade chain, recoil/ballistics, ammo/reloading, or suppressive fire yet.

The scenario fingerprint now starts with `F0-v1` and identifies the new combat policy.
Old C5 outcomes and calibration results are not interchangeable with F0 results.
Standalone DuelModel/Trade tests still cover the original analytic benchmarks;
ongoing-round tests verify damage conservation, cancellation, trades and determinism.

The D5 follow-up fixes label-dependent command assignment: T slots always receive
GO_A/GO_B/HOLD/GO_A/GO_B, CT slots HOLD/GO_A/GO_B/HOLD/GO_A. The first T carries the
bomb and now always receives GO_A. Geometry and tactics can still favor a side;
bomb pickup remains unimplemented. See [the diagnosis and follow-up](../docs/balance/BALANCE.md).

Small batches are for checking the tools, not tuning balance. D6's real-data targets
remain to be extracted, as does the 10,000-match performance validation. The rules that
will govern that comparison — which reference statistic may be compared to which report
value, and from which block on — are already fixed in
[data/reference/README.md](../data/reference/README.md). The metric definitions above are
the simulation side of that contract; the reference side recomputes them from raw demo
events with the same thresholds rather than copying a published statistic.

## Visual interface and checks

The workbench opens idle and exposes the same files, seed, side, shared weapon,
parallel flag, batch size and sweep bounds as the CLI. Run executes off the JavaFX
thread. Cancel prevents further round starts and waits for in-flight rounds; partial
runs are not exported. The plot shows the win rate and both Wilson bounds. Select a
sweep point to inspect its team summary, duration histogram and player table.
**Export CSV** writes the same three reports as the CLI.

Small checks, excluding the older 2,000/4,000-duel statistical tests:

```sh
./gradlew :batch:test :viewer:test
./gradlew :engine:test --tests '*RoundSimulatorTest' --tests '*RoundTelemetryTest'
./gradlew :viewer:batchDesktopSmokeCheck
```

The desktop check opens a temporary window, validates bad input, runs two rounds,
a three-point one-round sweep, and checks cancellation. It is separate from headless
CI. The original B6/B7 viewer remains available via `./gradlew :viewer:run`.

## Fractional sweeps

The workbench defaults to `From 0.01`, `To 99.9`, `Step 10`. All seven attributes accept
finite values throughout [0,100], including the requested 0.01–99.9 range, in both
JSON rosters and sweeps. Use a decimal point in the UI/CLI and JSON.

```sh
./gradlew :batch:run --args='--sweep AIM --from 0.01 --to 99.9 --step 10 --n 1000 --out generated/full-aim.csv'
```

Both endpoints are included; the final increment may be shorter. This example has
11 points and runs 11,000 rounds. Decimal stepping avoids accumulated rounding drift.
A sweep is limited to 10,001 points; rounds per point remain adjustable independently.

## D5: compare two variants with Common Random Numbers

```sh
./gradlew :batch:run --args='--a data/rosters/team_a.json --compare-a path/to/variant-a.json --n 10000 --seed 42 --out generated/paired.csv'
```

`--compare-a` replaces only A's roster in the second arm. B, map, weapon, side and
rules remain fixed. It is mutually exclusive with `--sweep`. Here `--n` means seed
pairs: 10,000 pairs run 20,000 independent rounds. Each arm receives seeds 42–10041,
with a fresh engine/RNG for each round. `--serial` and `--parallel` preserve pairing,
report values and CSV bytes. Batch size remains adjustable; the default is ten pairs.

The CLI prints full summaries for each arm plus **variant minus baseline** A win-rate
change in percentage points. Gained wins are baseline losses becoming variant wins;
lost wins are the reverse. Their difference divided by pair count is the reported
win-rate change. Unchanged pairs include both shared wins and shared losses.

Comparison mode writes one paired CSV at `--out` (instead of the normal three files).
It contains actual seeds, both setup fingerprints, sides, win indicators, signed
deltas, durations, end reasons and event hashes. Preserve the input JSON and code
revision as well. No independent-arm confidence interval is presented as an interval
for the paired difference; arm summaries retain their individual Wilson intervals.

The Java API `BatchRunner.compare(baseline, variant, count, seed, parallel)` accepts
any two scenarios. Keep team A's identity consistent if interpreting a change in its
win rate. `ComparisonReport` rejects unequal lengths or misaligned indices/seeds.
D4 sweeps and the visual workbench already reuse this same seed schedule at every point.

**Limit:** Common seeds start the same RNG sequence. Branching can change how many
random draws a round consumes, so later events need not stay aligned. This is seed-level
CRN, not event-indexed randomness; variance reduction is possible, not guaranteed.
It requires no extra RNG or changes to engine draw order. Identical variants must
still produce identical event hashes and exactly zero paired differences.


D6 export ordering: kills and damages carry a shared `event_index` (original event
ordinal within the round). This preserves same-tick ordering for later assist/trade
reduction. `defuse_s` is populated for a completed defuse. `--out` must be outside
`--events-out` so ordinary reports cannot overwrite neutral tables. Invalid counts
and overflowing seed ranges are rejected before existing export files are opened.
The Python reducer and its golden test remain unimplemented; current Java tests
verify the exporter independently.


The D6 Python reducer and live golden test are now implemented under `tools/refstats`.
CI compares every numeric Java report column against reduction of fresh raw exports.
Raw `amount_health` uses round-trip double precision (not eight-decimal rounding),
preventing changes to the 20-damage assist threshold during export. Full professional
reference targets and `batch --reference` remain pending; see the pipeline README.


## F7/G calibration inputs

`--ai-weights path.json` selects immutable weights for this scenario, including sweeps,
paired comparisons and raw-event exports. Setup hashes cover sorted weight content,
roster dispositions/assignments and bundled role rules; they are stable across JVMs.

The version-one roster format additionally accepts optional fields:

- `attributes.discipline`: finite 0–100 value, defaults to 50 for old rosters.
- Player `disposition`: an object with all three finite −1…1 fields `aggression`,
  `independence`, `utilityFocus`; defaults to neutral when omitted.
- Player `role`: a name in bundled `data/roles.json`, or omitted for no assignment.
- Player `zone`: a walkable map zone. Required for Anchor, Entry and MapControl;
  optional for other roles. A zone without a role is rejected.

For example, extend one existing player's object with:

```json
"disposition": {"aggression": 0.8, "independence": 0.4, "utilityFocus": 0.3},
"role": "Entry",
"zone": "A_SITE"
```

These fields configure existing F5/F6 roles and dispositions. IGL selection uses
the designation/profile/tactics inputs below; inventory is fixed and purchases await J. A Discipline sweep preserves all other skills and role/disposition inputs;
a sweep of another skill preserves Discipline. Higher role adherence can hurt when
the fixed assignment is poor.

The [calibration audit](../data/calibration/2026-09-15/REPORT.md) records all eight
curves, filtered demo comparisons and the rejected weight candidate. Reproduction
commands live in [tools/refstats](../tools/refstats/README.md#f7--g-calibration-audit).

## Read-only encounter audit

Add `--audit-out NEW_DIR` to a normal independent-round command. The audit is serial
and cannot combine with `--parallel`, sweeps, comparisons or `--events-out`. Keep
`--out` outside the new audit directory. Existing audit directories are refused.
It writes `encounters.csv` (first geometry/visibility/contact/kill stages),
`combat.csv` (existing combat events plus geometry), `deaths.csv` (trade windows,
ongoing contacts, teammate spacing, killer exposure), `actions.csv` (commitment
changes), and `setup.txt`. Observations do not change event hashes or RNG consumption.

Reduce with `python3 -m tools.refstats.encounter_report --audit NEW_DIR --out NEW_REPORT_DIR`.
FIRED means expected landed-hit quantum. Trade windows use inclusive tick timing;
kill sub-tick times are additional diagnostics. Blank measurements mean unobserved,
not zero. A Trade commitment does not prove intent toward a particular death.
See [the encounter report](../data/calibration/2026-09-15-encounters/REPORT.md) for
a complete command, provenance and representative seeds.

## Executable IGL plans

Roster `iglName` designates the actual player who pays the IGL cost. Each member may
carry `iglProfile` and `attributes.leadership`. Add `--tactics data/tactics` to
load compatible single-phase definitions and schema-2 graphs recursively. Both sides
use Engine's cached recommendations by default; graphs retain roles, utility requests
and conditional transitions. No designation or no compatible candidate retains the
explicit no-plan behavior. This differs from the viewer, whose default rosters now
have adaptable designated callers.

Graph files under `data/tactics/phase-plans/` show the schema. Deliberately poor-call
fixtures live separately under `data/tactic-experiments/` and are loaded only by
explicit experiments. `utilityReady` waits
for the designated slot's actual current-request effect. Any teammate/utility wait
must also have a pre-agreed elapsed timeout to a terminal fallback. A call is a local
priority, not a guaranteed throw. `enemyUtility` reads only dated visible evidence.
Malformed matching content is rejected; it is not silently ignored.

Event exports additionally write `tactics.csv` (tick, side, player, reason, detail).
The original five neutral tables keep their contract. Tactic failure rows count
individual action reviews; they must not be interpreted as independent requests.
Replay schema 3 stores Composure, its pressure policy, complete tactic content and accepted identities, checks actual
content hashes and reproduces recommendation RNG consumption even after overrides.

`SequenceRunner` carries observed site tendencies into subsequent actual CT choices.
It is a dependent fixed-loadout experiment using seed+i, not J's match lifecycle.
For the frozen pre-J matrix, use `python3 -m tools.refstats.pre_j_igl --out NEW_DIR`;
then reduce with `python3 -m tools.refstats.pre_j_igl_report --run NEW_DIR --out REPORT_DIR`.


J-09's `PressureExperiment OUT PAIRS FIRST_SEED` is a headless MR12/MR3 mechanism
pilot, separate from the round CLI: it accepts the production Engine's buys, varies
Composure 20/80, and records full-match outcomes and public pressure exposure.
See [protocol and results](../data/calibration/2026-09-24-j09/README.md). Single-round
replays now use schema 3; series replays and setup manifests use schema 2. Older replay
files require their original pinned engine; no silent behavior migration is attempted.

## Full-series CLI (J-10)

```sh
./gradlew :batch:installDist
batch/build/install/batch/bin/batch match --best-of 3 --seed 42 --n 2 --out generated/series
batch/build/install/batch/bin/batch match --replay generated/series/series-0001/replay.json --budget 1 --out generated/replayed
batch/build/install/batch/bin/batch match --config data/match-pools/diagnostic-v1.json --maps-only --out generated/map-check
```

The destination must not already exist. Defaults: BO3, seed 42, one series, budget
2,000 ticks per consumer call. `--best-of` accepts 1/3/5; `--n` accepts 1–1,000
independent series, run sequentially with seed+i. Rounds within a series share one
engine/RNG. `--budget` changes pacing only. Automatic decisions use the same cached
recommendations as the full-match desktop. Exit codes: 0 completion, 2 invalid input
or I/O, 3 safety abort. `match --help` lists options.

Replay uses its recorded seed/format; do not combine it with `--seed`, `--best-of`,
`--maps-only` or multiple runs. Supply the same `--config` for external pool content.
Content fingerprints are checked. CLI replay requires a completed series; use the
desktop to resume a valid saved prefix. Existing output is never overwritten.

The root contains `map-readiness.json`; each `series-NNNN` contains `players.csv`,
`economy.csv`, `rounds.csv`, `encounters.csv`, `summary.txt` and `result.json`. Original
runs also write `replay.json`. Players include K/D/A, firearm ADR, survival, trades,
clutches and the explicitly project-defined rating. Economy records spending, rewards
and closing balances. Encounter rows report completed-round duration, first acquired
contact and first damage; a blank timing means no such event. These rounds are
**dependent observations within maps/series**, not independent balance samples.

Pool configuration is documented in [match-pools/README.md](../data/match-pools/README.md).
The default is the active Map1–Map7 pool, selected but awaiting map/tactic review.
Use `--config diagnostic` for the historical two-geometry regression pool. Readiness checks validate real loaded geometry and report route
ETAs, midpoint-avoidance probes and tactic objectives; they do not certify balance,
fun, disjoint routes or complete site-execute coverage. Retained smoke evidence:
[2026-09-25-j10](../data/calibration/2026-09-25-j10/README.md).

## Map-independent acceptance and neutral J-series analysis (J-11)

After `./gradlew :batch:installDist`, run from the repository root:

```sh
python3 -m tools.refstats.run_match_acceptance /tmp/j11-acceptance
```

The destination must be new. This freezes the installed engine/batch jars, records
exact executable/source hashes and Java version **before** running 20 BO3 series at
seeds 1101100000–1101100019. It compares serial runs (2,000-tick budget), one-tick
replays and two-worker parallel runs (37-tick budget). Parallelism is only across
independent series. Every comparison includes event, full replay and reducer hashes.
Python then independently reconciles all Java round/player/economy metrics, final
balances and scores from raw events. Failures are errors, not filtered samples.
`--count` and `--seed` support separately declared cohorts; do not select seeds after
viewing outcomes. The wrapper records SHA-256 for every repository `data/**/*.json`
input and checks that content again after the run. To select a repository pool, pass
`--pool data/match-pools/active-v1.json`; the manifest records the selected pool
and the Java runner receives that same path. The wrapper refuses a pool outside
`data/`. It still freezes the installed jars, so rebuild the distribution first
after any Java source change.
`--best-of 1 --force-map Map4` runs a declared active-map BO1 stratum, retaining
the same serial/replay/parallel and Python checks. A forced map must be in the
selected pool; BO3 remains the default.

For an explicitly frozen external pool, invoke the underlying runner:

```sh
java -Xmx768m -cp 'batch/build/install/batch/lib/*' io.github.unofficialret3.cssim.batch.MatchAcceptance NEW_DIR 20 1101100000 POOL.json
python3 -m tools.refstats.full_match NEW_DIR --out NEW_VERIFICATION.json
```

Each series adds `events.jsonl.gz` (versioned header plus every emitted event, its raw
record fields and canonical text) and `java-statistics.json` (separate expected
reductions). These are **analysis evidence, not replay frames**. The analysis checks
raw count/hash before accepting reconciliation. Keep large cohorts outside source
control; retain protocol, executable hashes, signatures, reports and accepted-input
replays. Normal `batch match` output remains compact and does not emit raw evidence.

For Gate 4, a separate observer can write a versioned spatial sidecar for the
same seed and active pool. It refuses to overwrite an existing file and prints
the resulting event hash, which must equal the cohort signature before the
sidecar is interpreted:

```sh
java -Xmx768m -cp 'batch/build/install/batch/lib/*' io.github.unofficialret3.cssim.batch.Gate4SpatialCapture NEW-spatial.jsonl.gz 4204000000
python3 -c 'from tools.refstats.gate4_spatial_metrics import measure_spatial; print(measure_spatial("NEW-spatial.jsonl.gz"))'
```

An optional third argument selects the same explicit pool JSON as
`MatchAcceptance`; omitted means bundled active Map1–Map7. Add `1 Map4`
after a pool path to observe the matching forced-map BO1. See the
[Gate 4 metric dictionary](../data/calibration/2026-09-29-gate4/METRICS.md)
for threshold and missingness definitions.

CI runs a separate three-seed cohort on Linux/Windows/macOS and fails if any OS is
missing or canonical signatures differ. Local success does not establish cross-OS
success. See [J-11 review](../docs/j/J-11-review.md) for observed results and open gates.
