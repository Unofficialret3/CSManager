# Independent spatial plan/spec review

Reviewed 2026-09-27: spatial implementation plan, design spec and binding THROUGH-J-COMPLETION §2.1; spot-checked TacticalAi movement/review execution, Pathfinder and GeometryFacingPlanner. Read-only review; no production files changed.

Verdict: Architecture and six-slice order substantially match §2.1 A–F. Baseline-only Task 1 can proceed. Resolve the following contract/measurement ambiguities before implementing dependent behavior; the present documents are a sound outline, but not yet an unambiguous implementation specification. No evidence yet establishes affordability or behavioral acceptance.

## P1 — Predeclare a reproducible budget protocol before capturing the baseline

The spec declares a useful 1.35× CPU/wall-per-tick median limit but does not specify warm-up count, measured repetitions, whether medians are per fixture or pooled, allowed variability/retry rules, JVM settings, worker count/output retention, or how peak RSS and retained atlas heap are measured. A pooled median can conceal an expensive map or BO3. Task 1 can currently capture numbers that cannot determine the final pass/fail verdict consistently.

Action: Freeze fixture IDs/seeds/rosters/tactics and environment metadata plus a short measurement protocol before running it. Define CPU as process/thread CPU, identify RSS instrumentation, define atlas-memory accounting (in-memory retained representation, not JSON size), and state the aggregation rule. Preserve per-fixture costs and failures. Explicitly schedule the same reduced performance check after each slice: §2.1 F requires slice costs, whereas Task 6 currently provides the only explicit post-change performance run. The larger manager/sustained/OT campaign remains gate 5; do not silently pull its acceptance into gate 2.

## P1 — Define the objective transition's owner and its relationship to action RNG

The spec says spatial evaluation realizes an already selected action and leaves action selection/noise intact, but also requires a retake approach to yield to entry/defuse before a deadline. TacticalAi's action-review loop (around lines 616–617) owns choosing actions, while pursueDefuse (around 1197) owns the exact bomb destination/startDefuse interaction. Moving a Hold destination toward the bomb alone does not guarantee a Defuse action gets selected. Triggering new action reviews to solve this changes Gaussian draw timing and broader behavior.

Action: Specify which layer transitions retake approach → entry → exact defuse, how received staging goals interact, and whether urgency is spatial-only or an explicit existing-action-selection change. Require an integrated controlled test that begins in the retake Hold/approach action, reaches the planted cell and completes defuse within a feasible deadline, while recording action-review/RNG behavior. Include elapsed interaction time and remaining movement from the actual continuous mover position; a cell-distance estimate alone can understate arrival time.

## P1 — Define an aggregate work bound, including fallback and urgent reviews

The 32-position/four-detailed-route limits apply only to an ordinary review. Tasks 3 and 4 each can plausibly spend four queries, then fallback, while new calls/strong evidence/urgency can bypass cadence. No numeric fallback bound or coalescing rule is specified. Existing TacticalAi.nearestCellInZone/reachableCellByDistance can call A* for each candidate, and pursuePlant/pursueDefuse/pursuePickup retry when stopped; retaining those paths can defeat the intended bound. Pathfinder allocates map-sized arrays for each call.

Action: Define one per-player spatial-review accounting unit shared by destination and route policy, state whether direct versus risk-aware paths each consume a query, bound fallback explicitly, and coalesce repeated identical invalidations. Use atlas components/indexes to obtain a deterministic reachable fallback without A* per candidate. Define handling when a route cannot be computed inside the budget. Add counters/assertions on controlled unreachable, full-reservation and repeated-urgent-update fixtures.

## P2 — Specify the observation adapter before route/facing implementation

The prohibition on unseen hazards is correct, but 'permitted observations' does not define which smoke/fire facts become known, their expiry, blindness behavior, or whether own/team-thrown utility is known before it becomes visible. GeometryFacingPlanner currently receives live blockers/active hazards and uses them directly for smoke/fire preference discounts (around lines 123–127), while those same blockers are also needed for truthful observation credit.

Action: Introduce an explicit preference-knowledge snapshot/adapter contract shared by routing and facing; separate authoritative physical blockers from remembered/observed preference inputs. Pin visibility/timestamp/expiry rules and test paired worlds with equal knowledge, including partial visibility and later expiration. Avoid fixing the leak by filtering blockers used by actual detection.

## P2 — State what shortlist quality and directional feature validation count as passing

Tasks 2 and 3 require comparing bounded discovery with exact/exhaustive results, but declare neither score regret/recall criterion nor fixtures where the relevant useful alternative must be found. An implementation could produce consistently poor shortlists and still satisfy 'compare'. Similarly, bounded directional approaches are specified without a chosen sampling/identity rule, leaving attention persistence dependent on an arbitrary representation.

Action: Before Task 2/3 implementation, define stable approach IDs, the exact-LOS validation boundary, and controlled discovery acceptance: reachable fallback always found when present; named cover/support/escape/objective alternatives represented and selected as expected; report score regret for active-map samples and retain misses. Any numerical threshold should be declared before observing the implementation's results, not invented after seeing favorable outcomes.

## Positive checks

- Frozen geometry, single RNG, information separation, replay provenance and immutable reusable atlas are explicit.
- Coverage includes unzoned/disconnected/sight-blocking walkable cells and soft reservations.
- Dedicated objective locks and auditing every movement entry point are expressly required.
- Preserved failures and gate 4–6 exclusions prevent overstating implementation readiness as human/calibration acceptance.
- No all-pairs storage or runtime ML is needed; the outlined design is feasible in principle, subject to measured cost and a concrete bounded query implementation.


## Scoped clarification re-review — 2026-09-27

Scope: read only the new `Review clarifications before implementation` section of the design spec, against the five findings above. No implementation or benchmark evidence reviewed.

Verdict: four findings are addressed at specification level. The measurement protocol now fixes fixtures, repetition, environment, per-fixture thresholds and per-slice checks; the shared four-query bound includes fallback and invalidation coalescing; hazard knowledge has an explicit observation boundary; shortlist quality and stable anchor identity have declared acceptance rules. These are requirements to verify, not evidence of success. Task 1 baseline work may continue.

One remaining P1 detail in retake ownership should be resolved before Task 3: the new deterministic “objective-priority score term” does not say whether it guarantees that urgent feasible Defuse wins. If it is merely a finite additive bonus applied before or alongside the existing Gaussian noise, an urgent feasible defuse can still lose to Hold repeatedly and miss the deadline. State that urgent feasible Defuse receives explicit deterministic priority at the existing review (after preserving the ordinary RNG draws), or define the intended weaker behavior and retain deadline failures as unmet acceptance. Also specify that any received staging goal cannot veto this declared urgent-objective transition. No extra review or draw is needed to settle this.

Editorial reconciliation: the new four-A*-TOTAL rule should supersede the earlier “four finalists plus a bounded fallback” wording in the plan/spec. Updating those original sentences will prevent a builder from following the obsolete larger bound; this is a consistency cleanup, not a new design finding.


## Final scoped documentation verdict — 2026-09-27

Verified only the remaining urgent-Defuse P1 and four-query wording. Both are resolved: the specification guarantees urgent feasible Defuse priority after normal candidate scoring/RNG consumption, prevents staging-goal vetoes and preserves physical legality/interaction locks. The plan global constraint and original spec query limit now both state four total queries including fallback.

All five findings from this plan review are addressed at specification level. No remaining blocker from this scoped review; proceed with the reviewed implementation sequence. This verdict does not establish implementation correctness, measured budget compliance or behavioral acceptance. No tests, JVM processes or heavy computation were run for this documentation check.
