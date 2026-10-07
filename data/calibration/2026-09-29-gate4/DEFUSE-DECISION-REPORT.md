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
