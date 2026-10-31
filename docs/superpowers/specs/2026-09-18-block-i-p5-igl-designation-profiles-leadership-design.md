# Block I — P5: IGL Designation, Profiles, Leadership, Recommendation Evaluator — Design

Status: approved design for Block I's P5 slice, authored 2026-09-18 on branch
`worktree-block-i-p0-p1-round-construction` after P0/P1/P2/P3/P4 landed on the same
branch. Temporary working document; fold outcomes into `roadmap.md`/`DECISIONS.md`
once P5 lands.

[roadmap.md](../../../roadmap.md) Block I and [IGL-prework.md](../../archive/IGL-prework.md)
(§5 "I3 and I5 — Designation, profile and quality", §6 "I6 — Recommendation and
assignment", §12's P5 row) remain authoritative. This document is the concrete
engineering translation of those sections, grounded against the actual current
codebase: `engine.core.Attributes`/`Player`, `engine.tactics.GameplanDefinition`/
`GameplanAssignment`/`TacticArchetype`, `engine.core.RoundSetup`/`StandardRound`,
and `batch.Roster`/`Scenario`/`Inputs`.

## 0. Scope

Per the user's explicit scoping choice: this slice ships designation + `IglProfile` +
the `Leadership` attribute + an inspectable recommendation evaluator, using P3's
existing **fixed-binding** gameplan mechanism (authored slots plus explicit
positional player bindings). The 5!-permutation assignment optimizer IGL-prework
§6.1 describes as a later, separate improvement is explicitly **not** built in this
slice — "Do not start with a general optimizer."

**Explicitly not in scope:** I9 opponent-tendency memory (the evaluator uses only
"known map/side, own roster, fixed loadout and explicit priors" — no fabricated
"current resistance," per §6.2's closing paragraph); phase graphs (P6); personal
calling cost (P7); viewer UI beyond minimal wiring (P8's job, per §12: "UI can start
after P5"); `IglProfile.adaptability` is validated and stored but **not read** by
this slice's evaluator — P9's tendency-memory consumer is its first reader, exactly
mirroring how P3 stored `TacticArchetype` tags "read by Block I's later P5" before
any consumer existed.

## 1. Key grounding facts that shape this design

- **`RoundSetup`/`StandardRound` currently have zero gameplan wiring.** `StandardRound
  .assemble` calls `TacticalAi`'s 7-arg constructor only; the 9-arg constructor (with
  `gameplanZoneObjectives`/`gameplanUtilityObjectives`, from P3/P4) is exercised only
  by dedicated test harnesses, never by the production batch/viewer path. P3's own
  `DECISIONS.md` entry says this explicitly: "`GameplanAssignment` into player-bound
  objectives yet — that's P5's job, once an IGL [selects a plan]." This slice closes
  that gap — it is not optional scope creep, it is P5's documented responsibility.
- **`GameplanAssignment`'s own Javadoc names this slice by number**: "This type does
  not validate that `plan.side()` matches the actual `Side` of the bound players —
  that check, when needed, belongs to whichever future slice (Block I's P5) auto-binds
  players to slots." This slice satisfies it at `TeamPlanEvaluator.recommend`'s own
  boundary (every candidate's `side()` must equal the requested `side`, checked before
  any RNG draw) plus structurally at its one real call site (§7): `Scenario
  .toRoundSetup(Rng)` only ever passes a side's own already-side-partitioned player
  list as `orderedPlayers`, so a genuine side/player mismatch cannot arise from that
  call site by construction, not merely by convention.
- **`GameplanDefinition.tags()` already exists specifically for this slice** — its
  Javadoc: "read by Block I's later P5 IGL-preference matching, not by this slice."
  `styleAffinity` (below) is that consumer.
- **`batch.Roster`/`Scenario.toRoundSetup()` already establish the exact conventions
  to extend**: `Roster.Member` carries per-player data (`attributes`, `disposition`,
  `role`, `zone`) with blank-string/neutral-constant defaults for absence;
  `toRoundSetup()` assigns `PlayerId(team*5 + slot + 1)` (team A: 1-5, team B: 6-10,
  in roster slot order) and builds a `Map<PlayerId, RoleAssignment>` from
  name/blank-keyed `Roster.Member` fields. `IglProfile`/designation follow the same
  shape, and PlayerId resolution reuses this exact indexing scheme.
- **`Attributes` already has a two-tier compatibility-constructor precedent**
  (`discipline` defaults to 50 for every caller predating F6) — `Leadership` is added
  the same way, one tier deeper, so every existing caller keeps compiling unchanged.

## 2. `Leadership` — a 9th `Attributes` field

`Attributes` gains `leadership`, validated `[0, 100]` like every other skill. The
record header becomes the 9-arg canonical constructor (with the compact validator
extended for `leadership`); the current 8-arg constructor becomes an explicit
secondary constructor delegating `this(..., discipline, 50)`; the existing 7-arg
constructor is untouched (it already delegates to the 8-arg one, which now delegates
one layer further) — **zero source changes needed at any existing call site**, engine
or test. `AVERAGE` becomes 9× `50`.

**Every non-test production site that constructs/copies an `Attributes`** (traced
exhaustively so no copy path is silently skipped, mirroring the historical bug
IGL-prework itself warns about):

- `engine.core.Attributes.AVERAGE` — updated literal.
- `batch.Skill` (the sweep enum) — gains a `LEADERSHIP` constant; `replace()`'s
  `new Attributes(...)` call gains the 9th argument for every existing branch too.
- `batch.Inputs.parseRoster` — the `"skills"` JSON object's optional-fields list
  gains `"leadership"`, parsed exactly like `"discipline"` (defaults to `50` when
  absent).
- `batch.Scenario.varying()` — delegates to `Skill.replace`, no direct change needed.
- `viewer.LiveRound`'s one hardcoded `new Attributes(50,50,50,50,50,100,50)`
  (CombatLab-only, 7-arg) — needs **no change**; the 7-arg constructor still exists
  and still defaults `discipline`/`leadership` to 50 transitively.
- `engine.core.StandardRound.assemble` — forwards `spec.attributes()` untouched, no
  per-field touch.
- `batch.Scenario.fingerprint()` — hashes via `Roster`/`Attributes`' default record
  `toString()`, so the new field is automatically fingerprint-visible; **no code
  change needed there** (confirmed: the hardcoded policy string documents engine
  *behavioral* constants, not `Attributes`' own field list).

## 3. `IglProfile` — new record, `engine.igl` package

A new package `engine.igl`, parallel to `engine.tactics`/`engine.ai`, depending on
`engine.core` and `engine.tactics` (never the reverse — the same one-directional
convention Block I already established).

```java
package io.github.unofficialret3.cssim.engine.igl;

public record IglProfile(List<TacticArchetype> tagPreferenceOrder, double riskTolerance, double adaptability) {
    public static final IglProfile NEUTRAL = new IglProfile(List.of(), 0.0, 0.0);
    // compact constructor: null-checks, List.copyOf (rejects null elements), rejects
    // a duplicate tag in tagPreferenceOrder, requireRange("riskTolerance", -1, 1),
    // requireRange("adaptability", 0, 1) — NaN/out-of-range rejected per §5.
}
```

- `tagPreferenceOrder`: rank order, index 0 = most preferred; may be empty or a
  partial ranking (not every `TacticArchetype` need be ranked).
- `riskTolerance`: bipolar `[-1, 1]`, matching `Disposition`'s own bipolar-lean
  convention (`-1` risk-averse, `+1` risk-seeking) — a direction, not a magnitude.
- `adaptability`: unipolar `[0, 1]` (a rate, not a direction — `0` never changes
  style preference under new evidence, `1` adopts immediately) — **stored and
  validated, not read by this slice** (see §0).

## 4. Designation — stable identity, batch-level, not `Side`-based

Not a new type. `batch.Roster` gains `String iglName` (blank = no designation,
matching the existing `role`/`zone` blank-means-absent convention exactly); its
compact constructor validates a non-blank `iglName` matches one of the five
`players`' names, else `IllegalArgumentException`. `Roster.Member` gains an
`IglProfile iglProfile` field (always present, `IglProfile.NEUTRAL` via a
convenience constructor for existing callers) — "every player gets a valid
`IglProfile`, even when inactive," per §5.

`batch.Inputs.parseRoster` gains an optional `"iglName"` team-level field and an
optional `"iglProfile"` per-member field, parsed with the same strict-schema
`object(...)/number(...)/string(...)` helpers `disposition(...)` already uses,
defaulting to blank/`NEUTRAL` for legacy roster JSON.

`Scenario.toRoundSetup()`'s existing `PlayerId(team*5 + slot + 1)` indexing scheme
resolves `iglName` to a concrete `PlayerId` the same way `role`/`zone` already
resolve to a `RoleAssignment` — reusing the loop already there, no new indexing
scheme invented.

## 5. `TeamPlanEvaluator` — the I6 recommendation engine

A stateless, pure, static-method-only class (`engine.igl.TeamPlanEvaluator`, same
shape as `engine.ai.EffectiveDiscipline` — no instance state, matching "recommendation
reads are pure").

```java
public static Recommendation recommend(
        IglProfile designatedIglProfile, double leadership,
        List<GameplanDefinition> candidates, List<PlayerId> orderedPlayers,
        Side side, Rng rng)
```

**Validation (fail fast, before any RNG draw):** `candidates` non-empty; every
candidate's `side()` equals `side` — else `IllegalArgumentException` naming the
offending plan. This is the side-consistency check `GameplanAssignment`'s own
Javadoc names as this slice's responsibility.

**Per candidate `p`, in list order** (list order is the canonical, documented RNG
consumption order — never re-sorted):

- `styleAffinity(p)`: iterate `designatedIglProfile.tagPreferenceOrder()` (a `List`,
  deterministic order by construction), for each tag at rank index `i` present in
  `p.tags()`, add `1.0 / (i + 1)` — first-ranked tag contributes `1.0`, second `0.5`,
  and so on. Never iterates `p.tags()` (a `Set`) directly for anything order-sensitive
  — only membership-tests it.
- `estimatedTacticalValue(p)`: **`0.0`, explicit and documented.** Pre-I9, no live
  enemy evidence exists to estimate from; IGL-prework explicitly forbids fabricating
  one ("Do not fabricate 'current resistance' to make the first-round selector appear
  situationally intelligent"). Kept as an explicitly-named zero term — not removed —
  so the score decomposition's shape doesn't change once I9 supplies a real signal.
  Because this term is what Leadership-scaled noise attaches to (below), "quality"
  still becomes measurable through **decision reliability** even while the prior
  itself is flat: a low-Leadership IGL's noisy estimate flips their own true
  preference-argmax more often than a high-Leadership IGL's — exactly §5's own
  framing, "their ability to choose an appropriate instance differs."
- `estimatedRiskMismatch(p)`: `abs(impliedRisk(p) - designatedIglProfile
  .riskTolerance())`. `impliedRisk(p)` averages a static, exhaustive `switch`
  expression over `TacticArchetype` (compiler-enforced exhaustiveness — a future 13th
  archetype fails to compile here until scored), iterated via `TacticArchetype
  .values()` (enum declaration order, deterministic) filtered to tags present in
  `p.tags()`; `0.0` (neutral) if `p.tags()` is empty. Placeholder values, unsourced,
  documented pending calibration — same status as every other unsourced constant in
  this codebase (`CALL_PREFER_BONUS`, `PRESSURE_SLOPE`, `DISOBEY_FLOOR`, …):
  `RUSH=+1.0, FAST_TEMPO=+0.6, CONTACT_PLAY=+0.4, SPLIT=+0.3, MID_CONTROL=+0.1,
  DEFAULT=0.0, ECO_ADAPTED=-0.2, UTILITY_HEAVY=-0.3, EXECUTE=-0.3, LURK_HEAVY=-0.4,
  SLOW_TEMPO=-0.6, RETAKE_ORIENTED=-0.6`.
- `noise(p)`: `(2 * rng.nextDouble() - 1) * NOISE_MAGNITUDE * (1 - leadership /
  100.0)` — one RNG draw per candidate, consumed in `candidates`' list order. Own
  justified error model, not F3's Gaussian, per §6.2's explicit instruction ("team
  decisions happen at a different rate and need their own justified error model") —
  a bounded uniform draw scaled to zero at `leadership = 100`, full magnitude at
  `leadership = 0`. `NOISE_MAGNITUDE = 1.0` (unsourced placeholder, same order of
  magnitude as `styleAffinity`'s own typical range, so it can plausibly flip a close
  decision at low Leadership without swamping every decision at high Leadership).
- `totalScore(p) = styleAffinity(p) + (estimatedTacticalValue(p) + noise(p)) -
  estimatedRiskMismatch(p)` — noise is conceptually attached to the tactical-value
  estimate (roadmap: "bounded error in estimated tactical value scaled by
  Leadership, keeping profile preferences unchanged"), not the total score directly
  (arithmetically identical, but `CandidateScore` below exposes the components
  separately for inspectability).

**Selection:** deterministic argmax over `totalScore`, ties broken by first-enumerated
candidate (matches `TacticalAi.candidatesFor`'s own established tie-break convention).

**Assignment:** `new GameplanAssignment(selected, orderedPlayers)` — the existing,
already-validated constructor (throws on wrong slot count or a duplicate player),
reusing P3's fixed-binding mechanism exactly as scoped in §0. No new binding search.

**Reason codes** (`enum ReasonCode { PREFERRED_STYLE, RISK_ALIGNED,
NOISE_INFLUENCED_SELECTION, LOW_LEADERSHIP }`, multiple may apply):
- `PREFERRED_STYLE`: `selected` also has the maximum `styleAffinity` among all
  candidates.
- `RISK_ALIGNED`: `selected` has the minimum `estimatedRiskMismatch` among all
  candidates.
- `NOISE_INFLUENCED_SELECTION`: `selected` differs from the argmax of the
  noise-free score (`styleAffinity + estimatedTacticalValue - estimatedRiskMismatch`)
  — directly answers §6.1's "explain … without inventing knowledge it did not have":
  this reason is derivable purely from already-computed candidate scores, no new
  information.
- `LOW_LEADERSHIP`: `leadership < 50` — a contextual flag independent of whether
  noise happened to flip anything this particular call.

```java
public record CandidateScore(GameplanDefinition plan, double styleAffinity,
        double estimatedTacticalValue, double estimatedRiskMismatch, double noise,
        double totalScore) { }

public record Recommendation(GameplanDefinition selected, GameplanAssignment assignment,
        List<CandidateScore> candidateScores, List<ReasonCode> reasons) { }
```

`candidateScores` is sorted best-first by `totalScore` descending — documented as the
"top alternatives" view (§6.1); callers needing only alternatives slice past index 0
themselves, no separate accessor (YAGNI).

## 6. `RoundSetup`/`StandardRound` wiring — closing P3's documented gap

**A real constraint this design must respect:** `engine.core` (where `RoundSetup`
lives) must never import `engine.tactics` — `engine.tactics` already imports
`engine.core` (`GameplanDefinition` imports `Side`), so a direct `engine.core` →
`engine.tactics` edge (e.g. `RoundSetup` holding a `GameplanAssignment` or a
`UtilityObjective`-valued map) would be a genuine two-node package cycle, not merely
a style violation. `RoundSetup` therefore carries only the **flattened** result —
types `engine.core`/`engine.map` already own — never the typed `GameplanAssignment`
itself.

`RoundSetup` gains `Map<PlayerId, ZoneId> gameplanZoneObjectives` (default `Map.of()`
via a compatibility constructor — every existing caller keeps compiling and behaving
identically; `ZoneId` is `engine.map`, already a `RoundSetup` dependency, so this
introduces no new package edge). No validation beyond `Map.copyOf` is added — this
exactly mirrors `roleAssignments`' own existing precedent in this same record (also
un-cross-validated against `players`), and `TacticalAi`'s own `gameplanZoneObjectives`
field has no such validation either.

`gameplanUtilityObjectives` production wiring is **not** added by this slice:
`UtilityObjective` is an `engine.tactics` type, so it hits the exact same cycle
constraint. Its status is unchanged from before this slice — proven only by P3's own
dedicated test harness, not the production path. Nothing regresses; nothing new is
promised for it either.

`StandardRound.assemble` always calls `TacticalAi`'s 9-arg constructor now (`setup
.gameplanZoneObjectives()`, `Map.of()` for utility objectives) — never branches on
emptiness, because the 9-arg constructor with two empty maps is already, by its own
constructor-delegation chain, byte-for-byte identical to the 7-arg constructor. Every
setup that predates this slice supplies `Map.of()` via `RoundSetup`'s compatibility
constructor, so behavior is unchanged for it.

## 7. First consumer — a new `batch.Scenario.toRoundSetup(Rng)` overload

**A second real constraint:** the evaluator's noise draw needs an `Rng`, but
`Scenario.toRoundSetup()` runs *before* a round's `Engine` (and its one, match-wide
`Rng`) exists — `StandardRound.assemble(RoundSetup, long)`'s own convenience overload
creates that `Engine` *from* the already-built `RoundSetup`. Full unification of a
pre-round IGL decision with the match's single RNG stream is `DecisionPoint`
territory (P6/P8, per `roadmap.md`'s "soon `Seed + MatchSetup + input sequence`"
framing) — out of scope here. This slice takes the conservative, honest path
instead: an explicit new overload, not a change to the existing one.

`Scenario` gains `List<GameplanDefinition> candidatePlans` (default `List.of()` via a
compatibility constructor). The existing no-arg `toRoundSetup()` is **unchanged** —
still produces `gameplanZoneObjectives = Map.of()` unconditionally, identical to
today, regardless of `candidatePlans`/designation. A new overload,
`toRoundSetup(Rng rng)`, additionally: for each roster/side, filters `candidatePlans`
to that side's `Side` and this scenario's own `map().mapId()`; if the roster's
`iglName` is non-blank **and** that filtered list is non-empty, resolves the named
member's `IglProfile` and `Attributes.leadership()`, calls `TeamPlanEvaluator
.recommend(...)` with that side's ordered `PlayerId`s and the caller-supplied `rng`,
and folds the resulting `Recommendation.assignment().zoneObjectivesByPlayer()` into
one combined map passed to `RoundSetup`'s new field — mirroring exactly how the
existing loop already builds one combined `roleAssignments` map across both teams.

This satisfies "Add Leadership only with its first implemented consumer" (§5): the
overload plus its dedicated integration test (§8.5) is a real, tested, working
consumer. `BatchRunner`/`LiveRound`'s existing call sites are **not** modified — they
keep calling the plain `toRoundSetup()`, unaffected, exactly matching P3's own
scoping precedent (P3 also stopped at "proven via a dedicated test harness," not full
default-path CLI/viewer wiring, for its own vertical slice).

## 8. Testing plan

Mapped directly to the exit criterion: "Same-style quality and different-style
comparisons are measurable; recommendation reads are pure."

1. **Contracts**: `IglProfile`/`Roster` validation (NaN/out-of-range rejection,
   duplicate-tag rejection, blank `iglName` resolution, unknown `iglName` rejection);
   `TeamPlanEvaluator` determinism (same seed ⇒ same `Recommendation`, byte-for-byte);
   side-mismatch candidate rejection.
2. **Quality comparison** (same style, different Leadership): two designated IGLs
   with identical `tagPreferenceOrder`/`riskTolerance` but different `leadership`
   must show a measurably different rate of `selected` matching the noise-free
   argmax across many seeds — low Leadership picks its own true preference less
   reliably. Mirrors `ForbidElsewhereRuleTest`'s established statistical pattern.
3. **Style comparison** (different style, same Leadership): two IGLs with different
   `tagPreferenceOrder` (same Leadership) must show measurably different selection
   distributions over a fixed candidate set.
4. **Purity**: calling `recommend` twice with identical inputs and RNG state
   produces identical `Recommendation`s; no argument is mutated.
5. **Integration**: a `Scenario` with a designated IGL and candidate plans, run
   through the new `toRoundSetup(Rng)` overload, produces a `RoundSetup` whose
   `TacticalAi` actually receives the selected plan's zone objectives (a
   `GameplanBehaviorComparisonTest`-style harness, per P3's own precedent, proving the
   wiring is live end-to-end, not just unit-tested in isolation).
6. **Regression**: every existing `Attributes`/`Roster`/`Scenario`/`RoundSetup`/
   `StandardRound` test — including every call to the existing no-arg
   `toRoundSetup()`, which stays behaviorally identical — must stay green unmodified.
7. Full `./gradlew test` stays green throughout.

## 9. Self-review

- **Placeholder scan**: none — every formula, range, and default is concretely
  specified; `TAG_IMPLIED_RISK`/`NOISE_MAGNITUDE` are explicitly marked as unsourced
  placeholders (matching this codebase's existing convention for such constants),
  not left vague.
- **Internal consistency**: `TeamPlanEvaluator.recommend`'s inputs
  (`IglProfile`, `leadership`, `candidates`, `orderedPlayers`, `side`, `rng`) are all
  either already-existing engine types or this slice's own new types — no forward
  reference to anything not defined in this document. `RoundSetup`'s new field type
  (`Map<PlayerId, ZoneId>`, deliberately *not* `List<GameplanAssignment>` — see §6's
  package-cycle constraint) is exactly what §7's `toRoundSetup(Rng)` overload
  produces by calling `.zoneObjectivesByPlayer()` on the evaluator's
  `Recommendation.assignment()` before handing it to `RoundSetup`.
- **Package-layering check (caught during grounding, before any task was written)**:
  the first draft of this spec had `RoundSetup` hold a `List<GameplanAssignment>`
  directly and validate cross-side/duplicate-side consistency inside it. Grounding
  against the actual current import graph found this would make `engine.core` import
  `engine.tactics` — which already imports `engine.core` (`GameplanDefinition`
  imports `Side`) — a genuine two-node package cycle, not a style nitpick. Revised to
  the flattened-`Map` design in §6/§7 specifically to avoid it; no other section
  changed as a result.
- **Scope**: larger than P4 in raw surface area (a new attribute threaded through
  every copy site, a new package, and closing a previously-undone integration gap
  P3 explicitly deferred) but every piece maps to an IGL-prework §5/§6 requirement or
  a documented prerequisite (`GameplanAssignment`'s own Javadoc, P3's own DECISIONS.md
  entry) — nothing here is invented beyond what those sources already commit to.
- **Ambiguity check**: the assignment-optimizer scope question was resolved
  explicitly by the user (fixed bindings only). `estimatedTacticalValue`'s "explicit
  prior" language could have meant a new authored per-plan JSON field instead of a
  flat `0.0` — resolved in favor of the flat-zero approach specifically because (a) it
  avoids a schema migration for every existing `data/tactics/*.json` fixture, (b) it
  keeps the "no fabricated evidence" instruction unambiguously satisfied, and (c) it
  still makes the required "quality" comparison measurable through decision
  reliability alone, which is what §5's own prose actually asks for.
