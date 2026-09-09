# D6 reference pipeline

For broad demo collection (all discovered events, player movement/aim/economy state,
grenade trajectories, resumable directory processing), start with the
[telemetry archive guide](ARCHIVE.md). Its CSVs can feed this existing neutral
pipeline using `extract_demos --from-archive`, without parsing the demo again.

Implemented: strict neutral-export reader, shared Python metrics, live Java/Python
golden test in CI, local CS2 demo adapter, manifest replay and a **partial descriptive**
reference snapshot builder. No combat parameters are fitted. Full D6 is still open:
professional input demos and the remaining conditional metrics/fit design are needed.
The governing contract is [data/reference/README.md](../../data/reference/README.md).

## 1. Golden test — no Python dependencies

From the repository root, with Java 25 available:

```sh
./gradlew :batch:installDist
python3 -m unittest discover -s tools/refstats -t . -v
```

The golden test launches the actual Java runner twice (T/AK and CT/AWP, 64 rounds each,
including negative seeds). It independently computes all numeric player/team/duration
report columns from raw CSVs, including Wilson intervals, and compares them to Java
within 1e-7 (CSV rounding). It never reads Java-derived values as reducer inputs.
Missing build artifacts fail the test rather than silently skipping it. CI runs this
on Linux, Windows and macOS; only macOS has been exercised locally so far.

Hand-computed fixtures cover same-tick order, the 20-damage assist threshold, the
inclusive five-second trade boundary, empty/no-kill rounds, utility/friendly damage,
world deaths, unknown inputs and target provenance. Fixtures are never real targets.

The raw damage export now uses round-trip double precision: rounding 19.999999999 to
20.00000000 could otherwise create an assist that the Java reducer did not award.
Ordinary report formatting remains unchanged.

## 2. Read simulated events

```sh
./gradlew :batch:run --args='--n 20 --events-out generated/sim-events --out generated/sim-report.csv'
python3 -m tools.refstats.metrics generated/sim-events --out generated/sim-metrics.json
```

All five neutral tables and source.json are required. Missing telemetry stays empty;
undefined rates become JSON null, never zero/NaN. Kills and damages are merged using
the cross-table event_index, not just their tick. Per-player denominators use actual
appearances. Team identity stays stable through halftime in demo inputs.

## 3. Extract a local demo

```sh
python3 -m venv generated/refstats-venv
# Windows: use generated/refstats-venv/Scripts/python.exe for the following commands.
generated/refstats-venv/bin/python -m pip install -r tools/refstats/requirements.txt
generated/refstats-venv/bin/python -m tools.refstats.extract_demos \
  generated/reference/demos/match-mirage.dem \
  --out generated/reference/match-mirage \
  --map de_mirage --event 'IEM Cologne Major 2026' \
  --match-url 'https://www.hltv.org/matches/2394982/falcons-vs-monte-iem-cologne-major-2026' \
  --played-at 2026-06-13 --sample-kind professional
```

The URL/date above identify a candidate match; its file has **not** been acquired.
Use metadata matching the actual file. Extraction refuses an existing output directory.
Raw demos and parsed events stay under ignored `generated/`; do not commit them.

Outputs: five neutral CSVs, source.json (hash, parser version, demo header/build,
explicit ordering policy, exclusions), and raw-events.json. Raw events retain all
requested event types, including utility, warmup and excluded rounds, for audit.
The parser reads events once and snapshots at freeze ends once, not a full trajectory.
`run_manifest` checks all local file hashes first, then extracts in manifest order:

```sh
generated/refstats-venv/bin/python -m tools.refstats.run_manifest \
  data/reference/manifest.json --demo-root generated/reference/demos \
  --out generated/reference/cohort
```

No real manifest.json is committed until the actual files and hashes exist. The
example manifest documents the required input shape; it is not a dataset.

### Current adapter limits

- demoparser2 0.42.0 returns per-type tables. Normalized demo order is tick, then damage
  before death, then original within-type order. It is **not** original network order.
  Sim exports preserve their exact original ordinals. Same-tick demo sensitivity must
  be considered before comparing trade/assist rates at high precision.
- Warmup, ambiguous/incomplete rounds, missing live 5v5 rosters, knife-only rounds and
  substitutions are excluded and reported. Genuine no-fire/no-kill rounds are retained.
- World deaths count as deaths, without an enemy kill/opening. Friendly damage is not
  ADR. Demo damage is capped against tracked remaining health; original values remain
  in raw-events.json. There is no regeneration model.
- Distances are computed from 3D positions. The parser's death `distance` field is not
  assumed to use the same units. A game-unit/falloff spot check is still required before
  fitting. Times assume the declared tick rate (default 64), measured from freeze end.
- Fire rows are retained but hit, target, distance and movement classification stay
  unknown. A missed shot has no victim, and multiple hurt events can belong to one shot.
  No nearest-opponent guess is used to fabricate hit-rate denominators.
- Economy values at freeze end are observed; full/force/eco labels remain unavailable.
  Utility events are retained, but causal flash assists and zone trajectories are not
  yet computed. These gaps prevent full D6 target extraction and fitting today.

## 4. Reference snapshots

```sh
generated/refstats-venv/bin/python -m tools.refstats.targets \
  generated/reference/match-mirage \
  --out generated/reference/snapshot-v1 --version 1 --extracted-at 2026-09-08
```

Currently emits only conditional **observed head-hit shares**, plus manifest.json and
coverage.json. It rejects simulation/parser-test sources, duplicate hashes and mixed
events/maps/builds. Output directories are immutable; examples and empty observations
are never promoted to measured targets. The remaining planned rows are explicitly
listed as missing. These descriptive rows are parked at Q with no fitted constants:
flashes/recoil/penetration/selection are not controlled, and per-hit Wilson bounds do
not account for player/round clustering. A completed, actionable targets.v1.json needs
those design gaps resolved and enough real professional observations.

## Validation and acquisition status

The public [demoparser test demo](https://github.com/LaihoE/demoparser/blob/main/src/parser/test_demo.dem)
was used locally: nine complete Mirage rounds exported and reduced successfully. It
is a Valve-server test file, not a tier-1 dataset, and its known match date is unavailable.
It stays outside the repository; no reference numbers were generated from it.

The direct HLTV request returned HTTP 403. Supply an unpacked professional `.dem` in
`generated/reference/demos/` with its match URL. Start with one for integration, then
collect an event/map/build-consistent cohort. No target values have been invented.

## Professional integration check (2026-09-08)

User-supplied Cologne final demos resolve the earlier HTTP download blocker. All three
maps export 21 complete rounds. See `data/reference/cologne-final-mirage-v1/REPORT.md`
for the reproducible real snapshot. Entity-derived round ends are requested explicitly
even when absent from event discovery; unique tick windows handle the native/derived
counter difference. Full D6 extraction and fitting remain pending the documented gaps.

## Multipart maps and cohort audit

The optional demo `round_number` column is the freeze-end game counter plus one.
`cohort.py` groups manifest parts, validates contiguous rounds and expected scores,
and remaps local initial-side teams through persistent Steam IDs. Its manifest needs
`matches` (ID, URL, expectedScore, teamAnchors), per-file matchId/part/firstRound/lastRound
and `regulationRounds`. The actual Mirage v2 manifest is a runnable example.

```sh
python -m tools.refstats.run_manifest data/reference/cologne-mirage-v2/manifest.json --demo-root generated/reference/demos --out generated/reference/mirage-reproduced
python -m tools.refstats.cohort data/reference/cologne-mirage-v2/manifest.json generated/reference/mirage-reproduced --snapshot-out generated/reference/mirage-snapshot --version 2 --extracted-at 2026-09-08
```

For an audit summary only, replace `--snapshot-out ... --version ... --extracted-at ...`
with `--out generated/reference/mirage-summary.json`. Outputs must be new. Unknown
round counters, gaps, overlaps, excluded rounds, roster changes and score mismatches
prevent snapshot creation. `p2` can resume regulation, and OT can occur in one file.
See `data/reference/cologne-mirage-v2/REPORT.md` for the audited splits and limitations.
