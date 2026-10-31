# Block I — P3: Gameplan Vertical Slice — Design

Status: approved design for Block I's P3 slice, reviewed 2026-09-17 on branch
`worktree-block-i-p0-p1-round-construction` after P0/P1/P2 landed on the same branch.
Temporary working document; fold outcomes into `roadmap.md`/`DECISIONS.md` once P3 lands.

[roadmap.md](../../../roadmap.md) Block I and [IGL-prework.md](../../archive/IGL-prework.md)
(§3.1, §4, §12's P3 row, §13.2) remain authoritative. This document is the concrete
engineering translation of §4's already-settled recommendations, grounded against the
actual current `engine.ai` code (`TacticalAi`, `Push`/`Hold`/`ZoneObjective`,
`UtilityPlanner`, `RoleAssignment`/`RoleCatalog` from F6).

## 0. Scope

Block I's **P3** slice: "I1 vertical slice" per IGL-prework §12 — a typed, single-phase
gameplan that changes real player goals, with fixed (caller-supplied, not
auto-assigned) player bindings, plus §4.4's utility-intent contract wired into local
opportunity scoring. Explicitly **not** in scope: phase graphs/conditional transitions
(P6), IGL designation/profile/Leadership/selection (P5), Discipline-gated
adherence/disobedience (P4 — P3's bindings are unconditionally followed), coordinated
multi-player utility timing (P6), personal calling cost (P7), viewer UI (P8).

**DoD, quoted from IGL-prework §12's P3 row:** "Plan changes real goals; utility
requests use local feasibility; unsupported kinds fail validation."

## 1. Key grounding fact that shapes this design

`Push`/`Hold` (in `engine.ai`) are **already** zone-parameterized records
(`record Push(ZoneId zone) implements TacticalAction, ZoneObjective`) — `TacticalAi.
candidatesFor()` just hardcodes them to `siteA`/`siteB` today (`candidates.add(new
Push(siteA)); candidates.add(new Push(siteB)); ...`). This means P3 needs **no new
`TacticalAction` types** for "non-site objectives" — it needs `candidatesFor()` to
optionally source its zone candidates from a gameplan instead of the hardcoded site
pair.

## 2. New package: `engine.tactics`

Per IGL-prework §3.1: "engine.tactics: plan definitions/validation, execution
state, IGL selection, call semantics, opponent tendencies. No JavaFX or batch
dependency." P3 populates only the "plan definitions/validation" slice of that; IGL
selection is P5, call semantics are P6.

```java
public enum TacticArchetype {
    DEFAULT, EXECUTE, SPLIT, RUSH, CONTACT_PLAY,
    LURK_HEAVY, UTILITY_HEAVY, SLOW_TEMPO, FAST_TEMPO,
    MID_CONTROL, RETAKE_ORIENTED, ECO_ADAPTED
}
```
Exactly IGL-prework §4.3's list. Unconsumed until P5 (IGL preference matching); stored
and validated now so P5 needs no schema migration.

```java
public record GameplanSlot(
    String role,                              // RoleCatalog name, or blank for none
    ZoneId zoneObjective,                     // required: every P3 slot has a goal
    Optional<UtilityObjective> utilityObjective // optional
) {}

public record UtilityObjective(UtilityKind kind, ZoneId zone) {}

public record GameplanDefinition(
    String schemaVersion, String id, String revision,
    MapId mapId, Side side, String displayName,
    Set<TacticArchetype> tags,
    List<GameplanSlot> slots   // exactly 5
) {}
```

`UtilityObjective.kind` reuses the existing `engine.core.UtilityKind` enum
(`SMOKE`/`FLASH` today — Molotov stays explicitly unavailable per roadmap's existing
fire-AI capability gate, rejected at validation, not silently ignored).

```java
public record GameplanAssignment(GameplanDefinition plan, List<PlayerId> playerBySlot) {
    // playerBySlot.size() == plan.slots().size(), validated in the compact constructor
    public Map<PlayerId, ZoneId> zoneObjectivesByPlayer() { ... }
    public Map<PlayerId, UtilityObjective> utilityObjectivesByPlayer() { ... }
}
```

This is the **fixed assignment** IGL-prework §6.1 describes for pre-P5 work: "Early
assignment should use authored slots plus explicit player bindings." The caller (a
test fixture now; later a batch/viewer harness) supplies `playerBySlot` explicitly —
no assignment search yet.

### 2.1 Validation (`GameplanLoader`/`GameplanValidator`)

Per §4.3, scoped to what P3's flat, single-phase schema actually has (no phase graph,
so "unbounded graphs"/"missing fallbacks" don't apply yet):
- Schema version supported; exactly 5 slots; slot roles (when non-blank) exist in
  `RoleCatalog`.
- `zoneObjective` exists on the map and has walkable cells; **statically reachable**
  from the matching side's spawn zone (reuse `Pathfinder`, same reachability method
  P0/P1's `Scenario` validation already uses for spawn/site zones — a bounded
  static-connectivity check, not a runtime guarantee).
- `side`/`mapId` match the scenario being loaded into; reject otherwise.
- `utilityObjective.kind`, when present, is `SMOKE` or `FLASH` only — `MOLOTOV` (once
  it exists as a value) and any future kind requiring hazard-aware AI fail validation
  explicitly, never silently degrading to "no objective."
- Tags: deduplicated on load (mean-of-unique affinity is a later, P5 concern; here it's
  just "no duplicate tag entries"); reject contradictory tempo tags
  (`SLOW_TEMPO`+`FAST_TEMPO` together).

Uses this project's existing JSON-loading approach (same `engine.data.JsonParser`
pattern `GridMapLoader`/`AiWeightsLoader`/`RoleCatalogLoader` already use) — no new
JSON library dependency, `engine` stays dependency-free.

## 3. Wiring into `TacticalAi` — zone objectives

`TacticalAi` gains **one new, minimal, optional constructor input**:

```java
public TacticalAi(GridMap map, List<Player> players, ZoneId siteA, ZoneId siteB,
                   AiWeights weights, Rng rng, Map<PlayerId, RoleAssignment> roleAssignments,
                   Map<PlayerId, ZoneId> gameplanZoneObjectives) { ... }
```

(A convenience overload without the new map defaults it to `Map.of()`, exactly the
existing pattern for `roleAssignments`.) `TacticalAi` never imports `engine.tactics` —
the caller resolves a `GameplanAssignment` down to this plain `Map<PlayerId, ZoneId>`
before construction, keeping `engine.ai`/`engine.tactics` decoupled in both directions.

In `candidatesFor()`, for a player with an entry in `gameplanZoneObjectives`: **replace**
the generic `Push(siteA)/Push(siteB)/Hold(siteA)/Hold(siteB)` candidates with
`Push(objectiveZone)` and `Hold(objectiveZone)` (both — the existing scoring/
Consideration machinery still decides push-vs-hold at that zone; the plan fixes
*where*, not *push-or-hold*). Every other candidate source in `candidatesFor()`
(`Trade`, `Peek`, `Reposition`, `Plant`, `Defuse`, `PickupBomb`, and utility candidates)
is **untouched** — the plan constrains the zone-choice slice only, exactly matching
roadmap 1.9/IGL-prework's "goals express what to accomplish; local AI still chooses
legal movement and combat behavior."

This is deliberately **unconditional** for P3 (no Discipline/RoleRule adherence check)
— IGL-prework §12 explicitly reserves that integration for P4 ("existing per-rule
adherence... Preserve F6's per-rule disobedience semantics"). P3 proves the mechanical
path exists and is followed; P4 makes it a *judgment* rather than a hard rule.

## 4. Wiring into `UtilityPlanner` — utility intent (full scope, per this session's choice)

`UtilityPlanner.plan()` gains one new optional parameter, threaded from `TacticalAi.
addUtilityCandidates()`:

```java
static Plan plan(GridMap map, GridPosition origin, List<Threat> threats, List<Ally> allies,
                 List<SightBlocker> blockers, List<Reservation> reservations, Side side,
                 UtilityKind kind, int remaining, int now, Optional<ZoneId> requestedZone) { ... }
```

`value()` gains a bounded preference multiplier when a candidate `target`'s zone
matches `requestedZone` — mirroring `TacticalAi.score()`'s own existing
preference-cannot-manufacture-opportunity principle (`base = MIN_FACTOR * utilityValue
+ (1 - MIN_FACTOR) * sqrt(preference * utilityValue)`): the requested-zone bonus
**multiplies** local `opportunity`, never adds to it, so a target with zero real threat
exposure stays zero value regardless of the gameplan's request. This is exactly
IGL-prework §4.4's line: "A utility-focused call can change priorities; it cannot
manufacture enemy certainty or turn unsupported spending into a guaranteed throw."

`TacticalAi` resolves `gameplanUtilityObjectives.get(player.id())` (a second optional
constructor map, alongside the zone-objective one) into the `requestedZone` passed
into `UtilityPlanner.plan()`, filtered to the matching `UtilityKind` — a `SMOKE`
objective never biases a `FLASH` throw's target search or vice versa.

**Capability gate, explicit:** a `GameplanSlot.utilityObjective` with `kind == MOLOTOV`
(once that value exists) or any kind requiring hazard-aware routing fails validation at
load time (§2.1) — this slice does not silently degrade an unsupported utility
objective to "no objective," per roadmap's existing Molotov-AI capability gate
(IGL-prework §13.5).

## 5. Two contrasting fixture plans

Per IGL-prework §4.3's DoD framing ("a default-heavy team should look measurably
different from a hit-heavy team") and §12's P3 row ("two contrasting plans"): author
two small `GameplanDefinition` JSON fixtures for the existing `arena_01`/`control_01`
test maps — e.g. a **measured default** (tags `DEFAULT, SLOW_TEMPO`; slots hold/anchor
zones near each site plus a MID-contest slot) and a **fast MID push** (tags `RUSH,
FAST_TEMPO, MID_CONTROL`; most slots objective MID, one lurker held back) — used by
this slice's own batch-comparison test, not yet by any production batch/viewer path
(no auto-selection exists until P5/P8).

## 6. Testing plan (per IGL-prework §13.2's layers, scoped to P3)

1. **Contracts:** schema errors (missing field, wrong slot count, unknown role,
   unreachable zone, wrong side/map, duplicate/contradictory tags, unsupported utility
   kind); `GameplanAssignment`'s slot-count/player-count mismatch rejection; deep
   immutability of loaded definitions.
2. **Execution:** a player bound to a gameplan zone objective actually produces
   `Push`/`Hold` candidates for that zone (not the hardcoded sites) — direct
   `TacticalAi` unit test, no full round needed. A player with no gameplan entry
   behaves exactly as before (regression, existing `TacticalAiTest`/`RoleIntegrationTest`
   etc. must stay green unmodified).
3. **Utility intent:** a utility objective measurably shifts which feasible local
   target `UtilityPlanner` picks, but never picks a zero-opportunity target just
   because it was requested (a "no real threat near the requested zone" fixture must
   still yield value `0`, matching today's zero-opportunity behavior).
4. **Behavioral/batch:** the two fixture plans produce measurably different tempo
   proxies (early-contact timing, plant-zone distribution) across a batch comparison —
   the closest P3 can get to IGL-prework's stylistic DoD without P5/P9's full
   measurement apparatus, which stays explicitly open per §13.3.
5. **Integration:** full `./gradlew test` stays green throughout — this slice must not
   change any existing scenario's default (no-gameplan) event hash.

## 7. Self-review

- **Placeholder scan:** none; every type/method above has a concrete shape.
- **Internal consistency:** `GameplanAssignment`'s two resolved maps
  (`zoneObjectivesByPlayer`/`utilityObjectivesByPlayer`) are exactly the two new
  optional `TacticalAi` constructor inputs from §3/§4 — no renamed fields between them.
- **Scope:** one implementation plan's worth of work — new package, two existing-class
  wiring points, two fixtures, and a test layer. Comparable in size to Block I's P2
  slice.
- **Ambiguity check:** "replace vs. add" for zone-objective candidates is resolved
  explicitly (replace the site pair; nothing else changes) — the alternative
  (add-as-extra-candidate with a bonus) was considered and rejected because it would
  make "plan changes real goals" a probabilistic outcome rather than the mechanical
  proof P3's DoD asks for; that softer version is what P4's Discipline integration
  reintroduces on purpose.
