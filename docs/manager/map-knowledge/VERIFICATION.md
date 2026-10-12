# Limited Step 3B map-knowledge verification

2026-10-13, isolated `manager/step3-4` checkout, Task 5 base `348a3fd`.
The owner's 2026-10-12 approval covers the exact inference-count and utility
target-resolution formulas in [the reviewed proposal](../../superpowers/specs/2026-10-11-map-knowledge-engine-seam-design.md#5-proposed-bounded-mechanics).
The recorded [approval and baseline](BASELINE.md) remain unchanged. This is technical
evidence; independent implementation and branch review are tracked separately. Human behavior/balance
acceptance, full Step 3/K completion, Gate 6 and actual cross-OS proof remain outstanding.
Enemy arrival-time estimation and physical grenade lineups/miss physics are deferred.
Step 4 has not started.

## Implemented mechanics and controlled effects

Only information-urgency scoring reads the new inference approximation. With five alive
enemies and two fresh confidence-1 observations, the legacy unaccounted count is 3:

| Frozen knowledge | Unaccounted count | Urgency score |
| --- | ---: | ---: |
| 0 | 3.4 | 0.68 |
| 50 | 3, bit-exact | 0.6 |
| 100 | 2.6 | 0.52 |

Without observations the count stays 5 at every knowledge. Null-simulator urgency remains
0.5; zero alive enemies remains 0. Stored beliefs, contact expectation, GameSense and all
other attributes remain identical. Finite/range checks precede the neutral early return.

Utility fixtures use real loaded geometry, static LOS, the existing 1600-unit flash range,
and the existing last-grenade factor 0.8. On a five-cell row, origin `(2,0)` and one
mass-0.1 threat at `(4,0)`, origin scores 0.0768 and the later threat cell scores 0.08.
Knowledge 0 chooses the first positive origin in their shared zero rank bucket;
knowledge 50 chooses `(4,0)`. `Plan.value` retains the unrounded actual score.
No positive score is manufactured from zero opportunity or missing beliefs.

With equal mass-0.1 threats at `(0,0)` and `(4,0)` and a requested zone only at `(1,0)`,
the legacy winner is `(2,0)`, value 0.1536. Knowledge 100 finds the valid neighbour
`(1,0)`, value 0.2304, absent from the legacy stencil. Reservation overlap reduces that
neighbour to 0.04608; opposing-facing friendly observations reduce it to
0.11636363636363636. Smoke uses the same complete score: requested-neighbour value
0.24, or 0.2181818181818182 with a moving ally's existing cost.

The bounded refinement fixture scores one legacy cell and exactly four added cells at
knowledge 75, eight at 100, none at 50 or 56.249, and one at 56.25. At 74.999 there are
three added evaluations. These floor thresholds create plateaus despite unrounded stored
knowledge. Offset order and strict score improvement preserve first ties and the fixed
legacy anchor. Tests reject walls, unwalkable/unzoned cells, map edges and added targets
beyond 20 cells, while preserving legacy diagonal targets beyond that radius. Real
TacticalAi tests keep the two actions ordered SMOKE then FLASH, forward knowledge, and
produce identical candidates after changing hidden enemy positions alone.

## TDD and executed commands

The controller owned every Gradle invocation. The implementer held mutations during
each run, read the completed XML and recorded counts before later runs overwrote them.

1. RED, before production edits:
   `./gradlew :engine:test --tests '*MapKnowledgeInferenceTest' --tests '*MapKnowledgeUtilityTest' :manager:test --tests '*DevelopmentViewTest'`.
   First attempt: exit 1, BUILD FAILED in 836 ms; expected missing helper/overload plus
   four missing test weapon imports. After correcting only imports, clean RED: exit 1,
   BUILD FAILED in 770 ms, 12 actionable tasks / 2 executed / 10 up-to-date.
   Engine compilation reports 18 missing-helper/overload errors only; manager's active
   projection assertion fails on the old false flag. This is the brief's required
   missing-API RED, not a claim that inference/utility assertions ran before compilation.
2. Focused GREEN:
   `./gradlew :engine:test --tests '*MapKnowledgeInferenceTest' --tests '*MapKnowledgeUtilityTest' --tests '*UtilityPlannerRequestedZoneTest' --tests '*TacticalAiUtilityObjectiveIsolationTest' :manager:test --tests '*DevelopmentViewTest'`.
   Initial attempt found a test-only eight-argument TacticalAi constructor typo, masked
   by missing-API RED. Corrected to its existing nine-argument constructor; no production
   API was added. A friendly-cost fixture was also balanced during self-review before
   assertions ran. Final run: exit 0, BUILD SUCCESSFUL in 1 s; 13 actionable tasks /
   3 executed / 10 up-to-date; no warnings. XML: inference 4, utility 12, existing
   requested-zone 3, objective-isolation 1, development view 2: **22 passing**, no
   failures/errors/skips.
3. Compatibility/lifecycle GREEN:
   `./gradlew :batch:test --tests '*MapKnowledgeCompatibilityTest' :manager:test --tests '*ManagerMapKnowledgeCompatibilityTest' :engine:test --tests '*MapKnowledgeReplayTest' --tests '*MapKnowledgeLifecycleTest'`.
   Exit 0, BUILD SUCCESSFUL in 1 m 2 s; 16 actionable tasks / 4 executed / 12 up-to-date.
   XML: batch 2, manager neutral 1, replay 7, lifecycle 3: **13 passing**, no
   failures/errors/skips. Existing batch deprecated/unchecked compile notes remain.
4. Final all-project verification, run once:
   `./gradlew test :engine:javadoc :manager:javadoc :batch:javadoc :viewer:javadoc`.
   Exit 0, BUILD SUCCESSFUL in 6 m 26 s; 29 actionable tasks / 13 executed /
   16 up-to-date. All four Javadoc tasks completed; no Javadoc errors. Existing
   76 engine Javadoc warnings, JavaFX native-access warnings and unchecked compile
   notes remain. Final XML inventory: engine 161 suites / 1056 tests; batch 29 / 108;
   manager 30 / 115; viewer 5 / 36; tools 4 / 25: **1340 passing**, zero failures,
   errors or skips. SpatialDestinationRealizationTest's 16 tests include the real-map
   four-query route budget and observer on/off event-hash plus next-RNG-draw identity.
   ManagerMapKnowledgeSnapshotTest's seven tests pass with the active mechanics.

## Replay identity and ownership

The unchanged oracle checks seven forced-map BO1s and the active-pool BO3, supported
single-round replay, exact content/manifest/replay bytes and hashes, statistics and live
event hashes, terminal playback and series prefix resumption. All eight neutral event
hashes in [BASELINE](BASELINE.md#reconstructable-oracle) still match. Independent Map1
Gate 5 anchor, seed 4240011000: event SHA-256
`6ac22889f13bd87e3f92de8bb4a5e007f7d72348ef8c307b19f06f65183ed4ec`, replay SHA-256
`484000d3d3e49330dc30a09d76348ba626b9d05821b78007bdd877e09e4b408a`.
The genuine neutral manager snapshot remains
`ec12bdb04467d5e80f5f2a9f017c989de3387059d03e1312ce31f081a502b2ff`, event hash
`778f1d22df74769af4461b02fb171af2fab64391c2733a7d4c64df2dd100ce3a`.
Oracle resource SHA-256s remain:

- batch `468f9fb4f1693f3f866e4073cad2d445d49abca2324ea1f963efda3bd053a589`
- manager `0c34c9bdbeebb03d9d3d8121248ae1334c233ebaefb816af5a5cf678424a0d22`

Mixed nonneutral seven-map inputs include knowledge 0/100, fractional per-player values
and neutral maps. Two identical setups/seeds run to completion, save identical terminal
JSON, and each replay produces the same event hash despite current supplied templates
carrying different knowledge. Seed 4240011000 produced event SHA-256
`a7dab4fd46093f195ab04ca65e3d87a9166dcd71a3f8e3761e01723b1fca1d9b`, replay SHA-256
`fd39c535ccc3dc60b3773e40e3b9af3ae12c7c271c39d656e751c346f93188a9`.
The same test checks saved prefix replay, reset/restart and resumed terminal identity.
Its final input explicitly asserts knowledge 0 and 100. Selecting the last frozen roster
player replaces a literal PlayerId 10 without changing these inputs or either hash:
the actual active fixture uses IDs 1–10, not 0–9. An earlier implementer progress message
misstated that identity range; reading the retained fixture and MatchInputs corrected it.
Legacy supported round/manifest/series schemas 3/2/2 reconstruct explicit neutral 50;
nonneutral 4/3/3 retain recorded values. Unsupported pre-J09 schemas remain rejected.
Single-round format still has no series-prefix lifecycle; none was invented.

Existing seven-map round transport, canonical policy/identity rejection and mixed-schema
tests pass. Lifecycle tests exercise real halftime, overtime, tactic copies, map changes
and fixed-loadout transitions with frozen fractional knowledge. Prior Task 4 snapshot
tests cover map/career identity joins, reorderings, forged payload rejection, completed
manager replay and later development affecting future snapshots only; all seven passed
in the final suite. Frozen other career content remains externally hash-checked.

## Determinism, review and limits

`git diff` and
`rg -n 'rng|nextDouble|nextGaussian|nextInt|Math.random|ThreadLocalRandom' engine/src/main/java/io/github/unofficialret3/cssim/engine/ai`
were reviewed. Comparing matching lines in file order against `348a3fd` finds zero
RNG-related line/order changes; the new helper contains no RNG. The extracted complete
utility score has exactly the old operations in the old order (whitespace-normalized
comparison). Action kind enumeration, inventory, beliefs/threat sample construction,
grenade effects/physics, shared decay, combat, geometry, atlases and route budget are
unchanged. No build/dependency declarations changed; engine remains dependency-free.
Different nonneutral decisions may diverge in existing downstream branch-dependent draws;
global equal draw counts across different matches are not claimed.

Training/Roster notes now name inference and utility target selection, explicitly defer
arrival-time estimation and retain training restrictions. `DevelopmentView` reports the
active match effect and its regression asserts that behavior. Existing desktop-smoke
sources contain no assertion of the old inactive wording; this task claims no new
native desktop inspection. Historical 3A native evidence is retained separately in
[STEP-3-ACCEPTANCE](../STEP-3-ACCEPTANCE.md).

Self-review corrected test-fixture imports/constructor and the friendly fixture balance,
and clarified the active-roster endpoint coverage; no production issue remains. `git diff --check` passed. The unrelated
`gradlew.bat` edit is preserved and excluded. This local Java 25/macOS evidence does not
establish cross-platform execution, calibrated utility/inference truth accuracy,
arrival-time estimates, physical lineup precision or a guaranteed win-rate effect.
