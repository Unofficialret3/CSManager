# Block I P9d: Multi-round viewer session — design

## 0. Scope

Fourth and final sub-slice decomposing IGL-prework.md §11 (I9 — opponent tendencies
across rounds): P9a (tendency model) → P9b (sequence harness) → P9c (recommendation
scoring) → **P9d: a real multi-round viewer session**, all prior three complete and
merged. This is the first production caller of P9c's now-real `opponentTendency`
plumbing.

**A note on verification, matching P8d's own precedent**: this slice adds a new
JavaFX button and a status-label change — real UI code the implementer/reviewer
cannot visually run in this environment. Logic (tendency continuation, reset
semantics, gating) gets full headless test coverage; the rendered button/label is
unverified until a human runs the viewer, exactly as P8d's dialog was.

**Approved with the user before this spec was written**: a new **"Next Round"**
button, distinct from the existing "Reset" (replays the *same* round/seed) and "Load
round" (new scenario/seed, no continuity implied). "Next Round" keeps the current
`Scenario`, advances the seed by one, and carries the session's accumulated
`SiteCommitmentTendency` forward — only enabled once the current round has finished.
"Reset" and "Load round" both clear the accumulated tendency (§11.2: "reset tendency
memory for a new opponent/session"); only "Next Round" continues it. No new
`ReasonCode` — P9c's scoring is closed and reviewed; the dialog already renders
whatever `Recommendation` it's given.

## 1. Where the tendency's round-index bookkeeping lives

`SiteCommitmentTendency.lastUpdatedRound()` (P9a) already carries its own "next round
index" — `SiteCommitmentTracker.observe` needs `lastUpdatedRound() + 1`, not an
externally-tracked counter. This slice reuses that directly: `ViewerApp` never tracks
a separate round-index field; `LiveRound.nextSessionTendency()` derives it from
whatever tendency it was given. This is the same design P9b's `SequenceRunner`
already uses for the identical reason.

## 2. `LiveRound` changes

**New field**: `private final Optional<SiteCommitmentTendency> sessionTendency;` —
the tendency this round's recommendation was computed with (empty for the first
round of a session, or whenever CT has no designated IGL / this is a lab session).

**New constructor** (the two existing ones delegate to it with `Optional.empty()`,
preserving every existing caller/test unchanged):

```java
LiveRound(Scenario scenario, long seed) { this(scenario, seed, "Standard round", Optional.empty()); }
LiveRound(Scenario scenario, long seed, String mode) { this(scenario, seed, mode, Optional.empty()); }
LiveRound(Scenario scenario, long seed, String mode, Optional<SiteCommitmentTendency> sessionTendency) {
    this.sessionTendency = sessionTendency;
    // ... rest of the existing constructor body, unchanged, except computeRecommendations
    // now threads sessionTendency into CT's SideInput (see below)
}
```

**`computeRecommendations` changes**: CT's `SideInput` gets `sessionTendency` instead
of always `Optional.empty()`; T's stays `Optional.empty()` unconditionally — per
P9c's own validation (`observedSide() == side` is rejected), a tendency can only ever
validly describe `Side.T`'s commitment, so it can only ever be valid input for a
`Side.CT` call. This is not a new judgment call, it's the same structural fact P9c's
final review already traced through this exact file.

**New method**, the session-continuation step:

```java
/** Internal tendency continuation (roadmap I, P9d): folds this round's own observed
 *  outcome into {@link #sessionTendency} for the next round in the same viewer
 *  session, starting a fresh tendency if none was carried in yet. Returns empty when
 *  CT has no designated IGL (nothing to track) or this is a lab session (no real
 *  rounds to observe). Only meaningful once this round has actually finished -
 *  callers step/finish first. */
Optional<SiteCommitmentTendency> nextSessionTendency() {
    if (lab) return Optional.empty();
    Roster ctRoster = rosterFor(Side.CT);
    if (ctRoster.iglName().isBlank()) return Optional.empty();
    SiteCommitmentTendency base = sessionTendency.orElseGet(
            () -> SiteCommitmentTendency.initial(Side.T, scenario.map().mapId()));
    Optional<ZoneId> observedSite = SiteCommitmentObserver.deriveObservedSite(events());
    if (observedSite.isEmpty()) return Optional.of(base);
    var iglMember = resolveDesignatedIgl(ctRoster);
    double adaptability = iglMember.iglProfile().adaptability();
    return Optional.of(SiteCommitmentTracker.observe(base, observedSite.get(), adaptability,
            base.lastUpdatedRound() + 1));
}
```

**A small internal cleanup, done now rather than deferred a third time**: the
designated-IGL-member lookup (`roster.players().stream().filter(...).findFirst()
.orElseThrow(...)`) already appears once in `computeRecommendations`; this slice's
`nextSessionTendency` needs the identical lookup for CT specifically. P9b's own final
review already flagged this pattern's duplication *across files* (`Scenario`,
`LiveRound`, `SequenceRunner`) as a parked, deferred cleanup — extracting a shared
`Roster.designatedIgl()`-style helper stays deferred, that's a larger, cross-file
refactor genuinely out of scope here. But duplicating it a second time *within this
same file*, when this slice is what's creating the second call site, has no such
excuse. `computeRecommendations` and `nextSessionTendency` both call a new private
`resolveDesignatedIgl(Roster roster): Roster.Member` instead.

## 3. `ViewerApp` changes

**New field**: `private Optional<SiteCommitmentTendency> sessionTendency = Optional.empty();`

**New button**, declared and wired alongside the existing `load` button (needs
`seedInput`/`scenario`/`activeMode`, already in scope there):

```java
var nextRound = new Button("Next round");
nextRound.setId("next-round");
nextRound.setOnAction(event -> {
    if (demo.round() == null || !demo.round().isOver()) return;
    playback.stop();
    play.setText("Play");
    sessionTendency = demo.nextSessionTendency();
    seed = seed + 1;
    seedInput.setText(Long.toString(seed));
    demo = new LiveRound(scenario, seed, activeMode, sessionTendency);
    resolveRoundStartIfNeeded(stage);
    eventCursor = 0;
    shots.clear();
    nades.clear();
    log.clear();
    render();
});
```

Added to the existing `controls` `FlowPane` alongside `play`/`step`/`reset`.

**Reset semantics**: the existing `reset` handler and `load` handler both gain
`sessionTendency = Optional.empty();` before constructing their new `LiveRound` —
neither represents continuing a sequence (`reset` replays the identical round;
`load` may pick an entirely different opponent), so both clear accumulated memory,
per §11.2.

**Status visibility**: the existing `status` label (already reports map/seed/alive
counts/outcome/bomb state) gains one more clause, only rendered when
`sessionTendency` is present:

```java
+ sessionTendency.map(t -> String.format(Locale.ROOT, " · CT read: A_SITE %.0f%% (%d observed)",
        t.aSiteEstimate() * 100, t.opportunities())).orElse("")
```

## 4. What this slice explicitly does not do

- Does not add a new `ReasonCode` or change `TeamPlanEvaluator`/`RoundStartRecommender`
  in any way — P9c is closed; this slice is purely a new *caller* of its existing,
  reviewed contract.
- Does not persist a session's tendency across viewer restarts — matches every prior
  slice's "in-memory only" scope (§11.2: cross-match persistence is a later scouting
  design).
- Does not add any lab-mode tendency tracking — `nextSessionTendency()` returns empty
  unconditionally for a lab session, since lab sessions have no `Scenario`-driven
  rosters/IGL designation in the first sense the rest of this feature relies on.
- Does not change `resolveRoundStartIfNeeded`/`showDecisionDialog` (P8d) at all — they
  already render whatever `Recommendation` they're given; a real, non-placeholder
  `estimatedTacticalValue` reaching them is P9c's already-completed, already-reviewed
  work, not something this slice needs to touch.

## 5. Testing plan

All headless, `viewer` module, extending `LiveRoundTest.java`'s established patterns
(designated-IGL roster fixtures, inline `GameplanDefinition` construction — already
used by several of that file's P8d-era tests):

1. `nextSessionTendency()` returns empty for a lab session.
2. `nextSessionTendency()` returns empty when CT has no designated IGL (the bundled
   default scenario — matches every existing `LiveRoundTest` fixture's implicit
   assumption).
3. `nextSessionTendency()` starts from `SiteCommitmentTendency.initial(Side.T, map)`
   when no `sessionTendency` was carried in, and correctly folds an observation when
   the round produced one.
4. `nextSessionTendency()` correctly returns the prior tendency **unchanged** when
   the round produced no observation (no `BombPlanted`).
5. A `LiveRound` constructed with a real `sessionTendency` and a CT-side designated
   IGL exposes a `preparedRoundStart()` whose CT recommendation's
   `candidateScores()` show a nonzero `estimatedTacticalValue` — the actual
   end-to-end proof that a session-carried tendency reaches a real recommendation,
   the one thing no earlier sub-slice's tests could exercise (P9c's own tests never
   went through `LiveRound`).
6. Two chained `LiveRound` constructions (mirroring `SequenceRunner`'s own resume
   test from P9b) — build a round, finish it, call `nextSessionTendency()`, construct
   a second `LiveRound` with that result — never throws, and the second round's
   recommendation differs measurably from what an empty-tendency round would have
   produced when a real observation occurred in the first.
7. The two existing 2-arg/3-arg constructor overloads keep behaving identically
   (regression: every existing `LiveRoundTest` test continues passing unchanged,
   since they now route through the new 4-arg constructor with `Optional.empty()`).

No `ViewerApp`/`ViewerSmokeCheck` test is planned for the new button/label
themselves — matching P8d's own precedent (Task 3's smoke-check finding: a
structural-only check of a JavaFX element that can't meaningfully assert behavior
without a real display is worse than no check). A human running
`./gradlew :viewer:run` with a scenario that designates a CT IGL is what actually
verifies the button/label render and behave correctly.

## 6. Self-review

- **Placeholder scan**: every method above is given as exact, complete code; no
  "TBD"/"add appropriate handling" language.
- **Internal consistency**: `nextSessionTendency()`'s returned tendency's
  `observedSide()` is always `Side.T` (via `SiteCommitmentTendency.initial(Side.T,
  ...)` or by construction from a prior `Side.T`-observing tendency, since
  `SiteCommitmentTracker.observe` never changes `observedSide()`) — matching exactly
  what `computeRecommendations` requires when threading it into CT's `SideInput`
  (P9c: `observedSide() != side` must hold for `side == Side.CT`). No mismatch
  possible by construction.
- **Scope check**: two files touched (`LiveRound.java`, `ViewerApp.java`), zero new
  files, zero `engine`/`batch` changes — this slice is purely "wire an existing,
  reviewed capability into the one remaining production surface that doesn't use it
  yet," matching P8a→P8d's own precedent exactly.
- **Ambiguity check**: "only enabled once the current round has finished" is
  implemented as an explicit early-return guard (`if (demo.round() == null ||
  !demo.round().isOver()) return;`), not a vague UI-disabled-state description — a
  future reader sees exactly what "finished" means here.
