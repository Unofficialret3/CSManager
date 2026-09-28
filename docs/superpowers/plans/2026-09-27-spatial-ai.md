# Spatial AI §2.1 Implementation Plan

Plan as written 2026-09-27; its checkboxes were not maintained. Completion state lives in docs/j/THROUGH-J-COMPLETION.md §2.1.

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development. Steps use checkbox syntax for tracking.

**Goal:** Implement and verify THROUGH-J-COMPLETION §2.1 A–F without changing frozen maps or the simulation's information/determinism contracts.

**Architecture:** Immutable offline cell analysis feeds bounded position/route evaluation beneath existing action selection. Committed route intent feeds existing facing. Diagnostic consumers observe snapshots.

**Tech Stack:** Dependency-free Java engine, Gradle/JUnit, JavaFX viewer, existing JSON tools.

**Spec:** docs/superpowers/specs/2026-09-27-spatial-ai-design.md; binding checklist docs/j/THROUGH-J-COMPLETION.md §2.1.

## Global Constraints

- Exactly one RNG instance per match, consumed in stable player/action order; spatial scoring introduces no RNG.
- No HashMap/HashSet in decision-relevant code; no wall clock in engine; no within-match parallelism.
- Engine has zero project dependencies. Frozen Map1–Map7 geometry/content remains byte-identical.
- Preserve action legality, role/disposition/noise, combat timing, physical movement/LOS, turn limits and interaction locks.
- Only permitted player information may influence destination, route or attention preferences.
- Public APIs and record components require Javadoc; internal members explain their restriction.
- Warm CPU/wall per tick <=1.35× baseline; atlas <=32 MiB total; peak RSS <=baseline+128 MiB; offline generation <=120s.
- At most 32 spatial candidates and four detailed route queries TOTAL per spatial review, including direct/risk/fallback work; ordinary cadence is 30 ticks with coalesced strong invalidations.
- Implementer never spawns agents. Controller dispatches a distinct reviewer; no self-review substitutes for it.

## Review Focus

- Unzoned/disconnected/sight-blocking walkable cells remain represented and correctly reachable (Task 2).
- A fully reserved zone stays reachable and equivalent scores do not cause oscillation (Task 3).
- An urgent bomb objective cannot stall behind safe-position preferences (Tasks 3–4).
- Hidden enemies or unseen hazards cannot change preferences for equal permitted inputs (Tasks 4–5).
- Diagnostics/cache/parallel execution cannot change event or replay identity (Tasks 1 and 6).

### Task 1: Baseline, contracts and observable diagnostics

**Files:** batch/src/main/java/io/github/unofficialret3/cssim/batch/SpatialAcceptance.java (new harness); relevant batch tests; engine ai/core diagnostic accessors; viewer diagnostic overlay; docs/j/spatial-2-1/ baseline artifacts.

**Interfaces:** Produce a reproducible command/harness for full BO1/BO3 benchmarks and retained snapshots/replays. Diagnostic snapshots are immutable, bounded, read-only and contain tick/player/action/destination/route plus candidate/attention details when later slices supply them. Preserve existing diagnostic conventions rather than adding gameplay events solely for debugging.

- [ ] Read roadmap, spec, relevant diagnostics/session/viewer code and existing tests.
- [ ] Freeze source/content hashes; capture poor retake, post-plant, route and facing traces on current active maps, with replay/seed and tick/player references. Mark observed failures honestly.
- [ ] Build a batch benchmark outside engine measuring cold loading separately from warm CPU/wall and peak memory, fixed Map1–Map7 BO1 fixtures plus one BO3, retaining rounds/ticks/hash/completion. Run on baseline before any behavior changes.
- [ ] Add bounded snapshots and text/viewer presentation with tests proving reads/diagnostics toggles leave gameplay/RNG identical. Later slices enrich the same contract.
- [ ] Run focused tests, record exact commands/results and retained evidence, self-review and commit only task files.

### Task 2: Exhaustive static atlas and artifact lifecycle

**Files:** engine/map/analysis new SpatialAtlas, SpatialAtlasComputer and SpatialAtlasJson; tools regeneration CLI/Gradle task; batch content loading; replay provenance; data/maps/analysis/spatial; corresponding tests.

**Interfaces:** Immutable atlas exposes row-major IDs/cells, components, bounded directional approaches, clearance/escape facts, objective travel features and bounded candidate queries. Canonical geometry identity includes dimensions/cell properties/zones independent of pool alias. Reuse existing authoritative neighbor/LOS APIs.

**Controller interface decisions:** Use `docs/j/spatial-2-1/atlas-interface-proposal.md`
as the concrete API/seam guide, with `SpatialAtlas` for authored geometry and
`SpatialObjectives` for effective authored/derived zones. Add immutable derived-zone
enumeration; replay hashing includes canonical effective-zone mappings as well as
atlas algorithm identity. World cell IDs are `y * width + x`; components use minimum
member ID. Bounded discovery inspects at most 128 indexed entries to return at most
32 candidates; exact interaction target and valid existing commitment have priority.
Critical targets mean bomb/pickup interaction cell or one explicit approach target,
not every cell of a planting zone. Reject more mandatory IDs than query capacity.
Use fixed versioned directional stencil with authoritative exact LOS on returned
anchors; record approximation limitations. Atlas memory accounting includes objective
indexes, and custom-map cache has a 32 MiB retained limit with deterministic eviction.
Supplied artifacts validate stamp, payload checksum, complete coverage, component/
anchor/array bounds and finite scalar domains. They are trusted generated content,
not user-authored AI policies; canonical artifact identity is pinned in replay.
Do not silently recompute supplied invalid artifacts or hide rebuilding in warm matches.

- [ ] Add failing coverage/connectivity/LOS and artifact validation tests, including custom degenerate grids and all seven map counts.
- [ ] Implement exhaustive features and indexes without all-pairs matrices; directional features are geometry, never damage modifiers.
- [ ] Add versioned/hash/assumption-stamped offline codec and generator. Strictly reject malformed/stale supplied artifacts; missing custom-map artifacts reconstruct identically. Share immutable indexes with bounded lifetime/cache.
- [ ] Pin replay reconstruction/version identity; test cold/warm and serialized/reconstructed equality, malformed versions/hash/data rejection and ID aliases.
- [ ] Generate all seven artifacts, measure generation/memory, compare bounded discovery against exact queries; focused tests and independent review.

### Task 3: Tactical destination realization

**Files:** engine/ai new spatial evaluator/contracts; TacticalAi.java; existing SiteEntry/template integration if needed; tactical/spatial tests and diagnostics.

**Interfaces:** Consume atlas and permitted snapshot; return scored candidates, destination and bounded route finalists. Existing action selection/noise remains owner of the action. Use normalized score terms and stable tie ordering.

- [ ] Test Hold/retake/Reposition directional cover, support, escape and travel jointly; prove reachable fallback and soft reservation behavior.
- [ ] Replace nearest-edge/farthest logic for Hold/Reposition, then Push/Rotate/Fallback/Trade and applicable Peek/staging movement using shared destination contract.
- [ ] Implement retake approach-to-entry/defuse transition under evidence/deadline; use SiteEntry hold geometry or document the atlas replacement with behavioral proof.
- [ ] Implement actual plant-cell-aware bomb-defense repositioning and map-control positioning. Preserve dedicated objective targets/locks.
- [ ] Add commitment/switch margins and strong invalidation; evaluate at existing review cadence. Explain score terms/evidence/rejections in diagnostics.
- [ ] Compare shortlists with exhaustive offline reference, test no second RNG or candidate-count noise multiplication; focused integration tests and review.

### Task 4: Risk-aware route policy and execution

**Files:** engine spatial routing policy; TacticalAi movement call sites; Pathfinder only if required; tests/diagnostics.

**Interfaces:** Consume destination/urgency/permitted beliefs and observed hazards/teammate context. Produce committed direct or risk-aware route, cost breakdown, next-corner preview and switch reason; nonnegative edge costs and admissible heuristic.

- [ ] Test longer-safe/short-exposed corridors, single route, deadline fallback, unreachable target and diagonal corners.
- [ ] Integrate policy at every movement entry point including dedicated objective movement; preserve lock semantics. Document every audited call site.
- [ ] Bound meaningful alternatives and commit/replan on strong change; no random ties/forced detours. Keep fire policy subject to existing capability gates.
- [ ] Test equal permitted information with changed unseen hazards/enemies produces identical route decisions; emit route diagnostics, focused tests and review.

### Task 5: Shared approach and route-aware facing

**Files:** KnowledgeBasedFacing.java, GeometryFacingPlanner.java, read-only route intent interface, facing tests/viewer diagnostics.

**Interfaces:** Consume atlas approaches and actual next-corner/route intent without exposing hidden world state. Attention snapshots contain anchor/evidence/components/reasons.

- [ ] Test corner approach, retreat-facing, persistent anchors across movement and strong evidence interrupts.
- [ ] Reuse static atlas approaches, preserve geometrically valid attention/dwell, represent multiple plausible coarse-belief routes with bounded total evidence.
- [ ] Filter hazard preferences to permitted observations while authoritative blockers still govern detection/observation credit. Preserve target tracking, turn caps, perception order and pre-turn teammate coverage.
- [ ] Test hidden-information invariance, blindness, smoke and no shared-angle abandonment; enrich text/viewer diagnostics, focused tests and review.

### Task 6: Controlled integration and closure evidence

**Files:** spatial acceptance harness/tests; docs/j/spatial-2-1 evidence; THROUGH-J-COMPLETION.md, roadmap.md and DECISIONS.md updates.

**Interfaces:** Reuse Task 1 frozen fixtures and benchmark protocol with final production code; do not replace failures with easier seeds.

- [ ] Run full Java tests/Javadocs and relevant Python/desktop smoke checks; verify map hashes unchanged.
- [ ] Prove final replay, diagnostics on/off, cold/warm and serial/parallel match equivalence with retained signatures.
- [ ] Compare baseline poor traces and active-map site/side/role traces, retain regressions and actual objective outcomes. Run same performance cohort and enforce declared bounds.
- [ ] Obtain separate final branch review; implement findings through a builder and scoped reviewer.
- [ ] Update each checklist item only with linked concrete evidence; leave failed/unproved acceptance explicitly open. Do not claim gate 4–6 human/calibration acceptance.
