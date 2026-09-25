# Gate 2: organic tactical library — map analyzer, generic templates, scored IGL calls — design

## 0. Scope

`docs/j/THROUGH-J-COMPLETION.md` gate 2 ("Author and validate the tactical library")
requires map-specific T/CT plans for all of Map1–Map7 (frozen in gate 1, commit
`f1b2fee`), covering both sites, a T B-site execute (missing today), dead-caller and
utility-readiness fallbacks, and observed playback per map/site/side.

The user does not want tactics hand-authored per map: the active pool may change later,
and the seven current maps don't share zone names beyond the four the engine already
assumes (`T_SPAWN`, `CT_SPAWN`, `A_SITE`, `B_SITE` — see `StandardRound.java:70,86`,
`SiteCommitmentTracker.A_SITE`/`B_SITE`). This design instead writes each tactic **once**
as a map-agnostic template, and derives every map-specific detail (routes, entry
chokepoints, timing, control point, retake eligibility) from the map's own walkable
geometry through a new analyzer. A scored, personality-driven IGL makes the mid-round
decision that today's system can't: which eligible follow-up to call, and it keeps
calling after death from teammates' reports. Out of scope: gate 3's armor/grenade
evidence work, gate 4's behavioral acceptance and parameter tuning (only the *hooks*
for it are built here — see §9), any neural network or reinforcement learning, and
wiring approach lanes into `KnowledgeBasedFacing` (a separate follow-up per
`FACING-prework.md` §1 step 7).

Current baseline this design changes:
- `GameplanPhaseExecutor.advancePhaseGraph` (`ai/GameplanPhaseExecutor.java:189-212`)
  picks the **first** `PhaseTransition` in list order whose predicate evaluates `TRUE`
  — not a judgment call among eligible options.
- `advancePhaseGraph:205` skips every `CALLER_ISSUED` transition once the IGL is dead;
  `perception/Comms.java:77` refuses to deliver any report to a dead recipient. Together
  these mean a dead IGL today hears nothing and can call nothing.
- The only existing phase-plan content is `Map1-{hit,default,cover,stack-a,stack-b,
  utility}-a.json` (all site A, all `mapId: "untitled"`, all `role: ""`), duplicated
  verbatim under the diagnostic `arena_01`/`control_01` map IDs. There is no B-site
  execute anywhere in the repo.

## 1. Tactic set v1 and the eligibility principle

| Tactic | Side | Sketch |
|---|---|---|
| Push (A/B) | T | all 5 take the fastest reachable route to the site, throw utility on the way, no readiness wait, push through enemy utility |
| Split (A/B) | T | ≥2 disjoint entries, stage a group at the end of each, wait for both groups (or the deadline), commit together |
| Default | T | spread over T-side contact points (+ control point if present), duration governed by IGL patience, ends in a mid-round call |
| Heavy (A/B) | CT | 3 on the named site, 1 on the rotation path or control point, 1 anchoring the other site |
| Heavy mid | CT | 3 contest the control point, 1 anchor per site |
| Explore (A/B) | CT | 2–3 push into a T-side contact point on an approach route, with or without utility, then fall back |
| Retake (A/B) | CT | site left light, CTs stage at ≥2 disjoint CT-side entries, retake together after a plant |

**Eligibility is a hard gate, computed per map/site by the analyzer, never guessed or
faked at instantiation time** (the same eligibility-vs-priority split already applied
to `TacticalAi.candidatesFor`, per project convention):
- Split/heavy/explore need ≥2 disjoint entries from the relevant side.
- Heavy mid needs a control point (§2).
- Retake additionally needs angle separation between its entries and a CT travel time
  to each under a threshold (§2, §9 — tuned in gate 4, defaulted here).
A site/map combination that fails a tactic's `requires` clause produces **no** instance
of that template for that site — not an instance with recycled/wrong routing. The
editor's eligibility layer (§7) and the instantiator's own log record the reason.

## 2. Map analyzer — new package `engine.map.analysis`

Pure Java, zero dependencies (same rule as the rest of `engine`), input `GridMap`,
output an immutable `MapAnalysis` record. Analysis is a pure function of map geometry
only — no seed, no players, no round state — so it is computed **once per map, offline**,
never inside a match.

**2.1 Travel-time fields.** Dijkstra from `T_SPAWN`'s and `CT_SPAWN`'s walkable cells
(`GridMap.walkableCellsInZone`), reusing `Pathfinder`'s existing move-cost model
(`Pathfinder.java:60-149`, orthogonal/diagonal cost, hazard-aware but no hazards here)
run in flood-fill/Dijkstra form rather than single-pair A*, over one map's ~2.5k–4k
walkable cells (measured range across Map1–7, §"cost" below). Produces two `double[][]`
tick-cost fields.

**2.2 Site entries, per side.** For a site's zone cells, take the **frontier**: walkable
non-site cells adjacent to a site cell. Cluster frontier cells into disjoint entries by
walkable-adjacency (connected components of the frontier, not by proximity metric —
two frontier cells are the same entry iff connected through frontier cells alone,
which keeps entries decided by the map's own topology, not a tuned distance). Compute
this independently for "reachable predominantly via T-side travel-time field" and via
CT-side, since retake eligibility needs the **CT-side** count specifically (§1). Each
entry gets: its cell set, a **staging point** (the frontier cell with the lowest
travel-time-to-reach-here-without-entering-the-site, i.e. the natural last stop before
peeking in), and its choke width (entry cell count) for later route-quality checks.

**2.3 Control point.** The single walkable zone (existing authored zone, or largest
connected non-site/non-spawn zone if zones don't cover it) with the highest count of
distinct site-bound routes passing through it, provided that count clears a threshold
relative to the total number of routes. Below threshold ⇒ **no control point**, recorded
explicitly, not defaulted to the largest zone regardless of relevance — this is what
makes heavy mid ineligible on a map with no real mid (the user's stated requirement).

**2.4 CT rotation path.** Shortest CT-walkable path between the two sites' staging
regions that does not cross either site's interior, i.e. the path a CT actually takes
site-to-site rather than through it.

**2.5 First-contact timing points.** For a bounded candidate set (site entries' staging
points × T-side contact points, not all cell pairs — full O(n²) LOS over ~3k² cells is
the expensive case flagged below), find pairs `(t, c)` with line of sight
(`LineOfSight`, same corner-cutting/endpoint rules as combat/facing use) where
`max(tTravelTime[t], ctTravelTime[c])` is minimized. This is "the earliest tick either
side could actually be looking at the other here," not merely where paths cross.
Recorded as a list of `(cellT, cellCT, tick)` timing points per route.

**2.6 Approach lanes.** For a given position, the set of visible openings that lie on a
route toward that position weighted by how early a T could arrive through each,
reusing the same opening-finding geometry `FACING-prework.md` §3 already specifies for
`KnowledgeBasedFacing`'s candidate generation. Computed and stored for editor
visualization and for later route-quality scoring; **not** consumed by
`KnowledgeBasedFacing` in this gate (see §0 scope boundary).

**2.7 Per-template eligibility.** For each of the 7 templates (§1) and each site where
`perSite` applies, evaluate its `requires` clause against the above and record
`(templateId, site, eligible, reason)`.

**2.8 Derived zone layer.** `GridMap.zoneCenter`/`zoneNeighbors`/`walkableCellsInZone`
resolve one *authored* `ZoneId` per cell today. Entries, staging points and the control
point need to be addressable as `ZoneId`s for `GameplanSlot.zoneObjective` and
`Push`/`Reposition`/etc. (`ZoneObjective` sealed interface) to target them, without
colliding with authored labels (a cell keeps exactly one authored zone). Add a
`DerivedZoneRegistry` alongside `GridMap`: derived IDs are namespaced (e.g.
`"__derived:B_ENTRY_1"`) and resolve through the same three accessor methods via a
small adapter, so no code outside `engine.map` needs to know a zone is derived versus
authored. `MapAnalysis` carries the registry it produced.

**2.9 Cost.** Travel-time fields and entry/rotation-path extraction are cheap
(single-source shortest path, milliseconds). First-contact timing is the expensive
part — bounded to staging-point × contact-point pairs (tens to low hundreds, not
millions) keeps it to low single-digit seconds per map in Java. **This is computed
once per map and never inside the simulation loop**: a 500-match tuning batch (gate 4)
must not recompute it 500 times. See §2.10 for the storage/freshness contract that
enforces this.

**2.10 Storage and freshness.** `MapAnalyzer.analyze(GridMap)` is also exposed as a CLI
target and a `tools` Gradle task that writes
`data/maps/analysis/<MapId>.analysis.json`, stamped with the source map file's SHA-256
(same hashing already used for gate 1's freeze evidence) and an `analyzerVersion` int.
Match/batch loading reads the stored file and **fails loudly** (same style as existing
launch-time validation) if the stamped hash doesn't match the live map file — never
silently recomputes or silently serves stale routes. The map editor (§7) computes
analysis **live** in-process using the same `MapAnalyzer` class (no duplicated logic,
no drift between what you see and what a match gets) and offers "Save analysis" to
write the stamped file.

## 3. Templates — `data/tactics/templates/*.json` + instantiator in `engine.tactics`

**3.1 Schema (schemaVersion 3, additive alongside the existing schemaVersion 2 hand-
written plans — both remain loadable).** A template phase's slot targets an analyzer
concept instead of a literal `ZoneId`:

```json
{
  "schemaVersion": 3,
  "id": "split", "side": "T", "perSite": true,
  "tags": ["SPLIT", "EXECUTE"],
  "requires": { "entriesAtLeast": 2 },
  "parameters": {
    "groupSizes": { "default": [3, 2] },
    "entryPair": { "default": "twoFastestDisjointEntries" },
    "stageDeadlineTicks": { "default": { "derived": "slowestStagingArrival", "plusTicks": 50 } }
  },
  "phases": [
    { "id": "stage",
      "groups": [
        { "size": "groupSizes[0]", "to": "staging(entry[0])" },
        { "size": "groupSizes[1]", "to": "staging(entry[1])",
          "utility": { "kind": "SMOKE", "at": "ctApproach(site)" } }
      ],
      "transitions": [
        { "target": "execute", "kind": "PRE_AGREED", "when": "allGroupsReady" },
        { "target": "execute", "kind": "PRE_AGREED",
          "when": { "type": "elapsed", "ticks": "stageDeadlineTicks" } }
      ] },
    { "id": "execute",
      "groups": [
        { "size": "groupSizes[0]", "to": "site", "utility": { "kind": "FLASH", "at": "entry[0]" } },
        { "size": "groupSizes[1]", "to": "site" }
      ],
      "transitions": [] }
  ],
  "followUps": [ "push", "default.split", "default.push" ]
}
```

- `perSite: true` instantiates once per **eligible** site (§1); an ineligible site
  produces nothing, logged with its `requires` failure reason (§2.7).
- References resolve against `MapAnalysis`: `site`, `entry[i]`, `staging(entry[i])`,
  `ctApproach(site)`, `controlPoint` (only usable when present, else the referencing
  template is itself ineligible on that map), `rotationPath`. Each resolves to a
  `ZoneId` (derived, §2.8) or a travel-time-derived tick count.
- **Routing is implicit, not commanded.** A group told `"to": "staging(entry[0])"` then
  later `"to": "site"` naturally paths through that entry's chokepoint on the second
  leg, because it starts adjacent to it — this reuses existing zone-travel `TacticalAi`
  behavior unchanged; no new "use this route" instruction type is added to the
  protected `ai/` action vocabulary.
- Push templates omit any `utilityReady`-gated transition entirely — utility is thrown
  during travel via `PreferActionRule`'s existing mechanism (`ai/PreferActionRule.java`,
  `TacticalAi.java:509`), not waited on — matching "throw on the way, push through
  enemy util" from the user's description. Splits keep the existing
  `UtilityEffectReady`/elapsed-fallback pair the current `utility-a.json` plan already
  demonstrates (`data/tactics/phase-plans/Map1-utility-a.json:34-45`), which
  `IGL-prework.md` §7.4 requires unconditionally on every wait.
- `parameters` are named, analyzer-derived defaults from a **closed vocabulary**
  (`slowestStagingArrival`, `fastestSiteArrival`, `entryCount`, …) plus an
  offset/scale — deliberately not a general expression language, so gate 4's tuner has
  a small, enumerable knob set (§9) and the instantiator stays auditable.
- `followUps` names other templates' top-level phase (or `template.phase`) as this
  plan's mid-round options (§4).

**3.2 Instantiator.** `TemplateInstantiator.instantiate(GameplanTemplate, MapAnalysis,
site?) → GameplanPlan` is a pure function — same template + same analysis always
produces byte-identical output, satisfying the determinism rule. It resolves every
reference, expands `parameters` defaults, and emits the **existing**
`GameplanPlan`/`GameplanPhase`/`GameplanSlot`/`PhaseTransition` types
(`tactics/GameplanPlan.java`, `GameplanPhase.java`, `GameplanSlot.java`,
`PhaseTransition.java`) unchanged, so `GameplanPhaseExecutor`, `Call` delivery,
`TeammateReady`, and `UtilityEffectReady` all keep working with zero changes to their
own logic. Instantiated plans are validated through the same real-loader validation
path existing hand-written plans go through (gate 2's stated exit evidence requirement)
before being accepted into a match setup.

## 4. Mid-round IGL — scored caller in `engine.igl`

**4.1 Trigger.** `GameplanPhaseExecutor.advancePhaseGraph` (`ai/
GameplanPhaseExecutor.java:189-212`) changes from "first transition whose predicate is
`TRUE` wins" to: collect the current phase's `followUps` (§3.1) that pass their own
eligibility (alive count, reachable-before-time-runs-out via `MapAnalysis` travel
times), always including "keep current phase" as the first-enumerated option (safe
default first, per project convention on scored-decision tie-breaks), then ask the new
`MidRoundCaller` to score and pick one. Existing `PRE_AGREED`/`CALLER_ISSUED`
elapsed/readiness/deadline transitions (`ElapsedRoundTicksAtLeast`,
`TeammateReady`, `UtilityEffectReady`, etc. — the full `CallPredicate` sealed
hierarchy) are unaffected; they continue to fire exactly as today and are how a
template's own internal phases (stage → execute) progress. The caller only decides
among **cross-template** follow-ups, i.e. the actual "should we finish B split or
default longer" decision. Evaluation still respects `MIN_PHASE_DURATION_TICKS` and is
skipped while a call is already pending (`pendingCalls.stream().anyMatch` guard,
`GameplanPhaseExecutor.java:192`), so nothing here removes the existing
oscillation guards.

**4.2 Evidence.** `MidRoundCaller` receives only the same `RestrictedRoundView` the
predicates already receive (`buildView`, `GameplanPhaseExecutor.java:302`) — own
`teammateStatuses`, `enemyBeliefs`, `utilityReadiness`, `enemyUtility`, `bombState`.
No new information channel is introduced; this preserves `IGL-prework.md` §7.2's
"forbidden reads impossible through its API" property.

**4.3 Scoring.** For each eligible option, `situationalValue` = a function of per-site
enemy-strength read (`EnemyConfidenceInZoneAtLeast`-style aggregation over
`enemyBeliefs`), own alive count, time remaining vs. the analyzer's travel/plant-time
budget for that option, and bomb state. Personality then adjusts it:
- `riskTolerance` (existing `IglProfile` field, `[-1,1]`): scales an **uncertainty
  penalty** (a site with no read is riskier than one with a clear read; low
  `riskTolerance` penalizes it harder) and the **minimum margin** required before
  calling at all; also biases whether a lurker slot is kept on a route.
- **`patience`, new `IglProfile` field, `[0,1]`** (§4.5): raises "keep current
  (default)"'s score directly and raises the elapsed-time threshold at which a call
  becomes *forced* regardless of margin (a hard ceiling so default never runs forever
  even for a highly patient IGL — ties to the existing `MIN_PHASE_DURATION_TICKS`-style
  bound-the-wait principle already used throughout `ai/`).
- `adaptability` (existing, `[0,1]`): penalizes any option that isn't the round-start
  plan's own continuation, scaled by how far the evidence has moved since that plan was
  chosen.
- `tagPreferenceOrder` (existing): small fixed bonus by the option's target template's
  rank in the list, if present.
- **Noise**: one draw per IGL per evaluation from the match's single `Rng`, consumed in
  the existing fixed per-tick player-ascending order (extended to include this draw at
  a fixed, documented point in that order) — keeps replay byte-identical for a given
  seed while breaking exact determinism-by-situation, so the same board state doesn't
  always produce the exact same call.

**4.4 Decision rule.** Call only if `best.score > keepCurrent.score + MARGIN`; ties (or
anything within `MARGIN`) keep current — this is the same "enumerate the safe default
first, ties favor it" rule already applied elsewhere. A call that wins routes through
its target's own `stage` phase where one exists (§3.1), giving "rotate into position,
then commit together" for free rather than as special-cased logic in the caller.

**4.5 `IglProfile` change.** Add `patience` as a fourth `[0,1]`-range field alongside
`riskTolerance`/`adaptability`, validated the same way (`requireRange`,
`IglProfile.java`). `NEUTRAL` gets a mid-range default. This is a public record
component, so it needs full Javadoc per `CLAUDE.md`'s documentation rule, and every
existing `IglProfile` construction site (test fixtures, role catalog loaders, data
files if any) needs the new argument — enumerated exhaustively in the implementation
plan, not globbed.

**4.6 CT side.** Same `MidRoundCaller`, same scoring machinery. CT follow-ups are hold,
rotate N to site X, stack, retake-together (only reachable from a `retake` template's
own phase, since regular heavy setups don't have a "retake" follow-up before a plant
exists), and save. `riskTolerance` shifts rotate-early-on-thin-read vs.
wait-for-confirmation and retake-vs-save; `patience`/`adaptability`/noise apply
identically.

**4.7 Logging.** Every call records its full scored-option list and each option's top
contributing `ReasonCode`s (existing `igl.ReasonCode` enum), reusing
`simulator.recordTactic(..., TacticEvent.Kind.CALL_ISSUED, ...)`. This is gate 2's
"readable round logs" exit evidence and is also what a human reviews in §10.

**4.8 Weights.** Scoring coefficients live in a data JSON (`data/ai/igl-caller-weights.json`
or similar), loaded like `AiWeights`/`AiWeightsLoader` already load combat weights —
the explicit knob set gate 4's tuner adjusts later (§9), not touched by this gate's own
behavior beyond providing sane, documented defaults.

## 5. Dead IGL keeps calling

This changes `perception/` (protected area) — go-ahead already given in-conversation;
recorded as the `IGL-prework.md` §7.3 product decision it explicitly deferred, added to
`DECISIONS.md` in the same commit as the code change per that file's existing pattern.

- Remove the `!iglAlive` skip at `GameplanPhaseExecutor.java:205` for `CALLER_ISSUED`
  transitions driven by the `MidRoundCaller` (§4) — a dead IGL's already-agreed
  `PRE_AGREED` transitions already continue today (`IGL-prework.md` §7.3's existing
  "already agreed timed/objective transitions continue" behavior is unchanged).
- `perception/Comms.java:75-77`'s `if (!sender.alive()) return;` stays (a dead
  teammate can't send new reports — correct), but the **recipient**-aliveness check
  that currently also excludes dead listeners is relaxed specifically for the
  designated-IGL recipient, so **living teammates' reports continue reaching a dead
  IGL** with the same delay/drop/Communication-dependent behavior as any other
  delivery (`IGL-prework.md` §7.3: "Communication still affects the reports reaching
  the IGL").
- **Explicit non-goal, stated in `IGL-prework.md` §7.3 itself:** no spectator vision.
  A dead IGL's `enemyBeliefs`/`teammateStatuses` come from the same
  `RestrictedRoundView` construction as when alive — own beliefs at time of death
  (which keep decaying per existing belief-aging rules) plus whatever reports arrive
  afterward. No new read path into live `RoundState` is introduced for a dead player.

## 6. Editor — Analysis view in `tools/mapeditor`

`MapEditorApp.java` is already ~1,150 lines; this is added as new classes
(`AnalysisView`, `AnalysisOverlayRenderer`, one class per concern) invoked from the
existing app shell, not grown inline. `tools` already depends on `engine`
(`tools/build.gradle.kts`), so it calls `MapAnalyzer` directly — same code path as
match loading (§2.10), so what the editor shows is exactly what a match gets.

Toggleable layers: T/CT travel-time heatmaps; entries and their staging points per
site, one color per entry; the control point (or an explicit "none — heavy mid
ineligible" indicator); first-contact points as lines with their tick label; approach
lanes for a clicked cell; a template-eligibility table per site with reasons; the
generated `GameplanPlan` phases for the current map, human-readable. Live-computed on
map edit; a "Save analysis" action writes the stamped file (§2.10). A `tools` Gradle
task batch-regenerates all `data/maps/analysis/*.json` for CI/regen convenience.

## 7. Pool config

`data/match-pools/active-v1.json` map entries currently list explicit `tactics` file
paths (Map1 has six; Maps 2–7 have `[]`, per gate 1's frozen baseline note). Add a
`"tacticsSource"` option: `{"kind": "templates"}` (all eligible templates) or
`{"kind": "templates", "only": ["push-a", "split-b", ...]}`, alongside the existing
explicit-list form, which stays supported unchanged — the diagnostic pool and existing
tests keep using hand-written plans. The loader resolves `"templates"` by loading
`MapAnalysis` for that map (checking its hash per §2.10), then running the instantiator
(§3.2) over every template file, filtering to eligible-per-site instances.

## 8. What this explicitly does not do

- No neural network, no reinforcement learning, no search-based tuning of the
  parameters in production content — the parameter vocabulary (§3.1) and weights file
  (§4.8) exist so gate 4 *can* tune them later, under gate 4's own pre-declared,
  frozen-content protocol. A tuning harness and win-rate payoff-matrix generator are
  built in this gate (build-order step 6) but run only as an explicitly labeled pilot;
  nothing from that pilot is promoted into shipped content by this gate.
- No wiring of approach lanes (§2.6) into `KnowledgeBasedFacing` — computed and
  visualized only; that integration is its own follow-up per `FACING-prework.md` §1
  step 7, with its own before/after batch, because it changes protected `ai/`/
  `perception/` facing behavior on top of an already behavior-changing gate.
- No change to gate 3's armor/grenade-effect evidence work or gate 4's behavioral
  acceptance protocol; this gate's coverage batches (build-order step 6) report
  outcomes honestly (including the known ~2/467 retake-defuse rate from prior
  diagnostics) but only a *total* retake failure across every map blocks gate 2 —
  anything short of that is gate 4's root-cause work.

## 9. Build order

1. Analyzer + derived zone layer (`engine.map.analysis`, §2). Unit tests on small
   synthetic maps: two-opening room; single-CT-choke site (retake ineligible);
   no-control-point map (heavy mid ineligible); known-corridor contact timing.
   Generate stamped analyses for Map1–7; test the hash-mismatch failure path; test
   repeated runs are byte-identical.
2. Editor Analysis view (§6). Human checkpoint: review the analyzer's reading of all 7
   maps before templates are built on top of it.
3. Template schema + loader + instantiator + the v1 templates (§3). Every generated
   plan passes existing real-loader/phase-plan validation; every wait keeps its
   required pre-agreed deadline fallback; eligibility matrix per map reported.
4. `patience` trait (§4.5) + `MidRoundCaller` (§4) wired into the executor. Isolated
   scenario tests using filler entities to avoid contaminating the scenario under test
   (project convention): frag at A + sounds at B → split B; low-adaptability IGL keeps
   plan; near-tie → keep current; margin/hysteresis (no flip-flop). Then a before/after
   batch with root-cause tracing of every diff, per the engine-change-verification
   rigor this project already requires for `ai/` changes — surfaced to the user via
   AskUserQuestion, not decided unilaterally.
5. Dead-IGL calling + comms relaxation (§5), as a **separate commit** from step 4: dead
   IGL calls from reports only; a leakage test (moving an enemy nobody can see must not
   change the dead IGL's call); `DECISIONS.md` entry; its own before/after batch.
6. Pool switch (§7) + coverage batches + pilot tooling. Per-map/site/side coverage:
   every eligible T plan plants or releases utility; CT setups and retakes produce
   outcomes, reported honestly (§8). Tuning harness + payoff-matrix generator built and
   run once as a labeled pilot only.

## 10. Testing plan

- Java/Python full suites, Javadoc on every new public class/method/record component
  (`CLAUDE.md` rule), `:batch:jar`, `:tools:desktopSmokeCheck` for the new editor view.
- Determinism: identical event/input hashes across serial, parallel-independent-series,
  and replay on the templated active pool. The new RNG draw (§4.3) shifts every
  existing diagnostic hash — documented as an expected consequence, not hidden, per
  this project's determinism rules (`CLAUDE.md` "Determinism" section: RNG consumed in
  fixed order per tick, single instance, no parallelism inside a match — all preserved,
  just one more draw in the sequence).
- Before/after batch comparisons with root-cause tracing for build-order steps 4 and 5
  specifically (the two behavior-changing `ai/`/`perception/` steps).
- Gate 2 exit evidence, updated into `docs/j/THROUGH-J-COMPLETION.md`'s gate 2
  checkboxes with evidence links: real-loader/phase-plan validation; readable round
  logs showing scored IGL calls with reasons; actual viewer playback per map/site/side.

## 11. Self-review

- **Placeholders:** none — every section either states a concrete mechanism or
  explicitly defers to gate 4/a named follow-up.
- **Internal consistency:** §3.1's push templates omitting utility-ready waits matches
  §1's "throw on the way, push through enemy util"; §4.1's "cross-template only"
  scoping matches §3.1's `followUps` declaration and doesn't disturb the existing
  `CallPredicate` intra-template transitions verified in §4.1.
- **Scope:** this is one gate-2 design, not several independent projects — analyzer,
  templates and IGL calling are each meaningless without the others for this gate's
  goal (name a tactic once, make it playable on any map, let the IGL actually decide).
  Build order (§9) still lets each land and be verified independently.
- **Ambiguity resolved explicitly:** entry clustering by walkable-adjacency, not a
  tuned distance metric (§2.2); control-point threshold produces an explicit "none"
  rather than always picking a zone (§2.3); derived-zone namespacing to avoid collision
  with authored zones (§2.8); margin-based tie-break always favoring "keep current"
  (§4.4).
