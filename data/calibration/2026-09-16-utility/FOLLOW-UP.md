# What H5 exposes for the next utility pass

## Sequencing review — 2026-09-17

**Do the local utility repair before Block I; build coordination inside Block I.**
H5's measurement pass is complete. Its open professional-distribution acceptance
must not become a circular prerequisite for the IGL/tempo and economy mechanisms
needed to address those distributions.

**Pre-I handoff complete:** [IGL-prework.md](../../../docs/archive/IGL-prework.md) now contains
the completed readiness checklist (§1), in-stage utility tasks (§4.4/P3, §8/P4,
§7.4/P6, §13.4/P10) and the explicitly gated post-I backlog (§13.5).
No remaining item in this follow-up requires further implementation before I-P0/P1.

| Item below | Placement | Reason and implementation boundary |
|---|---|---|
| 1 — Opportunity | Before I | Grouped-spawn throwing is a local decision defect. It would distort comparisons between IGL styles. Implement knowledge/geometry-based resource value now. |
| 2 — Consistency interaction | Before I, then again at I acceptance | Retain the mechanic; measure fresh paired endpoints under the repaired policy. An unresolved endpoint does not establish an absent skill. |
| 3 — Target selection and spending | Local part before I; coordinated part in I P3/P4/P6 | Feasible landing cells, friendly cost and executed-friendly-throw overlap need no gameplan. Call delivery, readiness, designated throwers and synchronized executes do. |
| 4 — Effect fitting / fire | After I; fire statistics and hazard routing before any Molotov AI | Aggregate win rate cannot identify effect constants. Controlled extraction is independent and could run alongside I, but need not delay smoke/flash tactics. H1b remains a separate legacy-combat repair before that API is reused; the current round simulator does not call it. |
| 5 — Validation | Focused comparison before I; full G/H5 protocol at I P10 and after J | Use the same definitions, frozen baseline and fresh seeds now. Repeating all weight selection before adding tactical tempo has little value; full calibration must measure the final behavior stack. |

### Implemented local boundary

`UtilityPlanner` receives uncertain zone samples and own-team snapshots, not enemy
players. It searches bounded procedural landing cells and rejects wall-crossing
direct throws. It values likely flash exposure or smoke-blocked threat lines,
discounts friendly exposure/advancing teammates, remaining inventory and overlapping
executed friendly throws (including their flight). These are scored costs, not
hard cooldowns or authored areas. Confirmed-dead enemies have no positional beliefs
and therefore contribute no samples.

The planner's value combines geometrically with the existing preference score,
after removing its generic score floor; positive utility role bonuses are scaled
by resource value. This keeps an unsupported/unconfigured preference weak and lets
a zero opportunity remain zero before noise. All inventory-eligible actions remain
available: bad throws can still result from noise. The one-factor flash preference
weight still cancels; opportunity no longer depends on changing that inert weight.

Compared approaches: a spawn timer only hides the initial symptom; adding a second
zone-count consideration still cannot distinguish useful landing cells; a full
trajectory optimizer and shared execute scheduler would couple this repair to
contracts that Block I has not built. The bounded snapshot planner fixes the local
dependency and gives I a place to supply received intent later.

**Limits:** Five deterministic samples approximate each believed zone; unknown enemy
facing uses a uniform 90-degree-cone prior. Friendly exposure uses current facing,
not a promise about future movement. Throw feasibility covers direct visible targets,
not bank throws or arcs. Friendly reservations belong to this round's local driver;
Block I must replace/extend them with recipient-visible team intent, not read hidden
opponent utility events. Opportunity normalization, inventory and overlap costs are
explicit design placeholders, not fitted CS constants. Full effect/tempo realism
remains open.

### Validation contract

Run `python3 -m tools.refstats.utility_policy_check --baseline-runtime
generated/h5-calibration/sweeps/runtime --out generated/utility-policy-confirmation
--n 500 --seed 1000042 --consistency-seed 1050042`
(one shell line). This freezes both runtimes and runs 5,000 rounds: 500 per policy
on Arena/Control/Map1 at all-80 using seeds 1000042–1000541, plus Arena T Consistency
50/90 under each policy using seeds 1050042–1050541. Retain counts, timing
distributions, paired endpoints and hashes. An earlier 5,000-round development
comparison (900042/950042) exposed excessive suppression from multiplying bounded
scores; its evidence is retained separately. The final comparison is not a
weight search or a claim of full professional realism. The historical findings
below remain unchanged for comparison.

## Original H5 findings

**Local pass completed:** See [the 2026-09-17 report](../2026-09-17-local-utility/REPORT.md).
The final 500-round Map1 comparison has 168 flashes and 103 enemy exposures, versus
9,420 and zero before; median throw time is 22.7 s versus 0.1 s. The repaired Arena
T Consistency endpoint is +5.0 pp with a 95% interval [−0.66, +10.66], so its direction
remains statistically unresolved. Local work is ready for I to build on; coordinated
executes, effect fitting and full distribution acceptance remain open as listed above.

H5 measures the current H1–H4 implementation. Its weight decision is recorded in
`REPORT.md`; these behavior gaps require their own implementation and validation.

1. **Give flash a meaningful opportunity score.** `teamCommitment` only counts
   teammates in the current zone, so the grouped spawn is highly attractive. On
   the 500-seed Arena baseline, players spend 18 flashes per round at 0.0–0.1 s.
   There is no factor for whether anyone will benefit when the flash detonates.
   In the 2,000-round Map1 confirmation baseline, 37,719 flashes produce **zero**
   recorded blind exposures, and the 90th-percentile throw time is 0.1 s.
   A positive weight on this sole factor cancels mathematically. Evaluate expected
   usefulness and friendly exposure using map geometry, the player's beliefs and
   teammate intent; preserve the existing information boundaries. Do not introduce
   authored watch areas or inspect hidden enemy positions to score a throw.

2. **Validate the skill interaction when fixing that policy.** Consistency 50→90
   loses 12.4 pp on 500 fresh Arena T seeds with the current flash score, but gains
   8.8 pp with a zero flash base score on both teams. These are separate, paired
   effects within each policy. This exploratory result supports repairing the
   policy; it does not justify reversing the Consistency attribute or disabling
   utility in production. Keep this fixture as a future calibration comparison.

3. **Separate throw usefulness from target selection.** H4 selects a nearest-site
   target before scoring. Better timing alone cannot establish that the destination
   helps a teammate or blocks a useful sightline. Generate and score feasible
   candidates from geometry and available knowledge. Coordinate shared utility
   through future IGL intent when that contract exists; do not spend all inventory
   simply because several players share a zone. Remaining-inventory/overlap costs
   belong in the scored decision, not a hardcoded spawn timer.

4. **Keep grenade-effect fitting and fire integration explicit.** The current
   aggregates do not identify flash exposure curves, smoke radii or fire damage
   ramps. Those need controlled extraction with LOS, orientation, distance and
   overlapping-exposure handling. Before enabling Molotov AI, integrate `FireDamage`
   and `FireKill` into both Java statistics and neutral export, including friendly
   damage/death cases, then extend the shared golden test. Hazard-aware routing and
   H1b's legacy Trade expectation remain their existing roadmap items.

5. **Rerun the same protocol after behavior changes.** Use fresh confirmation seeds
   if any decision is informed by this report. Keep opening/contact distributions
   separate from the loss: the 200-round Map1 audit still opens at 17.36 s on average,
   whereas the eligible demo sample opens at 40.49 s. Map/tactical tempo, armor and
   the future economy/IGL layers remain confounders. Matching five-second trades
   alone does not close that gap: Map1's median traded-death delay is 0.400 s versus
   1.516 s in the eligible demos, despite its similar five-second traded-death rate.

The zero-score ablation retains decision candidates and noise and occasionally
still throws a flash. `utility.csv` counts overlapping exposures, not flash assists
or effective blind uptime. These limits apply to every conclusion above.
