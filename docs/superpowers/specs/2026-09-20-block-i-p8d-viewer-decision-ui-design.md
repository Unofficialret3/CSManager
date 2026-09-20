# Block I P8d: Viewer pause/decision UI — design

## 0. Scope

The last of four ordered sub-slices decomposing IGL-prework.md §10: P8a
catalog discovery → P8b typed decision content + barrier wiring → P8c
replay persistence → **P8d: the actual viewer pause/decision UI.** All
three prior sub-slices are headless, production-quality, but not yet
reachable from a real match — this slice is the first to actually wire
them into `viewer`'s live session.

**A note on verification, agreed with the user before starting this
slice**: this is the first JavaFX-rendering work in this entire "Block I"
effort. The underlying logic (decision-point interception, recommendation
computation, `GameplanChoice` construction) gets full headless JUnit
coverage, matching every other slice's rigor — but the actual rendered
dialog cannot be visually verified by the implementer or reviewer. The
plan includes a desktop-only smoke check (the established, already-
existing `ViewerSmokeCheck` pattern — excluded from CI, requires a real
JavaFX runtime) confirming the new UI elements exist and are wired
correctly by id, but a human running the actual viewer afterward is the
only real visual proof this slice gets, and the final report will say so
explicitly rather than claim full verification.

**Out of scope for this slice**:

- Packaging/distribution bundling of gameplan JSON as classpath resources
  (mirroring how `/maps/index.txt` already bundles maps). `GameplanCatalog.load`
  reads a filesystem `Path`; today's production code has **no established
  runtime convention** for resolving a `data/` subdirectory at all — the
  existing `cssim.dataDir` system property (confirmed via grounding: set by
  `batch/build.gradle.kts:tasks.test` and `engine/build.gradle.kts`'s
  equivalent) is **test-only**, letting suites round-trip against real
  bundled files "without depending on the test task's working directory."
  This slice reuses that exact property name at runtime too: `ViewerApp`
  resolves the tactics directory via `System.getProperty("cssim.dataDir")`
  (falling back to a working-directory-relative `"data"` for a plain `java
  -jar`/IDE run outside Gradle), and `viewer/build.gradle.kts` gains the
  same `systemProperty("cssim.dataDir", ...)` line already used elsewhere,
  applied additionally to its `run`/`desktopSmokeCheck`/`batchRun` JavaExec
  tasks — because Gradle's default `JavaExec`/`application` working
  directory is the *project* directory (`viewer/`), not the repo root, so a
  bare relative `Path.of("data", "tactics")` would silently miss the real
  directory under every standard way of launching this app. Bundling
  gameplan JSON into resources for a true installed distribution (matching
  `maps`/`weapons`/`roles`) is deferred, not silently assumed away.
- "Optional auto-accept for subsequent round starts" (§10). `Engine`'s own
  documentation confirms P2 handles exactly one round per `Engine`
  instance — `RUNNING` collapses straight to `FINISHED`, never reopening
  `AWAITING_ROUND_DECISIONS` (that's P9's job). There is no "subsequent
  round start" to auto-accept yet in a single-round `Engine` — this
  requirement genuinely doesn't apply until P9 exists.
- Any change to `Engine`/`Decision`/`GameplanChoice`/`RoundStartRecommender`/
  `GameplanCatalog` (all already complete and reviewed clean in P8a-c).
  This slice only *calls* them from `viewer`.
- `RoundDecisionView`. Confirmed genuinely unused by `Engine`'s actual
  `advanceToNextDecisionPoint()`/`submit()` flow (only `Controller`'s
  default-delegating overload and its own tests touch it) — this slice's
  "restricted situation information" comes directly from
  `Recommendation.reasons()`/`candidateScores()`, which are already
  structured for exactly this purpose.

## 1. Key grounding facts

- **`LiveRound`'s current non-lab branch** (`viewer/src/main/java/.../viewer/LiveRound.java:51-63`)
  is eager and fully synchronous on the JavaFX Application Thread —
  constructed directly inside `ViewerApp.start()` (line 124), `reset`'s
  handler (line 158), and `load`'s handler (line 230), all three blocking
  until construction completes. There is no existing async/`Task`-based
  structure anywhere in `ViewerApp` (that pattern exists only in the
  separate `BatchApp.java`, unrelated to this slice). Because both sides'
  `RoundStart` decisions are currently submitted via bare `DummyController`
  with zero pause, this "just works" today — inserting a genuine
  human-decision pause here requires restructuring the constructor, not
  just adding logic to it.
- **The restructuring shape**: split `LiveRound`'s non-lab construction
  into two phases. `prepare()` builds the `Engine`, resolves `MatchStart`,
  advances to `RoundStart`, and computes each side's `Recommendation` (via
  `RoundStartRecommender`, using `Engine`'s own `Rng` — never a second
  instance) — but does **not** yet call `submit(Side, Decision)`.
  `resume(Map<Side, Decision>)` accepts the caller's chosen decisions
  (`Acknowledge` or `GameplanChoice`, one per side), submits them, and
  finishes construction (`round = engine.round(); ai = engine.driver();
  simulator = engine.simulator();`). Nothing here needs a background
  thread — `RoundStartRecommender`'s work is cheap and CPU-light; the pause
  itself is just "don't call `resume()` until the dialog returns," driven
  entirely by `ViewerApp`'s own event-handler control flow (a `Dialog`'s
  `showAndWait()` already blocks synchronously and correctly pumps the FX
  event queue while open — the established, exact mechanism `Alert.showAndWait()`
  already uses elsewhere in this file).
- **`viewer` has zero module-boundary obstacle** reaching `engine.igl`/
  `engine.tactics` — `viewer/build.gradle.kts` depends on the whole
  `engine` module with no sub-package restriction (confirmed: `implementation(project(":engine"))`).
  The `engine.core`-must-never-import-`engine.tactics` rule is internal to
  `engine`'s own package graph and doesn't apply to a separate Gradle
  module.
- **`IglProfile` is already reachable, no new dependency needed**: `viewer`
  already depends on `:batch`; `batch.Roster.Member(String name, Attributes
  attributes, Disposition disposition, String role, String zone, IglProfile
  iglProfile)` already carries one, and `Roster.iglName()` (already used by
  `Scenario.toRoundSetup(Rng)`) is how the designated IGL member is found.
  `LiveRound` already holds a `Scenario` (which holds both `Roster`s).
- **Exact signatures re-confirmed**: `GameplanCatalog.load(Path directory,
  GridMap map, Side side, Predicate<String> roleExists): List<GameplanDefinition>`
  (P8a). `RoundStartRecommender.recommend(Map<Side, SideInput> perSide, Rng
  rng): Map<Side, Recommendation>`, `SideInput(IglProfile
  designatedIglProfile, double leadership, List<GameplanDefinition>
  candidates, List<PlayerId> orderedPlayers)` (P8b). `Recommendation(GameplanDefinition
  selected, GameplanAssignment assignment, List<CandidateScore>
  candidateScores, List<ReasonCode> reasons)` (P5). `GameplanAssignment.zoneObjectivesByPlayer():
  Map<PlayerId, ZoneId>` is the one-line conversion from a chosen
  `Recommendation` into a submittable `new GameplanChoice(...)`.
- **Role existence for `GameplanCatalog.load`'s `Predicate<String>
  roleExists` parameter**: needs a `RoleCatalog`. `viewer` doesn't
  currently load one anywhere — this slice adds exactly one new
  `RoleCatalogLoader.load(...)` call, mirroring how `Scenario`/`batch`
  already load their own catalogs from fixed `data/` paths.
- **Testing precedent**: `LiveRoundTest.java` (`viewer/src/test/java/.../viewer/LiveRoundTest.java`)
  is pure headless JUnit — constructs `LiveRound` directly, no JavaFX
  involved, confirming `LiveRound` is already deliberately UI-independent
  and testable this way. `ViewerSmokeCheck.java` is the established,
  already-existing desktop-only pattern (`Platform.startup(...)`,
  `new ViewerApp()`, `app.start(stage)` called directly, node lookups via
  `stage.getScene().lookup("#id")`) — declared as its own Gradle
  `desktopSmokeCheck` JavaExec task, explicitly excluded from headless
  `test`. This slice's new UI elements get `setId(...)` values so a smoke
  check can find them, following this exact established pattern.

## 1a. Correction found while writing the plan: `Scenario` already carries `candidatePlans`

`batch.Scenario` (record field `candidatePlans: List<GameplanDefinition>`, already
public, already population-ready since an earlier slice) is the intended home for
compatible-gameplan discovery — not something `LiveRound` should load itself.
`Scenario.toRoundSetup(Rng)` (an existing, pre-P8d method, unused by `viewer` today)
already implements the *exact* per-side gating this slice needs — non-blank
`Roster.iglName()`, at least one candidate matching `(side, mapId)` — via
`TeamPlanEvaluator.recommend`, baking the result straight into `RoundSetup` at
construction time. P8d cannot reuse that method directly (it bakes the choice in
*before* the engine exists, with no barrier and no override path), but `LiveRound`'s
new `computeRecommendations` reproduces the same two gating checks using only
`Scenario`'s public surface (`a()`/`b()`/`candidatePlans()`/`map()`/`aSide()`), this
time driving `RoundStartRecommender` (P8b) through the real `RoundStart` barrier
instead. Revised division of responsibility:

- **`ViewerApp`** loads `List<GameplanDefinition>` once per `Scenario` construction
  (`start()` and the `load` handler — `reset` reuses the existing `scenario` field
  unchanged, so it never needs to reload) via `GameplanCatalog.load(tacticsDirectory,
  map, side, Inputs.roles()::contains)`, called once per `Side`, concatenated into one
  list, and passed to `Scenario`'s full 8-arg constructor. A missing/unreadable
  tactics directory (the common case for anyone not running from a repo checkout with
  `data/tactics` present) is caught and treated as "no candidates" — the viewer must
  still start, just without round-start recommendations, exactly as it does today for
  a roster with no designated IGL.
- **`LiveRound.prepare()`** (the constructor) filters `scenario.candidatePlans()` per
  side and calls `RoundStartRecommender.recommend`, using the match's own `Rng`
  (`engine.state().rng()`) — never a second instance.
- **`batch.Inputs.roles()`** needs to become `public` (currently package-private) so
  `viewer` can build the same `Predicate<String> roleExists` `batch` already uses
  internally, without instantiating a second, possibly-divergent `RoleCatalog`.

## 2. `LiveRound`'s prepare/resume split

```java
final class LiveRound {
    // existing fields unchanged, plus:
    private PreparedRoundStart preparedRoundStart; // non-null only between prepare() and resume() for the non-lab path

    record PreparedRoundStart(Map<Side, Recommendation> recommendations, Side aSide) { }

    /** Constructs everything up to (not including) the round-aware Engine's
     *  RoundStart barrier commit — the caller must call {@link #resume} with
     *  a Decision per side before this LiveRound is usable for combat state. */
    LiveRound(Scenario scenario, long seed, String mode) {
        // ... lab branch unchanged ...
        // non-lab branch: build engine, resolve MatchStart, advanceToNextDecisionPoint()
        // to RoundStart, compute recommendations via RoundStartRecommender using
        // engine.state().rng(), store as preparedRoundStart. Does NOT call submit(Side, Decision).
    }

    /** Non-null only for a prepared-but-not-yet-resumed non-lab session. */
    Optional<PreparedRoundStart> preparedRoundStart() { return Optional.ofNullable(preparedRoundStart); }

    /** Submits the caller's chosen decisions and finishes construction. Only
     *  valid once, for a non-lab session with a non-null preparedRoundStart(). */
    void resume(Map<Side, Decision> decisions) {
        // engine.submit(Side.T, decisions.get(Side.T)); engine.submit(Side.CT, decisions.get(Side.CT));
        // round = engine.round(); ai = engine.driver(); simulator = engine.simulator();
        // preparedRoundStart = null;
    }
}
```

The lab branch is unaffected — it never used the round-aware barrier at
all (`engine.submit(new DummyController().decide(...))` only resolves
`MatchStart`, and `round`/`simulator` are hand-built directly), so
`preparedRoundStart()` is always empty for a lab session, and `ViewerApp`
skips the decision dialog entirely when it is.

Recommendation computation inside `prepare()`, per side (skipped for a
side with no compatible candidates or no real designated IGL — mirrors
`Scenario.toRoundSetup(Rng)`'s own existing "only sides with a non-blank
`iglName` and ≥1 compatible plan get a recommendation" convention exactly):

```java
List<GameplanDefinition> candidates = scenario.candidatePlans().stream()
        .filter(p -> p.side() == side && p.mapId().equals(scenario.map().mapId()))
        .toList();
if (!candidates.isEmpty() && !roster.iglName().isBlank()) {
    var iglMember = roster.players().stream()
            .filter(member -> member.name().equals(roster.iglName())).findFirst();
    // build SideInput, add to the perSide map for RoundStartRecommender.recommend
}
```

## 3. `ViewerApp`'s decision dialog

New method, called from `start()`/`reset`/`load` immediately after
constructing a `LiveRound`, before `render()`:

```java
private void resolveRoundStartIfNeeded() {
    var prepared = demo.preparedRoundStart();
    if (prepared.isEmpty()) return; // lab session, no barrier to resolve
    Map<Side, Decision> decisions = new EnumMap<>(Side.class);
    for (Side side : List.of(Side.T, Side.CT)) {
        Recommendation recommendation = prepared.get().recommendations().get(side);
        decisions.put(side, recommendation == null
                ? new Acknowledge()
                : showDecisionDialog(side, recommendation));
    }
    demo.resume(decisions);
}
```

`showDecisionDialog(Side, Recommendation)` is a `Dialog<ButtonType>` (the
one existing modal precedent in this file, via `Alert`) — content is a
`VBox` of `RadioButton`-per-candidate (label = `displayName` + tags,
`ToggleGroup`-linked, the `recommendation.selected()` one pre-selected), a
`Text` block rendering `recommendation.reasons()` as prose, and two
buttons: **Continue** (accept whichever radio is currently selected —
defaults to the cached suggestion, satisfying §10's "cached IGL suggestion
selected by default... 'Continue' to accept, plus explicit override
selection" in one control) and a plain `Cancel`-equivalent is not offered
— accepting is the only path forward, matching §10's framing that override
is a *selection*, not a way to skip deciding. Returns `new GameplanChoice(
chosenAssignment.zoneObjectivesByPlayer())` for whichever candidate's
`GameplanAssignment` was selected (each candidate's assignment is
recomputed via `new GameplanAssignment(candidate, orderedPlayers)` for a
non-default selection, reusing the exact same `orderedPlayers` list
`RoundStartRecommender` was given).

Dialog nodes get `setId(...)` values (`#round-start-dialog-<side>`,
`#round-start-candidate-<planId>`, `#round-start-continue`) for the
desktop-only smoke check to find, matching `ViewerSmokeCheck`'s existing
`#player-<id>`-style convention exactly.

## 4. Testing plan

1. **`LiveRoundTest`** (extend, headless): a non-lab `LiveRound` built from
   a `Scenario` with a real designated IGL and compatible candidate plans
   exposes a non-empty `preparedRoundStart()`; one without (blank `iglName`
   or no candidates) exposes an empty one. Calling `resume(...)` with a mix
   of `Acknowledge`/`GameplanChoice` correctly finishes construction
   (`round()`/`combat(...)`/`step()` all become usable afterward, matching
   existing test patterns in this file). A lab-mode `LiveRound`'s
   `preparedRoundStart()` is always empty.
2. **New headless test**: `RoundStartRecommender`'s output, once converted
   via `recommendation.assignment().zoneObjectivesByPlayer()` into a
   `GameplanChoice` and passed to `resume(...)`, measurably reaches
   `TacticalAi` — reusing the exact "average zone presence over many
   seeds" proof technique already established in `StandardRoundGameplanWiringTest`/
   `EngineSubmitGameplanChoiceTest`, this time through `LiveRound`'s own
   prepare/resume split specifically.
3. **Desktop-only smoke check** (extend `ViewerSmokeCheck`'s established
   pattern, excluded from CI): launches the app with a scenario that has a
   real designated IGL and candidate plans, confirms the decision dialog's
   nodes exist by id, confirms clicking `#round-start-continue` lets the
   round actually start (`combat`/`round` become queryable afterward).
   Explicitly labeled in the report as "structural existence check, not a
   substitute for a human visually confirming the dialog looks and behaves
   correctly."

## 5. Self-review

- **Placeholder scan**: no TBD/TODO; the two explicit scope deferrals (data
  directory resolution convention, auto-accept for a second round) are
  flagged reasoned exclusions with a stated rationale, not gaps.
- **Internal consistency**: `PreparedRoundStart`'s `recommendations` map
  and `resume`'s `decisions` map are both keyed by the same `Side` values;
  `ViewerApp.resolveRoundStartIfNeeded` iterates the identical `List.of(Side.T,
  Side.CT)` fixed order `RoundStartRecommender` itself already uses
  internally, so nothing re-introduces a caller-controlled-order risk this
  session's earlier slices worked to eliminate.
- **Scope check**: `LiveRound.java` (restructured, not rewritten — the lab
  branch and every existing accessor method are untouched), `ViewerApp.java`
  (one new private method plus three call sites updated), no `engine`
  module file touched at all. Genuinely additive at the `engine` layer,
  restructuring only at the `viewer` layer.
- **Ambiguity check**: the "which side gets no dialog at all" rule (no
  compatible candidates, or a blank `iglName`) is stated precisely and
  matches an already-established convention (`Scenario.toRoundSetup(Rng)`'s
  own identical gate) rather than being invented fresh for this slice.
