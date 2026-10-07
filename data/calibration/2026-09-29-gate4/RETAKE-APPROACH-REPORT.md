# Retake approach and defuse-pursuit diagnosis — 2026-10-07

This read-only diagnostic extends the [previous route-to-death reading](ROUTE-CONTACT-TRACE-20.md) on exactly its first 20 complete C1-training baseline matches on each of Map4 and Map6. It independently reverifies raw events and every frozen spatial sidecar digest. It consumes no partial current attribute or style results and changes no engine, map, atlas, policy or frozen runner.

## What the existing traces show

| Baseline map | Selected no-six explosions | CTs alive at plant | CTs observed in Defuse action | Those pursuers subsequently killed | Rounds with a Defuse action |
| --- | ---: | ---: | ---: | ---: | ---: |
| map4 | 59 | 190 | 82 | 81 | 32 |
| map6 | 77 | 238 | 127 | 126 | 47 |

`Defuse` is the observed tactical action. It includes pursuing the exact planted cell before `round.startDefuse()` succeeds. These defenders therefore did enter a bomb-directed pursuit; the label does not establish that a defuse interaction started or that the route was good. All living samples in these selected rounds remain beyond six bomb cells. The remaining defenders were never observed in Defuse in the captured living post-plant snapshots. An action selected and followed by death within one tick may be missed.

In all planted rounds of this fixed prefix, rather than only the no-six subset:

| Map | Planted rounds | CTs alive at plant | Defuse pursuers | Pursuers subsequently killed |
| --- | ---: | ---: | ---: | ---: |
| map4 | 172 | 567 | 276 | 156 |
| map6 | 180 | 563 | 342 | 224 |

The no-six subset is selected using terminal outcomes and living-distance history. Its pursuit/death counts are descriptive; do not estimate an action effect, survival advantage, or comparative map/policy effect from them. This is a historical 20-match prefix, not the full 500-match baseline population or a newly pre-outcome confirmatory cohort. Player/round rows are dependent within complete matches. Last actions are last observed living samples and can precede death by an observer tick; they do not establish the action at death. First-Defuse delays are first observed action samples, not exact commitment or interaction-start times. A pursuit can begin, be interrupted, and resume; the count records whether it was observed at least once.

## Decision-level gap

The existing spatial export contains action, position, destination and route summary fields. It omits the deadline-check trace: fuse remaining, estimated direct travel, expected defuse duration and override reason. Consequently it cannot distinguish a deliberately infeasible late retake, a feasible but unchosen defuse, or a feasible pursuit defeated by contact.

Source inspection narrows the next observer contract:

- `applyObjectiveDeadline()` returns immediately when ordinary scoring already selected Defuse. Such a selection has no override trace and must not be classified as an absent deadline opportunity.
- Otherwise, the override examines a legal Defuse candidate and computes direct-route travel plus expected defuse ticks plus one start tick. Feasible means that total fits inside the remaining fuse. Urgent additionally compares the remaining fuse with that need plus the review window and safety margin.
- A route-budget refusal is a distinct lower-bound estimate; it must not be treated as a measured direct route or unconditional feasibility.
- `SpatialSnapshot.Review` contains an override string, but it is cached by spatial destination reviews. `pursueDefuse()` uses its own planted-cell pursuit. A retained spatial review may predate the active Defuse action, so its string/timestamp must not be treated as a complete current action-review record.

## Next measurement before choosing a candidate

Record each actual post-plant action-review tick, player/actual side, legality, ordinary and chosen action, current fuse, own expected defuse ticks/kit, route query status and time-only travel estimate, feasibility, urgency and override category. Keep direct estimates separate from risk-aware adopted routes, budget refusal, stale cached values and no-route. Join subsequent bomb approach, first actual defuse interaction, interruptions, deaths and round completion using exact round/player/tick identity.

The observer must read cached decisions without rescoring, RNG consumption or new route queries, and pass complete same-seed event/statistics/replay identity checks before use. If the necessary decision facts require a new protected-AI diagnostic seam, obtain explicit folder authorization before implementation. No coefficient or candidate is proposed from this probe; changing the ten-tick safety margin now would skip the missing mechanism evidence.

## Retained evidence

- [Exact rows and source/input fingerprints](retake-approach/BASELINE-20.json.txt), SHA-256 `26d2dc46eb2a4d3890ae91cb1300b5fdc66b3246e0bfc0ec4c2c02c3ccac888e`.
- [Archived throwaway probe source](../../../docs/j/gate4-retake/retake-approach-probe.py.txt), SHA-256 `e8ab7492c84ff5ac298ef39e4542096ff0c28322b2f1f3d49eb23e4188aa1cef`. It is a diagnostic artifact, not a production capture runner.
- All 40 input series independently reverified; canonical event hashes and frozen sidecar digests are retained per seed.
- Original C1 rejection and Gate 4 acceptance status remain unchanged.

Independent read-only review reproduced the selected totals and checked Defuse pursuit semantics. All selected outcomes and exact per-player death ticks also reconcile to the earlier retained route-contact artifact.
