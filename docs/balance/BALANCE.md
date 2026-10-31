# September 8, 2026: side-bias investigation and trade correction

**Documentation location (2026-10-10):** Retained balance and calibration history. Current manager work follows [roadmap2manager.md](../../roadmap2manager.md).

These are independent C5 rounds, not full matches or CS balance estimates. Inputs:
bundled average rosters, arena_01, shared AK-47, no armor, default rules, parallel
runner. Seeds start at 42. No combat coefficients were tuned.

## Matched-seed before/after (1,000 rounds per row)

| Team A side | A wins before trade correction | A wins after | Plants before → after |
|---|---:|---:|---:|
| CT | 1,000 | 1,000 | 0 → 0 |
| T | 509 | 510 | 166 → 167 |

Every A=CT round ended at the 115-second timeout. The wound correction changes
real survivor health and damage attribution, but does not explain this imbalance.

## Cause and controlled comparison

Spawn coordinates are selected by **side and slot**, not the A/B label. However,
PlaceholderAi cycles GO_A, GO_B, HOLD across the combined A-then-B list:

| Team | Slot commands |
|---|---|
| A | GO_A, GO_B, HOLD, GO_A, GO_B |
| B | HOLD, GO_A, GO_B, HOLD, GO_A |

The first T carries the bomb. Thus B=T has a stationary HOLD carrier, whereas A=T
has a GO_A carrier. The AI never picks up dropped bombs. CT wins on timeout without
needing to eliminate the opponents; stationary survivors can therefore turn missing
objective behavior into an overwhelming result. This is a concrete scenario defect,
not evidence that the duel model grants CT a hidden statistical buff.

For a controlled diagnostic only, the same runner supplied PlaceholderAi with players
ordered T-first, CT-second, preserving within-side slot order. Round player IDs,
spawns, stats, weapon, rules and seeds stayed unchanged. This gives each side the same
command pattern regardless of whether it is labeled A or B. The production runner
was not changed to use this policy.

| After trade fix; 10,000 rounds, seeds 42–10041 | A wins | T plants |
|---|---:|---:|
| Production, A=T | 5,353 (53.53%) | 1,862 |
| Production, A=CT | 10,000 (100%) | 0 |
| Controlled AI order, A=T | 5,353 (53.53%) | 1,862 |
| Controlled AI order, A=CT | 4,647 (46.47%) | 1,862 |

Under the controlled policy, relabeling teams gives exactly complementary win totals.
That isolates command assignment as the large label-dependent effect. Remaining T/CT
differences still combine map geometry, assigned routes, objective rules and placeholder
behavior; they do not measure intrinsic combat balance. These default-input results
need not exactly reproduce runs with other rosters, weapons or seed ranges.

Facing currently follows movement (initially east). Either player's sight cone can
trigger contact, but both initial duel expectations are fixed at 0.5. Therefore this
runner does not yet translate being caught looking away into a surprise reaction penalty.
Trades use range/LOS eligibility. Those are separate perception/AI improvements, not
parameters to tune to force the current aggregate win rate toward 50%.

**Superseded (2026-09-08, later the same day):** E1/E2 replaced the flat 0.5
expectation with a real per-player belief state (`engine.perception`) — a duel's
`expectation` now depends on whether that side had already seen, heard, or been told
about the opponent's current zone, not a constant. "Being caught looking away" doesn't
translate into a surprise penalty in the geometric sense described above (facing still
only gates contact via `SightCone`, per C3/F1), but not knowing an opponent was there at
all now does. The side-bias measurements above (command-assignment order, not combat)
are unaffected by this change and remain the current explanation for this file's
numbers; see `DECISIONS.md`'s "E1/E2" entry for the belief-state design.

## Next measurement prerequisite

Before D5 calibration, make placeholder command assignment independent of A/B labels
and add a side-swap regression. Keep bomb pickup and actual looking/expectation decisions
in F1's AI work. Then measure both orientations and multiple seeds/maps. A perfectly
50/50 result on this one arena is not a sensible calibration target by itself.

Reproduce production measurements after `./gradlew :batch:installDist`:

```sh
batch/build/install/batch/bin/batch --n 10000 --seed 42 --a-side CT --out generated/ct.csv
batch/build/install/batch/bin/batch --n 10000 --seed 42 --a-side T --out generated/t.csv
```

## D5 completed: production correction and paired comparison

The preceding production-assignment limitation is now fixed in the **batch runner**.
It supplies the existing AI with T slots first, then CT slots, exactly as in the
controlled diagnostic. Engine combat coefficients and AI implementation are unchanged.
The regression swaps unequal rosters between A/B labels while preserving physical
sides and checks each seed's outcomes, duration, plants, kills, deaths and damage.

A new production run with 10,000 seeds (42–10041), the same average rosters and AK-47,
gives A=T 5,353 wins and A=CT 4,647 wins. The previous 100% A-as-CT timeout artifact is
gone. These remain placeholder-tactics measurements, not real-CS target distributions.

D5 also ran an explicit paired variant: all five A players' Aim changed from 50 to
75.5, all other inputs held fixed, A=T. Each arm ran the same 10,000 seeds.

| Paired statistic | Observed |
|---|---:|
| Baseline A wins | 5,353 (53.53%) |
| Variant A wins | 9,931 (99.31%) |
| Gained wins | 4,587 |
| Lost wins | 9 |
| Unchanged win/loss outcomes | 5,404 |
| Mean paired difference | +45.78 percentage points |

The nine adverse pairs illustrate why a higher aggregate skill result does not imply
an improvement on every seed: changed engagements and branches can alter later RNG
consumption. The steep aggregate response is a measurement for future calibration,
not evidence of a realistic skill curve. No coefficients were tuned in D5.

Local generated artifacts (ignored by Git): `generated/d5/variant-a.json`,
`generated/d5/paired.csv` and `generated/d5/ct*.csv`. The variant is the bundled A roster
with only every player's `aim` set to 75.5. Reproduce the comparison with:

```sh
batch/build/install/batch/bin/batch --compare-a generated/d5/variant-a.json --n 10000 --seed 42 --out generated/d5/paired.csv
```

Same-seed pairing is enforced by the API and validated on reports. Different branches
may still desynchronize the random draws. D5 therefore implements seed-level Common
Random Numbers without claiming guaranteed variance reduction or event-level coupling.


## D6 pipeline validation (September 8, 2026)

Python independently reproduces all Java player/team/duration report metrics for
64 T/AK rounds (seed 42) and 64 CT/AWP rounds (seed -1041), within 1e-7 export rounding.
The CI matrix now runs this live golden test. This is an implementation check, not
an actual-vs-professional balance result. A public demoparser test demo additionally
exercised the real parser: nine complete Mirage rounds were exported and reduced.
No measurements from that nonprofessional fixture are calibration targets. Acquisition
of professional files is blocked by HTTP 403 from the direct HLTV request; real targets
and meaningful calibration comparisons remain pending those files and extraction gaps.

## First professional demos (2026-09-08)

The user supplied all three Cologne final demos, resolving the earlier download blocker.
All 63 rounds were accepted; reconstructed scores are 8:13 on every map.
[The extraction report](../../data/reference/cologne-final-mirage-v1/REPORT.md) records actual
side wins, live durations, exclusions, hashes and reproduction commands. The first
versioned Mirage snapshot is descriptive only, with 21 rounds; other maps are kept
separate. No calibration or actual-vs-sim fit is claimed. D6 remains partially open.

## Expanded Mirage cohort (2026-09-08)

[Mirage v2](../../data/reference/cologne-mirage-v2/REPORT.md) covers 12 maps / 15 files /
287 complete rounds from the Cologne Major, including Swiss and playoff matches.
All reconstructed scores match the recorded match-page expectations. Multipart
recordings have contiguous, non-overlapping game round numbers; persistent Steam IDs
keep team identities stable across parts and side switches.

Regulation: 259 rounds, CT 147 / T 112 (56.76% CT); mean live duration 88.85 s.
Overtime: 28 rounds, CT 16 / T 12; mean 98.27 s. The 4,886 conditional head-hit
observations remain descriptive and gated, with no coefficient changes. This larger
cohort improves coverage but does not resolve full-buy filters or clustered uncertainty.

## F7 / G calibration audit (2026-09-15)

**Outcome:** G1, G2 and G4 have measured results. F7's tuning experiment was completed,
but no candidate qualified for adoption; F7/G3's full calibration acceptance remains
open. No AI weights, combat coefficients, role rules, attribute anchors or map geometry
were changed. The full [report](../../data/calibration/2026-09-15/REPORT.md) contains every
nine-point curve, confidence interval, candidate, reference comparison and verdict.

### Inputs and reference

`generated/d6-review/events/source.json` identifies **20 simulated rounds**, not demos.
The professional inputs are the already-extracted
`generated/reference/cologne-mirage-v2/` neutral events and
`generated/reference/telemetry-v1/` archives, joined through the existing v2 manifest.
No demos were downloaded or reparsed. V1 is contained in v2 and was not added again.

The 287-round/12-match/15-file Mirage cohort passes the existing score, multipart,
round-number and player-identity audit. The new filter accepts **96 rounds across all
12 match maps**: regulation, excluding rounds 1/13, with all ten starting players
holding armor and a rifle/sniper at the exact freeze-end tick. This is an explicit
**loadout proxy**, not an inference about spending intent: saved gear and inexpensive
rifle/sniper buys can qualify. Unknown states fail closed. Archive player-state hashes
are checked before reading; the report retains accepted round IDs, exclusions and
hashes of the neutral inputs.

| Eligible reference metric | Value | Whole-match-map bootstrap 95% interval |
|---|---:|---:|
| KAST | 74.38% | 71.58–77.32% |
| Survival | 33.65% | 30.50–36.78% |
| Death traded within 5 seconds | 21.82% | 18.40–24.77% |
| 2+ kills per player-round | 16.15% | 14.62–17.47% |
| First enemy kill, seconds since freeze end | 40.49 s | 34.71–45.07 s |

Intervals use 2,000 resamples of whole match maps with analysis seed 20260915;
correlated rounds/players are not treated as independent samples. Twelve clusters
still limit precision. Trade sensitivity: 13.66% at 2 s, 16.80% at 3 s. Reversing
cross-table event order within tied ticks changes none of these aggregate measurements
in this selected sample. This is a sensitivity check, not recovery of network order.
The gun ADR/duration/plant/side-win observations remain J-gated, and the prior
head-hit observations remain parked: no Level-A shot-target or confounder gaps are
silently declared solved.

### G1 and G2: all eight implemented attributes

32 complete curves, **576,000 rounds**: 50→90 in steps of 5, 2,000 common seeds per
point, both sides on `arena_01` and `control_01`. All five A players vary; B and all
other attributes remain at 80. The established professional anchor fixes only
Aim/Rifling/Awping; 80 on the remaining axes is an explicit experimental convention,
not an inferred professional profile. Awping uses AWP; other curves
use AK-47. Discipline uses Support assignments with conflicting dispositions on both
teams; other curves use neutral, unassigned players. Full values and Wilson intervals:
[curves.csv](../../data/calibration/2026-09-15/curves.csv).

| Attribute | Arena T: Δ50→90, percentage points | Arena CT | Control T | Control CT |
|---|---:|---:|---:|---:|
| Aim | +37.45 | +29.80 | +21.45 | +25.25 |
| Rifling | +13.65 | +11.45 | +9.45 | +10.85 |
| Awping | +11.00 | +11.25 | +9.40 | +9.55 |
| Reaction | +11.90 | +8.20 | +6.25 | +7.85 |
| GameSense | +26.40 | +24.45 | +17.85 | +22.30 |
| Consistency | +3.70 | +4.60 | +0.55 | +2.65 |
| Communication | +4.00 | +6.90 | +0.70 | −0.25 |
| Discipline (Support) | −0.35 | −0.60 | −3.35 | +0.20 |

The report supplies **seed-paired** 95% intervals for these endpoint differences.
They are pointwise diagnostics, not simultaneous significance claims over all curves.
Consistency and Communication have resolved positive effects on the arena; their
weaker control-map effects are not evidence that their mechanics are absent.

Discipline required a real measurement repair: `Skill` exposed only seven fields;
changing any other skill silently reset Discipline to 50, roster JSON could not set
it, and the runner assigned no roles. The runner now accepts all eight skills,
dispositions and catalog role/zone assignments, preserving them through every sweep.
The engine already had the mechanic; adding a win bonus or deleting the attribute
would have diagnosed the measurement fixture incorrectly.

Two additional 5,000-seed/point role curves (90,000 rounds) isolate zone assignments:
Control CT Anchor Δ = −1.18 pp [−3.01, +0.65]; Control T Entry Δ = **−0.84 pp
[−1.10, −0.58]**. Entry changes 103/5,000 endpoint event streams; Anchor changes
4,987/5,000. The negative Entry result is evidence of adherence to a poor fixed call,
not a hidden aim penalty: all other inputs stay fixed. Mechanistically, at pull 0.8
and no pressure, the existing disobedience probability falls from 0.460 at Discipline
50 to 0.188 at 90. Higher Discipline means following the assignment more reliably;
it cannot guarantee that the assignment is good. Tests additionally prove that it is
inert without an assigned role and changes live rounds when a role is assigned.

All eight attributes therefore retain distinct, exercised consumers. Composure is
still deferred to J's pressure model, not added as a ninth inert field. The existing
weapon-independent head-hit expectation and the fixed aim/miss movement-ladder split
remain documented model limitations; the gated head-hit sample cannot authorize a
new weapon term or coefficient fit.

### F7: proposed change rejected after independent confirmation

Eight candidates were declared before training: baseline; Hold belief weight
0.25/0.5/2.0; Push team-commitment 2.0; Trade distance 2.0; Trade belief 0.5; Fallback
health-urgency 1.0. Everything else stays at `data/ai_weights.json`'s existing values.
Training: 500 seeds 42–541 on both small maps. Objective: equal-weight squared errors
for KAST, survival, traded deaths and multi-kills, scaled by the larger of the
reference CI half-width and five percentage points. Opening time is excluded because
initial contact geometry dominates it; J-gated metrics never enter the objective.

`Trade.beliefMatch: 2.5 → 0.5` won training (mean loss 8.0387 → 7.1520) and improved
both small maps on 500 new seeds 100042–100541. A third confirmation used **2,000 new
seed pairs per map** (200042–202041), now including the user's `data/maps/Map1.json`.
The final rule requires an improvement resolved by the paired interval on all three
geometries. Negative loss differences favor the candidate.

| Confirmation map | Baseline loss | Candidate loss | Difference [paired 95% CI] |
|---|---:|---:|---:|
| arena_01 | 13.9437 | 13.6421 | −0.3016 [−1.0972, +0.4940] |
| control_01 | 2.7670 | 2.4921 | −0.2749 [−0.5272, −0.0226] |
| Map1 | 0.8193 | 1.0590 | +0.2396 [+0.1771, +0.3021] |

The final interval uses paired per-round influence values (delta method for the
traded-death ratio), conditional on the fixed reference sample. It does not include
reference re-estimation or selection uncertainty. The candidate **fails**: no resolved
arena improvement and a resolved regression on Map1. Existing weights are retained.
This is why the report includes rejected candidates rather than treating any closer
training number as a successful calibration.

### G3 acceptance and follow-up

The ungated distributions are now measured and comparable by explicit definitions,
but several remain OUT. In particular, arena traded-death rates remain around 56%
against 21.8% in the eligible demos, and its first kill occurs around 0.7 seconds
against 40.5 seconds. Across trial weights the opening mean is unchanged: changing
Trade's score cannot undo contact already determined by spawn geometry. Map1 instead
has a strongly T-favored baseline. No weight setting has been demonstrated to resolve
these differences across geometries.

**F7/G3 are not marked fully accepted.** Remaining work is concrete: diagnose contact
selection and spacing with the user-designed maps; revisit role timing when I's calls
exist; rerun the same comparison after H/J supply utility, equipment/economy and full
matches; separately resolve Level-A shot-target/confounder extraction before fitting
combat constants. The roadmap's full professional-distribution DoD is not satisfied
by having a CSV or by fitting a gated target.

### Reproduction and validation

See [the calibration commands](../../tools/refstats/README.md#f7--g-calibration-audit).
The retained primary experiments total **688,000 independent rounds** (576k main
sweeps + 90k role sweeps + 8k training + 2k validation + 12k confirmation), excluding
smoke tests and interrupted attempts. Raw results remain in
`generated/fg-calibration/`; small aggregated evidence is versioned under
`data/calibration/2026-09-15/`.

Java regression suites and engine/batch/viewer Javadoc builds pass. Javadoc still has
15 pre-existing engine warnings; the broken link to deleted `DisengageAi` was repaired.
Python's shared metrics/golden/manifest/archive/calibration tests pass (32 passed;
one optional CSV-writer integration test is skipped because pandas is unavailable).
Default 200-round outcomes and event hashes before/after the measurement changes are
identical. AI-weight keys are now sorted before hashing, fixing JVM-dependent setup
fingerprints; role content and per-scenario weights are fingerprinted as well. The retained [reproducibility audit](../../data/calibration/2026-09-15/reproducibility.json)
also verifies 40,000 event-hash comparisons between the different AK sweeps at their
identical all-80 point and records the input-only fingerprint-label transition.

## Encounter diagnosis and spacing — 2026-09-15

One spatial correction: deterministic, reachable teammate destination reservations
with occupied-cell fallback. No weights or combat coefficients changed.

500 matched fresh Map1 seeds, 400042–400541, all attributes 80, AK-47, A=T:

| Measurement | Before | After |
|---|---:|---:|
| Victims exactly overlapping a living teammate | 1,274 / 2,971 | 0 / 2,853 |
| Traded deaths, 2 / 3 / 5 seconds | 25.35 / 26.25 / 26.96% | 15.00 / 16.02 / 16.61% |
| Mean first kill | 17.476 s | 17.385 s |
| Opening victim sees attacker | 8.8% | 17.8% |
| CT wins | 25 / 500 | 30 / 500 |
| Timeouts | 11 / 500 | 22 / 500 |

Keep the correction for its demonstrated removal of shared-endpoint stacking. This
is not full calibration: five-second trades undershoot the 21.82% reference, most
opening victims remain blind, and timeouts increase. The arena fixture's CT wins
shift from 34 to 61 per 100; control shifts 52 to 48. Small maps are regression
fixtures, not required Mirage distribution fits.

The [full report](../../data/calibration/2026-09-15-encounters/REPORT.md) contains contact
stages, Trade-action context, seed traces, hashes, before/after runtimes and exact
reproduction commands. G1/G2/G4 remain completed; F7/G3 acceptance stays open.

## Procedural geometry facing — 2026-09-15

Facing now selects procedurally derived visible/hidden boundaries and broad approach
sectors, weighted by decayed beliefs, tactical zone intent, actual recent attention and
soft teammate coverage. No map-authored angles, RNG, combat coefficients or turn-rate
changes were introduced. Scenario fingerprint: `F7-v4-geometry-facing`.

Fresh matched Map1 seeds 700042–700241, all attributes 80, A=T, AK-47:

| Measurement | Retained pre-facing runtime | Geometry facing |
|---|---:|---:|
| Team A wins | 184 / 200 | 156 / 200 |
| Team A opening wins | 95.0% | 26.0% |
| CT wins | 16 / 200 | 44 / 200 |
| Mean round duration | 61.8 s | 60.3 s |
| Opening victim sees attacker | 20.0% | 46.0% |
| Mean first kill | 17.243 s | 17.308 s |
| Traded within 2 seconds | 15.57% | 19.16% |
| Traded within 5 seconds | 18.17% | 21.11% |

The first-kill clock is stable while visual preparedness changes materially, matching
the intended mechanism. This does not close F7/G3: CT outcomes shift substantially,
Map1 remains a custom geometry, and H5 will require recalibration after utility.
Design, limitations and future H/I seams are in [FACING-prework.md](../archive/FACING-prework.md).

## H5 post-utility calibration — 2026-09-16

Rerun G after H1–H4 and live-utility facing, using the existing extracted Mirage
cohort. The [protocol](../../data/calibration/2026-09-16-utility/PROTOCOL.md) fixes the
sample sizes, seed splits, candidate set, reference gates and promotion rule.
Simulation base: `2a1641f`; fingerprint `H5-v1-utility`. The measurement changes add
raw utility diagnostics and accurate provenance, with no engine behavior change.

Completed on 2026-09-17: 32 attribute curves (576,000 rounds), two role curves
(90,000), training/validation (12,000), and independent confirmation (12,000):
690,000 calibration rounds, plus 2,000 Consistency diagnostic rounds and a
200-round encounter audit. All 40,000 comparable all-80 event-hash pairs match.
See the [complete G report](../../data/calibration/2026-09-16-utility/REPORT.md) and
[utility/timing report](../../data/calibration/2026-09-16-utility/UTILITY.md).
Validation: 472 Java tests without failures; Python suite ran 38 tests with
37 passing and one optional skip; engine/batch Javadocs passed.

### Weight experiment and independent confirmation

Ten predeclared configurations: the previous eight plus smoke pressure weights
0.5 and 3.0, compared with the existing 1.5. The best training configuration is
`smoke-pressure-low`, with mean T1 loss 1.4292 versus baseline 2.1298. It passes
directional validation on 500 untouched seeds per map. Larger confirmation uses
2,000 new paired seeds per arm/map (200042–202041):

| Map | Baseline loss | Candidate loss | Difference [paired 95% CI] |
|---|---:|---:|---|
| Arena | 2.3625 | 2.3453 | −0.0172 [−0.0460, +0.0116] |
| Control | 2.1055 | 0.8454 | −1.2601 [−1.5396, −0.9806] |
| Map1 | 0.6004 | 0.6065 | +0.0061 [−0.0894, +0.1016] |

**Retain the current weights.** The candidate fails the predeclared rule requiring
a resolved improvement on every confirmation geometry. No combat or utility-effect
constant is changed. The loss includes KAST, survival, five-second trades and
multi-kills; it excludes opening timing and J-gated aggregates. On Control, the
candidate also shifts plant rate from 27.45% to 98.85% and CT wins from 64.10% to
23.45%. These are diagnostic policy changes, not eligible fitting targets.

### Remaining distribution and utility gaps

The eligible reference remains 96 loadout-filtered rounds from 12 Mirage matches,
with whole-match bootstrap intervals and checked extraction hashes. Current
baseline confirmation results:

| Metric | Arena | Control | Map1 | Demo |
|---|---:|---:|---:|---:|
| KAST | 60.295% | 71.305% | 67.160% | 74.375% |
| Five-second traded deaths | 27.389% | 35.446% | 23.507% | 21.821% |
| Mean opening kill (s) | 1.027 | 2.512 | 17.250 | 40.485 |

Map1 trades are in the provisional comparison band, but KAST and opening timing
are not. The trade-delay shape also remains too fast: Map1's median among traded
deaths is 0.400 s versus 1.516 s in the reference; two-second trade rates are 20.834%
versus 13.658%. These are diagnostic distributions, not additional fitted targets.
The separate 200-round encounter audit (700042–700241) gives first static
LOS 16.816 s, first acquisition 16.831 s and exact first kill 17.362 s on average.
Its frame visibility precedes the tick's utility update and is not exact fire-time
visibility. Shared neutral timing distributions retain their own tick timestamps.

Flash timing/targeting is a structural gap: the 2,000-round Map1 baseline spends
37,719 flashes with zero recorded blind exposures; 90% are thrown by 0.1 s. On the
Arena training fixture, all 18 flashes per round occur at 0.0–0.1 s, with frequent
friendly/self exposures. Flash has only one scoring factor, so any positive weight
cancels in the normalized geometric mean; a weight change cannot fix this policy.

Consistency makes the interaction visible. In the exploratory Arena T diagnostic,
500 new paired seeds (800042–800541), increasing Consistency 50→90 changes win rate
by −12.4 pp [−17.21, −7.59] under the current policy, but +8.8 pp [+3.25, +14.35]
when flash's base score is zero on both teams. The ablation retains candidates/noise
and occasionally still throws a flash. It is diagnostic only, not a production
candidate or a reason to reverse the Consistency mechanic.

H5 therefore does **not** close the full professional-distribution acceptance.
Useful utility opportunity/target scoring, conditional grenade-effect extraction,
and the existing I/J dependencies remain explicit follow-up work. See
[FOLLOW-UP.md](../../data/calibration/2026-09-16-utility/FOLLOW-UP.md). Historical G numbers
also predate spacing/facing changes, so they do not isolate utility's causal effect.

## Local utility prerequisite for Block I — 2026-09-17

H5 committed as `1c4228a`; the local follow-up adds procedural landing cells and
knowledge-based resource value, friendly costs and same-team throw overlap.
Fingerprint: `H5-v3-local-utility`. Combat/utility-effect constants, player attributes
and JSON preference weights remain unchanged. Team execute coordination belongs in I.

Fresh paired all-80 seeds 1000042–1000541, 500 rounds per map/policy:

| Measurement | H5 baseline | Local repair |
|---|---:|---:|
| Arena flashes / round | 18.000 | 1.270 |
| Control flashes / round | 18.294 | 0.888 |
| Map1 flashes / round | 18.840 | 0.336 |
| Map1 enemy blind exposures | 0 | 103 |
| Map1 median flash throw time | 0.1 s | 22.7 s |
| Map1 mean opening | 17.339 s | 17.191 s |
| Map1 five-second traded deaths | 25.12% | 20.41% |
| Map1 median trade delay | 0.400 s | 0.400 s |

On fresh Arena T seeds 1050042–1050541, Consistency 50→90 changes wins by −13.6 pp
[−18.29, −8.91] before and +5.0 pp [−0.66, +10.66] after. The repaired endpoint is
unresolved, not proof of a universal positive effect. Retain the attribute mechanic.

The first 5,000-round development comparison nearly suppressed utility altogether;
it exposed an overly restrictive product of preference/resource scores. The final
5,000-round comparison uses geometric composition with explicit score-floor handling
and revised friendly/overlap costs. Both passes are retained. No confirmation-based
weight search was performed.

Retain this local repair as the foundation for I, with full distribution acceptance
still open. Map1's trade-delay shape and opening remain far from the demo reference;
Arena's five-second trades rise from 28.81% to 47.18%. No combat coefficient is tuned
to hide those shifts. Full protocol repetition belongs at I P10 and after J.

[Report and reproduction](../../data/calibration/2026-09-17-local-utility/REPORT.md):
479 Java tests passed; Python 37 passed, one optional skip; engine/batch Javadocs
passed. All 5,000 final parallel-summary rounds agree with their serial exports on
seed, winner, duration ticks and scenario hash. Raw exposures can overlap and do not
measure flash assists or effective blind uptime.

## 2026-09-23 — Complete pre-J integration and repeat G/H5/I measurements

The audit found that several implemented I mechanisms were absent from production:
roster IGL flags were dropped, accepted plans lost phases/utility, recommendations
were outside replay, readiness used guessed timers, and sequence memory never
changed actual calls. The corrected shared Engine path preserves all of them.
The learning experiment additionally exposed Plant's nearest-site route bypass;
Plant preparation now follows received staging/site goals. No-plan behavior stays
identical in 120 paired three-map checks against the frozen calibration runtime.

The plan and critical review precede the changes; the planting correction has its
own recorded review and fresh final seeds. The first active-plan measurements and
unsuccessful smoke pilots are retained, not rewritten as successes.

| Final paired experiment | Measured change [pointwise 95% CI] |
|---|---|
| Slow − fast duration | Arena +16.84 s [16.00, 17.68]; control +20.08 s [19.25, 20.92]; Map1 +54.02 s [53.65, 54.40] |
| Leadership 90 − 50, correct defensive choice | About +32 pp on all three maps |
| Leadership 90 − 50, CT wins | Arena +13.0 pp [10.82, 15.18]; control +29.9 pp [27.05, 32.75]; Map1 unresolved/saturated |
| Designated − undesignated T caller, fixed plans | Damage: arena −0.46 [−0.74, −0.18]; control −2.02 [−2.76, −1.28]; Map1 −1.97 [−3.02, −0.91] |
| Useful − unsupported flash request, control, Consistency 90 | Actual effect-triggered release +84.6 pp [82.36, 86.84]; win difference unresolved |
| Discipline 90 − 50, control | Release +29.9 pp [26.69, 33.11]; win difference unresolved |
| Adaptation 0.8 − 0 after actual A→B plants | Later B selection +34.17 pp [30.74, 37.59], 100 independent paired sequences |

All 32 G curves (576,000 runs), two role probes (90,000), ten weight candidates,
separate validation/three-map confirmation, the Consistency ablation and encounter
rerun are complete. Active IGL final acceptance adds 47,500 rounds and 4,800 sequence
rounds. Style fixtures do not establish paired plant-time means where one/both arms
never plant; Map1's slow plan is a measured failure. Map1's utility fixture does not
release. Utility counts/overlap proxies are not flash assists or effective uptime.

**Retain existing weights.** `trade-belief-low` minimized training loss but failed
held-out directional validation. Its confirmation loss change was arena −0.6487
[−1.3075, +0.0101], control +0.1489 [−0.0799, +0.3776], Map1 +0.0051
[−0.0495, +0.0598]. No combat coefficient, attribute formula or grenade effect
constant is adjusted to make the reports pass. The only provisional call preference
introduced is the documented +0.35 existing Discipline-scaled utility-kind preference;
it is not fitted to professional telemetry.

Retain adverse findings: no-plan Arena-CT Consistency −6.0 pp [−8.79, −3.21] and
Communication −4.3 pp [−7.06, −1.54]. Better adherence/less randomness is not a
universal win bonus under these geometries/policies. The T Consistency ablation
remains exploratory; it is not promoted as a utility fix. G3 professional distribution
acceptance remains open, especially early contact and trade behavior. After J adds
armor/economy and match lifecycle, repeat capability-appropriate calibration.

J implementation can begin on the tested I foundation. Explicit fire/Molotov,
hazard-routing, controlled effect-fitting and full-match gates remain in
`IGL-prework.md` §13.5. Verification: 787 Java tests, 41 Python tests passed plus one
optional skip, all three Javadocs, and configured/legacy desktop smoke checks.

[Acceptance and remaining limits](../../data/calibration/2026-09-22-pre-j/ACCEPTANCE.md),
[complete protocol](../../data/calibration/2026-09-22-pre-j/PROTOCOL.md),
[all G/H5 curves and candidates](../../data/calibration/2026-09-22-pre-j/REPORT.md),
[active IGL](../../data/calibration/2026-09-22-pre-j/IGL.md),
[learning](../../data/calibration/2026-09-22-pre-j/LEARNING.md).

## 2026-09-30 — Gate 4 frozen active-pool control complete

The Gate 3 implementation and its limited-scope technical acceptance are closed;
post-J behavioral distribution acceptance remains open. The [Gate 4 control
protocol](../../data/calibration/2026-09-29-gate4/CONTROL.md) freezes seven 500-match
forced-map BO1 arms and 200 active-pool BO3s on disjoint seeds. All 3,700 event
exports have zero aborts, matching serial/one-tick-replay/parallel signatures,
and independent Python event reconciliation. The [full control
report](../../data/calibration/2026-09-29-gate4/CONTROL-REPORT.md) reverified all
3,700 same-seed spatial captures and records whole-match/series intervals.
It retains all seven maps, including adverse cells: Map5 has 1,703 defuses
among 10,123 plants [16.14%, 17.49%], whereas Map3 has 6,836/9,421
[71.54%, 73.59%]. Map4 and Map6 have the highest conditional no-six-cell
explosion rates, 1,281/1,874 [66.12%, 70.41%] and 1,871/2,763
[65.72%, 69.53%]. These map-specific control observations do not establish
why defenders failed to reach the bomb.

The separate [complete Map4/Map6 action-zone diagnostic](../../data/calibration/2026-09-29-gate4/ACTION-ZONE-REPORT.md)
replayed 1,000 matches with identical event hashes. All CTs initially held
non-bomb zones in 2,757/3,485 eligible Map4 plants and 2,651/4,084 Map6
plants, but 539/1,281 and 810/1,871 no-six explosions respectively had a
planted-site `Hold` within ten seconds. Off-site initial holds are therefore
an incomplete cause. The [C1 planted-bomb call candidate](../../data/calibration/2026-09-29-gate4/candidates/2026-09-30-ct-postplant-calls.md)
was predeclared for paired training; its later rejected result is recorded
below.

The [Map5 investigation](../../data/calibration/2026-09-29-gate4/INVESTIGATIONS.md)
separates that sparse-defuse cell from the Map4/Map6 rotation question:
only 648/8,220 eligible Map5 explosions lack a CT within six bomb cells,
and the adverse CT-win/defuse rates persist even in the all-ten armored
rifle/sniper stratum. In the first 20 Map3 and Map5 control matches selected
by seed order, four or five CTs are alive at plant in 310/413 versus
168/423 planted rounds. This is a descriptive, map-specific lead toward
pre-plant attrition and site fights, not a causal diagnosis or a buy change.
The independent untreated C1 training seed block now confirms this lead across
all 500 Map3 and 500 Map5 BO1s: four or five CTs are alive at plant in
6,957/9,223 (75.43%) versus 3,675/10,253 (35.84%) planted rounds. Within
that survivor-count stratum, defuses remain 5,532/6,957 (79.52%) versus
915/3,675 (24.90%). [Exact counts and match-level intervals](../../data/calibration/2026-09-29-gate4/MAP5-ATTRITION.json.txt)
show that earlier attrition alone cannot explain the gap; map/plan/entry-fight
causes remain unresolved.
The exact [placeholder inventory](../../data/calibration/2026-09-29-gate4/PLACEHOLDER-AUDIT.md)
records the spatial/facing/defuse constants without promoting any value.

The preselected [20-round trace review](../../data/calibration/2026-09-29-gate4/TRACE-REVIEW.md)
retains exact event and sidecar hashes. It exposes late successful retakes,
failed rotations with CT deaths, no-inventory utility requests, and limits on
support/crossfire and role-style interpretation. These are case observations,
not a fitted coefficient. The [200-BO3 reference overlap audit](../../data/calibration/2026-09-29-gate4/CONTROL.md)
finds only 37 regulation non-opening rounds with all ten players armored and
holding a rifle/sniper after buy among 9,932 gear-eligible rounds. All
custom-map-versus-Mirage fit verdicts remain `N/A (cohort unmatched)`; CS2
mechanics absent from the simulator are also `N/A`.

The [metric dictionary](../../data/calibration/2026-09-29-gate4/METRICS.md) identifies
exact event/loadout/pressure observations, whole-series intervals and fields
that cannot yet be measured. Candidate root-cause checks, J-equipment sweeps,
an accepted paired treatment and held-out confirmation are still pending. No Gate 4
behavioral checkbox is signed off by the untreated control.

## 2026-10-01 — C1 paired training rejected, treatment rolled back

The [C1 decision](../../data/calibration/2026-09-29-gate4/C1-TRAINING-DECISION.md)
preserves two fresh 500-pair target comparisons after complete baseline and
treatment event/spatial verification. Map4's conditional no-six explosion
rate fell from 1,331/1,995 to 1,217/1,874, paired delta −1.78 percentage
points with 95% interval [−4.71, +0.83]. Map6 fell from 1,845/2,748 to
1,655/2,659, delta −4.90 points [−7.32, −2.50]. The predeclared rule
required resolved improvement on **both** maps; Map4 is unresolved. C1 is
rejected, and its three CT tactic templates and mechanism test are restored
to the untreated baseline. The complete raw campaign and exact [primary
rows](../../data/calibration/2026-09-29-gate4/C1-TRAINING-PRIMARY.json.txt) remain
retained. Other-map nonregression, validation and confirmation were not run
after that target failure and are not marked as passes.

An exploratory first-20-match probe finds planted-site `Hold` within ten
seconds rose from 56.17% to 93.42% of eligible Map4 plants with C1, yet
most conditional no-six explosions still ended after all initially living
CTs died. This distinguishes an action-selection change from reaching the
bomb alive; it does not identify the route, contact or fight mechanism.
No C1 parameter is promoted, and Gate 4 remains open.

## 2026-10-02 — Physical survivor equipment measured in untreated control

The [read-only end-round observer](../../data/calibration/2026-09-29-gate4/EQUIPMENT-REPORT.md)
replayed all 3,700 frozen control series with exact event hashes, zero aborts
and per-player survivor counts matching the independent event reducer. Map5
CTs survive 7,537/56,900 player-rounds (13.25%) versus Ts 30,347/56,900
(53.33%); only 787/7,537 surviving CTs retain armor (10.44%), while
6,577/7,537 retain a rifle/sniper-category primary (87.26%). This records
physical inventory at round end. It does not explain Map5 attrition or
measure armor at impact, utility effectiveness, visibility or coverage.
No balance parameter is promoted; Gate 4 remains open.

The [post-loss buy-state extension](../../data/calibration/2026-09-29-gate4/POST-LOSS-REPORT.md)
reconciles all recovery counts across the same 3,700 series. Map5 CTs win
the round immediately after a loss in 1,843/7,621 cases (24.18%) with
0–1 current armored-rifle players and 110/353 (31.16%) with 2–5.
The latter is a small observational cell; these rates do not establish a
buy-policy effect or close the causal recovery investigation.

## Gate 4 rifle/armor budget exposure — 2026-10-02

The [complete untreated-control budget diagnostic](../../data/calibration/2026-09-29-gate4/BUY-BUDGET-REPORT.md)
reverified all 3,700 complete series and froze original catalog/rules identity.
Map5 CT's 31,390/49,137 qualifying first self-paid rifle purchases (63.88%, whole-match
95% interval [62.88,64.88]) demonstrate that ordinary weapon priority often spends
an otherwise affordable full armor package. This is not a combat/defuse treatment
effect or professional-policy fit. The [C2 card](../../data/calibration/2026-09-29-gate4/candidates/2026-10-02-ct-affordable-armor.md)
predeclares CT package reservation, fresh three-stage seed blocks, survival/defuse
primary gates and all-map nonregression. Current policy is unchanged; C2 has no
accepted treatment or confirmation outcome.


Gate 4 impact measurement update (2026-10-02): [complete report](../../data/calibration/2026-09-29-gate4/IMPACT-REPORT.md) retains all 3,700 exact control replays with pre-impact armor and firearm opening visibility/support. No policy or frozen CS2/map evidence changed. This resolves those control measurement gaps; useful utility/coverage and behavioral acceptance remain open.


C2 (2026-10-02) rejected after [complete 500-pair fresh Map5 training](../../data/calibration/2026-09-29-gate4/C2-TARGET-REPORT.md): survival −0.6123 pp [−1.2241,+0.0198]; defuses/plant +0.2726 pp [−0.6945,+1.2664]. Armor rose from 8.76% to 65.29%, but neither primary gain resolves. No accepted policy change or later-stage/held-out run. The rejected patch and all 1,000 signatures are retained.


Gate 4 execution update (2026-10-02): verified [dynamic sight](../../data/calibration/2026-09-29-gate4/SIGHT-PILOT.md), [marginal flash-window](../../data/calibration/2026-09-29-gate4/FLASH-INCREMENTAL-PILOT.md) and [across-match scheduling](../../data/calibration/2026-09-29-gate4/SWEEP-PARALLEL-PILOT.md) pilots are retained. Full sight/flash controls and unchanged full attribute budgets are running; no policy is promoted. The [trace-2 survival follow-up](../superpowers/plans/2026-10-02-gate4-trace2-survival.md) begins with a red/green isolated route-preview ablation fixture. Population comparisons and intentional semantic test differences still need verification.

Trace-2 execution freeze (2026-10-02): the four excluded diagnostic pilots pass
exact serial/parallel/replay and independent verification. The retained
`data/calibration/2026-09-29-gate4/TRACE2-PILOT.md` records the sole runtime class
change and all seven deliberate/trajectory-dependent Java fixture failures
(1,175/1,182 pass); this isolated ablation is not production compatible. The
fresh 2,000-execution survival diagnostic is ready under its fixed comparison
card. No policy promotion, held-out verdict or Gate 4 completion is claimed.

Gate 4 complete measurement update (2026-10-03): full flash, marginal flash and dynamic sight reports now retain all 3,700 original controls, exact replay/statistics/event identity and whole-series uncertainty. See `data/calibration/2026-09-29-gate4/{FLASH,FLASH-INCREMENTAL,SIGHT}-REPORT.md`. Physical effect, smoke geometry, sampled stopping exposure and bomb sight do not themselves establish tactical usefulness.

Trace-2 survival diagnostic is complete (`data/calibration/2026-09-29-gate4/TRACE2-REPORT.md`): 500 paired fresh matches per Map1/Map6, 2,000 zero-abort verified executions. Ablation minus accepted route preview: Map1 CT survival −4.550 pp [−5.325, −3.752], T +2.251 pp [+1.401, +3.132]; Map6 CT +3.783 pp [+3.030, +4.566], T +2.245 pp [+1.475, +3.000]. Map1 CT win rate falls 2.330 pp; Map6 win-rate difference unresolved. Independent review exactly reproduced primary bootstrap intervals. This resolves sensitivity, not universal superiority or policy acceptance. Round duration changes confound interpreting sampled lifetime as reaction/turn behavior. The isolated ablation remains unmerged and production incompatible; seven diagnosed fixture failures are retained. Exact CS2 artifacts, maps/atlases and accepted engine policy remain unchanged. Gate 4 remains open while full curves and remaining behavioral requirements proceed.

Independent Gate 4 follow-ups (2026-10-03): `PRESSURE-PILOT.md` retains fixed public-importance LOW/HIGH mechanism proof, all diagnosed production-incompatible test failures and twelve excluded BO1/BO3 contexts. The six-arm full card is 1,000 same-seed paired matches across seven maps (6,000 executions); numeric deficits remain endogenous. `STYLE-PILOT.md` verifies one-axis disposition/caller and active phase-slot role isolation, plus 22 excluded contexts with 44 duplicate complete live/replay executions. These do not substitute for readable paired traces or complete population uncertainty. `CALIBRATION-PREPARATION.md` connects completed sight/impact/trace-2 evidence to remaining mechanism joins; no constants are tuned. Files live in `data/calibration/2026-09-29-gate4/`. Accepted policy, exact CS2 evidence, maps/atlases and the running full attribute campaign are unchanged; Gate 4 remains open.
