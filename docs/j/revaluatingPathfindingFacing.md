# Re-evaluating pathfinding, positioning and facing

Assessment date: 2026-09-27. This is the supporting design evaluation under documentation flag `revaluatingPathfindingFacing`. Following the owner's request, the required spatial work has been adopted into [the completion checklist](THROUGH-J-COMPLETION.md) and [the roadmap](../../roadmap.md); those documents own scope, ordering and acceptance. Optional learning/LOD proposals here remain future work. No engine behavior was changed by these documentation updates.

## Recommendation

**Yes: build an exhaustive static description of every walkable cell, then use it to score a bounded set of tactical positions, routes and attention targets at runtime.** This fits the simulator and its manager-game direction. I would address this before the large post-J behavioral acceptance campaign, because positioning and facing change the distributions that campaign is supposed to validate.

**Do not build a table containing the best action or look direction for every cell in every game situation.** A cell has geometric properties; its tactical value depends on the objective, information, equipment, teammates, timing and the route needed to reach it. More offline computation does not remove that distinction.

The proposed framework is largely already the project's architecture. The valuable change is a substantial improvement to its **spatial decision layer**, rather than a replacement of the team AI, belief system or action-scoring framework. A better pathfinder alone will not repair poor destination selection.

My confidence is high that the static data is affordable on the current maps. Runtime affordability is plausible with bounded queries, but full-match throughput on this MacBook has not been measured in this assessment. I would not promise a manager-week latency from the existing evidence.

## Where the project actually stands

At the time of the initial assessment, [`THROUGH-J-COMPLETION.md`](THROUGH-J-COMPLETION.md) recorded gate 2 as closed on September 27, with poor CT retake positioning explicitly accepted pending this consideration. The subsequent owner-directed scope update **reopens gate 2 for spatial AI**, retaining the original library's completed evidence. Gates 3–6 remain open; consult the checklist for current status and required work.

The closure document identifies a concrete disconnect: `SiteEntry.holdPosition()` exists, but the retake template vocabulary cannot reference it. That is a useful first diagnostic case, although wiring that one field would not solve general movement and facing.

The following findings come from the checked-out source, not just design intentions:

| Proposed element | Existing implementation | Meaning for this proposal |
| --- | --- | --- |
| Tactical map knowledge | `MapAnalyzer`: travel fields, site entries, approach geometry, control point, rotation path and contact points | Extend existing analysis; do not create a competing map model. |
| Dynamic information | Per-player beliefs, perception/comms, bomb and utility state | Preserve information boundaries. The AI must not receive the complete hidden match state. |
| Team strategy | IGL, phase execution and map-instantiated tactical templates | Keep these as the owner of team objectives. |
| Scored individual actions | `TacticalAi`, considerations, role rules, disposition bias, decision noise and commitment | Already present. The missing choice is often *which position realizes the action*. |
| Movement | Deterministic eight-neighbor A*, corner-cutting prevention, `Mover` | Keep geometric correctness; extend destination and route policy above it. |
| Facing | `KnowledgeBasedFacing` and `GeometryFacingPlanner` | Already geometry/belief driven; improve context and candidate quality rather than returning to movement-facing. |
| Offline research | Dense sampled contact field | Useful raw geometry; not a learned policy or an exhaustive cell evaluation. |

### The current spatial limitations are real

`TacticalAi.nearestCellInZone()` sorts cells by geometric distance and uses A* to check reachability. This is **not even a comparison of shortest route lengths across all destinations**. `moveToZoneAndStop()` considers being anywhere inside the desired zone sufficient. `pickRepositionCell()` instead prefers a faraway reachable cell in the current zone, subject to teammate occupancy/reservations. Neither selection scores whether the position supports a crossfire, an escape, a trade or a bomb defense.

The ordinary `pathTo()` call uses the hazard-free `Pathfinder.findPath` overload. The pathfinder has an additive `PathHazard` overload, but its existence does not mean ordinary tactical movement currently uses hazard-aware routing. That distinction should be checked at every movement entry point during an implementation.

`GeometryFacingPlanner` has a local 18-cell horizon and at most one candidate in each of 24 angular bins. It scores geometry, beliefs, coarse zone intent, recent observation, teammate coverage, turn cost, smoke and fire. It uses a 12-tick minimum dwell and a switch margin. Its geometry and reverse-distance caches belong to a round, so static work can recur in subsequent rounds.

This is considerably more capable than “look where walking,” but it has relevant limits:

- Coarse zone intent does not describe the actual route, upcoming corner or desired defensive position.
- A single candidate per angular bin can discard distinct near/far approaches.
- Zone evidence is projected through a shortest-distance descent; multiple plausible enemy approaches are not explicitly represented as uncertainty over routes.
- On observer-cell changes the selected target and observation memory are reset. Persistent approach identities would better support attention while moving.
- Global live smoke/fire lists reach the planner. Actual visibility must use real blockers, but using an unseen hazard to change tactical preferences can reveal hidden state. Existing hazard wiring is not proof that this information boundary is satisfied.

These are better targets than adding arbitrary path variation.

## What “evaluate every walkable cell” should mean

Give every walkable cell a stable ID and a static feature record. Include unzoned cells, disconnected components and cells with unusual walkable/sight-blocking combinations; mark limitations rather than silently excluding them.

I recommend three distinct kinds of data:

| Data | Examples | Ownership |
| --- | --- | --- |
| Geometric facts | Connectivity, clearance, visible samples, occlusion boundaries, directional exposure, escape connectivity, distances to objectives | Immutable map artifact, computed offline |
| Behavioral priors | Likely approach use by side/phase, likely contact corridors, weapon/role position preferences | Optional versioned data learned offline, with support/confidence |
| Current evaluation | Belief-weighted danger, known smoke, teammate coverage, bomb deadline, received role/call | Per-player runtime state |

**Cover is directional and relational.** A wall nearby does not make a cell good cover against every approach. Store which approaches can expose the cell, which can be watched, and what nearby movement breaks sight. Do not introduce an automatic damage reduction merely because a new spatial score says “covered.” The existing map `cover` flag is not a substitute for these derived relationships.

Similarly:

- Visibility is an opportunity, not proof that an enemy is there.
- High exposure is dangerous for an anchor but can be useful for gathering information.
- A chokepoint should reflect constrained connectivity/approaches, not only a narrow local corridor.
- Rotation value depends on the relevant destinations and safe alternatives.
- Role suitability should derive from useful geometry and the role's task, not be one permanent winner label per cell.
- Bomb relevance must eventually account for the actual plant cell, access and remaining time, not just membership in `A_SITE` or `B_SITE`.

Use cells for precise destinations and movement, and a smaller set of derived approaches/regions for tactical reasoning. These representations complement each other. A region graph may eventually help route alternatives, but a complete map decomposition is not required for the first position-scoring slice.

## How I would connect the layers

```text
Received team call + assigned role + permitted player information
    → existing action candidates and scoring
    → bounded candidate positions for the chosen/shortlisted actions
    → position value AND route feasibility/cost
    → committed destination and route intent
    → deterministic path execution
    → attention selection using that intent and current observations
    → existing turn limit, perception and combat
```

Position and route evaluation cannot be completely independent. A strong holding cell reached only by crossing an exposed lane may be worse than a slightly weaker cell reached safely. Reject unreachable and deadline-infeasible choices, estimate route cost cheaply, then run detailed route queries for a shortlist. Avoid A* for every cell for every player at every review.

An illustrative position score is:

```text
objective usefulness + useful sightlines + support/trade opportunity
+ escape options + role fit
- belief-weighted exposure - travel cost - redundant coverage
- known hazard cost - switching cost
```

These are proposed terms, not calibrated weights. Normalize/cap them and log their contributions. “Safest” must not dominate “can still defuse before detonation.” Some constraints, such as reachability and action legality, belong outside the score.

A retake example makes the distinction concrete: first select a covered approach position that can support the intended entry; after contact, utility release or a deadline trigger, advance to a position that enables the defuse. Remaining safely outside forever is not successful retake positioning. Post-plant T movement similarly needs bomb-defense intent and a reason to reposition; more cells alone will not create it.

For routing, preserve A* and supply a declared route objective: travel time plus nonnegative costs for believed exposure, observed hazards and possibly teammate congestion. Directional crossing costs may require an edge-cost interface beyond today's destination-cell hazard cost. Keep the heuristic a valid lower bound; do not add negative “cover rewards” to edges.

When topology permits, shortlist a few meaningfully different corridors or waypoints. Choose between them based on intent, timing and information, then commit. Random A* tie-breaking mainly creates grid wiggle; it does not create an intelligent flank. Do not force diversity where only one sensible route exists, and do not replan on every small score fluctuation.

## Facing: learn opportunities, evaluate attention

**There is no universally smartest direction in a cell.** There can be several geometrically meaningful approaches and a situation-dependent ranking.

Precompute approach anchors, visible spans, occlusion boundaries and useful range information for every cell. At runtime combine these with:

- fresh/decayed enemy evidence and plausible arrival routes;
- actual movement intent and the next corner;
- objective and received role/call;
- teammate coverage from a common pre-turn snapshot;
- what the player has actually observed, including known smoke;
- current facing, turn cost and commitment.

Keep exact tracking of an observable combat target as the immediate priority. Preserve the current physical turn cap initially. Do not add a second reaction-delay or GameSense combat bonus through facing. Improvements should arise because the player watches a useful angle earlier.

For a zone-level report, divide evidence among plausible approaches instead of making the shortest route certain. An opening's score is not multiplied simply because it contains many samples. When routes or situations are unfamiliar, fall back to geometric opportunities and coarse beliefs rather than confidently using a poorly supported learned favorite.

Evaluate a position partly by the useful angles available there; after choosing it, let attention select among those angles as evidence changes. Avoid exhaustive joint optimization over every cell × angle × path × teammate assignment.

The dense contact field cannot answer “where should I look now?” directly. It samples only coordinates divisible by three in both axes, then records visible pairs using `floor(max(tArrival, ctArrival))`. The arrival fields originate at all spawn-zone cells. These are idealized static timing opportunities, **not observed contact probabilities**, actual assigned-player arrival times or mid-round occupancy estimates. Narrow unsampled features can be missed. The files are also currently unstamped research artifacts; production use requires geometry/version validation.

## What fits the roadmap, and what needs an explicit revision

This direction supports [roadmap](../../roadmap.md) §§1.5–1.10: grid maps, belief-driven intelligence, mechanistic attributes, map knowledge and one deterministic engine. It also develops the extension points in [FACING-prework.md](../archive/FACING-prework.md).

There are four changes I would **not** import from the generic framework unchanged:

1. **Weighted randomness:** the current project deliberately chose additive Gaussian score noise over softmax (September 9 F3 entry in [DECISIONS.md](../../DECISIONS.md)). Both can yield imperfect choices. Keep the existing mechanism initially; changing it while also changing spatial evaluation makes attribution difficult. More noisy candidates also create more opportunities for extreme noise, so candidate-count changes require review.
2. **Attributes:** aggression belongs to disposition, confidence to existing form/pressure concepts, and career personality stays outside the match engine. Do not add teamwork/risk-tolerance attributes without distinct mechanisms and evidence that existing disposition, communication, roles and discipline cannot express the intended behavior.
3. **Perfect map knowledge:** geometric topology may be available to everyone; learned tactical priors should respect the map-familiarity design. Low skill should produce imperfect evaluation, not broken navigation or permission to violate rules.
4. **Visibility matrices:** a static visibility cache can coexist with dynamic smoke if it is only a static geometric filter and live LOS remains authoritative. However, the current facing prework explicitly rejects a full all-pairs matrix for its initial scope. Adopting one requires updating that design decision; silently treating it as current approval would be wrong.

The engine can remain dependency-free. Offline analysis/training can live in tools; the engine consumes validated immutable data and small evaluators. Runtime model inference libraries are unnecessary for this proposal.

## Cost on the actual maps

I counted walkable cells directly from each current map's JSON legend and cell grid:

| Map | Grid dimensions | Walkable cells |
| --- | --- | ---: |
| Map1 | 125 × 81 | 3,602 |
| Map2 | 150 × 81 | 3,939 |
| Map3 | 120 × 75 | 3,403 |
| Map4 | 120 × 75 | 2,995 |
| Map5 | 125 × 75 | 3,245 |
| Map6 | 125 × 75 | 2,479 |
| Map7 | 125 × 75 | 2,316 |

These are small enough for exhaustive **static cell coverage**. Example packed-array sizes, excluding metadata, Java object overhead and serialization:

- 32 four-byte features per cell on Map2: about **0.48 MiB**.
- 24 directions × four four-byte features per cell on Map2: about **1.44 MiB**.
- A full directed static visibility bit matrix on Map2: about **1.85 MiB** (`N² / 8`). Across all seven current maps: approximately **8.47 MiB** before row padding/metadata.
- Full all-pairs four-byte distances on Map2: about **59.2 MiB**, before storing any actual paths. Prefer objective/landmark fields initially.

Thus even all-pairs static visibility is not inherently a memory disaster at today's scale. Its construction needs about 15.5 million ordered pair checks on the largest map, with ray traversal work per check. Measure that build time; do not equate pair count with seconds. A packed bit matrix is also very different from millions of JSON contact records or Java objects.

For a hypothetical 16,000-walkable-cell map, the same visibility matrix is about 30.5 MiB, and four-byte all-pairs distances about 977 MiB. Linear cell features scale much better. Store only the expensive relations that have demonstrated runtime value.

### Runtime and manager simulation

As an illustrative budget, ten alive players reviewing 32 position candidates twice per simulated second require **640 candidate evaluations per simulated second**. Across 24 rounds of 60 active seconds, that is about **921,600 evaluations per match**. This is a workload estimate, not a benchmark; deaths reduce it, longer rounds/OT increase it, and candidate cost matters greatly.

Scanning all 3,939 cells at that same cadence would require about **113 million evaluations per such match**, before routing, facing, combat or utility. Simple arithmetic scans might still be possible, but there is no reason to pay that cost when a spatial index can shortlist relevant options. Adding raycasts or path searches inside each evaluation is the dangerous version.

Precompute every cell; query only a bounded set near the relevant objective, current position or useful approaches. Preserve a deterministic fallback search when the shortlist is unreachable or tactically invalid. Test shortlist quality against an exhaustive reference evaluator offline so the optimization does not permanently hide useful cells.

The current action commitment interval is 30 ticks (three seconds) absent strong triggers. Moving to two spatial reviews per second is therefore **not automatically a speed optimization**. Separate slow team decisions, bounded position/route reviews and per-tick turning/movement/perception. Immediate events should invalidate stale plans without waiting for the next routine review.

The viewer can interpolate the same authoritative stream while background matches omit rendering. This does not make the underlying AI free. Also avoid retaining detailed visual/debug event histories for every concurrent background match when a streaming statistics consumer suffices. Share immutable map indexes across matches; keep beliefs, reservations and attention private to each match.

For a manager week, a useful first estimate is:

```text
latency ≈ number of matches × mean CPU-seconds per match
          / effective parallel workers
          + scheduling, loading, output and UI overhead
```

For example, 50 matches at 0.25 CPU-seconds each on six effective workers gives a 2.1-second ideal compute component; at 2 CPU-seconds each it is 16.7 seconds. **Neither rate is measured here.** Effective workers are not simply the advertised core count, and sustained laptop thermal behavior matters.

The roadmap's performance paragraph is an assumption-based estimate; historical round benchmarks are not full-match benchmarks. Benchmark current full BO1/BO3 units before promising acceptable manager performance. Block M already allows a statistically validated background LOD later. Do not introduce a second outcome formula now or assume LOD preserves individual replay identity.

## Offline learning: worthwhile later, not required for cell mapping

Most geometry needs computation, not training. Days of simulation can help estimate approach-use priors, conditional position values or scoring weights once the evaluator is understandable.

Do not assign each cell a permanent win rate from self-play. Popular cells receive more data; strong teams occupy different positions; equipment and starting advantage confound outcomes; an AI can learn to exploit its own blind spots. Unvisited cells are unknown, not bad. Training every complete situation is combinatorial even before continuous positions, uncertain information and utility timings are included.

Start with interpretable features and controlled situations. Later train bounded corrections or priors, retain support/uncertainty, and evaluate on held-out seeds, tactics and maps. Use varied opposing policies and an unchanged baseline. Revalidate learned data whenever movement, visibility, combat or tactical policy changes. Expensive offline work can make runtime cheap, but cannot guarantee that the learned policy generalizes.

## A practical implementation sequence

| Slice | Deliverable | What it establishes |
| --- | --- | --- |
| 1. Baseline and traces | Frozen source/content, representative poor retake/post-plant/route/facing examples, current full-match performance | Defines the problem and cost before changing behavior. |
| 2. Static cell atlas | Every walkable cell, directional geometric features, stable approaches, content/version checks; debug overlay | Shows the geometry is correct without AI changes. |
| 3. Position selection | Bounded candidate scorer integrated into Hold/retake and Reposition first; explicit destination commitment | Tests whether spatial choice fixes observed poor positions. |
| 4. Route policy | Route-cost evaluation, observed hazards, alternatives where useful, bounded replanning | Tests safe/fast/support routes without random wandering. |
| 5. Facing integration | Shared approach features, route preview, persistent attention identity, restricted dynamic inputs | Connects gaze to the actual intended maneuver. |
| 6. Broader behavior | Post-plant and other action integrations, support/crossfire coordination, then optional learned priors | Expands only after the basic mechanism is useful. |

This is several substantive work packages, not a one-file pathfinding change. The hardest work is defining tactical value and validating behavior, rather than calculating a few thousand cell records. I would avoid simultaneously replacing the noise model, combat timings and team planner.

Every artifact used by runtime needs a map-content hash, schema/analyzer version and any movement/LOS assumptions it depends on. Active maps currently use remapped pool identities while authored IDs read `untitled`; a map ID alone is not a safe cache key. Learned artifacts additionally need policy/training provenance. Replay must pin the artifact/rules identity or reliably reconstruct it. Reject stale data or use an explicit deterministic fallback; never silently use stale research output.

Keep one match RNG and stable enumeration/tie-breaking. Cache state, parallel worker scheduling, viewer pacing and debug overlays must not change choices. New candidate/noise consumption may legitimately change historical hashes; identical current-version inputs must still reproduce. Share immutable arrays, not mutable per-player decisions.

## What should count as success

Before a large campaign, require controlled examples of:

- two similar positions where cover direction, bomb access or escape makes one preferable;
- a shortest exposed route versus a longer useful route, plus an urgent deadline that reverses that choice;
- no feasible alternate route, disconnected cells and diagonal corners;
- approaching a corner, watching a flank while retreating, and meaningful post-plant repositioning;
- uncertainty over two enemy approaches without hidden-coordinate tracking;
- smoke blocking sight without an unseen smoke changing tactical preference;
- teammate coverage without all players choosing the same cell or abandoning the same angle together;
- sensible fallbacks when a learned prior or a static shortlist is unavailable.

Repeat information-invariance tests: same permitted observations and intent, different hidden enemy positions/unseen hazards, same tactical choices. Actual detection may of course differ when visibility changes; policy must not know before observation.

Measure path length/detour, deadline failures, exposed stopping time, useful bomb coverage, position/angle switching, stuck time, contact timing, opening victim visibility, trades and plant/defuse outcomes. Inspect traces as well as aggregates: a higher win rate alone can reward passive exploits or merely transfer an advantage between sides.

For performance, report cold artifact load/build separately from warm simulation, CPU time per complete match, throughput at bounded concurrency, peak memory/allocation and viewer tick responsiveness. Compare baseline and each slice on the same declared cohort, then use held-out confirmation. Preserve adverse outcomes. Cross-platform determinism remains required.

## Effect on J completion

I recommend making this an explicitly scoped spatial-AI follow-up **before gate 4's expensive behavioral calibration**, while independent gate-3 evidence work can continue. Keep the approved map geometry frozen. Changing policy does not undo the human map approval, but it does require fresh evidence for affected tactical behavior, replay hashes, performance and final sign-off.

Gate 2's accepted retake limitation should be updated only when replacement behavior has actually been reviewed. Gate 5 must run on the final policy/content/artifacts, and gate 6 must include human inspection of the resulting movement and gaze. Do not mark the gates complete simply because an atlas or scorer exists.

My preferred first behavioral change is **better tactical destinations using directional geometry**, with route feasibility included. Then improve routing and facing from the same spatial vocabulary. Exhaustive cell coverage is a sound foundation; exhaustive situational lookup and a wholesale AI rewrite are unnecessary for the problem the current code exhibits.

## Source anchors

- [Roadmap](../../roadmap.md): §§1.1, 1.5, 1.7–1.10; Blocks J and K–M.
- [Completion gates and accepted retake limitation](THROUGH-J-COMPLETION.md).
- [Decisions](../../DECISIONS.md): F3 noise, September 15 geometry-facing decision, September 26 dense-contact research decision.
- [Facing prework](../archive/FACING-prework.md): information boundary, attention stability and caching contracts.
- [TacticalAi](../../engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/TacticalAi.java): `advanceOneTick`, `moveToZoneAndStop`, `pathTo`, `nearestCellInZone`, `pickRepositionCell`.
- [Pathfinder](../../engine/src/main/java/io/github/unofficialret3/cssim/engine/map/Pathfinder.java).
- [GeometryFacingPlanner](../../engine/src/main/java/io/github/unofficialret3/cssim/engine/core/GeometryFacingPlanner.java) and [KnowledgeBasedFacing](../../engine/src/main/java/io/github/unofficialret3/cssim/engine/core/KnowledgeBasedFacing.java).
- [MapAnalyzer](../../engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/MapAnalyzer.java), [TravelTimeComputer](../../engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/TravelTimeComputer.java) and [DenseContactFieldComputer](../../engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/DenseContactFieldComputer.java).

Validation performed for this assessment: source/document inspection and map-cell counts. No new simulation benchmark, training run or behavior experiment was performed; all projected costs above are explicitly arithmetic estimates.
