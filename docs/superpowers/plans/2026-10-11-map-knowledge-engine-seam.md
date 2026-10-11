# Map Knowledge Engine Seam Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** After explicit owner approval, freeze and replay per-map knowledge and apply bounded inference-count and utility target-resolution effects while preserving neutral behavior.

**Architecture:** Add immutable engine-owned knowledge alongside RoundSetup players, retain legacy neutral serialization, and pass knowledge through existing round assembly into two AI consumers. Manager snapshots join map IDs and career IDs before veto. Opponent arrival-time estimation remains a separately approved scope decision, not an implemented mechanic.

**Tech Stack:** Java 25, existing Gradle/JUnit/JavaFX, existing engine JSON codecs; no added dependencies.

**Spec:** [2026-10-11-map-knowledge-engine-seam-design.md](../specs/2026-10-11-map-knowledge-engine-seam-design.md)

## Global Constraints

- Java 25; existing Gradle/JUnit/JavaFX and existing JSON parser/writer; no new library or SQLite.
- Engine remains dependency-free; one match RNG, fixed consumption order, no additional match draw or RNG instance.
- Knowledge is finite double 0–100, neutral 50; no rounding except the explicitly proposed target-resolution formula.
- No changes to Aim, Reaction, GameSense, other attributes, combat coefficients, movement, route budget, map geometry, atlases, or observation visibility.
- Immutable setup snapshots; replay reads recorded knowledge, never the current career. Unknown/missing map identity is rejected.
- Neutral 50 preserves old event hashes, content hashes, manifests, replay bytes and manager snapshot hashes for otherwise identical inputs.
- No win-rate guarantee. Technical pass is not balance acceptance, full Step 3 completion, or Gate 6 sign-off.
- Public classes/methods/record components require full Javadoc; internal visibility needs a reason.

## Review Focus

- Reordered development maps and nonsequential local player IDs must retain correct career ownership; Task 4 tests permute both.
- Halftime/OT/tactic reconstruction must preserve knowledge by identity across sides; Task 2 tests every Engine copy path.
- Caller-supplied nonneutral templates must not contaminate old replays, nor current career attributes silently replace frozen content; Task 3 tests both.
- Edge/wall/refinement ties and rounded-to-zero utility scores must never invent feasible or positive utility; Task 5 tests these conditions.
- A recomputed snapshot hash must not authorize mismatched development data or mutate an active match; Task 4 tests forged start and frozen restart.

---

## Execution gate and file conventions

**Do not execute any implementation task until the owner approves the written spec**, including the reduced scope (no enemy arrival-time estimator, target resolution instead of physical lineups), proposed coefficients/version formats, the three existing protected AI files, and the new internal MapKnowledgeInference helper. Controller obtains and records that decision. This document is a proposal prepared by Step 3 Task 10; its checkboxes are all future work. The chosen session method is SDD; do not ask again for method selection. An owner request for all three roadmap mechanics requires revising the spec/plan first.

For exact file paths below, expand these fixed repository-relative prefixes (no discovery or guessed package location):

- `E/` = `engine/src/main/java/io/github/unofficialret3/cssim/engine/`
- `ET/` = `engine/src/test/java/io/github/unofficialret3/cssim/engine/`
- `M/` = `manager/src/main/java/io/github/unofficialret3/cssim/manager/`
- `MT/` = `manager/src/test/java/io/github/unofficialret3/cssim/manager/`
- `B/` = `batch/src/main/java/io/github/unofficialret3/cssim/batch/`
- `BT/` = `batch/src/test/java/io/github/unofficialret3/cssim/batch/`
- `V/` = `viewer/src/main/java/io/github/unofficialret3/cssim/viewer/`
- `VT/` = `viewer/src/test/java/io/github/unofficialret3/cssim/viewer/`

These prefixes only shorten this document; stage actual expanded paths. Each task ends with its own test/review/commit gate. Do not commit unrelated edits such as the pre-existing gradlew.bat modification. Do not modify main, merge, push, regenerate maps or claim Step 4 delivery.

## Task 1: Capture the pre-change compatibility oracle

**Files:** Create `BT/MapKnowledgeCompatibilityTest.java`; create `batch/src/test/resources/map-knowledge-v1/legacy.json`; create `MT/match/ManagerMapKnowledgeCompatibilityTest.java` and `manager/src/test/resources/map-knowledge-v1/legacy-manager.json`; create `docs/manager/map-knowledge/BASELINE.md`.

**Interfaces:** Consumes existing MatchInputs/MatchSession/FullMatchManifest/RoundContent and replay codecs. Produces a versioned fixture file recording setup selector, seed, accepted journals, supported legacy replay JSON, event/content/manifest/snapshot hashes and baseline commit; no new engine API.

- [ ] Record owner approval and exact scope in BASELINE.md, pin the unmodified implementation baseline commit, use an isolated checkout, and read Gate 5 `evidence/PROTOCOL.json` and retained source/content pins before choosing fixture constructors. Keep actual setup data/provenance sufficient to reconstruct every expected hash.
- [ ] Add `legacyFixturesReproduceBaseline`: seven forced-map BO1s (Map1–Map7), one BO3, one single round, and one manager-derived frozen snapshot in the separate manager compatibility test (manager already depends on batch; never add a reverse dependency). Assert exact event hashes, replay JSON bytes, manifest JSON bytes, content hashes and snapshot hashes from the baseline output; save schema 3 round and schema 2 series JSON. Capture supported prefix replay as well as terminal replay. Use existing MatchSession driving conventions, no fabricated match result. Keep fixture generation outside the assertion path; tests must never overwrite expected outputs.
- [ ] Run `./gradlew :batch:test --tests '*MapKnowledgeCompatibilityTest' :manager:test --tests '*ManagerMapKnowledgeCompatibilityTest'` on the pinned unchanged engine. Expected: BUILD SUCCESSFUL and all baseline assertions pass. This capture is characterization, not a fake failing feature test. A retained Gate 5 anchor with reproducible matching setup must agree; explain content mismatches rather than replacing history.
- [ ] Record commands/runtime/identities and fixture provenance in BASELINE.md. Commit only these Task 1 files as `test: capture pre-seam map knowledge compatibility fixtures`.

## Task 2: Add immutable map input and preserve lifecycle identity

**Files:** Create `E/core/MapKnowledge.java`, `ET/core/MapKnowledgeTest.java`, `ET/core/MapKnowledgeLifecycleTest.java`. Modify `E/core/RoundSetup.java` (audited :41), `E/core/Engine.java` (:555, :606, :958, :1045, :1193), `E/core/RoundSimulator.java` (:152). FullMatchSetup and StandardRound are reviewed consumers; no production changes are necessary unless a test exposes an actual lost payload.

**Interfaces:** Produces exact Spec §4 MapKnowledge record/Entry/POLICY, neutral/value/isNeutral methods; appended RoundSetup.mapKnowledge component and withMapKnowledge method; seven-argument simulator constructor and mapKnowledgeOf accessor. Existing constructors remain source compatible and neutral.

- [ ] Add failing `neutralAndExplicitCoverage`, `rejectsInvalidKnowledgeAndIdentity`, `sideSwapOtAndTacticCopiesPreserveKnowledge` tests. Assert neutral value is 50.0; explicit fractional 73.125 survives; values −0.1/100.1/NaN/infinities fail; duplicate/omitted/extra IDs and map mismatch fail. Build ten distinct values keyed to IDs, verify them after normal round transition, halftime, OT, map change and accepted tactic-choice copying; another map may hold different values. Mutating input lists must not mutate setup.
- [ ] Run `./gradlew :engine:test --tests '*MapKnowledgeTest' --tests '*MapKnowledgeLifecycleTest'`. Expected initial failure: missing new APIs/constructor, not unrelated test errors.
- [ ] Implement Spec §4 exactly, canonicalizing entries ascending by PlayerId but preserving original RoundSetup player order. Pass payload through every `new RoundSetup` in Engine and into simulator construction. Keep Player, PlayerSetup, MatchSetup unchanged; constructor compatibility creates neutral values only from an already known map/roster. Validate simulator map/player coverage as well as setup coverage.
- [ ] Run the focused engine tests and Task 1 characterization. Expected: BUILD SUCCESSFUL, exact neutral baseline preserved before mechanics are wired. Assert no new serialization/hash dependence on RoundSetup.toString or hashCode with `rg -n 'setup.toString|setup.hashCode|RoundContent.hash|new RoundSetup' engine/src/main/java batch/src/main/java manager/src/main/java` and inspect results.
- [ ] Stage only Task 2 production/test files; commit `feat(engine): freeze per-map player knowledge in round setups`.

## Task 3: Version knowledge transport without changing neutral bytes

**Files:** Create `E/replay/MapKnowledgeJson.java`, `ET/replay/MapKnowledgeReplayTest.java`. Modify `E/replay/RoundContent.java`, `ReplayWriter.java`, `ReplayLoader.java`, `FullMatchManifest.java`, `FullMatchReplay.java`; extend `BT/MapKnowledgeCompatibilityTest.java`. Update existing replay test expected-version assertions only where they test nonneutral new formats; never replace neutral goldens.

**Interfaces:** Produces public `MapKnowledgeJson.encode(MapKnowledge): Map<String,Object>` and `decode(Object): MapKnowledge`. Existing public replay/manifest signatures remain unchanged. Consumers receive fully reconstructed RoundSetup values from recorded transport, with external non-knowledge content verified.

- [ ] Add failing tests `neutralWritesOldBytes`, `legacyReadsIgnoreSuppliedKnowledge`, `nonneutralAllMapRoundTrip`, `unknownMapAndPolicyReject`, `missingDuplicatePlayerReject`, `mixedSchemaReject`, `currentAttributesCannotReplaceFrozenContent`, and `prefixRestartKeepsRecordedKnowledge`. Assert exact old bytes/hashes at 50; schemas 4/3/3 for nonneutral round/manifest/series; every map/player including neutral maps in mixed pools round-trips; a changed nonneutral value changes content and setup hash. Old schema receives 50 even if caller template knowledge is 100. Pre-J09 formats still reject explicitly.
- [ ] Run `./gradlew :engine:test --tests '*MapKnowledgeReplayTest'`. Expected failure: missing codec/version/payload behavior. Record actual failure.
- [ ] Implement strict encoding/decoding and version dispatch from Spec §6. RoundContent retains its old body and player textual representation verbatim; append policy plus canonical payload only for nonneutral. Neutral writers emit the old versions and exactly old key order. New manifest read overlays recorded knowledge on supplied frozen templates before hash verification; old manifest read overlays neutral first. Require matching outer/nested version pairing, map equality and roster coverage; do not weaken any other hash/policy/content checks.
- [ ] Run `./gradlew :engine:test --tests '*MapKnowledgeReplayTest' --tests '*Replay*Test' --tests '*FullMatchManifestTest' :batch:test --tests '*MapKnowledgeCompatibilityTest'`. Expected BUILD SUCCESSFUL with all legacy neutral fixture bytes/hashes exact and supported saved prefix restart intact. Whole-match tests must drive recorded inputs, not compare serialization alone.
- [ ] Stage only Task 3 files; commit `feat(replay): persist map knowledge with neutral legacy compatibility`.

## Task 4: Freeze career knowledge for all maps before veto

**Files:** Modify `M/match/ManagerMatchAdapter.java`, `M/season/SeasonCoordinator.java`, `M/season/SeasonRunner.java`, `V/ManagerController.java`. Create `MT/match/ManagerMapKnowledgeSnapshotTest.java`; extend existing `VT/ManagerControllerTest.java`.

**Interfaces:** New adapter overload exactly `prepare(WorldState, DevelopmentState, Fixture, Optional<ClubId>, MatchInputs, long): PreparedMatch`. Original overload remains explicitly neutral compatibility API. PreparedMatch and snapshotHash signatures unchanged; replay loading keeps consuming its frozen MatchInputs.

- [ ] Add failing `allSevenMapsJoinByCareerAndMapId`, `officialStartRejectsForgedKnowledge`, `activeRestartIgnoresLaterDevelopment`, `headlessAndViewerPassDevelopment`, `neutralSnapshotHashUnchanged` tests. Permute development map order; assign distinct fractional knowledge per player/map; swap roster selection and use nonsequential template IDs. Assert join via local→career mapping. Missing/unknown map/player fails without active state changes. Recompute snapshot hash after maliciously changing knowledge; StartMatch must still reject. Train another immutable career state after a saved PreparedMatch, then replay/restart the saved session and assert unchanged setup/hash; next snapshot changes only corresponding map/player value.
- [ ] Run `./gradlew :manager:test --tests '*ManagerMapKnowledgeSnapshotTest' :viewer:test --tests '*Manager*ControllerTest'`. Expected failure: missing overload/current callers ignore development.
- [ ] Implement Spec §7. Validate exact seven-map identity set, resolve values by IDs, populate every map before veto. Update both official preparation call sites and SeasonCoordinator validation. Keep active snapshots immutable and avoid additional manager→engine dependency or live callbacks. Preserve old neutral digest bytes through unchanged snapshotHash algorithm.
- [ ] Run the focused tests plus `./gradlew :manager:test :viewer:test`. Expected BUILD SUCCESSFUL. Drive one real completed manager series through save/replay using its frozen inputs, then apply a development change and repeat playback from the saved snapshot. Current-career attributes are not a replacement for frozen replay content.
- [ ] Stage only Task 4 files; commit `feat(manager): snapshot career map knowledge before series veto`.

## Task 5: Wire bounded inference and utility precision, verify and label accurately

**Files:** Create `E/ai/MapKnowledgeInference.java`, `ET/ai/MapKnowledgeInferenceTest.java`, `ET/ai/MapKnowledgeUtilityTest.java`. Modify protected `E/ai/InformationUrgencyConsideration.java`, `E/ai/UtilityPlanner.java`, `E/ai/TacticalAi.java`; modify `V/TrainingPane.java`, `V/RosterPane.java`. Extend `BT/MapKnowledgeCompatibilityTest.java`; create `docs/manager/map-knowledge/VERIFICATION.md`.

**Interfaces:** Package-private inference helper `unaccounted(double, int, double): double`. UtilityPlanner.plan existing arguments plus final `double knowledge`, old overload delegates 50. TacticalAi forwards simulator knowledge; no other attribute/AI weighting interface changes.

- [ ] Verify recorded owner approval covers these three exact existing protected files, the new internal MapKnowledgeInference helper, and Spec §5 constants. If not, stop before edits and return the concrete package to controller; never infer approval from the existence of this plan.
- [ ] Add failing inference tests: `(3,5,0)≈3.4`, `(3,5,50)==3` bit-exact, `(3,5,100)≈2.6` within 1e−12; `(5,5,k)==5` for 0/50/100; bounds/invalid arguments; direct InformationUrgency score changes with controlled beliefs, but stored beliefs/contact expectation/attributes do not. Null-simulator and zero-enemy paths stay existing constants.
- [ ] Add failing utility tests from Spec §5. Use deterministic geometry/threat fixtures with score bucket ties: at k0 an earlier lower-v positive candidate wins a shared 0.1 bucket; k50 picks higher-v legacy candidate; k100 chooses a strictly better valid neighbouring target absent from legacy candidates. Assert k75 checks four offsets and k100 at most eight, floor threshold behavior, unchanged action kind count/order, original unrounded Plan.value, no positive throw when legacy opportunity is zero, no hidden-position access, fixed tie order, LOS/wall/boundary rejection, reservation/friendly/requested-zone scoring reuse. Retain existing UtilityPlannerRequestedZone and TacticalAiUtilityObjectiveIsolation tests.
- [ ] Run `./gradlew :engine:test --tests '*MapKnowledgeInferenceTest' --tests '*MapKnowledgeUtilityTest'`. Expected failure: missing helper/signature and no knowledge effects. Fixture geometry must first demonstrate its legacy target/score assumptions; do not fabricate expected opportunities.
- [ ] Implement exact Spec §5 formulas and neutral early branches. Extract only the existing complete utility score into a private helper for identical reuse, preserving arithmetic order. Add bounded refinement after finding the legacy winner, retain best score on strict improvement only. Keep threats, grenade effects, throw execution, global GameSense, noise and RNG calls unchanged. Update the two UI notes to Spec §7 text while preserving training restrictions.
- [ ] Run focused AI tests and `./gradlew :batch:test --tests '*MapKnowledgeCompatibilityTest'`. Expected BUILD SUCCESSFUL and every old neutral byte/hash unchanged. Run two identical nonneutral setups and seeds through complete save/replay and compare event hashes; differing values need controlled mechanical effect, not a guaranteed match winner change. Audit `git diff` plus `rg -n 'rng|nextDouble|nextGaussian|nextInt|Math.random|ThreadLocalRandom' engine/src/main/java/io/github/unofficialret3/cssim/engine/ai` to confirm no added draws, reordered draw calls, or extra action candidates.
- [ ] Run final `./gradlew test :engine:javadoc :manager:javadoc :batch:javadoc :viewer:javadoc`. Expected BUILD SUCCESSFUL, no failing tests or new Javadoc errors; preserve evidence of existing warnings. Run existing route-budget/observer tests in this suite and review unchanged dependency declarations. Record exact commands/test counts, neutral old-replay hashes, nonneutral controlled effects, replay/prefix/halftime/OT/all-map coverage and remaining timing/lineup/balance gaps in VERIFICATION.md. Local pass is not cross-OS proof.
- [ ] Stage only Task 5 files; commit `feat(engine): apply approved map knowledge inference and utility resolution`. Complete independent task/branch review under the chosen SDD process. Obtain human behavior evaluation separately before any full Step 3 claim, using the recorded owner scope decision to determine whether a later arrival-estimator project remains required.

## Plan self-review and handoff

Spec §§1–2 are the execution gate/global constraints; §3 call sites map to Tasks 2–5; §4 to Task 2; §5 to Task 5; §6 to Tasks 1/3; §7 to Task 4 and final labels; §8 to characterization and final verification. Every Review Focus entry has an owning named test. There are no implementation steps for the absent arrival-time mechanic and no implicit authorization to add one. Task 1's characterization is explicitly a baseline capture; later tasks use real failing feature tests. No tests above were run by the documentation audit.

Review this concrete proposal before dispatch. Owner must decide the reduced mechanics scope, formulas and protected-file permission. The existing SDD execution choice is retained; a second method-selection question is unnecessary.
