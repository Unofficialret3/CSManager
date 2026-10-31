# Geometry-based facing — implementation plan

**Documentation location (2026-10-10):** Archived engine implementation/design document. Historical status below is retained; current manager work follows [roadmap2manager.md](../../roadmap2manager.md), and remaining A–J acceptance is tracked in [THROUGH-J-COMPLETION.md](../j/THROUGH-J-COMPLETION.md).

Status: implemented first production version on 2026-09-15 and retained as its design
and extension guide. This implements option 2: **no authored watch areas, fixed map-specific
angles, or tactic files containing look-at coordinates**. All spatial candidates are
derived from map geometry and the observer's position. Global algorithm parameters
such as review cadence are versioned policy, not hand-authored map content.

## 1. Recommendation and implementation order

Build a geometry-based attention selector behind the existing turn-rate-limited facing
mechanism. It chooses a useful region to watch; it does not move the player, fabricate
an enemy position, or bypass normal combat acquisition.

1. Make the perception/facing timing contract explicit and remove hidden-target tracking.
2. Implement a reference geometry query and procedural candidate generation.
3. Make stationary players hold useful directions without beliefs or authored hints.
4. Rank candidates using existing beliefs and add bounded attention memory.
5. Extend the same candidates to travel/peek/fallback intent.
6. Add conservative teammate coverage preferences from a shared tick snapshot.
7. Integrate H utility and IGL inputs when their actual contracts exist; validate each
   behavior change separately and optimize geometry only after profiling.

First deliverable: in an unannotated room with two openings, a stationary player holds
an opening, remains stable, and can react to credible evidence from the other side.
Moving a hidden enemy must not change that decision. Do not begin with coordinated
five-player clearing or a full probabilistic occupancy map.

## 2. Current code and the seams to preserve

- `KnowledgeBasedFacing` currently advances movement, then follows an active target's
  live position, else a recent belief's zone center, else the movement driver's facing.
  Belief selection uses a fixed five-second age limit rather than decayed confidence.
- `TacticalAi.updateFacing` retains its last movement direction when stationary. Keep
  this as a last fallback, not the normal Hold policy.
- `RoundSimulator.advanceCombat` checks contact visibility after facing has updated.
  Therefore last tick's active target ID is insufficient authorization to read its
  current hidden position while choosing this tick's facing.
- `SightCone` uses continuous bearings; `LineOfSight` uses cell geometry and its existing
  corner-cutting/endpoint rules. Keep detection consistent with those rules.
- `GridMap.zoneNeighbors` is adjacency of zone labels; it does not test walkability.
  Zone centroids can be outside an irregular/disconnected zone. Neither is an entrance
  or valid watch target by itself.
- Static geometry is immutable. `SightBlocker` already admits dynamic occlusion, but
  does not expose an invalidation version or observation provenance. Do not assume those
  APIs exist when describing a cache or a smoke-aware policy.
- Confirmed deaths now invalidate positional beliefs. Facing consumes that knowledge,
  including the absence of any possible living enemy, rather than recreating old targets.

Relevant code: [facing](../../engine/src/main/java/io/github/unofficialret3/cssim/engine/core/KnowledgeBasedFacing.java),
[grid](../../engine/src/main/java/io/github/unofficialret3/cssim/engine/map/GridMap.java),
[LOS](../../engine/src/main/java/io/github/unofficialret3/cssim/engine/map/LineOfSight.java),
[round scheduler](../../engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundSimulator.java).
The [roadmap](../../roadmap.md) and [decisions](../../DECISIONS.md) remain authoritative for B7/F1,
perception, turn timing, map knowledge, and later H/I behavior.

## 3. Architecture: separate geometry, knowledge, choice and turning

| Responsibility | Inputs | Output / ownership |
|---|---|---|
| Static geometry index | Immutable cells, walkability, sight blocking, movement connectivity | Immutable spatial data shared by independent matches |
| Candidate builder | Observer position/cell, static geometry, own intent | Bounded list of derived observation regions; no enemies |
| Observation view | Previous facing, actual perception results, existing beliefs, public deaths | Immutable permitted information; no unrestricted enemy Player references |
| Attention policy | Candidates, observation view, own action, previous attention state | Desired direction plus structured reason |
| Turn controller | Current angle, desired angle, existing turn cap | Next physical facing |
| Optional diagnostics | Read-only choice details | Viewer overlay and batch measures |

Keep `KnowledgeBasedFacing` as the integration boundary initially. Extract geometry and
selection into focused helpers; do not create a new framework of interchangeable plugins.
Place reusable geometry in `engine.map`, choice policy in `engine.ai` or an explicit
attention subpackage, and observational facts in perception/core as appropriate. Engine
retains zero external dependencies. No map schema or map editor changes are required.

## 4. Generate candidates from real geometry

### 4.1 Baseline algorithm: visible-to-hidden boundaries

Define a geometric visibility region for an observer cell using existing static LOS.
This query ignores facing only to reason about the *known map*, not to perceive enemies.
For each visible, walkable cell, examine legal movement-neighbor edges to cells outside
that visible region. Such an edge is a possible place where someone can emerge from
behind an occluding corner. It is a **visibility boundary**, not necessarily a named
zone entrance or a narrow doorway.

Group spatially connected boundary edges with similar bearings into candidates. Split
widely separated openings, even if they share a ZoneId. Represent each candidate by
its constituent boundary samples, angular extent, visible-side walkable representative
point, and stable identity. Do not average across two openings and aim into the wall
between them. Bound clustering by spatial connectivity and bearing, not ZoneId alone.

Use the same legal movement edge rules as Pathfinder, including diagonal restrictions.
A walkable cell can still block sight; reject endpoint samples that represent opaque
obstacles rather than exposed standing space. Preserve LineOfSight's current semantics
for detection; do not silently fix raycasting in this feature.

### 4.2 Cases where boundaries alone are insufficient

An open field may have no occluding corner. A straight corridor can end at the query
horizon without an actual obstacle. Add a second candidate family: broad visible
approach sectors derived from traversable space. Use stable angular bins and measure
exposed samples/depth within each bin, merging overlapping candidates. These are
procedurally generated directions, not preassigned compass-angle watch instructions.

Always include candidates supported by own intent and credible beliefs, even if ordinary
geometry candidates are capped. A same-cell or coincident representative has no useful
bearing; retain the current direction or choose another valid sample. An enclosed room
with no useful candidate retains its facing; it must not manufacture a perpetual scan.

A query horizon is a computation/attention limit, **not a new detection range**. Mark
horizon boundaries separately from occlusion boundaries. Do not describe truncated
space as a doorway or “unseen due to a wall”. Distant believed threats need an expanded
or targeted static query so local truncation does not erase relevant evidence.

### 4.3 Reference implementation before optimization

Start with straightforward LOS evaluation over a bounded neighborhood and exact static
connectivity. It is easy to compare with the engine's visibility behavior. Precompute
walkable connectivity and wall edges once; compute observer-specific boundaries lazily.

A full all-cells-by-all-cells visibility matrix is unnecessary and conflicts with the
roadmap's dynamic-occluder design. A permanent whole-map portal/region decomposition is
also too large a first step: narrow doors, broad corridors and disconnected labels make
it easy to build a graph that looks plausible but is tactically wrong.

An optimized shadowcasting or ray-fan implementation is a later option. It may differ
from Bresenham at corners or miss narrow openings; compare against the reference query
before replacing it. Approximate candidate discovery must still validate shortlisted
samples using the authoritative LOS implementation.

## 5. Pick useful directions without seeing hidden enemies

### 5.1 Candidate scoring

Use bounded, separately logged components rather than a single opaque heuristic:

- **Known threat:** decayed confidence supporting this approach, freshness and whether
  the belief has already been discounted as obsolete. Use existing GameSense-dependent
  decay rather than inventing another faster/slower belief clock.
- **Own objective:** holding versus advancing, retreat direction, current Peek objective,
  and the role's assigned area. These affect what matters, not the physical turn speed.
- **Approach relevance:** visible openings and exposed traversable space; avoid rewarding
  a huge empty region merely because it contains more cells.
- **Recent attention:** weak preference to revisit insufficiently observed alternatives.
- **Known teammate coverage:** later, a bounded discount for redundant coverage.
- **Switching cost:** angular travel and commitment to the current candidate.

Normalize geometry by candidate size/angular extent, cap each contribution, and publish
reason components. Candidate counts must not amplify a single belief: one enemy's
confidence budget is divided among plausible approaches, not copied at full strength
into every opening. These weights are hypotheses to validate, not calibrated facts.

### 5.2 Project a zone belief onto approaches

A report says “enemy in B”, not “enemy stands at B's center”. Associate the report with
visible parts of B and with boundary approaches connecting the observer's visible area
to B through static walkable space. Use connectivity/path distance to rank plausible
approaches, not straight-line bearing through intervening walls. Avoid a single shortest
path giving false certainty when multiple routes are plausible.

For disconnected regions sharing one label, retain ambiguity; do not identify the actual
component using hidden enemy coordinates. If a belief cannot be mapped confidently,
keep it as coarse evidence and let geometry/intent decide. This is attention weighting,
not a new precise EnemyBelief or a free contact-expectation bonus.

### 5.3 Hold attention; do not rotate continuously

Store selected candidate ID, selected tick, current score and recently observed support.
Use minimum dwell plus a meaningful improvement margin to switch. Invalidate the choice
when movement makes its geometric anchor irrelevant. Strong newly available evidence
or a currently observed combat target can interrupt the dwell.

“Not checked recently” is a bounded preference, not a debt increasing forever. A
credible threat may justify holding an angle indefinitely. Count an area as checked
only when it actually spent sufficient ticks in the current cone with unobstructed
visibility, not when the desired direction pointed toward it. Turning takes time.

Candidate identity should use stable static boundary anchors, not a per-query list index;
for broad sectors use deterministic overlap matching as the observer moves. Otherwise
small positional changes reset dwell timers and create jitter. Memory is bounded and
cleared each round. Do not infer that an unseen area is empty merely because a related
entrance was checked.

## 6. Exact perception/facing order and target tracking

Define this before modifying the decorator:

1. Deliver already-due comms and reconcile confirmed deaths.
2. Let the existing movement policy advance everyone.
3. Capture immutable post-movement positions and **pre-turn facings** for the entire team.
4. Through a restricted query, permit precise live tracking only if a retained target
   remains observable from that pre-turn cone and current blockers. Otherwise use a
   last-observed point/zone, never the hidden live target coordinate.
5. Compute all facing choices from the same snapshot, then apply turn limits.
6. Run the normal post-turn perception/contact/combat pipeline and record observations
   for subsequent facing choices.

The tracking query is not a second combat acquisition and must not consume RNG or
update belief before the existing surprise calculation. Newly visible contacts enter
through normal acquisition. Snapshotting prevents the first player's freshly chosen
angle from influencing the next player's choice in the same tick.

Prefer a value such as “permitted tracked bearing / last observed evidence” from core
rather than handing the attention policy enemy objects. This makes hidden-position
invariance testable. Preserve existing plant/defuse movement/fire locks; do not add a
new facing lock without a separate decision. Keep the 360°/s cap unchanged initially.

## 7. Stationary, moving and teamed behavior

**Stationary Hold:** maintain an exposed approach that fits current evidence and intent.
With equally plausible alternatives, use stable tie-breaking initially. Generic
geometry alone cannot identify which entrance opponents prefer; it is acceptable for
a player without information to choose the wrong plausible angle.

**Travel:** prioritize visible approaches near the player's own route and upcoming
corners, while retaining credible flank threats. Movement direction is a contextual
preference, not a mandatory gaze. A future movement-intent value can expose a bounded
own-route preview; the facing policy must never redirect the Mover itself.

**Peek/fallback:** a Peek's relevant approach guides facing before it becomes visible;
a fallback can keep watching the known threat while retreating. Static map knowledge
can identify a corner, but does not reveal whether an enemy occupies it. Role/call
integration supplies intent, not authored look-at points.

**Team coverage:** defer until individual behavior works. Use previous/pre-turn physical
facings and teammate positions from the snapshot; never their just-computed choices.
Only count actual coverage of the same world-space samples. Equal angles from different
positions are not equivalent coverage. Exclude dead teammates; later exclude impaired
coverage only when that impairment is information the player may know.

Begin with a soft redundancy discount, not exclusive angle reservations or an omniscient
team optimizer. High-confidence threats can justify overlapping coverage. Test symmetric
players for synchronized switching; dwell and snapshotting alone may not break symmetry.
If needed, assign stable player-ID tie-break preferences over equal-score candidates.
This is not a map-specific angle assignment; validate label/ID bias statistically.

## 8. H, I and map knowledge extension points

| Later feature | Extension | Limit |
|---|---|---|
| Smoke | Existing live LOS prevents actual seeing; observed smoke can turn a formerly visible approach into an exit-edge watch candidate | Do not drop a candidate merely because an omniscient dynamic-blocker query detects an unseen smoke behind the player |
| Flash | Actual visual observation/attention memory respects H's impairment model | No second Reaction or GameSense penalty in facing |
| Molotov | Movement policy/path costs change usable routes; observed hazards can affect intent relevance | Do not equate non-traversability with blocked sight |
| IGL | Received call/role supplies objective and priority inputs | No raw opponent plans or instantaneous undelivered call effects |
| Map familiarity | Modify learned route/threat priors through the roadmap's player/map knowledge seam | No aim buff and no need to hide the base grid topology initially |
| New/editable maps | Derive geometry from immutable map content | No watch-area authoring or special cases for A/B/MID labels |

**Smoke/Flash/Molotov implemented (2026-09-16):** Block H's contracts now exist
(`RoundSimulator.blockers`, `Player.isFullyBlind`/`flashPenalty`, `MolotovFire`
implementing `PathHazard`), so these three extension points are wired into
`GeometryFacingPlanner`. `KnowledgeBasedFacing` threads two new per-tick snapshot
parameters down from `RoundSimulator` (`liveBlockers()`, `activeHazards()`, both new
package-private accessors) alongside the existing facings/beliefs/intent snapshot,
keeping roadmap §6's "compute all facing choices from the same snapshot" rule. Candidate
*generation* (`candidatesFrom`, cached per observer cell) stays static-only and
untouched, per §9's caching guidance — only the live per-tick queries changed:

- **Flash:** the observation-credit loop and `teammateCovers` now skip a fully blind
  player/teammate (`Player.isFullyBlind`) entirely — a blinded player still turns toward
  its best candidate, it just stops banking false "I actually saw this" credit while
  blind. No new penalty anywhere; `DuelModel`'s own reaction-time penalty (H2) is
  untouched, matching the "no second penalty" limit.
- **Smoke:** the observation-credit and `teammateCovers` checks now use the round's real
  live blocker list (static geometry plus every live `SmokeCloud`) instead of a
  static-only one. User-decided scope: score-only reweighting, not candidate
  regeneration — `score()` detects a candidate visible under static geometry but blocked
  live (`smoked`), suppresses its staleness ("not checked recently") bonus to zero, and
  applies a new placeholder `SMOKE_DISCOUNT` (0.35) so an un-smoked candidate wins
  instead. Documented limit: if no un-smoked alternative exists nearby, the AI still aims
  at *some* discounted, smoked candidate — candidate-position regeneration near live
  smoke is deferred as a follow-up, not built speculatively.
- **Molotov:** unchanged as a non-`SightBlocker` (no LOS/candidate-generation effect at
  all — the "don't equate non-traversability with blocked sight" limit was already true
  by construction). `score()` adds a placeholder `FIRE_DISCOUNT` (0.20) when a
  candidate's own cell currently burns (via the existing `PathHazard.extraCost`
  abstraction `Pathfinder` already uses). `routeDistanceCache`/`buildDistanceField`
  (belief-projection routing) stays hazard-free by design — fire affects a candidate's
  desirability directly, not the belief-projection route math, keeping this bounded
  instead of reopening the Dijkstra-vs-caching tradeoff §9 already resolved for
  candidate geometry.

New focused tests cover blind-self/blind-teammate credit suppression, the
static-visible-but-live-blocked "smoked" detection, and burning-cell detection via the
live hazard list, plus one full `KnowledgeBasedFacing`/`RoundSimulator` wiring check with
real thrown smoke and molotov. Full Java suite and Javadocs pass. `batch:run --n 200
--seed 42` (default scenario; F-block's standard sanity gate) shows a small, expected
shift — A 29.5%→30.5%, mean duration 5.5s→5.6s — well within the unchanged 95% CI
overlap, consistent with a narrow correctness fix rather than a policy change; the
default scenario already throws smoke/flash sometimes via H4's wired-in utility AI.

Separate static geometric opportunities from live observations. It is valid to know
where a corridor is from the map. It is not valid to know which unseen corridor has a
new smoke or enemy. Only observed dynamic changes may influence attention preferences;
actual LOS remains authoritative for detection in every direction the player faces.

## 9. Performance and determinism

- No new RNG initially. Stable row-major geometry, stable IDs, explicit tie-breaking,
  simulation ticks only. Keep turn arithmetic consistent with SightCone's strict math.
- Cache only immutable static candidate data by map content and observer cell. Recompute
  bearings from continuous position; revalidate shortlisted samples when needed.
- Never cache live visibility against static geometry alone. Initially query dynamic LOS
  for actual observation/coverage as needed. If H later provides blocker revisions,
  use them for cache invalidation—not as an information signal to the player's policy.
- Shared map indexes may be reused across matches; player attention/memory cannot.
  Keep any lazy cache bounded and non-decision-relevant: cache hit/miss/eviction must
  produce identical candidates. Prefer session-owned lazy caches first; cross-worker
  cache sharing is an optimization, not a correctness dependency.
- Generate candidates on cell change and bounded reviews; recompute threat rankings on
  meaningful evidence changes. Turning still advances each tick. Moving within a cell
  can change continuous FOV bearings, so observation updates cannot be skipped solely
  because the grid cell is unchanged.
- Profile static-index build time, candidate generation, live LOS queries, per-round
  allocation and batch throughput. Declare acceptable overhead against measured current
  performance before optimization; do not promise an unmeasured runtime budget.

## 10. Implementation slices and acceptance

| Slice | Work | Required evidence |
|---|---|---|
| L0 | Baseline facing traces and restricted tracking contract | Reproduce frozen Hold and check retained-target occlusion; no behavior changes |
| L1 | Static geometry query and candidate generator | Doorway, L-corner, broad corridor, open room, unzoned/disconnected areas, diagonal walls; no enemy inputs |
| L2 | Stationary selector, stable identity, dwell and turn integration | Useful no-belief Hold; no wall-center aiming or endless scanning; existing turn cap respected |
| L3 | Belief projection and attention memory | Decayed evidence changes priority; no confidence multiplication; confirmed deaths excluded; actual rather than desired gaze earns observation credit |
| L4 | Movement/Peek/fallback intent | Corner approach and retreat examples; no path or combat-coefficient changes |
| L5 | Conservative teammate coverage | Different positions and blocked sightlines handled; no same-tick coordination leak or synchronized angle abandonment |
| L6 | Held-out evaluation and optimization | Determinism, acceptable measured cost, meaningful behavioral improvements and documented regressions |

Close the hidden-target tracking gap in the first behavior-changing integration (L2),
using L0's regression. H/I adapters are separate follow-ups, not fake neutral fields
claiming those mechanics are already supported. The design leaves seams for them.

### Tests and measurements

- Same permitted observations, same map/intent, different hidden enemy positions:
  identical choices. Repeat for unseen dynamic hazards.
- Same seed/setup yields identical event hashes across platforms and live/batch cadence;
  diagnostics enabled/disabled and cold/warm caches do not change decisions.
- A target passing behind a corner is no longer tracked at its hidden live coordinate.
- Opposite-side credible evidence can interrupt a held angle; weak/stale reports cannot
  force perpetual oscillation. Death removes that enemy's evidence immediately.
- Two openings remain two candidates; centroid averaging cannot aim through their wall.
- Distinguish actual cone coverage from possible static visibility, including during turns.
- No remaining enemies: no enemy-belief or unobserved-enemy bonus; objective facing may
  continue during a still-active bomb round without inventing an opponent.
- Measure geometric approach coverage, stationary wall-facing time, switches/second,
  held-angle durations, opening victim visibility, first-contact/kill timing and trades.
  Coverage is an algorithm diagnostic, not proof that the chosen tactical angle is optimal.

Use Map1 as the primary behavioral scenario and small maps as regression fixtures.
Inspect representative seed traces with candidate regions, chosen bearing, reason,
current cone and evidence source drawn in the viewer. Evaluate fresh matched seeds
only after fixture behavior makes sense. Do not tune turn speed or combat reaction to
force a reference first-kill time. Existing F7/G3 calibration gates remain open.

## 11. Why this is the preferred scope

It solves the missing default behavior without replacing the tactical AI or requiring
manual map annotations. The initial cost is a geometry query, a small candidate list,
a stable selector and a clear information boundary. More elaborate navigation-region
hierarchies, enemy occupancy probabilities, learned angle values and coordinated
clearing remain optional improvements with measurable reasons to add them.

The main uncertainty is not whether a direction can be generated, but whether the
ranking gives useful behavior across different geometry. Address that with interpretable
features and adversarial fixtures, not a large collection of map-specific exceptions.

## 12. Implemented scope and measured result

The first production version includes L0–L5's core behavior: authoritative retained-
target visibility checks, static visibility-boundary and broad-sector candidates,
stable candidate identities, dwell/switch hysteresis, actual-cone observation credit,
GameSense-decayed belief projection, coarse tactical-zone intent, soft previous-facing
teammate coverage, and the existing turn-rate controller. It adds no RNG and no map
content. Dynamic H and I adapters remain future work because those mechanics do not
yet expose the required observed-hazard/call contracts.

Zone projection uses a lazily built deterministic reverse-distance field per referenced
zone. This replaced the first correct but expensive implementation, which ran A* for
many player/cell/zone combinations. Candidate geometry remains cached per observer cell
inside the round; cache state does not affect output.

Focused tests cover procedural corner boundaries, broad stationary attention, gradual
tracking, sound-driven turning across zones and hidden-position invariance. The full
Java suite and Javadocs pass. A 200-round fresh-seed Map1 check with all attributes 80
changed Team A's wins from 184 to 156, opening wins from 95.0% to 26.0%, and mean
duration from 61.8s to 60.3s versus the retained pre-facing runtime. Wall time was
3.94s versus 5.08s for that run, while aggregate worker CPU rose from 22.09s to 33.64s;
parallel wall time alone does not erase that remaining CPU cost. This is a behavior
audit, not a balance target: the old one-sided openings were a known facing artifact.
The matching read-only encounter audit shows opening victims seeing their attacker
20.0%→46.0%, mean first kill 17.243s→17.308s, two-second trades 15.57%→19.16%,
and five-second trades 18.17%→21.11%. Future tuning still belongs to F7/G3/H5.
