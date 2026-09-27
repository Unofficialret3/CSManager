# What remains before roadmap A–J can be called complete

Status: 2026-09-27. This is the consolidated closure checklist for **everything through
Block J, including J**, not just J-11. `roadmap.md` remains authoritative. Completed
implementation and successful diagnostic runs do not close unmet behavioral or human
acceptance criteria. No acceptance criterion is waived by this document.

**Scope update (project owner, 2026-09-27):** gate 2 is reopened for spatial AI
(cell evaluation, tactical destinations, routes and facing). Its original tactical
library work remains completed; the new work and its downstream acceptance are open.
Documentation flag **`revaluatingPathfindingFacing`** refers to the
[detailed assessment](revaluatingPathfindingFacing.md) for rationale, source inspection,
examples and cost estimates. This checklist owns required work; the assessment is
supporting documentation, not a second completion plan. Optional learning/LOD proposals
in that assessment are not prerequisites for J.

## Current baseline

J-01–J-10 mechanics and J-11's local technical checks are implemented. The last full
validation before active-pool selection passed 888 Java tests, 49 Python tests (one
optional dependency skip) and three real desktop checks. Twenty diagnostic BO3s
completed 1,289 rounds, with identical serial/parallel/replay hashes and independent
statistics/ledger/score reconciliation. The neutral J-series reducer gap is closed.
Replay provenance, malformed immediate replay rejection and zero-round abort reporting
are fixed. See [J-11 review](J-11-review.md) and its retained evidence.

**Stale as of gate 2 (2026-09-26):** the diagnostic pool's specific hash/round-count/
winner evidence above no longer reproduces under current code, and is not expected to
again. Gate 2 Phase 5 (`10e056e`, "a dead designated IGL keeps receiving relayed
reports") added a new RNG draw that fires whenever a relay reaches a dead designated
IGL — conditional, but common, since an IGL dying mid-round is the ordinary case in a
CS-style round, not an edge case. Roadmap 1.1's own rule ("changing consumption order
shifts the entire downstream stream") means this single, intentional change shifts
every later round's RNG sequence for any match where it fires, which for the diagnostic
pool is effectively every match — all 20 of its BO3 series diverge from this baseline's
recorded hashes, confirmed by a direct before/after re-run (gate 2 plan, Task 25).
**What still holds**: this is a deterministic shift, not new non-determinism — the same
seed on the same (current) code still reproduces identically, and serial/parallel/
replay/pacing-mode consistency for the *current* code was re-validated as part of the
same Task 25 follow-up (`c4c2f4b`; four previously-passing `batch` tests that hardcoded
specific seeds/round-count margins had to be re-tuned, without weakening what any of
them verify, once their fixed seeds' behavior legitimately changed). **What does not
hold**: this document's own recorded hash/round-count numbers above, which describe a
pre-gate-2 code snapshot and should not be treated as a regression target for any
future diagnostic-pool run. Re-run `--config diagnostic` and record fresh numbers here
if this baseline needs to be current again; do not silently update the numbers above
without noting the code version they were captured against, or a future reader will
assume old and new hashes are directly comparable when they are not.

**Active pool now means `Map1.json` through `Map7.json`, in that order**, configured in
[`active-v1.json`](../../data/match-pools/active-v1.json). CLI and desktop default to it.
These are the user's maps; **reviewed and approved for freeze on 2026-09-25** — see
gate 1 below for the human sign-off, per-map hashes and known limitations. Their
editor IDs currently read `untitled`; explicit pool IDs Map1–Map7 remap loaded copies
without rewriting authored files. The initial Map1-only authored library has since been
replaced as the active pool's approach by map-specific template instantiation on all
seven maps (original gate-2 closure below). The spatial follow-up remains open.
Ordinary runtime validation remains enabled.

The old diagnostic pool is retained explicitly via `--config diagnostic` and for
regression/CI acceptance tooling. None of its geometry, gameplay or hash evidence is
retroactively attributed to the new active pool.

## Required closure work, in dependency order

### 1. Review and freeze the active maps (J6) — CLOSED 2026-09-25

Owner: user for map design/play feel; implementation agent for requested mechanical
checks and repairs.

- [x] Review Map1–Map7 in the editor and real loader: at least five usable spawn cells
  per side, both sites, connected required cells, intended sightlines and collision.
- [x] Check assigned-spawn→site travel, A↔B rotations, meaningful route alternatives,
  first-contact timing and encounter locations. A midpoint-avoidance probe alone is
  not proof of useful alternative routes or enjoyable play.
- [x] Confirm stable pool IDs, distinct geometry and intentional zone/objective names.
  Resolve launch-time validation errors before the pool is considered runnable.
- [x] Freeze the reviewed map content and pool configuration for subsequent campaigns;
  any later geometry/tactic change invalidates the affected behavioral acceptance.

Exit evidence: dated per-map report, hashes, known limitations and explicit human map
approval. Existence of seven files and selection as the active pool do not satisfy it.

**Human map approval (2026-09-25):** user reviewed Map1–Map7 in the editor and real
loader — spawns/sites/connectivity, sightlines and collision, assigned-spawn→site
travel, A↔B rotations and route alternatives, and pool ID/geometry/zone-naming
stability — and approved all seven for freeze. No known limitations were flagged.

Per-map content hashes (SHA-256) at freeze, `data/maps/`:

| Map | SHA-256 |
| --- | --- |
| Map1.json | `6fa5b4bb66d4d9176276835a3e7801e34553ddc41f9281d1702ee393455c277e` |
| Map2.json | `82f2938d9ef510d398afc81c51f4076a7c804e779f4d78b9bd7e36d7b6b166fb` |
| Map3.json | `e9c039cb8aa2b701dc862e14901a5d6c79de6aa00e6d4ec72759d7a568813c36` |
| Map4.json | `e34bbd9a2712e4e8bf6bfc135a001c2de30f6f134cc0fc09db5fb574d5ae9afb` |
| Map5.json | `1b68bb77209b96e1a9db70552ae5a74f6354108269bde9573c6c951889e61cbf` |
| Map6.json | `2836e13d602069eb5cf07b7432c1c2ff7ace07fe675d2d101f6ce2c8a69650f9` |
| Map7.json | `1e973fa459fd977a690b37c1e68726b47979927bfa1a3362ca7382f6dc7edc81` |

Content is now frozen for subsequent campaigns: any later geometry/tactic change to
these files invalidates the affected behavioral acceptance and requires re-review.

### 2. Tactical library and spatial AI (F/I/J6) — REOPENED 2026-09-27

The original library scope below was closed on 2026-09-27. Preserve its checked items
and historical evidence; they do not close the newly required spatial work in §2.1.

- [x] Author map-specific T/CT plans for Maps 2–7 and review Map1's plans against its
  intended geometry. Do not copy another map's tactical objectives blindly.
- [x] Provide actual T executes for **both A and B**, sensible defaults, CT defenses,
  rotations/retake behavior and bounded fallbacks; Map1's existing library lacks a
  T B-site execute. Validate roles, zone references, phase conditions and timing.
  **T executes, CT defenses and rotations are done; retake behavior is functionally
  present with one accepted, documented limitation — see the known-limitation note
  below, accepted as-is by the project owner (2026-09-27) rather than fixed now.**
- [x] Check dead-caller, interrupted/dead-slot, unreachable-objective and utility
  readiness fallbacks; no indefinite waits or dependencies on unsupported equipment.
- [x] Observe the authored plans on the active maps. Preserve failed/poor plans as
  failures to fix, not as evidence that the underlying IGL mechanics were accepted.

Exit evidence: real-loader/phase-plan validation plus readable round logs and actual
playback for each map/site/side. Plans that load but never plant or release utility
are not sufficient coverage.

**Approach taken:** rather than hand-author fixed plans per map, gate 2 built a
map-agnostic tactical *template* system (`docs/superpowers/specs/2026-09-25-gate2-
organic-tactics-design.md`) that instantiates real, map-specific `GameplanPlan`s from
seven fixed templates (`t-push`, `t-split`, merged into one `t-default`; `ct-heavy`,
`ct-heavy-mid`, `ct-explore`, `ct-retake`) against each map's own analyzed geometry
(entries, staging points, control point, rotation path, contact timing). This produces
T executes for both A and B, CT defenses (including a control-point-gated mid setup),
and retake behavior on every map where the analysis marks it eligible, per-map, without
per-map hand-authoring — the gate's actual design choice, not a shortcut around the
requirement.

**Evidence, by sub-item:**
- Map-specific instantiation, both-sites T executes, CT defenses/retake: map analyzer +
  template schema + instantiator (Phase 1–3, `data/tactics/templates/*.json`),
  `TemplatePoolAssembler` (`13c2d44`) instantiating every eligible template per map, the
  active pool switched onto this system (`data/match-pools/active-v1.json`, `83dd4ad`).
  Every template independently cross-checked against `TemplateEligibilityComputer`'s
  real rules (Task 18 review) and validated to instantiate walkably/reachably on
  Map1–Map7 (Task 19).
- Dead-caller fallback: `IglProfile.patience` + `MidRoundWeights`/`MidRoundCaller`
  (Phase 4, scored mid-round follow-up calls, replacing "nothing at all") plus Phase 5
  (`10e056e`, a dead designated IGL keeps receiving relayed reports and can still call —
  tested for enemy-position leakage and confirmed clean, `9c7d2dc`).
- Unreachable-objective/well-formedness fallback: template schema validation (negative
  slot counts, unknown zone refs, PRE_AGREED-only transition targets, duplicate phase
  ids — Task 13) plus the walkability/reachability check above (Task 19).
- Observed on the active maps: a 700-series tactic-coverage batch across all 7 maps
  (`TacticCoverageReport`, `70a110f`/`71c230a`) — every eligible template selected at
  least once on every map; retakes succeeded on Map2 (12/214 defuses), Map3 (9/62), and
  Map7 (1/3) — not a zero-everywhere failure, so the design doc's retake gate (§1/§8)
  does not block. Map6 showed zero successful retake-executes across 150 series, a real,
  flagged, non-blocking observation (not investigated further — plausibly rare given
  Map6's high CT plant-prevention rate elsewhere, not confirmed). Human playback review
  (2026-09-27, project owner, both viewer replay and live play against the switched
  active pool) confirmed round-start tactic selection, T-side plan coordination, and
  general readability are real and working — three initially-reported issues (empty
  tactic-choice dropdown, an uncoordinated-looking T split, and player pathing that
  looked like it ignored the chosen plan) were traced to the reviewer's viewer window
  having been launched before the active-pool switch landed, holding a stale, pre-switch
  copy of the pool with genuinely-empty tactics for Maps 2–7 in memory; confirmed
  resolved on a fresh relaunch against the current pool.

**Previously accepted limitation (original closure, 2026-09-27; now targeted by §2.1):** CT retake positioning is
functionally present but qualitatively poor — a retaking player was observed standing at
the exposed edge of the site rather than a covered position with a sightline and a
fallback route. Root cause confirmed by code inspection: `ct-retake.json`'s templates
target only `{"kind":"staging"}` and `{"kind":"site"}` zone references; `SiteEntry
.holdPosition()` (the doorway/corridor hold-position analysis this same gate built and
independently re-verified — see the Phase 2 follow-up work above) is never referenced,
because `TemplateZoneRef`'s sealed interface has no case for it at all. The analysis
data is correct; it was simply never wired into the template vocabulary that could use
it. This is real, in-scope gate-2 work that was **not** fixed as part of this closure —
the project owner explicitly chose to accept it as a documented limitation rather than
fix it now, wanting to consider a related, similar change first before committing to an
approach here. Not waived silently: recorded here so a future pass (gate-2 follow-up, or
whatever the project owner's related consideration turns into) has the exact root cause
without re-deriving it. The subsequent scope update now requires fixing and reviewing
this behavior; the earlier acceptance is not an exemption from the reopened gate.

A dense, sampled T/CT contact-timing field now exists per map
(`data/maps/analysis/dense-contact/*.dense-contact-field.json`, regenerate via
`:tools:regenerateDenseContactField`) as raw research data for a future
facing-integration follow-up. Wiring this data into `engine.core.KnowledgeBasedFacing`
(per `FACING-prework.md`) was not part of the original gate-2 exit evidence. The new
work must evaluate its usefulness, not assume sampled contacts are production priors
or require loading these raw research files directly.

#### 2.1 Required spatial follow-up — `revaluatingPathfindingFacing`

Implement in the following order, with observable, reviewable slices. Keep the existing
team planner, belief system, role/disposition model, additive Gaussian action noise,
combat timing and authoritative movement/LOS rules. Preserve gate 1's geometry freeze.
This is an extension of the spatial decision layer, not a wholesale AI replacement.

**A. Baseline, contracts and diagnostics**

- [ ] Freeze source/content and retain reproducible retake, post-plant, exposed-route
  and poor-facing traces. Record full-match CPU/wall time and memory before changing
  behavior; separate cold loading/building from warm simulation. Predeclare a bounded
  runtime/memory budget for the slices, rather than accepting any overhead afterward.
- [ ] Define the ownership contract: received call/role and permitted information →
  action → candidate positions and route costs → committed destination/route intent →
  movement and attention. Specify action legality, objective deadlines, review cadence,
  strong-event invalidation and fallback behavior. Keep movement/turning/perception on
  ticks; more frequent spatial reviews are a behavior/cost change, not assumed savings.
- [ ] Expose destination candidates, selected route/attention anchor, score components,
  evidence sources and rejection/switch reasons in readable diagnostics and a viewer
  overlay. Diagnostics must not consume RNG or change decisions.

**B. Exhaustive static cell atlas**

- [ ] Extend the existing map-analysis approach with stable IDs and coverage of **every
  walkable cell** on Map1–Map7, including unzoned/disconnected and walkable-but-sight-
  blocking cells. Record connectivity and unsupported/degenerate cases explicitly.
- [ ] Derive directional exposure/cover opportunities, visible approaches and occlusion
  boundaries, useful sightline ranges, local clearance, escape connectivity and
  objective/rotation travel features. Separate geometric facts from role-dependent
  desirability; neither nearby walls nor the existing `cover` flag grants a damage buff.
- [ ] Provide bounded spatial/approach queries for candidate discovery. Reuse the
  authoritative LOS and no-corner-cutting rules; validate approximation shortlists
  against exact queries. Do not require all-pairs routes or a cell × situation policy
  table. If full static visibility caching is chosen, explicitly revise the facing
  prework's initial-scope decision and preserve authoritative live dynamic LOS.
- [ ] Add schema/analyzer versions, geometry-content hashes and movement/LOS assumptions
  to runtime artifacts; define rejection or explicit deterministic fallback for missing,
  malformed or stale data. Pool IDs or authored `untitled` IDs alone are insufficient.
  Pin artifact identity in replay provenance or guarantee exact reconstruction.
- [ ] Keep expensive generation offline and immutable indexes reusable across matches;
  bound runtime allocations/caches. Sampled dense-contact timing remains a static
  opportunity estimate, not enemy occupancy or a learned probability. Validate/version
  any data promoted from the unstamped research files.

**C. Tactical destination selection**

- [ ] Replace nearest-zone-edge/farthest-in-zone selection with a bounded, explainable
  position scorer, starting with Hold/CT retake and Reposition. Include objective value,
  directional exposure, useful angles, support/trade opportunity, escape, role fit,
  travel cost and teammate redundancy. Preserve hard legality/reachability constraints.
- [ ] Evaluate route feasibility/cost with the destination; avoid A* per map cell per
  review. Keep deterministic fallback discovery when the shortlist fails and compare
  shortlists with an exhaustive offline reference to detect missed useful positions.
- [ ] Repair retake positioning through usable hold/approach geometry and an explicit
  transition to entry/defuse as evidence or deadlines require. Connect existing
  `SiteEntry.holdPosition()` where appropriate or document its replacement; merely
  exposing it in template syntax does not prove the behavioral fix.
- [ ] Extend the shared destination contract to the remaining applicable zone actions,
  including push/rotate/fallback/trade, and implement meaningful post-plant bomb-defense
  repositioning and map-control positioning. Preserve dedicated plant/defuse/pickup
  targets and locks. Being anywhere in a zone is not sufficient tactical completion.
- [ ] Use soft teammate reservations/coverage and switching margins to avoid stacking
  and oscillation without making a full zone unreachable. Normalize/cap scoring terms;
  review candidate-count effects on existing decision noise instead of silently adding
  a second randomness or attribute mechanism.

**D. Route policy and execution**

- [ ] Retain deterministic A* correctness while supporting declared time/risk costs from
  beliefs, observed hazards and teammate context. Audit every movement entry point:
  existence of a hazard-aware overload is not evidence callers use it. Use nonnegative
  costs and an admissible heuristic; add directional edge costs only where needed.
- [ ] Select bounded, meaningfully different corridors/waypoints when topology and
  intent justify them. Commit to routes and replan on meaningful changes; do not use
  random tie-breaking or forced detours as a proxy for tactical variety.
- [ ] Respect urgency: prefer a viable direct route when a safer detour misses the
  objective deadline. Keep physical hazards distinct from what the player knows about
  them; route preference must not reveal unseen utility. Fire-policy activation remains
  subject to the conditional capability gates below.

**E. Facing integration**

- [ ] Share static approach features with position evaluation and supply actual route
  preview/next-corner intent to attention. Rank a bounded set of useful angles from
  beliefs, objective, recent observation and pre-turn teammate coverage; do not store
  one universal best direction per cell.
- [ ] Preserve approach identity/attention across movement where geometrically valid;
  retain dwell/switch hysteresis and timely evidence interrupts. Represent multiple
  plausible routes for coarse enemy reports without multiplying one belief across
  samples or treating a shortest path as certainty.
- [ ] Keep observable-target tracking, physical turn limits and the existing perception
  order. Credit actual cone/LOS observation, not desired gaze. Restrict dynamic hazard
  preference inputs to permitted observations; real blockers still govern detection.
  No hidden target tracking, extra reaction delay or second GameSense combat bonus.

**F. Controlled integration acceptance**

- [ ] Verify directional-cover alternatives, useful escape/support positions, urgent
  retakes, post-plant defense, longer-safe versus shorter-exposed routes, single-route
  maps, disconnected regions, diagonal corners, corner approach and retreat-facing.
- [ ] Prove information invariance for changed hidden enemies/unseen hazards with equal
  permitted information; verify smoke, blindness and teammate coverage without shared
  angle abandonment. Verify objective completion and no indefinite safe-position waits.
- [ ] Check stable enumeration and the single match RNG, cold/warm-cache equivalence,
  diagnostics on/off equivalence, replay and serial/parallel-independent-match agreement
  for each slice. New behavior may change old hashes; current-version determinism may not.
- [ ] Review active-map traces across sites/sides and intended roles; show that the
  retained poor-position examples improve without hiding regressions. Record slice
  performance against A's declared budget and update the former retake limitation with
  evidence. Unresolved behavioral failures remain open or require an explicit scope decision.

Exit evidence for the reopened gate: atlas coverage/validation, artifact and information
contracts, integrated position/route/facing behavior, controlled tests, readable active-
map playback and measured slice costs. This closes implementation readiness only;
population-level calibration belongs to gate 4, final technical acceptance to gate 5,
and human play-feel sign-off to gate 6. Independent gate-3 evidence work may proceed
alongside this work. Offline ML, new personality attributes and background LOD are not
required to close gate 2.

**Other work carried forward from gate 2's original human review:**
- *To gate 4 (post-J behavioral acceptance)*, since it already covers economy/equipment
  sweeps and tactical/style plausibility review: (a) buy-policy calibration — eco mode's
  per-player budget cap ($700) exactly matches the Deagle's price, producing an
  every-round-eco-into-a-Deagle pattern even on the very first pistol round, where real
  play would favor armor+save; the policy doesn't currently distinguish a first pistol
  round from a later eco. (b) General economy management observed as weak in a live
  playtest (rifles bought most rounds, armor rarely, money not building) — plausibly the
  same calibration gap, not independently confirmed. Movement/pathfinding realism and
  missing post-plant/map-control behavior now have implementation work in §2.1;
  gate 4 retains their distribution-level evaluation, not the first implementation.
- *To gate 6 (human review and final sign-off)*, since it already requires demonstrating
  a full BO3 in the viewer: three viewer-tooling bugs surfaced during this gate's human
  review, none of them tactics/engine defects — (a) `MatchApp`'s "Load replay…" fails
  silently when the underlying exception has a null message (`MatchApp.guard()`, no
  visible error shown); (b) the veto flow shows the human player their own ban/pick
  dialogs but never surfaces the opponent's picks, making a fully-deterministic outcome
  look arbitrary; (c) the buy dialog offers the full weapon catalog with no live
  side/affordability filtering, only erroring on commit. A bomb-carrier/status visual
  clarity improvement (who's carrying, planted/ticking/defusing state) was also
  requested, deferred by the project owner as a low-priority visual polish item, not
  tied to any gate.

### 3. Close remaining rule/effect evidence gates (D6/H/J)

- [ ] Resolve J-04's armor gate with controlled primary evidence for coverage,
  penetration and depletion, then validate the simulator's expected-damage model
  against the declared approximation. Its arithmetic tests alone do not establish
  exact CS equivalence. If retaining an approximation, obtain an explicit scope/DoD
  decision and record it; do not silently mark the original evidence gate complete.
- [ ] Complete the applicable controlled grenade-effect work from
  [`IGL-prework.md` §13.5](../../IGL-prework.md): conditional LOS, facing, distance,
  overlap and effective exposure, separate from aggregate win-rate fitting.
- [ ] Revisit D6 capability flags after J: unlock only metrics supported by actual
  armor/loadout/economy/lifecycle data. Extend the shared demo/simulator comparison
  path for the J-appropriate reference cohort. The new independent J reducer proves
  simulator metric consistency, not comparability with every professional metric.
- [ ] `revaluatingPathfindingFacing`: verify the spatial integration against controlled
  smoke/flash/facing/LOS cases and the existing combat-effect approximation. Separate
  actual dynamic blocking from observation-limited policy knowledge. Directional cover
  scores must not silently change damage or armor mechanics; changed exposure must not
  be fitted away by altering reaction/turn/combat constants. Repeat affected effect
  evidence on final integrated code; pure geometry does not establish physical realism.

Unsupported shot counts, discrete hitgroups, movement states or fire capabilities
must remain N/A rather than invented zeroes or fitted-away gaps.

### 4. Run post-J behavioral acceptance (F7/G3/H5/I/J9–J11)

The earlier measurement passes are complete, but **F7/G3/H5 distribution acceptance
was not achieved**. Read `BALANCE.md`, the pre-J acceptance report and the J-09 pilot
before designing new experiments; retain their adverse/null findings.

Dependency: complete gate 2's spatial implementation and applicable gate-3 contracts
before freezing this campaign. Earlier template/facing evidence remains historical;
new policy requires fresh affected behavioral acceptance.

- [ ] Predeclare frozen content, policies, fresh training/validation/confirmation seed
  ranges, independent sample units, primary metrics and acceptance/precision rules.
  J-prework §13 proposes 500 matches per map/policy arm, 200 BO3s and 1,000 paired
  pressure comparisons. Adjust those budgets through a documented precision review
  **before** observing treatment outcomes, not until a favorable result appears.
- [ ] Repeat applicable attribute/role/IGL/utility sweeps with actual J equipment,
  economy and lifecycle. Include Composure's pressure-dependent effect independently
  from Consistency. Investigate adverse Consistency/Communication/Discipline contexts;
  adherence does not promise universally higher win rate.
- [ ] Compare capability-matched demo/reference cohorts: actual loadout, armor, side,
  regulation/OT and equipment support. Never compare all economic rounds to the old
  full-buy cohort or claim custom geometry reproduces Mirage.
- [ ] Report buys, spending, survivor equipment, loss recovery, duration, OT, side
  wins, plants/defuses, armor-conditioned damage, utility effects and pressure contexts.
  Distinguish useful utility/exposure from raw throw counts or same-zone overlap.
- [ ] Review sparse/adverse outcomes, including the diagnostic cohort's two defuses
  among 467 plants. Determine whether map, plan, observation or execution changes
  are needed before promoting parameters; this result alone does not identify cause.
- [ ] Run held-out confirmation, retain every candidate and uncertainty at the
  independent match/series level, and update `BALANCE.md` with the decision.
- [ ] Read at least 20 suitably sampled round logs for F's plausibility DoD and inspect
  visible role/disposition/style differences on the intended maps.
- [ ] `revaluatingPathfindingFacing`: predeclare matched baseline/slice comparisons and
  held-out confirmation across the active maps, sides, roles, equipment and tactics.
  Freeze atlas/policy hashes with content; use independent matches/series for uncertainty.
  Measure route detour, exposed stopping time, useful bomb coverage, deadline failures,
  stuck time, position/angle switching, contact timing, opening-victim visibility,
  trades, plants/defuses and post-plant/retake outcomes. Investigate passive exploits,
  route/position monopolies and sparse failures rather than accepting a win-rate gain alone.
- [ ] `revaluatingPathfindingFacing`: repeat relevant attribute/disposition/discipline
  sweeps after candidate generation changes; verify readable support/crossfire, rotation
  and attention differences without multiplying noise/skill effects. Review fresh sampled
  traces alongside aggregate results and retain all regressions/rejected candidates in
  `BALANCE.md`. Any further policy change invalidates affected confirmation evidence.

Exit evidence: declared gates actually pass, or the user explicitly revises the
relevant scope/DoD. A completed experiment, rejected weight candidate or unresolved
fit is not a checked-off F7/G3/H5 acceptance. No professional-realism claim follows
from deterministic replay or agreement between Java and Python.

### 5. Finish technical acceptance on the final content (A/D/J11)

- [ ] Observe real Linux, Windows and macOS CI artifacts and the downstream comparison
  job. It is configured; only local macOS has been observed so far. All three actual
  OS results must agree; synthetic comparator tests do not substitute.
- [ ] Run a fresh 20-series smoke on the reviewed **active** pool, followed by the
  separately declared lifecycle/performance cohort. Freeze executable/content hashes;
  require no unexplained crashes, hangs, illegal purchases or silent aborts.
- [ ] Reconcile event/input hashes across serial, parallel independent-series, paced,
  automatic, override and replay modes; reconcile stats, score and signed economy in
  the independent Python reducer. Preserve failures and aborted results explicitly.
- [ ] Exercise BO1/BO3/BO5, veto/side overrides, buys/tactics, survivor carry, new-map
  resets, halftime, OT and prefix/resume on the final content. Controlled OT fixtures
  remain necessary even when naturally occurring OT is sparse.
- [ ] Run final Java/Python/Javadocs and actual desktop checks; explain optional skips
  and legacy warnings. Record source/build/inputs, commands and exact results.
- [ ] Re-measure D's performance claim with the full-match unit. The historical
  “10,000 rounds in under five minutes” result is not a 10,000-match benchmark. Record
  a real match benchmark or explicitly resolve the roadmap's round/match scope first.
- [ ] `revaluatingPathfindingFacing`: include final atlas/schema/analyzer/rules identity
  in reproducibility evidence. Exercise stale/malformed/missing artifacts, deterministic
  fallback, cold/warm caches and diagnostics enabled/disabled. Confirm cross-platform
  choices and replay hashes with immutable shared indexes and isolated per-match state.
- [ ] `revaluatingPathfindingFacing`: benchmark complete BO1/BO3 simulation and a declared
  manager-style batch workload on the target MacBook. Report cold generation/loading
  separately, warm CPU-seconds per match, wall throughput at bounded concurrency, peak
  memory/allocation and viewer tick responsiveness. Include representative long/OT cases
  and sustained runs; distinguish rendering/output retention from AI cost. Compare to
  gate 2's declared budget, record hardware/build/workers/output mode, and resolve any
  unacceptable overhead before sign-off. Do not claim background affordability from
  cell-count arithmetic, round-only timings or advertised core count.

### 6. Human review and final sign-off (F/H/I/J)

- [ ] Demonstrate a full BO3 on the approved active pool in both viewer and batch,
  including legal purchases, carry, side swaps, supported OT and identical replay.
- [ ] Human reviews map/play feel, readable actions, utility before executes, CT-anchor
  defensive utility and tactical/style behavior. Record concrete failures and fixes.
- [ ] `revaluatingPathfindingFacing`: review retake cover-to-entry/defuse transitions,
  post-plant defense, route choices under danger/deadlines, support/crossfires and gaze
  while holding, approaching corners and retreating. Use overlays to explain choices,
  then review ordinary playback for readability, unwanted jitter/passivity/stacking and
  responsiveness. Explicitly accept the replacement retake behavior and record any
  remaining limitations; the earlier accepted defect does not close this review.
- [ ] Update this checklist, `roadmap.md`, J-prework and balance reports with evidence
  links. Separate accepted approximations, conditional future capabilities and still
  unmet DoDs. Only then label A–J complete within the explicitly accepted scope.

## Conditional capabilities: keep gated, do not silently expand J

The following are retained scope boundaries, not a reason to invent new requirements
or enable unvalidated mechanics while closing the current J implementation:

- Molotov/incendiary purchasing or AI and fire-dependent tactics require full production
  fire-statistics/neutral-export parity and hazard-aware routing first. J's Python
  reducer handles fire records; that alone does not enable the whole fire stack.
- The unused legacy `engine.combat.Trade` API requires its H1b smoke-aware expectation
  work **before reuse**, not merely because J is being signed off.
- Ammunition/reloads, pickup/drop behavior, sampled hitgroups, richer movement and
  grenade trajectories retain their documented scope/capability limits. Do not present
  unsupported metrics as measured or call project rating a professional rating.
- Career/tournament/map-familiarity effects remain neutral where the roadmap assigns
  them to later work. Manager/tournament/database blocks K+ are outside this checklist.
- `revaluatingPathfindingFacing`: offline learned approach/role/position priors are
  optional follow-up after the interpretable spatial baseline. If introduced later,
  require support/uncertainty, training-policy provenance, held-out seeds/tactics/maps
  and stale-model handling; never label raw contact timing a learned probability.
  Learned map knowledge retains the roadmap's familiarity seam. Actual manager-week
  scheduling and statistically validated background LOD remain L/M work; gate 5 measures
  feasibility without implementing a second match-outcome model. No exhaustive
  cell-by-game-situation policy, new attribute/noise model or runtime ML dependency is
  required for J.

Any claim of *literal* completion that includes an excluded capability first needs its
scope reconciled with the authoritative roadmap. Do not turn a deferral into a success.

## Next work

Gate 1 remains closed. Gate 2's original tactical library remains completed, but gate 2
is **reopened for §2.1, `revaluatingPathfindingFacing`**. Start with baseline/contracts,
then static atlas, destination selection, route policy, facing and controlled integration
acceptance. Independent gate-3 rule/effect evidence can proceed in parallel; rerun
integration-sensitive evidence afterward. Only then freeze gate 4's behavioral campaign,
including the retained buy-policy issues, and gate 5's final technical/performance cohort.
Finish with gate 6's human spatial-behavior review and the retained viewer-tooling issues.

Historical selection-change verification only (not verification of the new scope): `:batch:compileTestJava`,
`:viewer:compileTestJava`, `:batch:javadoc` and `:batch:jar` passed. The active
configuration's seven file references and packaged resource names were checked.
No active-map loader, connectivity, tactics or gameplay checks were run. The earlier
888-test/20-series evidence remains evidence for its recorded diagnostic inputs.
