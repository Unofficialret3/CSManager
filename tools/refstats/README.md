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

## F7 / G calibration audit

The 2026-09-15 audit uses **existing extracted CSVs**, not a new download or demo parse.
`generated/d6-review` is a simulation fixture; professional inputs are the verified
Mirage-v2 neutral cohort and the corresponding broad archives. The output is an
explicitly filtered observation/comparison report, **not** a replacement for the
strict `targets.v*.json` contract or an ungating of existing Q/J rows.

Build once, then run from the repository root (all analysis scripts use only Python's
standard library). Output directories must be new. Calibration scripts copy the installed
runtime under their generated output so subsequent builds cannot replace in-use JARs.

```sh
./gradlew :batch:installDist
python3 -m tools.refstats.calibration_reference --out generated/fg-run/reference.json
python3 -m tools.refstats.calibration_sweeps --out generated/fg-run/sweeps --n 2000
python3 -m tools.refstats.calibration_sweeps --out generated/fg-run/roles --role-probes --n 5000
python3 -m tools.refstats.calibration_weights --out generated/fg-run/weights --reference generated/fg-run/reference.json --rosters generated/fg-run/sweeps --n 500
python3 -m tools.refstats.calibration_weights --out generated/fg-run/confirmation --reference generated/fg-run/reference.json --rosters generated/fg-run/sweeps --n 2000 --candidate trade-belief-low --maps arena_01 control_01 data/maps/Map1.json
python3 -m tools.refstats.calibration_confirmation --confirmation generated/fg-run/confirmation --reference generated/fg-run/reference.json
```

`calibration_sweeps` supports `--maps`, `--sides`, `--seed` and `--ai-weights`; its default
is 32 nine-point curves, 576,000 independent rounds. Both rosters use 80 on every
implemented skill as a **controlled experimental baseline**, not an inferred set of
professional player attributes. The prior professional anchor formally fixes only
Aim/Rifling/Awping; 80 on the other axes is this experiment's stated convention.
AWPING uses AWP. DISCIPLINE uses Support assignments and fixed conflicting dispositions;
all other sweeps use neutral, unassigned players. Reports retain actual seed-paired
endpoint differences, event-stream changes and pointwise Wilson intervals.

The reference filter requires all ten exact freeze-end snapshots to show armor and a
rifle/sniper; it excludes pistol and overtime rounds. It is a loadout proxy (saved and
inexpensive gear can qualify), not inferred spending intent. Missing snapshots do not
qualify. The existing cohort audit verifies scores, parts, identities and provenance;
archive player-state checksums are verified and the neutral table hashes recorded.
Uncertainty resamples whole match maps; trade-window and same-tick ordering sensitivity
are retained. This produces 96 accepted rounds across 12 matches from the 287-round cohort.

`calibration_weights` tests eight bounded, predeclared candidates using identical seeds,
selects by T1 loss only, and validates direction on disjoint seeds. Its
`passedDirectionalValidation` is **not approval to change production weights**:
`calibration_confirmation` additionally measures seed-paired loss uncertainty on a
larger, new sample and a third geometry. On the recorded data, the candidate fails
that final rule. Existing weights remain unchanged.

The two additional role curves use 5,000 seeds per point, Control CT Anchor / Control
T Entry, with A slots alternating A_SITE/B_SITE, disposition (0.8, 0.4, 0.3), all
non-swept attributes 80, and neutral unassigned B. Their input JSONs are
included in the versioned calibration evidence under `role-inputs/`. Run them with ordinary `batch --a ...
--b ... --map control_01 --a-side CT|T --sweep DISCIPLINE --n 5000 --seed 42 --out ...`.

`calibration_report` aggregates the completed outputs into a **new** report directory:

```sh
python3 -m tools.refstats.calibration_report --sweeps generated/fg-calibration/sweeps generated/fg-calibration/sweeps-control-ct --reference generated/fg-calibration/reference-audited.json --weights generated/fg-calibration/weights --confirmation generated/fg-calibration/confirmation-v2 --roles generated/fg-calibration/roles --out generated/fg-report-copy
```

The two sweep directories in that historical command cover the same 32 experiments
as one uninterrupted default run. Retained evidence:
[data/calibration/2026-09-15](../../data/calibration/2026-09-15/REPORT.md).
`BALANCE.md` records why G1/G2/G4 are complete while F7/G3's full calibration acceptance
remains open. No coefficient is fitted from J-gated aggregates, unknown missed-shot
targets, or parked head-hit observations.

## Encounter diagnostics

For the post-utility H5 rerun, use the commands and acceptance rule in
[the H5 protocol](../../data/calibration/2026-09-16-utility/PROTOCOL.md).
`calibration_weights --h5` adds two smoke-pressure ratios to the original eight
candidates. `calibration_confirmation --selection PATH` also enforces held-out
directional validation and the exact three confirmation geometries.
`calibration_report --h5` labels the new measurement pass;
`calibration_utility_report --run RUN_DIR --out REPORT_DIR` adds raw utility counts,
shared demo/sim timing distributions, input/runtime hashes, frozen inputs and
all-80 replay checks. The utility report revalidates neutral-file checksums against
the audited reference before reusing its eligible round IDs.

For the local utility repair before Block I, `python3 -m tools.refstats.utility_policy_check
--baseline-runtime PATH --out NEW_DIR --n 500 --seed 1000042 --consistency-seed 1050042`
(one shell line) freezes both runtimes and compares three all-80 map fixtures plus
Arena T Consistency endpoints. It retains raw exports, commands, runtime hashes,
utility/timing summaries and paired endpoint intervals. This is focused policy
validation, not the full H5 weight search; the [follow-up review](../../data/calibration/2026-09-16-utility/FOLLOW-UP.md)
explains what precedes I and what belongs in its acceptance pass.

`python3 -m tools.refstats.encounter_report --audit AUDIT_DIR [AUDIT_DIR ...] --out NEW_DIR`
reduces the batch CLI's `--audit-out` CSVs into `summary.json` and `REPORT.md`.
Use distinct audit directory basenames in a combined report. Outputs distinguish
geometric LOS, directed visibility, acquisition, firing and exact first kill; trade
actions, ongoing contacts, teammate spacing and killer exposure remain separate.
Missing observations retain explicit denominators. Global first stages may involve
different pairs; post-kill exposure is only measured on subsequent ticks.

See [the Map1 investigation](../../data/calibration/2026-09-15-encounters/REPORT.md)
for commands and measurement limits. These diagnostics explain simulator behavior;
they do not infer human intent or reaction times from demos.

## Pre-J executable IGL acceptance

The [2026-09-22/23 review](../../data/calibration/2026-09-22-pre-j/ACCEPTANCE.md)
repeats G/H5 as an explicit no-plan control and separately measures configured IGLs.
`calibration_sweeps` and `calibration_weights` accept `--runtime` for an immutable
installDist copy; weight training, validation and confirmation have separate seed
options. `calibration_report --pre-j` labels this scope without reusing old H5
conclusions. The utility supplement reads actual current probe seeds.

`python3 -m tools.refstats.pre_j_igl --out NEW_RUN` freezes runtime plus external
maps/tactics and runs the declared 47,500-round matrix. The default final seed base
is 5,500,000; `--seed-base` is explicit for a new campaign. Reduce with
`pre_j_igl_report --run NEW_RUN --out REPORT_DIR`. Missing timings stay missing;
paired comparisons verify seeds and only use observed pairs for conditional timing.

For learning, run the frozen `IglLearningAcceptance` class with `OUT_CSV 100 5800000`
from a directory containing the frozen `data/maps` and `data/tactics` trees.
`pre_j_learning_report --run RUN --out REPORT_DIR` requires its runtime/input
`manifest.json`, complete histories, and disjoint sequence seeds. It computes
uncertainty across independent sequence replicates, not their dependent rounds.
See the [protocol](../../data/calibration/2026-09-22-pre-j/PROTOCOL.md) for complete
ranges, held-out rules, retained unsuccessful runs and reproduction commands.

## J-series independent acceptance reducer

`full_match.py` is separate from the pre-J reference adapter: persistent team IDs,
real RoundLifecycle boundaries, economy resets and complete series need different
contracts. It reads version-1 `events.jsonl.gz`, not Java summary CSVs, and compares
all fields of Java's separate `java-statistics.json`. Canonical event strings verify
the complete raw stream hash. Project definitions are explicit: 20 firearm damage
for an assist; an inclusive 50-tick firearm trade window; fire kills count in K/D,
but fire damage is separate and excluded from assists, ADR and the project rating.
A first lone-survivor moment registers a clutch, without a simultaneous-1v1 exception.
Completed rounds preceding a safety abort remain in round diagnostics; an aborted
series is not accepted as a completed-series sample. Signed cash deltas include
negative resets/team-kill debits; capped awards use actual applied amounts.

```sh
./gradlew :batch:installDist
python3 -m unittest tools.refstats.test_full_match tools.refstats.test_match_signatures -v
python3 -m tools.refstats.run_match_acceptance /tmp/j11-fresh
python3 -m tools.refstats.full_match /tmp/j11-fresh/cohort --out /tmp/j11-rechecked.json
```

The freeze wrapper defaults to the predeclared 20-series diagnostic BO3 cohort. It
copies installed jars and checks they remain unchanged; do not rebuild those copied
jars during a run. The manifest is written before any series. A new destination is
required, retaining failed attempts rather than overwriting evidence. Actual engine
input content is embedded in the frozen jars and fingerprinted in accepted replays.

`compare_match_signatures.py` is CI's three-OS artifact gate. Its unit test exercises
missing/mismatched-artifact rejection; synthetic artifacts do not establish real OS
parity. The real matrix has a downstream comparison job and publishes canonical
signatures, not platform-dependent compressed-file hashes. Schema/component changes
need an explicit exporter/reducer review. Unknown event types fail closed.

No professional-reference calibration is inferred from agreement between these two
simulator reducers. Armor/loadout/regulation/OT-matched G/H5 cohorts and map-dependent
calibration remain separate work. [J-11 review](../../docs/j/J-11-review.md).
