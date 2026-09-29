# Reference data and target distributions (roadmap D6)

Status note (2026-09-29): the line below is the historical D6 contract baseline. Audited
Mirage targets and a J-series diagnostic comparison now exist; see
[`cologne-mirage-v2/REPORT.md`](cologne-mirage-v2/REPORT.md) and
[`docs/j/gate-3-d6.md`](../../docs/j/gate-3-d6.md). The full-buy comparison remains gated
because the inspected J BO3 has zero rounds meeting the all-ten armored rifle/sniper
filter, and the bundled maps do not match Mirage. The opt-in acceptance export now
records post-buy armor and primary gear; see the linked Gate 3 review.

Historical status: **contract written, targets not yet extracted.** This file is the
implemented contract portion of D6: it says which real-CS number may be compared to
which simulated number, under which filter, and from which roadmap block on.
`targets.v*.json` only carries the numbers.

Every claim below about the current code was checked against the repository on
2026-09-08 (`DuelModel`, `Combatant`, `RoundSimulator`, `batch/README.md`,
`data/maps/arena_01.json`). F0 round-timing, movement and output notes were updated
on 2026-09-09; historical C5 calibration observations do not describe F0 outcomes.

---

## 1. What D6 is, and what it is deliberately not

D6 is not a tuning session. Its output is a contract plus a pipeline.

The failure mode this document exists to prevent is specific: `DuelModel`'s curve
constants are on record as placeholders to be refitted in D6/G3 (`DECISIONS.md`,
2026-09-07, "C3 uses curve-based modulator shapes"; also `DuelModel`'s own class
Javadoc). If a target distribution is compared against a simulation that is missing
utility, economy, a complete belief state (sight/sound/death-info exist since E1/E2,
2026-09-08; communication and confidence decay arrived with E3/E4 on 2026-09-09), real maps and real
decision-making, then any constant
fitted to close that gap absorbs the missing mechanics. It looks like successful
calibration, and it has to be torn out at H5 ("komplette Neukalibrierung") and again
after J. Worse, it makes G2 ("attributes without a measurable effect: delete them or
build the missing mechanic") unanswerable, because the absence has been papered over
numerically.

So every target carries a **gate**. But — and this is what makes D6 productive rather
than purely defensive — the gate does not apply at one level of the model. See §3.

---

## 2. The gap between the current simulation and real CS

State as of 2026-09-08 (D1–D5 complete, D6 open).

| Real CS | Simulation today | Consequence |
|---|---|---|
| BO1/BO3, two halves, MR12, overtime | one independent 5v5 round, no match | every per-match and per-half statistic is undefined |
| Economy: buys, saves, force, armour, kit | `RoundSimulator` gives every player the same AK-47 and `armored = false` | round-level lethality is not comparable |
| Utility | none | real ADR includes utility damage; real duels are shaped by flashes |
| Real maps | synthetic `arena_01`: 33 × 19 cells at `cellSize = 32`, so ~1056 × 608 game units | every *spatial* statistic is not comparable, and the duel-distance range tops out around 1200 units |
| Perception: sound, comms, holding an angle | `PlaceholderAi`; facing from movement delta; E1–E4 belief-based expectation; F0 ongoing combat | tactical contact selection is still a placeholder; timing now advances on the round clock |
| Movement while shooting | `RoundSimulator` always passes `MovementState.STANDING` | the movement penalties are never exercised in a round |
| Bomb pickup, retakes, defaults | bomb carrier fixed, dropped bombs never picked up | plant rate is an artefact — see `BALANCE.md`, 2026-09-08 |

`BALANCE.md`'s September 8 entry shows how fragile this still is: a single
command-assignment detail moved the aggregate win rate from 53.53 % to 100 %.

---

## 3. Two calibration levels

The structural fact that shapes this document: **`DuelModel` is a pure function of
observable covariates.** `resolve` reads only attributes, weapon, distance, movement
state, expectation, armour and health. Several of its sub-functions map directly onto
quantities a demo parser measures per shot:

| `DuelModel` function | Real-data counterpart | Measurable from a demo? |
|---|---|---|
| `1 - missChance(self, effectiveAim)` | shots with a landed hit ÷ eligible shots fired, by distance and movement state | yes — `weapon_fire` vs `player_hurt` |
| `headshotChance` inside `effectiveDamagePerShot` | headshot share of landed hits | yes — `player_hurt.hitgroup` |
| `effectiveDamagePerShot` | health damage per landed hit, by distance and victim armour | yes — `player_hurt.dmg_health` |
| `effectiveIntervalMs` | time between successive landed hits, same attacker on same victim | yes |
| `tReact`, `tAim` | not directly observable | no — only their sum enters observable timings |

F0's `CombatTiming` reuses these curves for ongoing rounds; it does not call the
atomic `DuelModel.resolve` winner selection. Level-A function measurements still apply,
but old whole-duel win rates or round distributions must be rerun under the new scheduler.

That splits D6's work in two, with very different gating.

### Level A — function-level calibration

Compare `DuelModel`'s closed-form functions against demo-measured conditional rates.
**No simulation run is involved**, so the simulated placeholder tactics do not enter
the calculation. Real-data selection and confounders still matter: flashes, recoil,
wall penetration, target selection and health-capped lethal hits require explicit filters
or a model of their effects. Raw `player_hurt` row counts are not a hit probability:
one shot can hurt multiple players. Missed shots also have no victim from which to
read distance or armor; the extractor must define an eligible engagement and target
for every shot, or declare those conditional hit rates unavailable.
This is where D6 produces work G3 can act on now.

Level A splits again, and the split matters:

- **Shape parameters may be identifiable under explicit sampling assumptions.** `missChance` is
  multiplicative: `MISS_CHANCE_BASE × skillFactor(aim) × distanceFactor(d) ×
  movementFactor(m)`. Taking logs, the skill term is a per-player constant. So a
  *within-player* regression of log miss probability on distance and movement state identifies
  `DISTANCE_MAX_FACTOR`, `DISTANCE_SATURATION_UNITS` and the movement ladder **without
  knowing where a pro sits on the 0–100 attribute scale**, only in the uncapped
  region. The log decomposition does not apply to hit probability (1 minus miss
  probability), and saturation at `MISS_CHANCE_MAX` needs a censored/nonlinear fit.
  Sufficient within-player distance/movement variation and controlled confounders are
  prerequisites, not established facts about the future dataset. The same holds for the
  distance dependence of damage per hit, which is pinned harder still because
  `rangeModifier` is weapon data, not a free constant.
- **Level parameters need one documented assumption.** `MISS_CHANCE_BASE`,
  `MISS_CHANCE_SKILL_REDUCTION` and `HEADSHOT_CHANCE_BASE/SCALE/EXPONENT` can only be
  anchored once you say what `aim` value a tier-1 pro corresponds to. That is Block Q's
  inverse problem leaking backwards. A single anchor cannot separately identify every
  base, scale and exponent: pin additional coefficients or add independent information
  before fitting several level parameters. It must be written into the target row's
  `definitionNotes` and revisited at Q — never chosen silently to make a number come out.

### Level B — round and aggregate level

Everything computed from `batch`'s reports. Gated by tier (§4). Today almost all of it
is `N/A (gated)`, and that is the correct outcome.

### Two things Level A will immediately surface

Both are findings, not bookkeeping:

1. **`headshotChance` is weapon-independent.** It reads only `effectiveAim`, so the model
   predicts the same headshot share for a Deagle, an AK and an AWP at equal effective
   aim. Real headshot share differs strongly by weapon. Level A will show this as a
   systematic per-weapon residual — exactly the evidence G2 wants: either the curve gains
   a weapon term, or the discrepancy is accepted and documented.
2. **There are two movement ladders for one phenomenon.** `movementPenalty` (used by
   `tAim`) is `STANDING/JUST_STOPPED 1.0`, `WALKING 1.4`, `RUNNING 2.0`; the switch inside
   `missChance` is `1.0 / 1.3 / 1.8`. Demos constrain the *combined* effect on duel
   outcomes, not the two separately, so the fit is under-determined unless one ladder is
   fixed by fiat. Decide which before fitting, and record the decision.

---

## 4. Tiers and gates (Level B)

| Tier | Gate | What it covers |
|---|---|---|
| **T0** | C3 — **Level A only** | Per-shot mechanics: hit rate, headshot share, damage per hit, interval between landed hits |
| **T1** | F (real AI) + E (belief state) | Trade rate, opening-duel share and timing, multi-kill mix, KAST, survival rate |
| **T2** | H (utility) | Utility damage share, flash-assisted kills, post-smoke engagements |
| **T3** | J (economy + full match) | ADR, per-side round-win rate, round-duration distribution, plant/defuse rate, end-reason mix, clutch rates |
| **T4** | J6 (real map) | Spatial: kill positions, kill-distance distribution, rotation time, site split |
| **T5** | Q | Per-player statlines as the objective function for attribute fitting |

### 4.1 The conditioning rule

Every duel-level target is stored as a **conditional** distribution, never a marginal
one. "Average time to kill with an AK" in real CS is dominated by the distance
distribution of real maps; the same average on `arena_01` is dominated by a 1056 × 608
unit box. Comparing the marginals compares the maps, not the model. Compare instead
*per distance bucket, per armour state, per weapon*. `targets.schema.json` enforces the
shape.

### 4.2 Distance range and units

`arena_01` uses `cellSize = 32`, the same grid convention as Hammer units, and
`rangeModifier` is defined per 500 units, matching CS's own falloff convention — so
engine distances and demo distances are on the same scale. But the arena's diagonal is
about 1218 units, while real sightlines on a competitive map run well past 2500. So:

- Fit the distance curve on the overlapping range and say so.
- Extrapolation past ~1200 units is untested until J6 brings a real map. Record that as a
  known limit on the fitted `DISTANCE_SATURATION_UNITS` rather than pretending the fit
  covers the full range.
- Spot-check the unit assumption once against a known CS damage-falloff value before
  trusting the fit. The assumption is well supported by `cellSize = 32` and the per-500-
  unit falloff convention, but it has not been verified against the game.

### 4.3 What the simulation cannot emit at all

Checked against the code, so the extractor does not wait for data that will never come:

- **No discrete headshot event.** `headshotChance` scales the *expected magnitude* of a
  landed hit; no hit region is ever rolled. Headshot share is therefore a Level A target
  only — `batch` can never report it.
- **No physical shot count in round output.** F0 emits `CombatActivity.FIRED` for an
  expected landed-hit quantum, followed by actual health damage. Misses are represented
  by longer hit intervals; those quanta cannot be used as physical shot counts or
  accuracy denominators. The neutral `shots.csv` remains header-only.
- **Armour is not exercised in a round.** `RoundSimulator.toCombatant` still sets
  `armored = false`; armour branches remain Level A until equipment/economy exists.
- **Movement penalties are exercised since F0.** Position changes produce RUNNING;
  the first stationary tick is JUST_STOPPED, then STANDING. Distinct walking speeds,
  scoped movement and tactical counter-strafing are not implemented.
- **Firing time advances, geometry remains tick-sampled.** F0 orders firing within
  100-ms intervals; direct fire is interrupted when the next geometry sample loses
  sight. Neutral damage/kill timestamps remain tick-granular and event ordinals
  preserve ordering. Suppressive fire, ballistics and recoil remain unavailable.

---

## 5. Definition alignment

Definition drift is the second failure mode. The project's definitions live in
`batch/README.md`; the mismatches with public statistics are real and specific:

| Metric | Project definition (`batch/README.md`, verified) | Real-world definition | Verdict |
|---|---|---|---|
| Assist | ≥ 20 accumulated damage before a teammate's kill, killer excluded, no flash assists, no decay | HLTV **Rating 3.0** (since 2025-08-20) uses **40** damage; Rating 2.0 used 25 | Never compare against HLTV. Recompute from demos with the project's 20 threshold |
| Traded death | a teammate kills your killer within 50 ticks (5 s), inclusive, derived from chronological kills — deliberately *not* `Kill.wasTrade`, which C5 also sets on failed-trade multikills | HLTV's window is not published | Recompute from demos. Emit 2 s / 3 s / 5 s variants for sensitivity |
| ADR | actual enemy health removed, capped at remaining health; no overkill, no armour damage, no inferred damage | HLTV ADR includes utility damage | Define `adr_gun` from demos (health damage only, no utility, no team damage). HLTV ADR is unusable |
| KAST | kill ∨ assist ∨ survival ∨ traded death, logical OR, never a sum | same wording, unpublished trade window | Recompute from demos with the project's window |
| Opening | the **first `Kill` in event order per round**, not per team. Team opening rate = rounds with any opening ÷ all rounds; opening win rate excludes no-kill rounds | first kill of the round | Aligned. Exclude no-kill rounds on both sides |
| Plant rate | completed `BombPlanted` ÷ rounds for T; interrupted attempts excluded; CT's is structurally zero | share of T rounds with a completed plant | Aligned in definition, gated in substance (no bomb pickup) |
| Duration | engine ticks × 0.1 s; median/p90 by nearest rank | round time from freeze-time end | Aligned; gated to J |
| Damage | health only | demos give `dmg_health` and `dmg_armor` separately | Use `dmg_health`. Armour exists in `DuelModel` but not in rounds |
| Rating | not implemented | Rating 2.0's formula was never published; Rating 3.0 (2025-08-20) added round-swing and an economy adjustment, also unpublished | **Excluded permanently as a target.** May appear at Q as a read-out only |

Rule: **no reference number is ever copied from a site that computed it.** Reference
numbers are computed by our own extractor from raw demo events with our own definitions.
Aggregator sites are a coarse sanity check only, and then the exact filter and the
retrieval date go into the row's provenance.

---

## 6. One metric implementation, two inputs

The definitions in §5 must exist exactly once in executable form.

```
demos (.dem) ──demoparser2──┐
                            ├──► neutral event schema ──► metrics.py ──► numbers
batch (Java) ──event export─┘         (§6.1)               (one impl)
```

`batch`'s Java aggregation (D3) stays as it is and is pinned to the Python
implementation by a golden test: `metrics.py` over an event export from a fixed batch
seed must equal `batch`'s own report within tolerance. If someone later moves the assist
threshold on one side only, the test fails. Without it the drift is silent and surfaces
months later as a wrong calibration.

**Alternatives considered.** (a) Hand-copy the definitions into the Python extractor —
rejected, that is the drift the golden test exists to catch. (b) Port demo parsing into
`batch` — rejected: the maintained CS2 parsers are Rust/Python/Go, and `engine` must keep
zero dependencies (roadmap Teil 2, enforced in `CLAUDE.md`), so a parser lives in `tools/`
either way and a port buys only the port. (c) Compare at the level of `batch`'s printed
report — rejected, that fixes the definitions in Java where the demo side cannot reuse
them.

### 6.1 Neutral event schema

Times in **seconds from round start**, not ticks — CS2 demos are 64 tick, the engine is
`TICK_MS = 100`. Distances in game units (§4.2).

**Raw facts only.** No table carries a derived quantity — no opening flag, no
traded-death flag, no survival flag, no per-player totals. Those are computed by
`metrics.py` for both sides, and the golden test requires that its results reproduce
`batch`'s independent Java reduction of the same rounds. Exporting the derived values
would make that test compare a number against itself.

`rounds.csv`
: `round_id, source, seed, scenario_hash, map, ticks, duration_s, winner_side, end_reason, bomb_planted, plant_s, defuse_s, eq_value_t, eq_value_ct, buy_type_t, buy_type_ct`

`shots.csv` *(demo only — the simulation has no shot events, §4.3; written with its header and no rows)*
: `round_id, tick, t_s, attacker_id, weapon, distance, movement_state, hit, hitgroup, dmg_health, dmg_armor, victim_id, victim_armored`

`kills.csv`
: `round_id, tick, t_s, attacker_id, attacker_side, victim_id, victim_side, weapon, headshot, distance, attacker_x, attacker_y, victim_x, victim_y, event_index`

`damages.csv`
: `round_id, tick, t_s, attacker_id, victim_id, amount_health, amount_armor, weapon, is_utility, hitgroup, event_index`

`players.csv`
: `round_id, player_id, team, name, side, equipment_value, has_armor, has_helmet`

`event_index` is the zero-based ordinal in the original round event stream, shared
across kills and damages (gaps from other event types are valid). Merge those tables
by `(round_id, event_index)` before reducing metrics. Tick/time alone cannot order
same-tick damage and kills, and sorting all damage before all kills changes assists.
The future demo adapter must preserve an equivalent cross-event ordering.
`defuse_s` is the completed defuse time, taken from a BOMB_DEFUSED round ending;
it is empty for other end reasons.

Each export directory also carries a `source.json` provenance sidecar (schema version,
source, scenario hash, map, weapon revision, rosters, first seed, round count, tick
length) so a target row's provenance block can be filled without guessing.

Columns a source cannot fill are written empty, and `metrics.py` treats empty as "not
applicable", never as zero. A metric whose inputs are empty on the simulation side
returns `N/A (gated)`. That is how the gates in §4 are enforced mechanically instead of
from memory. Two values are deliberately *not* empty on the simulation side —
`is_utility` and `has_armor` are written as `false`, because those are true statements
about the current scenario rather than missing data.

**Implemented (2026-09-08):** the simulation half of this schema exists as
`batch --events-out DIR` (`EventExport`). It runs serially and streams one round at a
time; the report it produces is asserted equal to a parallel run's. The demo half
(`tools/refstats/extract_demos.py`) and `metrics.py` are still to be written.

### 6.2 Layout

```
data/reference/
  README.md              this file — the contract
  PLANNED_TARGETS.md     the extraction worklist
  targets.schema.json    schema for target files
  targets.example.json   shape example with invented numbers; delete once v1 exists
  targets.v1.json        the numbers, versioned and immutable
  manifest.json          which demos produced v1
tools/refstats/
  extract_demos.py       .dem  -> neutral schema
  extract_sim.py         batch -> neutral schema
  fit_duel_model.py      Level A: fit DuelModel's functions directly
  metrics.py             the single metric implementation
  test_golden.py         metrics.py(sim export) == batch report
```

---

## 7. Acquisition plan

**Demos, not aggregate sites.** Roadmap Teil 7 already argues this: the simulation is
spatial and temporal, HLTV aggregates are neither. Demos give the mechanisms Level A
needs — per-shot hit/miss, hitgroup, distance, movement state — which no aggregate has.

- **Where:** HLTV publishes GOTV demos on match pages; download limits and speed caps
  were removed in December 2022.
- **How much:** one tier-1 event, one map, ~40–60 demos ≈ 1000–1500 rounds. At n = 1200
  rounds the standard error of a round-level rate near 50 % is ≈ 1.4 pp; a per-weapon
  shot-level statistic will have tens of thousands of observations, which is what Level A
  actually needs. More data would not change any conclusion D6 can currently draw.
- **Parser:** `demoparser2` (0.42.0, August 2026) — actively maintained, Rust core,
  ~300–750 MB/s, and it exposes per-tick positions, view angles and `player_hurt`
  hitgroups, which Level A depends on. `awpy` (2.0.2, March 2025) optional and only for
  nav-mesh/visibility helpers; note its slower cadence before depending on it.
- **Filters, applied and recorded:** for Level A, restrict to the weapon in question and
  record victim armour per shot; exclude utility damage, team damage, and warmup/knife
  rounds. For Level B, full-buy vs full-buy only, excluding pistol, eco, force and
  overtime rounds.
- **What goes in the repo:** the manifest (HLTV match ids, demo SHA-256, map, dates), the
  extraction scripts, and the aggregated `targets.v1.json`. **Not** the `.dem` files and
  not bulk parsed events. `generated/` is already gitignored; keep raw and intermediate
  data there. Check HLTV's terms before publishing anything derived — the repo stays
  reproducible by reference, not by redistribution.

---

## 8. Target file rules

Every row carries provenance or it is not committed: `sourceType`, `manifest`, `map`,
`dateRange`, `gameBuild`, `n` (per bucket), `filter`, `tool`, `toolVersion`,
`extractedAt`, `value` with `ci95`, `tier`, `gateBlock`, and a `tolerance` with a
one-line justification. `n = 0` marks a row that has not been extracted yet; the
comparison tool must report it as `N/A`, never as a match.

Target files are **immutable and versioned**. A re-pull with more demos, a new patch or a
changed filter produces `targets.v2.json`; it never edits v1. `BALANCE.md` entries cite
the version they were judged against, so an old balance decision stays readable after the
reference data moves.

**Pass criterion.** band = value ± max(ci95 half-width, tolerance). Verdicts `MATCH` /
`OUT` / `N/A (gated)`. Any engine-coefficient change citing a target needs a `BALANCE.md`
entry with before/after numbers and the exact command (G4). A row with verdict `N/A` may
never appear in such a justification.

**One extra rule for Level A.** A fit that relies on an attribute-scale anchor (§3) must
state the anchor in `definitionNotes` and be re-checked at Q. A fit that does not rely on
one says so too — those are the results that survive Block Q unchanged.

---

## 9. Definition of Done for D6

1. This file committed. *(done)*
2. `manifest.json` listing the demos actually used.
3. `targets.v1.json` populated: the T0/Level A set fully, T1–T5 extracted and parked —
   they cost nothing extra once the extractor runs, and they are G2's and G3's input.
4. `tools/refstats/` present, `test_golden.py` green in CI.
5. `batch --reference data/reference/targets.v1.json` prints a sim-vs-target table with
   the three verdicts.
6. A `BALANCE.md` entry with that table. **Most Level B rows will read `N/A (gated)`.
   That is the correct outcome and is what closes D6** — Block D's DoD asks that you know
   your actual distributions, your target distributions and the distance between them. It
   does not ask that the distance be small.
7. `DECISIONS.md` entries for the tier/gate rule, the two-level split and the
   single-metric-implementation rule. *(done)*
8. roadmap.md: D6 marked done, with the note that G3 may act on ungated rows only.

---

## 10. Open questions

- ~~Which movement ladder is fixed by fiat?~~ Decided 2026-09-08: `missChance`'s ladder
  is fitted, `movementPenalty` stays as it is. See `DECISIONS.md`.
- ~~What `aim` value anchors a tier-1 pro?~~ Decided 2026-09-08: `aim = rifling =
  awping = 80`, giving `effectiveAim` 0.736 for rifles and 0.800 for pistols. See
  `DECISIONS.md` for the predictions this pins down.
- ~~Does `batch` need an event exporter?~~ Written 2026-09-08, see §6.1.
- Which event and map to pull. A map already in the J6 plan (Mirage) makes the T4 rows
  usable without a second pull on a different patch.


## Review corrections and sources (2026-09-08)

The merge review verified the simulation exporter and contract, not a completed D6
pipeline. `metrics.py`, the cross-language golden test, real manifests/targets and
`batch --reference` are still planned. A header-only shots table represents unavailable
shot telemetry, not a measured zero-shot round. Numerical schema validation enforces
Level A bucketed shapes; cross-field checks such as CI ordering, histogram lengths,
count sums, unique target IDs and valid gate dependencies remain requirements for the
future target loader. Gates must be checked explicitly: nonempty aggregate inputs do
not by themselves prove that missing utility, economy or AI has been implemented.

Primary sources checked for the documented version/definition claims:

- [demoparser2 0.42.0](https://pypi.org/project/demoparser2/0.42.0/) — published August 8, 2026.
- [Awpy 2.0.2](https://pypi.org/project/awpy/2.0.2/) — parser/helper package reference.
- [demoparser repository](https://github.com/LaihoE/demoparser) — supported data fields;
  its 328–749 MB/s benchmark measures death-coordinate extraction, not this proposed
  full shot pipeline. No throughput promise for D6 follows from it.
- [HLTV Rating 3.0 announcement](https://www.hltv.org/news/42485/introducing-rating-30)
  — August 20, 2025; assist threshold reset to 40 damage. This supports recomputing
  our own 20-damage assists instead of equating the definitions.


## Pipeline implementation follow-up (2026-09-08)

`tools/refstats/metrics.py` and the live Java/Python golden test are implemented and
wired into CI. `extract_sim.py` validates the shared schema; `extract_demos.py` parses
local CS2 files and preserves raw selected events. `run_manifest.py` verifies hashes
before extraction. See tools/refstats/README.md for runnable commands and exclusions.

A public parser-test Mirage demo produced nine complete rounds. It is not professional
reference data. Direct HLTV access returned HTTP 403; real match files are required
before producing an actual reference dataset. No real manifest or targets.v1.json has
been committed. `targets.py` currently emits only explicitly partial, descriptive
head-hit observations and coverage gaps from verified professional sources; these are
parked at Q and do not authorize a fit. Full-buy filtering, missed-shot target assignment,
continuous map trajectories, causal utility metrics and clustered uncertainty remain
outstanding. D6 is not marked complete by a successful parser smoke test.

Demo event_index is a documented normalized order (tick, damage before death,
within-type parser order), because the parser does not expose the original cross-type
ordinal. This differs from the exact sim ordinal. Per-round ordering sensitivity must
be tested before interpreting close real-data trade/assist differences.

## First real snapshot (2026-09-08)

The user supplied the Cologne final demos; the acquisition blocker above is resolved.
See [Mirage v1](cologne-final-mirage-v1/REPORT.md) for the first real manifest, partial
target snapshot and audit report. All three maps yielded 21 complete rounds each;
only Mirage belongs to this cohort. Coverage is explicitly incomplete; D6 stays open.

## Expanded Mirage snapshot (2026-09-08)

[Mirage v2](cologne-mirage-v2/REPORT.md) contains 12 verified match maps, 287 rounds
and a manifest for all 15 recording parts. Regulation and OT are reported separately;
part filenames never determine the phase. This includes the v1 final demo once. Use
v2 as the expanded cohort, not v1 plus v2. Targets remain descriptive, D6 incomplete.

## F7/G filtered archive observations (2026-09-15)

The [F7/G audit](../calibration/2026-09-15/REPORT.md) reuses the existing Mirage-v2
neutral cohort and broad telemetry archives. It adds exact freeze-end loadout filtering
(armor plus rifle/sniper for all ten players), yielding 96 regulation rounds from 12
verified match maps. Match-cluster intervals, accepted round IDs, input hashes,
trade-window sensitivity and same-tick-order sensitivity are retained. The filter is
an observed-loadout proxy, not a claim about spending intent.

These are versioned **observations and comparisons**, not a replacement for
`targets.v*.json` or a declaration that D6's full target set is complete. T1 metrics
support provisional AI experiments; J-gated aggregates and the earlier parked
head-hit observations remain unavailable for coefficient fitting. The best tested
weight candidate failed independent confirmation on the user's Map1 and was rejected.
The complete eight-attribute curves and remaining F7/G3 acceptance gaps are documented
in `BALANCE.md`. No demo was downloaded/reparsed and no prior reference snapshot edited.
