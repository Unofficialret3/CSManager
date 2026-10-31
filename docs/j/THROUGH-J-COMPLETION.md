# What remains before roadmap A–J can be called complete

**Current phase — 2026-10-10:** The project owner has moved active work to [Roadmap 2 — Manager](../../roadmap2manager.md), expanding roadmap K+. Gate 4 is accepted with documented limitations (§4); Gate 5 is closed locally under owner-revised scope (§5), with cross-OS verification deferred. Gate 6 human review remains unchecked (§6). This handoff does not assert that A–J has received final human sign-off. Historical status and campaign updates below describe their recorded dates; this notice governs the current work priority.

Status: 2026-09-27; §2.1 implementation-readiness update 2026-09-29 (see §2.1 and
"Next work"): implementation readiness is closed, while its behavioral residuals stay open
and are routed to gate 4 by explicit scope decision. This is the consolidated closure checklist for **everything through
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
seven maps (original gate-2 closure below). For the spatial follow-up (§2.1),
implementation readiness is closed as of 2026-09-29, while the behavioral residuals named
in §2.1-F are open and routed to gate 4 by explicit scope decision (see §2.1-F and "Next work").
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

### 2. Tactical library and spatial AI (F/I/J6) — REOPENED 2026-09-27; §2.1 implementation readiness closed 2026-09-29, behavioral residuals open and routed to gate 4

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

**Update (2026-09-28, §2.1-C):** the root cause above is addressed without a new
`TemplateZoneRef` case. Post-plant CT holds at the bomb site are realized by the RETAKE
spatial profile, which anchors on the CT `SiteEntry` hold/staging cells and the planted
cell, and a feasible defuse deterministically overrides the scored action when it is urgent
or uncontested (`e1761ea`, `474c77a`). Behavioral evidence: `SpatialDestinationRealizationTest`
(`retakeHoldCompletesAFeasibleDefuseBeforeTheDeadline`,
`anUncontestedCtDefusesAtOnceInsteadOfHoldingUntilTheDeadline`), the committed
[post-plant reaction results](spatial-2-1/task-3-postplant-reaction/results.txt) (no on-site
CT freezes for 45 ticks after any of 106 plants), and the
[active-map post-plant comparison](spatial-2-1/task-6-final/README.md#active-map-post-plant-ct-reaction-seven-frozen-bo1s).
The limitation is **not** closed as accepted behavior: it has 11 retained residual rounds (see
§2.1-F), and gate 6 must still review and explicitly accept the replacement retake behavior.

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

**Status 2026-09-29:** A–F are implemented and checked on branch `spatial-ai-2-1`
(`47c89c7`…`2c3dff0`). **§2.1 implementation readiness is closed as of 2026-09-29; the
behavioral residuals below are open and routed to gate 4 by explicit scope decision**
([DECISIONS.md 2026-09-29](../../DECISIONS.md)): trace 2's facing-direction shift (survival
significance unknown), the 11 exploded rounds with at least 2 CTs alive at plant and none approaching within 6 cells of the bomb (the probe does not separate holds from late rotations or deaths), and the uncalibrated placeholder constants. They are not fixed. Closure
evidence is indexed in [`spatial-2-1/task-6-final/README.md`](spatial-2-1/task-6-final/README.md)
and, for the memory budget, [`spatial-2-1/task-6-allocation/README.md`](spatial-2-1/task-6-allocation/README.md).
The `89799d9` peak-footprint result failed the budget and was fixed by `a14f6e8` + `2c3dff0`
(see A). Each checked item below cites its evidence. Checked items close implementation
readiness only; they do not close gates 4–6.

**A. Baseline, contracts and diagnostics**

- [x] Freeze source/content and retain reproducible retake, post-plant, exposed-route
  and poor-facing traces. Record full-match CPU/wall time and memory before changing
  behavior; separate cold loading/building from warm simulation. Predeclare a bounded
  runtime/memory budget for the slices, rather than accepting any overhead afterward.
  *Evidence:* `47c89c7`. Source `9f78e2a` and content hashes are in
  [`baseline-source-content.json`](spatial-2-1/baseline-source-content.json). Frozen
  protocol (seeds 210100–210106 = Map1–Map7 BO1, 210107 = active BO3) and measurements
  are in [`baseline/`](spatial-2-1/baseline/protocol.json), with cold load timed separately
  from warm simulation by `SpatialAcceptance`. A first attempt without RSS is retained as
  [invalid](spatial-2-1/baseline-rss-unavailable/INVALID.md). Four cited traces (post-plant/
  retake, 180° back-turn, two exposed routes) are in
  [`baseline-failure-traces.md`](spatial-2-1/baseline-failure-traces.md). The budget was
  predeclared before any behavior change, in the design spec's
  [Predeclared budget and acceptance](../superpowers/specs/2026-09-27-spatial-ai-design.md#predeclared-budget-and-acceptance)
  section: warm CPU/wall per tick ≤1.35× per fixture, atlas ≤32 MiB, peak memory ≤ baseline
  +128 MiB, offline generation ≤120 s. The spec says "peak RSS"; this was interpreted as
  peak **footprint**, and the budget metric is peak footprint (`/usr/bin/time -l`, median of
  ≥3 runs) against the **pooled** baseline median, 272.9 MiB (7 runs of `47c89c7`; all 10
  pooled runs give 274.7), per [DECISIONS.md 2026-09-28](../../DECISIONS.md) as amended
  2026-09-29. Result history: the `89799d9` final **failed**, median 404.9 MiB, +132.0 MiB
  vs pooled 272.9, over the +128 MiB budget by 4.0 MiB. The fix commits `a14f6e8`
  (incremental line-of-sight stepping) and `2c3dff0` (release an ended round's
  static-geometry memo caches) brought the final median to **364.2 MiB** (runs 368.1 /
  364.2 / 363.0), **+91.3 MiB**, margin 36.7 MiB, every run passing (per-run deltas +95.2 /
  +91.3 / +90.0); evidence in
  [task-6-allocation/README.md](spatial-2-1/task-6-allocation/README.md) and its
  [comparison.txt](spatial-2-1/task-6-allocation/perf/comparison.txt). The earlier single
  4-run rebaseline reading (median 279.8, "passes by 2.9 MiB") is **superseded**: the same
  baseline code's sample medians differ by 7.4 MiB across sessions, so the pooled median is
  the reference. The **literal max-RSS reading still exceeds** the +128 MiB budget (final
  median 516.0 MiB, +160.9 MiB vs the pooled baseline max-RSS median 355.2); it is reported
  only, with the metric switch recorded in DECISIONS.md.
- [x] Define the ownership contract: received call/role and permitted information →
  action → candidate positions and route costs → committed destination/route intent →
  movement and attention. Specify action legality, objective deadlines, review cadence,
  strong-event invalidation and fallback behavior. Keep movement/turning/perception on
  ticks; more frequent spatial reviews are a behavior/cost change, not assumed savings.
  *Evidence:* the contract lives in the `TacticalAi` class Javadoc (§2.1-C/§2.1-D) and in the
  `SpatialEvaluator` "Ownership"/"Information" Javadoc. The Gaussian selector still owns
  *which* action; the evaluator owns *where*. The existing 30-tick cadence (`COMMIT_TICKS`)
  applies, with at most one spatial review per player per tick, coalesced invalidations and a
  shared four-query `RouteBudget`. The deterministic objective-deadline and uncontested defuse
  override uses the pre-rule legal list. Tests: `SpatialDestinationRealizationTest`
  (`aReceivedGoalElsewhereCannotVetoTheUrgentDefuse`,
  `aRuleThatFiltersOutDefuseCannotVetoTheUrgentDefuse`,
  `anImpossibleDefuseDeadlineIsReportedNotForced`, `theDeadlineOverrideDrawsNoRandomness`)
  and `RoutePolicyTest.aStuckReviewIsCoalescedUntilTheNextOrdinaryReview` (`e1761ea`,
  `17a5b3e`, `474c77a`).
- [x] Expose destination candidates, selected route/attention anchor, score components,
  evidence sources and rejection/switch reasons in readable diagnostics and a viewer
  overlay. Diagnostics must not consume RNG or change decisions.
  *Evidence:* `SpatialSnapshot`, `Engine.spatialSnapshots()` and `SpatialDiagnostics.text()`
  (`47c89c7`) were enriched with candidates/review (`e1761ea`), route plans (`17a5b3e`) and
  attention (`b816bd8`). The viewer has an opt-in debug overlay (`c60a9c0`,
  `MatchAppSpatialOverlayTest`). No-RNG/no-decision-change tests:
  `SpatialDiagnosticsTest` (diagnostic pool, plus a frozen active-map BO1 with populated
  route/attention/candidate diagnostics, `d6a8389`; an injected RNG draw makes it fail
  (verified manually, not committed as a test)),
  `SpatialDestinationRealizationTest.readingSpatialDiagnosticsNeverRescoresOrDraws`,
  `RoutePolicyTest.readingRouteDiagnosticsNeverChangesTheMatch` and
  `FacingAttentionTest.readingAttentionDiagnosticsNeverChangesFacing`. Readable output:
  [spot-check traces](spatial-2-1/task-6-final/active-map/spot-check-Map1-Map4-Map6-Map7.txt).

**B. Exhaustive static cell atlas**

- [x] Extend the existing map-analysis approach with stable IDs and coverage of **every
  walkable cell** on Map1–Map7, including unzoned/disconnected and walkable-but-sight-
  blocking cells. Record connectivity and unsupported/degenerate cases explicitly.
  *Evidence:* `ce9ba35` (`SpatialAtlas`, `SpatialAtlasComputer`; row-major world cell IDs,
  components with the minimum member ID as root). `SpatialAtlasComputerTest` covers
  disconnected islands, enclosed single cells, unzoned and sight-blocking walkable cells.
  `Map1To7SpatialAtlasTest.realMapCoversEveryWalkableCellWithNoAllPairsBlowup` and
  `realMapAtlasMatchesCommittedArtifactAndIsDeterministic` cover the real maps.
- [x] Derive directional exposure/cover opportunities, visible approaches and occlusion
  boundaries, useful sightline ranges, local clearance, escape connectivity and
  objective/rotation travel features. Separate geometric facts from role-dependent
  desirability; neither nearby walls nor the existing `cover` flag grants a damage buff.
  *Evidence:* `ce9ba35` (a fixed 16-sector/24-cell approach stencil with range/boundary,
  clearance, escape branches, per-zone travel fields via `SpatialObjectives`), tested by
  `SpatialAtlasComputerTest`. Role-dependent weighting lives only in `SpatialProfile` and
  `SpatialEvaluator` (`e1761ea`). No `engine/combat` or `engine/perception` source changed on
  the branch (`git diff --stat main..HEAD` on those packages is empty).
- [x] Provide bounded spatial/approach queries for candidate discovery. Reuse the
  authoritative LOS and no-corner-cutting rules; validate approximation shortlists
  against exact queries. Do not require all-pairs routes or a cell × situation policy
  table. If full static visibility caching is chosen, explicitly revise the facing
  prework's initial-scope decision and preserve authoritative live dynamic LOS.
  *Evidence:* `SpatialDiscovery` inspects ≤128 entries and returns ≤32 candidates
  (`SpatialDiscoveryTest.inspectsAtMost128EntriesAndReturnsAtMost32Candidates`,
  `exactExhaustiveScanAgreesWithDiscoveryOnFullyReachableSite`). The stencil is validated
  against exact LOS (`Map1To7SpatialAtlasTest.approachStencilAgreesWithExactLosOnASampleOfRealCells`).
  Full static visibility caching was **not** chosen, so the facing prework's scope decision
  stands. Live dynamic LOS remains authoritative (see E).
- [x] Add schema/analyzer versions, geometry-content hashes and movement/LOS assumptions
  to runtime artifacts; define rejection or explicit deterministic fallback for missing,
  malformed or stale data. Pool IDs or authored `untitled` IDs alone are insufficient.
  Pin artifact identity in replay provenance or guarantee exact reconstruction.
  *Evidence:* `SpatialAtlasJson` (versioned, hashed, checksummed) is tested by
  `SpatialAtlasJsonTest` (`rejectsUnknownSchemaVersion`, `rejectsWrongPayloadChecksum`,
  `rejectsStaleGeometryHash`, …). `SpatialAtlasRepositoryTest` covers missing custom-map
  artifacts reconstructing identically, invalid supplied artifacts being rejected rather
  than recomputed, and alias-independent caching. Replay identity is covered by
  `RoundContentSpatialIdentityTest`. `MatchInputsSpatialAtlasTest` shows a corrupted
  packaged artifact fails pool load (`ce9ba35`, `d7e2d0d`, `f31d582`).
- [x] Keep expensive generation offline and immutable indexes reusable across matches;
  bound runtime allocations/caches. Sampled dense-contact timing remains a static
  opportunity estimate, not enemy occupancy or a learned probability. Validate/version
  any data promoted from the unstamped research files.
  *Evidence:* offline `:tools:regenerateSpatialAtlas` produces committed artifacts under
  `data/maps/analysis/spatial/`. `Map1To7SpatialAtlasTest.allSevenMapsGenerateWellWithinThe120SecondBudget`
  covers the ~0.8 s generation. `SpatialAtlasRepository.ACTIVE` has a 32 MiB LRU cap
  (`retainedBytesCapEvictsLeastRecentlyUsedAtlas`). Measured retained size after all seven
  maps at final HEAD is 30.01 MiB (atlases plus one lazily built objectives catalog per map;
  [cold-order.txt](spatial-2-1/task-6-final/equivalence/cold-order.txt)), which passes with
  2 MiB headroom. No dense-contact research data is read by decision code: only
  `DenseContactField*` in `map/analysis` and its offline regeneration CLI reference it,
  and nothing was promoted.

**C. Tactical destination selection**

- [x] Replace nearest-zone-edge/farthest-in-zone selection with a bounded, explainable
  position scorer, starting with Hold/CT retake and Reposition. Include objective value,
  directional exposure, useful angles, support/trade opportunity, escape, role fit,
  travel cost and teammate redundancy. Preserve hard legality/reachability constraints.
  *Evidence:* `e1761ea` (`SpatialEvaluator`: eight normalized, capped terms, stable cell-ID
  ties). `SpatialEvaluatorTest` covers `holdPrefersACoveredCellWatchingTheThreatApproachOverTheNearestEdgeAndExposedCells`,
  `aTeammateAnchorProducesATradeableNonStackedSecondPosition` and
  `fallbackWeighsTravelAndEscapeOverTheBestStaticHold`. `SpatialDestinationRealizationTest`
  covers `holdWalksPastTheZoneEdgeAndSettlesOnItsSelectedCell` and
  `repositionStaysOneCandidateWithARealAlternativeCell`.
- [x] Evaluate route feasibility/cost with the destination; avoid A* per map cell per
  review. Keep deterministic fallback discovery when the shortlist fails and compare
  shortlists with an exhaustive offline reference to detect missed useful positions.
  *Evidence:* one shared four-query `RouteBudget` per review
  (`SpatialEvaluatorTest.routeBudgetRefusesTheFifthQuery`,
  `SpatialDestinationRealizationTest.aRealMapRoundRespectsTheRouteBudgetAndDiscoveryBoundsDeterministically`).
  Component-aware fallback is covered by `SpatialDiscoveryTest.unreachableObjectiveYieldsExplicitFallbackReason`
  and `exhaustingInspectedBudgetOnIllegalSupportAnchorsYieldsShortlistEmptyFallback`. The
  shortlist-vs-exhaustive comparison is `SpatialShortlistRegretTest`, with
  [summary](spatial-2-1/task-3-regret/summary.txt): 4,656 queries, max regret 0.0547 against
  the declared 0.10, 0 missed objective-critical targets. All 798 nonzero-regret queries are
  retained in [misses.txt](spatial-2-1/task-3-regret/misses.txt) (`cabe36a`).
- [x] Repair retake positioning through usable hold/approach geometry and an explicit
  transition to entry/defuse as evidence or deadlines require. Connect existing
  `SiteEntry.holdPosition()` where appropriate or document its replacement; merely
  exposing it in template syntax does not prove the behavioral fix.
  *Evidence:* the RETAKE profile anchors on CT `SiteEntry` hold/staging cells (`e1761ea`). The
  transition is the deterministic urgent/uncontested defuse override (`e1761ea`, `474c77a`),
  tested by `SpatialDestinationRealizationTest.retakeHoldCompletesAFeasibleDefuseBeforeTheDeadline`
  and `anUncontestedCtDefusesAtOnceInsteadOfHoldingUntilTheDeadline`. Behavior on the seven
  frozen BO1s is in `PostPlantReactionAcceptanceTest` and its
  [results](spatial-2-1/task-3-postplant-reaction/results.txt) (106 plants: 0 on-site
  45-tick freezes, 0 uncontested stays, longest no-T wait 42 ticks, 55 defused). See also the
  updated limitation note in §2 above. Human acceptance of this retake behavior stays with
  gate 6.
- [x] Extend the shared destination contract to the remaining applicable zone actions,
  including push/rotate/fallback/trade, and implement meaningful post-plant bomb-defense
  repositioning and map-control positioning. Preserve dedicated plant/defuse/pickup
  targets and locks. Being anywhere in a zone is not sufficient tactical completion.
  *Evidence:* `e1761ea` covers Push/Hold/Rotate/Fallback/Trade, Peek's outbound leg and
  carrier staging, with completion meaning the selected cell is reached; plant, defuse and
  pickup keep exact targets. Tests: `tBombDefenseWatchesThePlantedCellFromUsefulRange` and
  `holdRealizesMapControlPositioningInANonSiteZone` (`428a30b`). Active-map post-plant CT
  reaction: the share of CTs that never came within 6 cells of the bomb fell from 67% to 35%
  ([comparison](spatial-2-1/task-6-final/README.md#active-map-post-plant-ct-reaction-seven-frozen-bo1s)).
  The residual is kept open under F.
- [x] Use soft teammate reservations/coverage and switching margins to avoid stacking
  and oscillation without making a full zone unreachable. Normalize/cap scoring terms;
  review candidate-count effects on existing decision noise instead of silently adding
  a second randomness or attribute mechanism.
  *Evidence:* `SpatialEvaluatorTest.fullyReservedZoneStaysReachableAndDisconnectedIslandsAreNeverCandidates`
  and `scoringIsDeterministicAndStablyOrdered`. The switch margins are
  `SpatialEvaluator.SWITCH_MARGIN` (0.05) and `REPOSITION_STICKY_MARGIN` (0.15); commitment
  keeping is tested by `SpatialDestinationRealizationTest.unchangedStateKeepsTheCommitmentAcrossOrdinaryReviews`.
  `spatialCandidateCountDoesNotChangeActionNoiseConsumption` shows the candidate count does
  not change action-noise RNG consumption, and the evaluator has no RNG access
  (`SpatialEvaluator` "Ownership" Javadoc).

**D. Route policy and execution**

- [x] Retain deterministic A* correctness while supporting declared time/risk costs from
  beliefs, observed hazards and teammate context. Audit every movement entry point:
  existence of a hazard-aware overload is not evidence callers use it. Use nonnegative
  costs and an admissible heuristic; add directional edge costs only where needed.
  *Evidence:* `17a5b3e` and `854509f`. Route cost is time plus nonnegative static exposure to
  the permitted threat reference (decayed belief, public bomb state or static spawn), plus
  own-team smoke. `RoutePolicyTest` covers
  `everyMovementEntryPointPlansThroughTheRoutePolicy` (the audit),
  `riskTermsAreFiniteNonnegativeAndBoundedOnEveryActiveMap` and
  `anOwnTeamSmokeMakesACorridorCostlierThanTheIdenticalClearOne`. `Pathfinder` rejects
  negative/NaN hazard costs. **Scope note:** route cost prices only *own-team* hazards.
  Observed *enemy* smoke goes into facing preference only. Adding it to route cost was
  deliberately deferred, not decided, in
  [DECISIONS.md 2026-09-28, "Hazard knowledge"](../../DECISIONS.md) (`4030142`, option c),
  and `RoutePolicy` refuses `OBSERVED` entries until someone designs and measures it.
- [x] Select bounded, meaningfully different corridors/waypoints when topology and
  intent justify them. Commit to routes and replan on meaningful changes; do not use
  random tie-breaking or forced detours as a proxy for tactical variety.
  *Evidence:* the tests are `RoutePolicyTest.prefersTheLongerCoveredCorridorOverTheShorterExposedOne`,
  `theCorridorSelectionRuleChecksEveryBoundInFixedOrder`,
  `aFollowedRouteIsRetainedAcrossOrdinaryReviewsWithoutNewQueries`,
  `aChangedThreatReferenceReplansTheSameDestinationOnce` and `routePolicyDrawsNoRandomness`.
  Across the seven frozen BO1s, [route-exposure results](spatial-2-1/task-4-route-exposure/results.txt)
  (`b0c32d4`, refreshed at final code in `d6a8389`) show 7,581 plans, 36.1% risk-aware,
  8.3% less summed exposure for 1.2% longer routes, and 0.99 route queries per plan (baseline
  traces 3 and 4).
- [x] Respect urgency: prefer a viable direct route when a safer detour misses the
  objective deadline. Keep physical hazards distinct from what the player knows about
  them; route preference must not reveal unseen utility. Fire-policy activation remains
  subject to the conditional capability gates below.
  *Evidence:* the tests are `RoutePolicyTest.aDeadlineTheSaferCorridorWouldMissSelectsTheDirectRoute`,
  `defuseApproachUsesTheSaferCorridorOnlyWhenTheFuseAllowsIt`,
  `aRefusedDeadlineQueryIsNeverReportedAsInfeasible`,
  `equalPermittedInformationWithChangedHiddenEnemiesAndUnseenHazardsGivesIdenticalRoutes`,
  `ownTeamSmokeChangesTheRouteWhileAnIdenticalEnemySmokeDoesNot` and
  `routePolicyRefusesObservedEnemySmokeKnowledge`. Fire is not a route input.

**E. Facing integration**

- [x] Share static approach features with position evaluation and supply actual route
  preview/next-corner intent to attention. Rank a bounded set of useful angles from
  beliefs, objective, recent observation and pre-turn teammate coverage; do not store
  one universal best direction per cell.
  *Evidence:* `b816bd8`. Candidates are the nearest corner per angular bin plus the atlas
  approach anchors that position scoring also uses. `FacingAttentionTest` covers
  `cornerApproachPreAimsTheRoutesNextCorner`,
  `movingPlayerAimsAlongItsActualRouteNotTheCoarseZoneProjection`,
  `anchorIdsAreStableAtlasCellIdsIncludingAtlasApproaches` and
  `twoTeammatesNeverBothAbandonTheReportedApproach`. **Open observation (trace 2):**
  route-preview intent raises the >135° back-turn proxy (corrected 56-BO1 rate 12.4% → 13.0%;
  11.0% with intent ablated). The share of kills from outside the view cone is statistically
  unchanged (40.8% vs 40.6%). Whether that facing-direction shift matters for survival is
  unknown and needs turn-time or round-outcome data. Re-weighting is a pending facing-design
  decision; see the [trace-2 investigation](spatial-2-1/task-5-facing/trace2-investigation/README.md),
  finding 3, and the correction notes in DECISIONS.md 2026-09-28 (§2.1-E). At final HEAD
  the seven frozen BO1s show 12.6% ([kill bearing](spatial-2-1/task-6-final/active-map/facing-kill-bearing-7fixtures-final.txt)).
  Baseline trace 2 is therefore not shown to be improved; it is carried to gate 4's
  opening-victim/angle measurement.
- [x] Preserve approach identity/attention across movement where geometrically valid;
  retain dwell/switch hysteresis and timely evidence interrupts. Represent multiple
  plausible routes for coarse enemy reports without multiplying one belief across
  samples or treating a shortest path as certainty.
  *Evidence:* `b816bd8` and `5541734`. `FacingAttentionTest` covers
  `attentionAnchorPersistsAcrossMovementWhileGeometricallyValid`,
  `aRetainedAnchorSurvivesACellChangeWithinTheSwitchMargin`, `anchorIsDroppedOnceMovementHidesIt`,
  `strongMultiRouteEvidenceInterruptsDwellForAStationaryObserver`,
  `weakEvidenceDoesNotInterruptDwellForAStationaryObserver` and
  `oneCoarseBeliefIsSplitOverPlausibleRoutesWithoutDuplicatingEvidence`. The two
  DECISIONS.md 2026-09-28 §2.1-E entries record why dwell is scoped to the selection cell and
  why the interrupt reads belief strength.
- [x] Keep observable-target tracking, physical turn limits and the existing perception
  order. Credit actual cone/LOS observation, not desired gaze. Restrict dynamic hazard
  preference inputs to permitted observations; real blockers still govern detection.
  No hidden target tracking, extra reaction delay or second GameSense combat bonus.
  *Evidence:* `b816bd8`, plus `4030142` (one simulator-owned `HazardKnowledge` snapshot;
  DECISIONS.md 2026-09-28). The tests are `KnowledgeBasedFacingTest.turnsTowardAnAcquiredTargetGraduallyNotInstantly`
  and `fullyBlindPlayerEarnsNoObservationCredit`, and
  `FacingAttentionTest.observationCreditUsesLiveBlockersWhileSmokePreferenceUsesOnlyKnowledge`,
  `enemySmokeInViewIsObservedButStillBlocksRealSightWhateverIsKnown`,
  `anUnseenEnemySmokeCannotChangeFacing`, `aFullyBlindPlayerGainsNoSmokeKnowledge`,
  `observedEnemySmokeKnowledgeExpiresAfterItsDeclaredRetention` and
  `ownTeamHazardKnowledgeIsOneSnapshotSharedByTheDriverPhaseAndFacing`. No `engine/combat`
  or `engine/perception` source changed on the branch.

**F. Controlled integration acceptance**

- [x] Verify directional-cover alternatives, useful escape/support positions, urgent
  retakes, post-plant defense, longer-safe versus shorter-exposed routes, single-route
  maps, disconnected regions, diagonal corners, corner approach and retreat-facing.
  *Evidence:* the controlled test for each case, in order:
  `SpatialEvaluatorTest.holdPrefersACoveredCell…` (directional cover),
  `aTeammateAnchorProducesATradeableNonStackedSecondPosition` and
  `fallbackWeighsTravelAndEscapeOverTheBestStaticHold` (support/escape),
  `SpatialDestinationRealizationTest.retakeHoldCompletesAFeasibleDefuseBeforeTheDeadline`
  (urgent retake), `tBombDefenseWatchesThePlantedCellFromUsefulRange` (post-plant defense),
  `RoutePolicyTest.prefersTheLongerCoveredCorridorOverTheShorterExposedOne`,
  `aSingleCorridorMapKeepsTheDirectRoute`,
  `SpatialEvaluatorTest.fullyReservedZoneStaysReachableAndDisconnectedIslandsAreNeverCandidates`
  (disconnected regions), `RoutePolicyTest.riskAwareRoutesNeverCutDiagonalCorners`,
  `FacingAttentionTest.cornerApproachPreAimsTheRoutesNextCorner` and
  `retreatingPlayerKeepsFacingTheReportedThreat`.
- [x] Prove information invariance for changed hidden enemies/unseen hazards with equal
  permitted information; verify smoke, blindness and teammate coverage without shared
  angle abandonment. Verify objective completion and no indefinite safe-position waits.
  *Evidence:* the invariance tests are
  `RoutePolicyTest.equalPermittedInformationWithChangedHiddenEnemiesAndUnseenHazardsGivesIdenticalRoutes`
  (plus belief-branch variants 3/4, `854509f`),
  `KnowledgeBasedFacingTest.hiddenEnemyPositionCannotAffectGeometryAndBeliefChoice` and
  `FacingAttentionTest.anUnseenSmokeChangesNoCandidateScore` / `anUnseenEnemyMolotovCannotChangeFacing`.
  Smoke, blindness and coverage are tested by `aFullyBlindPlayerGainsNoSmokeKnowledge` and
  `twoTeammatesNeverBothAbandonTheReportedApproach`. Objective completion is tested by the
  urgent and uncontested defuse tests and by `PostPlantReactionAcceptanceTest`
  ([results](spatial-2-1/task-3-postplant-reaction/results.txt): 0 uncontested stays,
  longest no-T wait 42 ticks). All frozen fixtures and 6 active-pool BO3s complete without
  aborts. **Scope note (F2, objective completion / no indefinite safe-position waits):** this
  evidence covers **on-site CTs and stretches with no T alive** only. It does not cover the
  off-site case: 11 exploded rounds with at least 2 CTs alive at plant and none approaching within 6 cells of the bomb (the probe does not separate holds from late rotations or deaths) on the seven frozen BO1s (for example Map1 round 6: 4 CTs alive, 0 approached, first actions
  `Hold(CT_MID)`/`Reposition`, in
  [postplant-ct-final-89799d9.txt](spatial-2-1/task-6-final/active-map/postplant-ct-final-89799d9.txt); see
  [task-6-final/README.md](spatial-2-1/task-6-final/README.md#active-map-post-plant-ct-reaction-seven-frozen-bo1s)).
  That off-site residual is **open** and routed to gate 4 by explicit scope decision
  ([DECISIONS.md 2026-09-29](../../DECISIONS.md)); the box is checked for the on-site and
  uncontested scope stated here only, and it makes no claim about off-site holds.
- [x] Check stable enumeration and the single match RNG, cold/warm-cache equivalence,
  diagnostics on/off equivalence, replay and serial/parallel-independent-match agreement
  for each slice. New behavior may change old hashes; current-version determinism may not.
  *Evidence:* each slice commit added its own no-RNG/diagnostics tests (see A–E). The final
  HEAD evidence is in [task-6-final/README.md § Equivalence](spatial-2-1/task-6-final/README.md#equivalence-at-final-head).
  The full suite passed (1,165 tests, 2026-09-28; 1,167 tests, 2026-09-29, retained in [final-checks.txt](spatial-2-1/task-6-allocation/final-checks.txt) at HEAD `d7ad227`, production code identical to `2c3dff0`), including `DeterminismTest`,
  `FullMatchReplayTest`, `BatchRunnerTest` (serial == parallel) and `SpatialDiagnosticsTest`.
  Fresh-JVM cold orders, including fully reversed, reproduce the warm hashes for all 8
  fixtures ([cold-order.txt](spatial-2-1/task-6-final/equivalence/cold-order.txt)). On 6
  active-pool BO3s, serial, one-tick-replay and 2-worker-parallel signatures are identical
  ([verification.json](spatial-2-1/task-6-final/equivalence/match-acceptance-active-6xBO3/verification.json)).
  Map1–Map7 hashes are unchanged from the gate-1 freeze
  ([map-hashes.txt](spatial-2-1/task-6-final/map-hashes.txt)).
- [x] Review active-map traces across sites/sides and intended roles; show that the
  retained poor-position examples improve without hiding regressions. Record slice
  performance against A's declared budget and update the former retake limitation with
  evidence. Unresolved behavioral failures remain open or require an explicit scope decision.
  *Checked 2026-09-29 for implementation readiness only. The behavioral residuals below are
  **not fixed**: they stay open and are carried to gate 4 by explicit scope decision
  ([DECISIONS.md 2026-09-29](../../DECISIONS.md)).*
  **Done:** active-map post-plant CT reaction across all seven frozen BO1s, before vs final.
  The share of CTs that never approached the bomb fell from 67% to 35%, and exploded rounds
  with ≥2 living CTs of which none approached fell from 62 to 11
  ([comparison](spatial-2-1/task-6-final/README.md#active-map-post-plant-ct-reaction-seven-frozen-bo1s)).
  Per-player spot-check traces for both sides and sites on Map1/Map4/Map6/Map7 are in
  [spot-check](spatial-2-1/task-6-final/active-map/spot-check-Map1-Map4-Map6-Map7.txt).
  Route traces 3 and 4 are covered under D. **The former retake limitation is updated** in §2
  above (the "Update (2026-09-28, §2.1-C)" note, with its evidence links).
  **Performance against A's declared budget, recorded and passing:** warm CPU/wall per tick
  passes on every fixture (worst ratio 0.70 vs the pooled baseline at `2c3dff0`, 0.93–0.95 at
  the earlier `89799d9` measurement, budget 1.35;
  [comparison.txt](spatial-2-1/task-6-allocation/perf/comparison.txt),
  [earlier comparison](spatial-2-1/task-6-final/perf/comparison.txt)), atlas 30.01 MiB passes
  against 32 MiB, and offline generation (~0.8 s) passes against 120 s. Peak footprint
  (budget metric, median of 3 runs against the pooled 272.9 MiB baseline median): `89799d9`
  **failed** at 404.9 MiB (+132.0, over by 4.0 MiB); `a14f6e8` + `2c3dff0` **pass** at
  364.2 MiB (+91.3 vs the +128 budget, margin 36.7 MiB, every run passing). The literal
  max-RSS reading still exceeds the budget (final median 516.0 MiB, +160.9 vs the pooled
  max-RSS median 355.2) and is reported only, per DECISIONS.md. Earlier measurements under
  the frozen protocol: [task-6-performance-fix/SUMMARY.md](spatial-2-1/task-6-performance-fix/SUMMARY.md)
  (Task-3-era recheck, before and after the cold-load fix).
  **Behavioral residuals, open and routed to gate 4 by explicit scope decision** (recorded in
  [DECISIONS.md 2026-09-29](../../DECISIONS.md); see also gate 4's checklist):
  1. **Post-plant residual (not root-caused).** The 11 exploded rounds with at least 2 CTs alive at plant and none approaching within 6 cells of the bomb (the probe does not separate holds from late rotations or deaths).
     Most first post-plant actions keep a pre-plant team
     call (hold the other site's T entry, `CT_MID`, or rotate elsewhere). That is
     team-call/action-selection scope, not spatial realization; a few are real rotations that
     arrived too late. See the same README section.
  2. **Trace 2 (poor facing) not shown to be improved.** See E: the back-turn proxy rose, the
     outside-cone share is unchanged, and survival significance is unknown.
  3. **Uncalibrated placeholder constants** introduced by §2.1 (listed in the DECISIONS.md
     2026-09-29 gate-4 routing entry).

Exit evidence for the reopened gate: atlas coverage/validation, artifact and information
contracts, integrated position/route/facing behavior, controlled tests, readable active-
map playback and measured slice costs. This closes implementation readiness only, with the
behavioral residuals above open and routed to gate 4;
population-level calibration belongs to gate 4, final technical acceptance to gate 5,
and human play-feel sign-off to gate 6. Independent gate-3 evidence work may proceed
alongside this work. Offline ML, new personality attributes and background LOD are not
required to close gate 2.

**Exit evidence status (2026-09-29; the atlas, contract, integrated-behavior, controlled-test, equivalence and readable-evidence items are unchanged from 2026-09-28):**
- Atlas coverage/validation: B, `ce9ba35`, `Map1To7SpatialAtlasTest`.
- Artifact and information contracts: A and B, plus the invariance tests under D/E/F.
- Integrated position/route/facing behavior: C–E (`e1761ea`, `17a5b3e`, `854509f`,
  `474c77a`, `b816bd8`, `5541734`, `4030142`).
- Controlled tests: F items 1–2.
- Equivalence: F item 3.
- Readable active-map evidence: text traces and the debug overlay (A, F item 4). This is
  **not** human playback review, which is gate 6.
- Measured slice costs: [task-6-allocation/](spatial-2-1/task-6-allocation/README.md)
  (final `2c3dff0`: footprint +91.3 MiB vs pooled baseline, budget +128; the `89799d9`
  measurement in [task-6-final/perf/](spatial-2-1/task-6-final/perf/comparison.txt) failed at
  +132.0 MiB and is superseded) and [task-6-performance-fix/SUMMARY.md](spatial-2-1/task-6-performance-fix/SUMMARY.md).
- Behavioral residuals (open, routed to gate 4): F item 4 residuals 1–3.

Final checks (2026-09-29; retained in [final-checks.txt](spatial-2-1/task-6-allocation/final-checks.txt), run at HEAD `d7ad227`, whose production code is identical to `2c3dff0`; commits after `2c3dff0` are documentation and evidence only):
- `./gradlew clean test javadoc --rerun-tasks`: BUILD SUCCESSFUL; 1,167 tests (engine 1017,
  batch 102, tools 25, viewer 23), 0 failures, 0 errors, 0 skipped; 0 javadoc warning lines.
  The 1,167 are the 1,165 above plus 2 new: `LineOfSightTest` against the original list-based
  walk, `KnowledgeBasedFacingTest` cache-release equality. This run did not include the Python
  `tools/refstats` tests or the opt-in desktop smoke checks; those are covered by the
  [task-6-final](spatial-2-1/task-6-final/README.md) evidence.
- Fixture event hashes, ticks, rounds and completion are identical to `89799d9` on all 8
  fixtures ([comparison.txt](spatial-2-1/task-6-allocation/perf/comparison.txt)).
- Documentation-only commits after `2c3dff0` changed no code; the full build above at `d7ad227` covers the identical production code.

Historical, at `d6a8389` plus the Javadoc-only fix (2026-09-28), kept for the record and
not re-run at `2c3dff0`:
- `./gradlew clean test javadoc --rerun-tasks`: 1,165 tests, 0 failures, 0 skipped.
- Javadoc: no warnings remain in files changed on this branch. The 4 `SpatialAtlas`
  accessor warnings were fixed; the 76 engine and 31 tools warnings are older, in untouched
  files.
- `python3 -m unittest discover -s tools/refstats -t .`: 50 tests OK, 1 optional-dependency
  skip.
- Real-window desktop checks passed: `:viewer:desktopSmokeCheck` (retuned in `89799d9`),
  `batchDesktopSmokeCheck`, `tacticsDesktopSmokeCheck`, `matchDesktopSmokeCheck` and
  `:tools:desktopSmokeCheck`.

**§2.1 implementation readiness is closed as of 2026-09-29.** The behavioral residuals named
in F item 4 (post-plant off-site holds, trace 2 survival significance, uncalibrated
placeholder constants) are open and routed to gate 4 by explicit scope decision
([DECISIONS.md 2026-09-29](../../DECISIONS.md)), not fixed. Nothing here claims gate 4, 5 or 6
acceptance.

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

**Evidence pass, 2026-09-29:** [armor](gate-3-armor.md),
[grenade/spatial effects](gate-3-effects.md), and [D6 comparison](gate-3-d6.md)
were rerun on the integrated code. The integrated simulator-effect checks below are
complete. Armor, D6 and grenade effects are accepted under revised owner decisions
below. No reaction, turn, combat, armor or
grenade constants were fitted to the new spatial behavior.

- [x] Resolve J-04's armor evidence gate under the revised manager-game scope.
  **Owner decision, 2026-09-29:** accept the content-addressed 40-demo observations,
  selected simulator-model comparison, [Memorin's 29/30 recorded-damage result](https://memorin.app/mechanics/bullet-damage),
  and [live weapon-data extraction](https://github.com/scros22/cs2-universal-offsets/blob/main/include/weapons/weapons.json)
  as sufficient for this gate ([decision log](../../DECISIONS.md),
  [armor report](gate-3-armor.md)). This supersedes the earlier decision to require a
  new controlled CS2 capture. The simulator remains an expected-hit approximation;
  exact per-shot equivalence, low-armor depletion, and damage through surfaces are
  unverified and must not be claimed.
- [x] Accept the integrated flash/smoke model as an explicit manager-game
  approximation, with controlled simulator tests for LOS, facing, distance,
  overlap and effective exposure. **Owner decision, 2026-09-29:** this revises
  [`IGL-prework.md` §13.5](../archive/IGL-prework.md) for Gate 3; a conditional CS2
  fit and paired controlled recording are optional future fidelity work, not
  evidence of present accuracy ([decision](../../DECISIONS.md),
  [effect report](gate-3-effects.md)). **Follow-up audit:** all 40 raw demos yielded zero `player_blind` events under
  the pinned parser; a SHA-verified smoke event probe paired 5,523 detonation/expiry
  intervals, 5,521 of them exactly 1,412 ticks at 64 Hz. This validates a smoke
  event lifetime, not effective occlusion or flash-victim exposure
  ([effect report](gate-3-effects.md)). The minimum controlled capture input is
  specified in [the optional capture protocol](gate-3-external-input.md). A public-source search found
  aligned professional POV video, but no paired controlled trial set for the
  conditional effect matrix ([source audit](gate-3-effects.md#public-recording-search-2026-09-29)).
- [x] Revisit D6 capability flags after J: unlock only metrics supported by actual
  armor/loadout/economy/lifecycle data. Extend the shared demo/simulator comparison
  path for the J-appropriate reference cohort. The new independent J reducer proves
  simulator metric consistency, not comparability with every professional metric.
  **Follow-up audit:** exact freeze-end gear is present in all 235 regulation
  non-pistol Mirage rounds. The 39 J rounds have 0–5 armored rifle/sniper players;
  14 have counts 0–1 with no Mirage counterpart, and 25 overlap Mirage counts 2–5
  only superficially. Geometry and loadouts are still unmatched
  ([D6 report](gate-3-d6.md)). **Owner decision, 2026-09-29:** accept the completed
  capability audit, post-buy loadout observer and shared reducer as the Gate 3 D6
  deliverable. Keep every unsupported or unmatched professional comparison `N/A`;
  move distributional realism and buy-policy evaluation to Gate 4. This supersedes
  the earlier requirement for a same-map/gear-matched fit in Gate 3
  ([decision](../../DECISIONS.md), [handoff](gate-3-external-input.md)).
- [x] `revaluatingPathfindingFacing`: verify the spatial integration against controlled
  smoke/flash/facing/LOS cases and the existing combat-effect approximation. Separate
  actual dynamic blocking from observation-limited policy knowledge. Directional cover
  scores must not silently change damage or armor mechanics; changed exposure must not
  be fitted away by altering reaction/turn/combat constants. Repeat affected effect
  evidence on final integrated code; pure geometry does not establish physical realism.
  *Evidence:* `GrenadeEffectIntegrationTest` runs the current `RoundSimulator` through
  facing, static-wall and live-smoke flash cases, numeric distance windows, overlapping
  flash and smoke lifetimes, and a paired off-sightline cover change with equal actual
  firearm damage and armor depletion. Existing smoke, flash, spatial and equipment
  tests passed in the same focused run (28 tests total). The paired case fixes physical
  positions; policy-driven exposure changes remain for Gate 4. See
  [the effect report](gate-3-effects.md). External physical effect fitting remains
  unverified under the revised scope above.

The armor report verifies 40 content-addressed demo archives and compares selected
nonfatal body hits to the declared expected-damage approximation. The owner accepted
this limited evidence together with the recent online results for the armor gate;
the controlled experiment remains a possible future accuracy study, not a Gate 3
requirement ([armor report](gate-3-armor.md)).
The D6 path now shares metric definitions with the existing demo reducer and rejects
unsupported/mismatched comparisons as `N/A`. A new opt-in, post-buy equipment artifact
records both teams' armor and primary weapons without changing the event stream.
The reconciled 43-round J BO3 has 39 regulation non-pistol rounds but zero with all
ten armored rifle/sniper players; its maps also differ from the audited Mirage
reference. D6 is accepted as a capability audit, with no external fit verdict.
See [the D6 report](gate-3-d6.md).

Current validation (2026-09-29, source `aebd84f` plus this evidence pass):
`./gradlew test :engine:javadoc :batch:javadoc :viewer:javadoc` passed (1,173 Java
tests, zero failures); the follow-up `python3 -m unittest discover -s tools/refstats -t . -v`
passed 60 tests with one optional demo-dependency skip. The archive reducers were
rerun; armor totals and the 43,122 flash candidate observations match their reports.
Map1–Map7 hashes still match gate 1's freeze, and the combat/flash/smoke source
hashes were unchanged. This validation establishes current mechanics and reducer
integrity, not an external CS2 effect fit.

**Gate 3 sign-off (2026-09-29):** All four §3 items are complete under the
recorded owner decisions. The focused integrated effect suite was rerun without
Gradle's test cache and passed; the 60 reference-analysis tests passed with one
optional dependency skip. This accepts declared simulator behavior, not an
exact CS2 grenade model or matched professional distributions.

Unsupported shot counts, discrete hitgroups, movement states or fire capabilities
must remain N/A rather than invented zeroes or fitted-away gaps.

### 4. Run post-J behavioral acceptance (F7/G3/H5/I/J9–J11) — CLOSED by owner scope revision 2026-10-10

**Started 2026-09-29:** The [Gate 4 design](../superpowers/specs/2026-09-29-gate4-behavioral-acceptance-design.md),
[implementation plan](../superpowers/plans/2026-09-29-gate4-behavioral-acceptance.md)
and [three-series active-pool pipeline pilot](../../data/calibration/2026-09-29-gate4/PILOT.md)
are recorded. The pilot verifies frozen input identity and Java/Python series
reconciliation; it is excluded from training and confirmation. No §4 behavior
acceptance checkbox is closed by the pilot. A new [match-level metric dictionary](../../data/calibration/2026-09-29-gate4/METRICS.md)
and independent reducer preserve planted-round, gear and match/series denominators;
unsupported effect and survivor-inventory fields remain `N/A` in the match-only
export. The read-only spatial sidecar adds exact public J-09 pressure contexts.
The [working Gate 4 acceptance ledger](../../data/calibration/2026-09-29-gate4/ACCEPTANCE.md)
indexes the frozen 3,700-unit control campaign, preselected 20-round trace review,
capability-matched reference audit and remaining §4 proof. No §4 checkbox is
closed by this progress evidence.

**Control completed 2026-09-30:** the [verified seven-map BO1 and active BO3
report](../../data/calibration/2026-09-29-gate4/CONTROL-REPORT.md) rechecked all
3,700 complete event streams and same-seed spatial sidecars. It reports
whole-match/series uncertainty and retains large adverse map differences,
including low Map5 defuse rate and high conditional no-six-cell explosion
rates on Map4 and Map6. This is untreated control evidence, not a causal
diagnosis, treatment result or Gate 4 sign-off; the working ledger lists the
remaining candidate, sweep and held-out requirements.

**C1 training rejected 2026-10-01:** the [predeclared three-template CT
post-plant call candidate](../../data/calibration/2026-09-29-gate4/C1-TRAINING-DECISION.md)
completed exact baseline and treatment event/spatial verification. Paired
500-match Map4 and Map6 primary comparisons gave −1.78 percentage points
[−4.71, +0.83] and −4.90 [−7.32, −2.50], respectively. Map4 did not resolve
an improvement, so the candidate failed its two-map gate and the templates
were rolled back. No validation or confirmation was run, and no §4 checkbox
is closed by this rejected candidate.

**Survivor-equipment control completed 2026-10-02:** a [read-only physical
inventory replay](../../data/calibration/2026-09-29-gate4/EQUIPMENT-REPORT.md)
reconciled every player in all 3,700 frozen control series against the
independent survival export and preserved exact event hashes. It closes the
untreated-control survivor-equipment measurement gap. Armor at impact,
effective smoke occlusion, distinct useful flash throws and dynamic
visibility/coverage still need verified observers. No §4 acceptance checkbox
is closed by this measurement alone.

**Rifle/armor budget control completed 2026-10-02:** the [complete 3,700-series
diagnostic](../../data/calibration/2026-09-29-gate4/BUY-BUDGET-REPORT.md)
finds 31,390/49,137 eligible Map5 CT rifle purchases crowded out an otherwise
affordable complete armor package (63.88% [62.88,64.88]). This establishes
a specific ordinary-buy tradeoff, not a causal survival/defuse effect. The
[C2 card](../../data/calibration/2026-09-29-gate4/candidates/2026-10-02-ct-affordable-armor.md)
predeclares a bounded CT package-priority test and fresh three-stage seeds;
the complete C2 target comparison is now rejected (see the retained decision below); no held-out outcome is available. No §4 checkbox is closed.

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
- [x] `revaluatingPathfindingFacing` (routed from §2.1, explicit scope decision, DECISIONS.md
  2026-09-29): resolve **trace-2 survival significance**. Route-preview intent shifts
  unseen-killer deaths toward the >135° bucket without changing the overall unseen-death
  rate; whether that matters for survival needs turn-time or round/win-outcome data. See the
  [trace-2 investigation](spatial-2-1/task-5-facing/trace2-investigation/README.md).
- [ ] `revaluatingPathfindingFacing` (routed from §2.1, DECISIONS.md 2026-09-29): investigate
  the **11 exploded rounds with at least 2 CTs alive at plant and none approaching within 6 cells of the bomb (the probe does not separate holds from late rotations or deaths)**
  (most first post-plant actions keep a pre-plant team call; not root-caused), see
  [task-6-final/README.md](spatial-2-1/task-6-final/README.md#active-map-post-plant-ct-reaction-seven-frozen-bo1s).
  Measure it at distribution level rather than accepting the on-site-only F2 evidence.
- [ ] `revaluatingPathfindingFacing` (routed from §2.1, DECISIONS.md 2026-09-29): **calibrate
  the uncalibrated placeholder constants** §2.1 introduced: `RoutePolicy.RISK_COST_PER_CELL`,
  `RoutePolicy.OWN_SMOKE_COST_PER_CELL`, `SpatialEvaluator.TRAVEL_NORM_CELLS`, the
  `SpatialProfile` term weights, `TacticalAi.DEFUSE_SAFETY_MARGIN_TICKS` and
  `HazardKnowledge.OBSERVED_SMOKE_RETENTION_TICKS` (marked placeholder in source), and the
  unmarked hand-picked `SpatialEvaluator.SWITCH_MARGIN`/`REPOSITION_STICKY_MARGIN` and
  `RoutePolicy` norm/detour constants, and the belief-route and horizon constants in `GeometryFacingPlanner.MAX_BELIEF_ROUTES`, `BELIEF_ROUTE_SEPARATION_DEGREES`, `BELIEF_ROUTE_SLACK_FRACTION`, `BELIEF_ROUTE_MIN_SLACK_CELLS`, `ROUTE_PREVIEW_CELLS`, `MIN_ANCHOR_CELLS` and `UNCHECKED_HORIZON_TICKS`. Any change invalidates affected confirmation evidence.

Exit evidence: declared gates actually pass, or the user explicitly revises the
relevant scope/DoD. A completed experiment, rejected weight candidate or unresolved
fit is not a checked-off F7/G3/H5 acceptance. No professional-realism claim follows
from deterministic replay or agreement between Java and Python.


**Closure disposition 2026-10-10:** The owner explicitly accepted the unchanged baseline with documented limitations. The original unchecked requirements above remain a historical record of proof not established; they are superseded for this closure by the [owner decision and evidence ledger](../../data/calibration/2026-09-29-gate4/ACCEPTANCE.md#owner-closure--2026-10-10). No claim of calibrated constants, useful support/utility or held-out candidate success is made. All three studies are complete and adverse findings retained.

### 5. Finish technical acceptance on the final content (A/D/J11) — CLOSED locally, owner-revised scope

- [x] Owner scope revision: local macOS acceptance; actual Linux/Windows CI and downstream cross-OS agreement explicitly deferred. They have not been observed.
- [x] Run a fresh 20-series smoke on the reviewed **active** pool, followed by the
  separately declared lifecycle/performance cohort. Freeze executable/content hashes;
  require no unexplained crashes, hangs, illegal purchases or silent aborts.
- [x] Reconcile event/input hashes across serial, parallel independent-series, paced,
  automatic, override and replay modes; reconcile stats, score and signed economy in
  the independent Python reducer. Preserve failures and aborted results explicitly.
- [x] Exercise BO1/BO3/BO5, veto/side overrides, buys/tactics, survivor carry, new-map
  resets, halftime, OT and prefix/resume on the final content. Controlled OT fixtures
  remain necessary even when naturally occurring OT is sparse.
- [x] Run final Java/Python/Javadocs and actual desktop checks; explain optional skips
  and legacy warnings. Record source/build/inputs, commands and exact results.
- [x] Re-measure D's performance claim with the full-match unit. The historical
  “10,000 rounds in under five minutes” result is not a 10,000-match benchmark. Record
  a real match benchmark or explicitly resolve the roadmap's round/match scope first.
- [x] `revaluatingPathfindingFacing`: include final atlas/schema/analyzer/rules identity
  in reproducibility evidence. Exercise stale/malformed/missing artifacts, deterministic
  fallback, cold/warm caches and diagnostics enabled/disabled. Confirm local
  choices and replay hashes (actual cross-platform verification owner-deferred) with immutable shared indexes and isolated per-match state.
- [x] `revaluatingPathfindingFacing`: benchmark complete BO1/BO3 simulation and a declared
  manager-style batch workload on the target MacBook. Report cold generation/loading
  separately, warm CPU-seconds per match, wall throughput at bounded concurrency, peak
  memory/allocation and viewer tick responsiveness. Include representative long/OT cases
  and sustained runs; distinguish rendering/output retention from AI cost. Compare to
  gate 2's declared budget, record hardware/build/workers/output mode, and resolve any
  unacceptable overhead before sign-off. Do not claim background affordability from
  cell-count arithmetic, round-only timings or advertised core count.

**Closure evidence (2026-10-10):** [Final local report](gate5/REPORT.md) records actual checks, immutable producer/content identities, complete lifecycle cohorts, independent reconciliation, measured costs and unchanged spatial budgets. The obsolete 10,000-full-match target is retired by owner decision. Cross-OS verification remains deferred, and measured viewer pulse gaps remain a limitation for Gate 6 human review.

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

**Current priority (2026-10-10):** Follow [roadmap2manager.md](../../roadmap2manager.md) §3/§5 for the manager adapter and eight-team, four-week prototype. Retain §6 human review as outstanding engine acceptance work. The gate-4/5 closures above supersede the earlier next-work snapshot below.

### Historical next-work snapshot (before the 2026-10-10 closures)

Gate 1 remains closed. Gate 2's original tactical library remains completed. **§2.1
(`revaluatingPathfindingFacing`) implementation readiness is closed as of 2026-09-29** on
branch `spatial-ai-2-1` (A–F checked with linked evidence; the footprint budget passes after
`a14f6e8` + `2c3dff0`), while its behavioral residuals are open and routed to gate 4 by
explicit scope decision ([DECISIONS.md 2026-09-29](../../DECISIONS.md)). Gate 2 as a whole is
not closed. No owner decision is pending on the footprint budget. Genuinely open:

1. **Carried to gate 4 as open behavioral residuals, not root-caused or fixed:** the 11-round
   post-plant off-site residual (kept pre-plant team calls, §2.1-F item 4), trace 2's
   facing-direction shift whose survival significance is unknown (§2.1-E, trace-2
   investigation), and the uncalibrated placeholder constants. All three are lines in gate 4's
   checklist. Also the deliberately deferred pricing of observed enemy smoke in route cost
   (§2.1-D scope note), which needs its own design if wanted.
2. **Literal max-RSS** still exceeds the +128 MiB budget (median 516.0 MiB, +160.9 MiB vs the
   pooled baseline); it is reported only, with the metric decision in DECISIONS.md.

Gate 3's integrated effect checks and first primary-data/comparison pass are now recorded
in §3. Armor, D6 and grenade effects are accepted under revised manager-game scope;
external grenade-effect fidelity remains unverified. Next, freeze gate 4's
behavioral campaign, including the retained buy-policy issues and the §2.1 observations
above, and gate 5's final
technical/performance cohort. Finish with gate 6's human spatial-behavior review,
including explicit acceptance of the replacement retake behavior, and the retained
viewer-tooling issues. Gates 3–6 remain open as documented above.

Historical selection-change verification only (not verification of the new scope): `:batch:compileTestJava`,
`:viewer:compileTestJava`, `:batch:javadoc` and `:batch:jar` passed. The active
configuration's seven file references and packaged resource names were checked.
No active-map loader, connectivity, tactics or gameplay checks were run. The earlier
888-test/20-series evidence remains evidence for its recorded diagnostic inputs.


Gate 4 impact measurement update (2026-10-02): the [complete report](../../data/calibration/2026-09-29-gate4/IMPACT-REPORT.md) verifies pre-impact armor and firearm opening visibility/support on all 3,700 exact control replays. Earlier open observer statements are superseded for these measurements only. No §4 acceptance checkbox closes; dynamic useful utility/coverage and behavioral acceptance remain open.


Gate 4 execution update (2026-10-02): [dynamic sight](../../data/calibration/2026-09-29-gate4/SIGHT-PILOT.md) and [marginal flash-window](../../data/calibration/2026-09-29-gate4/FLASH-INCREMENTAL-PILOT.md) pilots are verified. Full sight and flash populations are running. The [full sweep scheduler](gate4-sweeps/EXECUTION.md) preserves all 366,300 units and resumes retained evidence across four independent match owners. An [isolated trace-2 survival diagnostic](../superpowers/plans/2026-10-02-gate4-trace2-survival.md) has a red/green mechanism fixture; full test inventory and paired population proof remain pending. No §4 checkbox closes from these execution milestones.

Trace-2 execution freeze (2026-10-02): the four excluded diagnostic pilots pass
exact serial/parallel/replay and independent verification. The retained
`data/calibration/2026-09-29-gate4/TRACE2-PILOT.md` records the sole runtime class
change and all seven deliberate/trajectory-dependent Java fixture failures
(1,175/1,182 pass); this isolated ablation is not production compatible. The
fresh 2,000-execution survival diagnostic is ready under its fixed comparison
card. No policy promotion, held-out verdict or Gate 4 completion is claimed.

Gate 4 population evidence update (2026-10-03): complete [flash effects](../../data/calibration/2026-09-29-gate4/FLASH-REPORT.md), [marginal living flash windows](../../data/calibration/2026-09-29-gate4/FLASH-INCREMENTAL-REPORT.md), and [dynamic sight](../../data/calibration/2026-09-29-gate4/SIGHT-REPORT.md) independently reconcile all 3,700 exact control units. These supersede pending-capture statements only. They measure physical effects, sampled movement exposure and bomb/defuser sight, not tactical usefulness or policy acceptance.

The [complete trace-2 diagnostic](../../data/calibration/2026-09-29-gate4/TRACE2-REPORT.md) resolves its narrow survival-sensitivity item: 500 paired fresh matches on each of Map1/Map6 show resolved terminal-survival differences, with opposite CT directions by map. All 2,000 executions pass exact replay/parallel and independent verification; a second reviewer exactly reproduced all four primary intervals. The deliberately incompatible isolated ablation remains unmerged, with all seven diagnosed fixture failures retained. No universal superiority or held-out verdict is claimed. Full attribute curves, controlled pressure, readable roles/IGL, accepted mechanism changes and placeholder calibration remain open.

Independent Gate 4 follow-ups (2026-10-03): `PRESSURE-PILOT.md` retains fixed public-importance LOW/HIGH mechanism proof, all diagnosed production-incompatible test failures and twelve excluded BO1/BO3 contexts. The six-arm full card is 1,000 same-seed paired matches across seven maps (6,000 executions); numeric deficits remain endogenous. `STYLE-PILOT.md` verifies one-axis disposition/caller and active phase-slot role isolation, plus 22 excluded contexts with 44 duplicate complete live/replay executions. These do not substitute for readable paired traces or complete population uncertainty. `CALIBRATION-PREPARATION.md` connects completed sight/impact/trace-2 evidence to remaining mechanism joins; no constants are tuned. Files live in `data/calibration/2026-09-29-gate4/`. Accepted policy, exact CS2 evidence, maps/atlases and the running full attribute campaign are unchanged; Gate 4 remains open.


Gate 4 owner scope revision and recovery (2026-10-05): the owner requested a practical attribute-study runtime, approved batching with unchanged producers, and selected three attribute values (50/70/90) at 200 paired BO1s per map and 100 paired BO3s per value across all eleven axes: 49,500 fresh units. The [protocol and precision review](gate4-batching/PROTOCOL.md) replaces fine five-point-step curve acceptance with coarse effect characterization. Historical partial original results remain retained and excluded from replacement estimates. The pressure card completed all 6,000 verified executions; full paired reduction is in progress. Style retains its full 40,700-unit card and now resumes through the reviewed batch scheduler. No §4 checkbox closes from these milestones.
