# Map knowledge engine seam — audited approval proposal

Date: 2026-10-11. Audited source: `20159839152b97a550c247c925e28850e96a899a`.
Status: **proposal only; no engine implementation or protected-file approval**.

This is Task 10 of [Step 3](../plans/2026-10-11-manager-step-3-development-training.md), under [the approved manager design §6](2026-10-11-manager-step-3-4-design.md). It supplies the concrete review surface for a later 3B implementation. Formulas and signatures below are proposed decisions for owner review, not an assertion that the earlier design already approved them. Task 9's 3A acceptance is independent and still pending at this audit. No Step 4 work is included.

## 1. Decision required before implementation

Approve or revise the bounded **inference-count and utility target-resolution** scope below, including the exact coefficients and protected AI files. The engine has neither an opponent arrival-time estimator nor a physical lineup/miss model. Accepting target-resolution as the initial utility-precision representation, and deferring arrival-time inference, are explicit owner scope decisions. They do not satisfy the literal three-mechanic vision in `roadmap.md:262` by themselves. If the owner requires all three before Step 3 completion, a separate arrival-estimator design must precede completion; this plan must not silently substitute call-delivery speed, movement speed, or combat reaction time.

Permission requested by this package is limited to future edits of `engine/ai/InformationUrgencyConsideration.java`, `engine/ai/UtilityPlanner.java`, and `engine/ai/TacticalAi.java`, creation of internal `engine/ai/MapKnowledgeInference.java`, and their tests. No `combat/` or `perception/` implementation edits are proposed. Paths in this paragraph are relative to `engine/src/main/java/io/github/unofficialret3/cssim/`. `CLAUDE.md` and the supplied AGENTS instructions explicitly protect all three areas. Owner approval of the written proposal must be recorded before an implementer starts; producing these documents does not confer it.

## 2. Constraints

- Java 25; existing Gradle/JUnit/JavaFX and existing JSON parser/writer; no new library or SQLite.
- Engine remains dependency-free; one match RNG, fixed consumption order, no additional match draw or RNG instance.
- Knowledge is finite double 0–100, neutral 50; no rounding except the explicitly proposed target-resolution formula.
- No changes to Aim, Reaction, GameSense, other attributes, combat coefficients, movement, route budget, map geometry, atlases, or observation visibility.
- Immutable setup snapshots; replay reads recorded knowledge, never the current career. Unknown/missing map identity is rejected.
- Neutral 50 preserves old event hashes, content hashes, manifests, replay bytes and manager snapshot hashes for otherwise identical inputs.
- No win-rate guarantee. Technical pass is not balance acceptance, full Step 3 completion, or Gate 6 sign-off.
- Public classes/methods/record components require full Javadoc; internal visibility needs a reason.

## 3. Read-only audit and actual seams

All paths in this table abbreviate the common Java prefix `src/main/java/io/github/unofficialret3/cssim/`; line numbers identify audited code, not future patch offsets.

| Area | Actual call site | Finding and proposed use |
|---|---|---|
| Map architecture | `roadmap.md:252`, `:262`; `engine/.../engine/core/MatchSetup.java:13` | Map identity exists. Legacy MatchSetup is only MapId; it is not the full roster snapshot or replay codec. Keep its shape unchanged. |
| Input | `engine/.../engine/core/RoundSetup.java:41`, `:125`; `FullMatchSetup.java:22` | PlayerSetup has skills/disposition/IGL but no knowledge. FullMatchSetup requires stable attributes across maps; map knowledge must be allowed to differ by map. |
| Elimination inference | `engine/.../engine/perception/BeliefState.java:206`; `engine/.../engine/ai/InformationUrgencyConsideration.java:34`; `Peek.java:5` | stillUnaccounted sums decayed known beliefs; informationUrgency consumes it for action scoring. BeliefState's old “not wired” Javadoc is stale; actual caller wins. Adapt this one consumer, without changing shared belief confidence or contact expectation. |
| Shared belief decay | `engine/.../engine/perception/BeliefState.java:138`, `:165`; `engine/.../engine/core/RoundSimulator.java:827`; `GeometryFacingPlanner.java:321` | Used by contact expectation/facing as well as decisions. Globally changing decay or effective GameSense would spread into duels and navigation. Excluded. |
| Opponent timing | `engine/.../engine/map/analysis/TravelTimeField.java:10`; `ContactPointComputer.java:25`; `engine/.../engine/ai/GameplanPhaseExecutor.java:297` | Geometry analysis computes travel/contact timings. No player knowledge-conditioned enemy arrival estimate was found. Phase calls currently use fixed five-tick delivery, not enemy timing inference. Excluded, explicitly unresolved. |
| Utility candidate generation | `engine/.../engine/ai/TacticalAi.java:1124`, `:1142`, `:1161` | Threats come from decayed zone beliefs, capped five static zone samples; own allies are observable. Pass this player's knowledge to the planner without touching threat confidence, sample cache, inventory or action enumeration. |
| Utility target precision | `engine/.../engine/ai/UtilityPlanner.java:38`, `:43`, `:58`, `:76` | Stable origin/ring/threat-cell search; direct static LOS; maximizes benefit with friendly costs, reservation and requested-zone factors. Bounded coarser ranking below 50 and local refinement above 50 fit this seam. |
| Throw execution | `engine/.../engine/ai/TacticalAi.java:1392`, `:1402`; `engine/.../engine/core/RoundSimulator.java:305`, `:327`; `engine/.../engine/utility/GrenadeFlight.java:6`, `:33` | Smoke/flash land exactly at selected cell after deterministic delay; no ballistic arc, miss, RNG or authored lineup. Target-resolution is a proposed abstraction, not an existing physical precision mechanic. Molotov is unsupported in equipped play; exclude it. |
| Round copying | `engine/.../engine/core/Engine.java:555`, `:606`, `:1045`, `:1193`, `:1224`; `StandardRound.java:59` | Copies occur for tactics, side changes, repeated rounds, OT/map transitions. Knowledge must survive all round copies; local identity, not side/spawn, owns the value. |
| Runtime bridge | `engine/.../engine/core/Engine.java:958`; `RoundSimulator.java:152` | Simulator is assembled with round/map/driver. Add immutable knowledge constructor input plus validated per-player accessor; keep old constructor neutral. No Player/PlayerSetup expansion required. |
| Content hash | `engine/.../engine/replay/RoundContent.java:24`, `:38` | Hash appends PlayerSetup list text. Adding a PlayerSetup component would change even neutral legacy hashes. Separate RoundSetup payload avoids that trap; neutral path retains exact old hash body. |
| Round replay | `engine/.../engine/replay/ReplayWriter.java:73`; `ReplayLoader.java:105`, `:131`, `:139` | Current single-round schema 3 stores players and checks content hash. Knowledge requires versioned transport plus explicit legacy reconstruction. |
| Series replay | `engine/.../engine/replay/FullMatchManifest.java:29`, `:46`; `FullMatchReplay.java:35`, `:95`, `:128` | Current manifest/series schemas 2 contain hashes of externally supplied round templates, not self-contained career players. Knowledge must be recorded per map; retaining frozen other career content remains required. |
| Career bridge | `manager/.../manager/match/ManagerMatchAdapter.java:26`, `:35`, `:61`; `PreparedMatch.java:17`; `manager/.../manager/development/DevelopmentState.java:15` | Adapter freezes seven maps and explicit local→career IDs. Development currently stores seven values in its own map-ID order. Join by map ID and mapped career ID, not pool index. Snapshot digest already includes manifest. |
| Snapshot validation/start | `manager/.../manager/season/SeasonCoordinator.java:119`; `SeasonRunner.java:65`; `viewer/.../viewer/ManagerController.java:116` | Validate knowledge against current development only when accepting StartMatch. Headless/human callers must both provide development. Restart uses frozen PreparedMatch. |
| Playback | `batch/.../batch/MatchSession.java:57`, `:177`; `MatchInputs.java:135` | Playback resolves external templates, then drives saved journals; save/restart must use frozen setup. Current career cannot supply replacement knowledge. |

The broad audit command was `rg -n 'infer|inference|timing|lineup|precision|gameSense' engine/src/main/java/io/github/unofficialret3/cssim/engine` (exit 0). Follow-up searches covered all RoundSetup/PlayerSetup constructors, setup hashing, replay schema checks, RNG users, utility planning/execution, and manager snapshot callers. This is evidence of audited paths, not RED/GREEN or feature correctness. No `BUILD SUCCESSFUL` claim follows from rg. Task 10's contradictory sample expectation is superseded by its explicit documentation-only requirement.

## 4. Proposed immutable domain and transport

New `engine/core/MapKnowledge.java`:

```java
public record MapKnowledge(MapId mapId, List<Entry> players) {
    public record Entry(PlayerId playerId, double value) { }
    public static MapKnowledge neutral(MapId mapId, List<PlayerId> players);
    public double value(PlayerId playerId);
    public boolean isNeutral();
}
```

Policy constant: `public static final String POLICY = "map-knowledge-v1"`. Canonicalize entries in ascending PlayerId; reject duplicate IDs, nulls, nonfinite/out-of-range values. Do not hardcode map names into engine; a MapId must match its supplied GridMap and resolve in the caller's pool. `RoundSetup` appends `MapKnowledge mapKnowledge` after `tactics`; retain existing 5/6/7-argument constructors delegating to neutral. Its canonical constructor requires exact player-ID coverage and matching map ID; no absent value defaults in the new explicit payload. Unknown player lookup throws IllegalArgumentException; null reference throws NullPointerException. `MapKnowledge.neutral` is the sole compatibility fill path, never an unknown-map fallback.

New `RoundSetup withMapKnowledge(MapKnowledge replacement)` copies all original fields/order. Do not change PlayerSetup or MatchSetup fields/toString, or reconstruct skills as modified values. FullMatchSetup allows different knowledge per map while retaining existing player/attribute checks. Every Engine RoundSetup reconstruction passes the source mapKnowledge, including side swaps and committed tactics. Simulator adds the overload `RoundSimulator(Engine, RoundState, GridMap, List<SightBlocker>, WeaponDefinition, RoundDriver, MapKnowledge)`; old six-argument constructor supplies neutral for its round players. Validate map and exact player coverage before assignment. Public `double mapKnowledgeOf(PlayerId playerId)` returns the frozen value. No callback to manager and no mutable setter.

## 5. Proposed bounded mechanics

### Inference count: one consumer only

New package-private `engine/ai/MapKnowledgeInference.java` with `static double unaccounted(double legacyUnaccounted, int aliveCount, double knowledge)`; restricted because only information-urgency scoring owns this approximation. Arguments finite; count positive; unaccounted in [0,count]; knowledge in [0,100], otherwise IllegalArgumentException. At exactly 50 return legacyUnaccounted immediately. Otherwise:

```
accounted = aliveCount - legacyUnaccounted
factor = 0.8 + 0.004 * knowledge
result = max(0, min(aliveCount, aliveCount - accounted * factor))
```

InformationUrgencyConsideration keeps its existing simulator-null and zero-enemy branches, obtains legacy count exactly as before, applies this helper using simulator.mapKnowledgeOf(player.id()), then divides by aliveCount exactly as before. With five enemies and legacyUnaccounted=3: knowledge 0→3.4, 50→3, 100→2.6. No observed enemies gives 5 at every knowledge. This adjusts reliance on existing elimination evidence, never creates a location or reads hidden positions. It is a deliberately narrow inference-quality proxy; higher confidence is not proof of better truth estimation or higher win rate. No shared BeliefState mutation and no direct DuelModel effect.

### Utility target-resolution, smoke and flash only

Add final `double knowledge` argument to UtilityPlanner.plan; keep the old package-private signature delegating with 50. TacticalAi supplies simulator.mapKnowledgeOf(player.id()). Knowledge 50 uses the existing loop and floating-point operations exactly, including stable `>` tie behavior.

Let v(c) be the current complete candidate score (including reservations, inventory and requested-zone multiplier). Below 50, compare `rank(c)=floor(v(c)/q)*q`, where `q=(50-knowledge)/500` (maximum 0.1); store the original v(c) in Plan.value. Compare only candidates with v(c)>0 and initialize winner rank to −1, so a positive candidate whose rounded rank is zero remains eligible; ties keep the first positive legacy candidate. Preserve the legacy origin/zero result if no candidate has positive v. Thus ranking loses at most one quantum, never invents positive utility or bypasses safety.

Above 50, first choose the exact legacy winner, then inspect `n=floor(8*(knowledge-50)/50)` adjacent cells around that winner in offset order `(-1,-1),(0,-1),(1,-1),(-1,0),(1,0),(-1,1),(0,1),(1,1)`. n ranges 0…8. Deduplicate; require in bounds, walkable, zoned, direct static LOS from thrower, and distance from thrower ≤20 cells for added cells. Score each by the exact same v; replace only on strictly higher value. No refinement if legacy value is zero. Existing legacy candidates are not filtered by the new radius rule. At 100 at most eight added cell evaluations; at 50 none. At 75 exactly four. Candidate action count/order and RNG draw sites remain unchanged. Fractional training can cross discrete resolution thresholds; disclose plateaus, do not round stored knowledge.

Controlled planner fixtures must show k=0 choosing an earlier candidate in the same 0.1 bucket despite a later slightly better candidate; k=50 chooses that better legacy candidate; k=100 finds a feasible neighbouring improvement missed by the legacy stencil. This is required observable mechanical effect, not an assumed full-match win-rate effect. Throw physics and effect durations/radii stay unchanged.

### Timing gap and stochastic contract

There is no proposed opponent timing implementation. Do not route knowledge into GrenadeFlight, CALL_DELIVERY_DELAY_TICKS, CombatTiming, movement or shared decay as a surrogate. Those have different meanings.

The helpers take no RNG. Leave original RNG call sites, ordering and action candidate counts intact. For nonneutral knowledge, later decisions/outcomes can change and existing branch-dependent downstream draws may diverge; promising globally equal draw counts across different matches would be false. Identical setup/seed stays deterministic, and neutral execution must reproduce the entire old stream. Observers remain read-only and the shared four-query RouteBudget is unchanged.

## 6. Content identity and backward replay compatibility

`RoundContent.hash` must execute its current serialization verbatim for all-neutral payloads. For nonneutral payloads only, append after the legacy body `map-knowledge-v1\n`, then canonical JSON and `\n` before digesting. Canonical JSON keys: `policy`, `mapId`, `players`; entry keys `playerId`, `value`; IDs sorted ascending, values unrounded. Introduce public `MapKnowledgeJson.encode(MapKnowledge): Map<String,Object>` and `decode(Object): MapKnowledge` in engine/replay; strict exact fields, policy, numeric finite bounds, duplicate rejection. RoundContent hashes the same encoding as transport. Neutral omission is an explicit v1 compatibility rule, not failure to pin future policies; any new mechanics policy needs a separate reviewed version.

| Transport | Existing neutral form retained | New nonneutral form |
|---|---|---|
| Single-round replay | schema 3, exact old key order/bytes, loader constructs neutral | schema 4, add required `mapKnowledge` after `contentHash`; all other fields/policy/journal unchanged |
| FullMatchManifest | schema 2 when every map neutral, exact old bytes | schema 3; each ordered mapPool entry is `mapId`, `contentHash`, `mapKnowledge`; include complete ten-player payload even for neutral maps in a mixed pool |
| FullMatchReplay | schema 2 for neutral setup, exact old bytes | schema 3; nested manifest must be schema 3; existing pressurePolicy and journals retained |

New readers accept the paired old/current formats, rejecting mismatched outer/nested versions, missing new payloads, unknown policies, map IDs, player omissions/duplicates, or changed content. For legacy manifest schema 2, replace any knowledge on caller-supplied templates with explicit neutral **before** verifying their old hash. For schema 3, replace only caller-supplied knowledge with recorded payload, validate map/player coverage, then verify recorded hash. Other external content, including frozen career attributes/disposition/IGL/tactics, still must match exactly: replay remains externally content-checked, not self-contained. Changed current-career attributes must cause rejection, not regeneration of an old replay with new values. A round schema 3 similarly reconstructs neutral before hash verification.

Pre-J09 round schemas 1/2 and series/manifest schema 1 are already rejected and require their pinned engines (`ReplayLoader:106`, `FullMatchReplay:133`). This proposal preserves that rejection; it does not claim compatibility with every historical engine generation. “Old replays get 50” means the immediately supported pre-3B schemas 3/2/2, not silently reviving incompatible pre-J09 behavior.

## 7. Manager integration and snapshot ownership

Add overload `ManagerMatchAdapter.prepare(WorldState world, DevelopmentState development, Fixture fixture, Optional<ClubId> controlledClub, MatchInputs base, long revision)`. Keep old overload as an explicitly documented neutral legacy/test compatibility path. Official SeasonRunner and ManagerController must call the new one with state.development(). Require exact development map-ID set equality with the seven-map pool (order may differ) and all mapped players present. For every template player, resolve `mapping.get(old.id())`, then development.player(careerId), then knowledge at `development.mapIds().indexOf(template.map().mapId().value())`. Reject missing identity before index access. Do not infer career identity from side or assume different maps share list indices. Build MapKnowledge for every map before veto; never fetch development at map start.

SeasonCoordinator.validateSnapshot validates that same join against each setup map's knowledge at StartMatch. Forged nonneutral payload plus recomputed snapshot hash must still be rejected. After StartMatch, replay/restart uses the immutable PreparedMatch and needs no live-development validation. Changes in training, roster order, or current development affect only future snapshots. SnapshotHash already incorporates FullMatchManifest.write; preserve old neutral bytes and include new knowledge for nonneutral snapshots. No new duplicate mutable snapshot state.

After implementation/acceptance, replace the two misleading inactive labels in TrainingPane:19 and RosterPane:50 with: “Map knowledge affects inference and utility target selection. Enemy arrival-time estimation is not implemented. Load and morale affect training only.” Preserve the other training restrictions in TrainingPane. Until that implementation is approved and verified, retain current inactive wording. No Step 4 feature is part of this package.

## 8. Evidence required from later implementation

Capture pre-change supported single-round and series replay JSON, content hashes, event hashes and setup hashes from an isolated baseline checkout **before** changing codecs. Include seven forced-map BO1s, one active-pool BO3, mixed per-player knowledge/side swap/OT/prefix cases, and one genuine manager snapshot/replay before and after development. Use existing retained Gate 5 signatures as independent baseline anchors; e.g. `docs/j/gate5/evidence/final-bo1-map1__cohort__signatures.json` records seed 4240011000 event hash `6ac22889f13bd87e3f92de8bb4a5e007f7d72348ef8c307b19f06f65183ed4ec`. Reproduce its pinned setup/protocol; the seed alone is not sufficient. Raw Gate 5 replays live outside this worktree under generated output per its report; do not claim they were loaded here.

Require exact neutral baseline identity and legacy/new playback tests; input rejection; controlled 0/50/100 mechanics; map/player/snapshot isolation; all reconstruction paths including halftime/OT; no extra RNG calls; unchanged observer/route-budget tests; Java/Javadoc/module checks. Nonneutral smoke/flash target tests must cover walls, map edges, ties, requested zones, reservations, friendly costs, no beliefs and zero opportunity. Report balance/behavior evidence separately. A failure blocks completion, never triggers rebaselining legacy goldens. Cross-platform determinism requires actual platform evidence; a local run cannot claim it.

Owner review must explicitly resolve the reduced mechanics scope and coefficients before implementation, then human review of behavior before any Step 3 completion claim. This audit ran only read/search/document checks; no feature tests or hash equivalence were executed.
