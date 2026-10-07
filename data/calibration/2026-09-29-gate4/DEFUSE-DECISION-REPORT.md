# Isolated defuse-decision diagnostic — 2026-10-07

Diagnostic only; Gate 4 remains open. The observer is retained on the isolated `gate4/defuse-decision-observer` branch and has not been integrated into the production producer. The shared running style and attribute captures remain unchanged.

## Verification and scope

Replayed the same first 20 historical C1 training baseline BO1s on each of Map4 and Map6. All 40 event, statistics, and replay hashes matched the frozen original signatures exactly. All retained sidecar SHA-256 digests were checked again before archiving. Full project tests passed; engine Javadoc and batch distribution build passed. Six observer fixtures include same-tick interaction/death retention.

The observer caches existing deadline calculations without extra RNG consumption or route searches. Ordinary Defuse choices have unknown deadline flags. Actual interaction starts are cached immediately after action execution, including starts followed by death in the same tick. First interaction only is retained per player per round.

## Selected failed-retake diagnosis

The selection is inherited from RETAKE-APPROACH-REPORT.md: explosions with at least two CTs alive at plant and no living CT subsequently within six bomb cells. These are outcome-conditioned historical-prefix diagnostics, not population estimates or causal comparisons.

| Measurement | Map4 | Map6 |
|---|---:|---:|
| Selected rounds | 59 | 77 |
| CTs alive at plant | 190 | 238 |
| CTs choosing Defuse | 83 | 127 |
| Those subsequently dying | 82 | 126 |
| Feasible review but no Defuse choice | 107 | 111 |
| First Defuse choice from urgent override | 77 | 120 |
| First Defuse choice from ordinary action | 6 | 7 |
| Actual defuse interaction starts | 0 | 0 |

Every selected CT had an action review. Feasibility means the existing time calculation permits completion; it does not establish route safety or survival. These traces distinguish death without post-plant Defuse selection from death after selection (including same-tick death). They do not establish that the urgency threshold or route selection causes the failures.

Map4 has one additional Defuse choice compared with the earlier living-player snapshots: seed 4205103003, context round index 10, player 7 chose Defuse at review tick 4172 and died in that same simulation tick. The post-tick living snapshot therefore missed the choice. This explains the count revision from 82 to 83 without changing the original replay.

## Retained evidence

`defuse-decision/BASELINE-20.json.txt` retains the joined diagnostic rows and counts. `VERIFICATION.json.txt` records all 40 signatures and sidecar hashes; `RUNTIME-MANIFEST.json.txt` pins the diagnostic runtime. `OBSERVER.patch` retains the isolated source and capture runner. Raw sidecars remain under `.worktrees/gate4-defuse-observer/generated/defuse-observer/cohort/`.

No calibration candidate or Gate 4 signoff follows from this selected sample. A subsequent candidate would need a predeclared comparison on an independent cohort with replay identity and survival/interaction outcomes checked together.

## Combat check and disposition — 2026-10-07

Exact baseline Kill events were joined by seed, victim and death tick to the retained selected CT rows. All 189 Map4 and 237 Map6 deaths are firearm kills (pistol, rifle or SMG). This includes all 82 Map4 and 126 Map6 deaths after Defuse selection: 208/208 firearm kills. No selected living CT reached the six-cell bomb area and no actual defuse interaction began. The retained category counts are in `defuse-decision/DEATH-CHECK.json.txt`.

**Flag: retake attrition; defer behavior changes per user direction.** These selected cases are consistent with defenders being killed before reaching the bomb, rather than failing a defuse interaction. A previous Defuse choice does not prove continuous pursuit or reciprocal firing at death. The 107/111 CTs without a Defuse choice also died, so this finding must not be generalized to every CT having committed to a retake. Route safety and deadline timing remain unproven causes.

The recommended disposition is to leave combat, routes and urgency thresholds unchanged. If this becomes a priority later, first compare full post-plant survival, approach and interaction outcomes on an independent cohort; only investigate coordinated support/cover or earlier objective commitment if that comparison identifies a specific failure. Raising the urgency margin now has no demonstrated benefit and could increase exposure.

This is a deferred flagged weakness, not a fix or Gate 4 signoff. Current captures continue with the frozen producer.
