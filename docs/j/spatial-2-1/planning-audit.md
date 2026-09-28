# Spatial implementation planning audit

Read-only inspection of THROUGH-J-COMPLETION §2.1, revaluatingPathfindingFacing, TacticalAi, Pathfinder, KnowledgeBasedFacing, GeometryFacingPlanner and existing test anchors.

## Concrete seams and risks

- TacticalAi.advanceOneTick (596) reviews actions every COMMIT_TICKS=30 or strong trigger, then executes and advances movement in stable player order. Preserve this cadence for initial integration; separate spatial commitment from action noise. Merely recomputing the same route every forced action review loses route commitment.
- All Push/Hold/Rotate/Fallback/Trade share moveToZoneAndStop (1227). Its early return upon zone membership is precisely why edge cells are treated as completion. Replace this with selected-cell completion. Peek (1150/1162), planting staging/site pursuit (1170), defuse (1197) and pickup (1212) also route; defuse/pickup bypass pathTo entirely. Audit all seven entry patterns.
- nearestCellInZone (1255) and pickRepositionCell (1273) currently sort cells by Euclidean distance and then call A* until reachable. Full free-cell failure can be expensive. A connected-component atlas eliminates this reachability search. Current reservations are soft and must stay so: disconnected free islands cannot hide reachable occupied cells (existing test ~358).
- Reposition is already included as a single candidate selected before Gaussian action scoring. Keep one Reposition candidate and score its spatial alternatives deterministically; adding spatial candidates to action list changes Gaussian extreme-value selection and RNG consumption.
- destinations map currently removes completed destinations and therefore is movement state, not persistent position intent. Introduce durable destination/route commitment separately; stale destination invalidation must cover action/zone changes, bomb events, reached cells, death and route exhaustion.
- Dedicated plant/defuse/pickup targets and immobilization locks are real constraints, not preferences. A CT retake hold scorer alone can indefinitely avoid defuse unless deadline/phase progression is explicit. Use actual bomb position/time when public and preserve startDefuse eligibility.
- Pathfinder already has deterministic 8-neighbor no-corner-cutting A*, octile heuristic, fixed expansion order and f/y/x ties. Existing hazard overload is NOT used by TacticalAi movement. Its interface accepts arbitrary extraCost values without checking negativity/NaN; any new policy must supply bounded finite nonnegative terms. Time/risk costs can extend this seam, with direct-path fallback for infeasible deadlines.
- KnowledgeBasedFacing advances wrapped movement first, snapshots all previous facings, computes desired headings, then applies unchanged 360 degrees/second cap. Preserve this order and visible combat-target override.
- GeometryFacingPlanner caches per-observer-cell geometric candidates and per-zone distance fields inside each per-round planner. It clears target/dwell/history whenever observer cell changes (~87); this defeats attention continuity during movement. Replace target identity with stable atlas anchor/approach identity while validating continued usefulness.
- Facing accepts only coarse attentionZone today, projects it onto ONE shortest distance-field direction, and has no actual committed route preview. RoundDriver needs a small immutable optional spatial intent/route-preview accessor forwarded through decorators.
- Facing currently receives ALL simulator.liveBlockers and activeHazards; score discounts smoked/burning angles regardless of whether player observed them. This is the explicit unseen-hazard information leak to close. Keep live blockers for authoritative cone/LOS observation and target detection; use an observer-scoped known-hazard snapshot solely for preference. Do not equate smoke preventing LOS with observer knowing which unseen remote angle is smoked.
- Existing atlas-adjacent code: MapAnalyzer, TravelTimeComputer/Field, SiteEntryComputer, ApproachLaneComputer. Existing SiteEntry.holdPosition is valid integration input but insufficient as a complete scorer or retake transition. Dense contact research files are unstamped and should remain excluded from runtime for this scope.

## Safe slices

1. Baseline tooling/contracts + fixed seed cohort, source/map hashes, full-match CPU/wall/heap, trace snapshots and predeclared budget; no AI changes.
2. Versioned exhaustive immutable atlas and exact reconstruction/content validation, stable row-major cell IDs, components, bounded directional facts, objective fields and approach indices. Offline generation and overlay can proceed alongside scorer design once schema is fixed. Avoid full visibility matrix initially.
3. Pure position query/scorer + offline exhaustive comparator; integrate Hold/Reposition first, preserving RNG/cadence. Diagnostics are immutable query snapshots and cannot trigger decision recomputation.
4. Shared route policy/intent on every movement entry; direct-versus-risk deadline tests; then broader actions, retake progress, post-plant and map control.
5. Facing shares atlas anchors and route preview, adds observer-limited hazards, preserves snapshot/turn/perception timing and tests multiple plausible routes for coarse beliefs.
6. Controlled and active-map evidence, warm performance/cohort comparisons, replay/debug/cache/parallel equivalence. Keep human sign-off and population calibration separate and unchecked.

## Existing verification anchors

TacticalAiTest covers objective behavior, action commitment, occupied/disconnected fallback (~358), hidden enemy utility invariance (~598). TacticalAiGameplanCallMutationTest and TacticalAiUtilityObjectiveIsolationTest protect team-call ownership. PathfinderTest/PathfinderNeighborsTest protect route correctness and corner rules. MapAnalyzerTest protects prior analysis. KnowledgeBasedFacingTest protects hidden enemy coordinate invariance (~171), smoke geometry (~225), hazards and turn behavior; add unseen-hazard invariance rather than treating current smoke-discount tests as sufficient. DeterminismTest plus batch replay/serial-parallel suites cover current-version identity.

Major acceptance caveat: §2.1 is six substantive work packages with behavioral evidence, not simply an atlas feature. Do not mark cells checked based only on compiled helper APIs or isolated arithmetic tests; movement call-site wiring, useful retake transitions, active-map traces, measured full-match costs and observer-information invariance are required.
