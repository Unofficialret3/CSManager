# Block I P7: Personal IGL cost — design

## 0. Scope

Implements IGL-prework.md §9 (I4 — Personal IGL cost), slice P7 per §12's
implementation table:

> P7: I4 | Explicit calling load through Combatant/timing path; compatibility
> defaults | Isolated personal cost measured with fixed plans; no change to
> stored skills or non-IGL context

A constant, explicit personal attention cost applied to a designated IGL's
own reaction-acquisition timing, isolated to `DuelModel.tReact`'s GameSense
term. Reaction and every stored attribute value are read but never mutated.
A non-designated-IGL combatant reproduces today's formula byte-for-byte
("compatibility defaults" / "no change to... non-IGL context").

**Out of scope for this slice** (matching how P6 shipped — mechanism
proven, not yet reachable end-to-end in a real selector-driven match):

- Wiring a real selection/recommendation-driven designation into production
  match setup. P6's own `GameplanPhaseExecutor.designatedIgls` has no
  production caller yet either, and §12 explicitly frames P6 and P7 as
  "independent once their inputs exist, but implement/review them
  separately" — this slice implements and proves the mechanism against
  test/fixture-supplied designation, exactly matching the exit criterion's
  "isolated personal cost measured with fixed plans."
- Time-varying/accumulating call workload (§9 explicitly defers this: "a
  candidate implementation reduces only the GameSense contribution... Time-
  varying call workload... can be a later experiment").
- Any additive/flat-penalty alternative mechanism. §9 recommends the
  GameSense-reduction approach as the v1 default and explicitly warns
  against layering both a multiplicative and an additive penalty "to force
  an aggregate result" without a demonstrated product requirement for a
  nonzero cost at GameSense 0. No such requirement exists today, so this
  slice implements exactly one mechanism.
- Any change to `tAim`. §9 scopes the cost to reaction acquisition only;
  `tAim` already reads GameSense separately (via `preAimFactor`) for an
  unrelated purpose (pre-aim quality) and is not touched.

## 1. Key grounding facts (verified directly against source before writing
this spec — not assumed from memory of earlier slices)

- `DuelModel.tReact(Combatant self)`
  (`engine/src/main/java/.../engine/combat/DuelModel.java:173-179`), the
  exact current implementation:

  ```java
  static double tReact(Combatant self) {
      double surprise = Math.pow(1 - self.expectation(), 2);
      double base = MIN_REACT_MS + (BASE_REACT_MS - MIN_REACT_MS) * surprise;
      double reactSkill = (self.attributes().reaction() + self.attributes().gameSense()) / 200.0;
      return base * (1 - Math.pow(reactSkill, 1.5) * REACT_SKILL_MAX_REDUCTION)
              * (1 + FLASH_REACT_PENALTY_MAX * self.flashPenalty());
  }
  ```

  Constants in scope: `BASE_REACT_MS = 500.0`, `MIN_REACT_MS = 50.0`,
  `REACT_SKILL_MAX_REDUCTION = 0.6`.

- `Combatant` (`engine/src/main/java/.../engine/combat/Combatant.java`) is
  an 8-component record, deliberately decoupled from `engine.core.Player` so
  `DuelModel` stays a pure, directly testable function. It has a canonical
  8-arg constructor plus two convenience overloads (6-arg defaulting
  `health=FULL_HEALTH, flashPenalty=0.0`; 7-arg defaulting
  `flashPenalty=0.0`) — the exact template this slice's new field follows
  (see §2).

- `Player` (`engine/src/main/java/.../engine/core/Player.java`) is a plain
  final class with two constructors (5-arg delegating to a 6-arg canonical
  one with `Disposition.NEUTRAL`). `alive`/`health`/flash/fire-exposure are
  mutable per-round state; `id`/`side`/`mover`/`attributes`/`disposition`
  are fixed at construction.

- `RoundSetup.PlayerSetup`
  (`engine/src/main/java/.../engine/core/RoundSetup.java:104-118`) is a
  5-component record (`id, side, spawn, attributes, disposition`) with a
  single compact constructor — no existing compatibility overload, since
  every field has always been mandatory since this record was introduced.

- `RoundSimulator.toCombatant(Player self, Player opponent)`
  (`engine/src/main/java/.../engine/core/RoundSimulator.java:589-595`) is
  the **single production path** building a `Combatant` from live match
  state:

  ```java
  private Combatant toCombatant(Player self, Player opponent) {
      double distance = distanceBetween(self, opponent);
      double expectation = expectationOf(self, opponent);
      return new Combatant(
              self.attributes(), defaultWeapon, distance, movement.get(self.id()), expectation, false,
              self.health(), self.flashPenalty(engine.state().tickIndex()));
  }
  ```

  Called from `advanceCombat()` in two places: acquisition
  (`CombatTiming.acquire(toCombatant(player, target), ...)`, line 489 — the
  only call site that triggers `tReact`) and firing/damage
  (`toCombatant(shooter, target)`/`toCombatant(target, shooter)`, lines
  523-524, which feed `CombatTiming.damage`, not `tReact`). Every call
  builds the `Combatant` from `self`'s own `attributes()` — confirming that
  threading `self.isDesignatedIgl()` into this one method covers every live
  case where `tReact` is invoked.

- `Attributes`
  (`engine/src/main/java/.../engine/core/Attributes.java`) already carries
  a `leadership` field, `[0, 100]`, validated the same way as every other
  attribute. It is already read by `engine.igl.TeamPlanEvaluator.recommend`
  (P5) to scale recommendation/decision quality — this slice is a second,
  mechanically distinct use of the same attribute ("how good a leader are
  you" → both better decisions *and* less personal cost while leading), not
  a new or redundant attribute.

- Designated-IGL representation from P6: `GameplanPhaseExecutor` (package
  `engine.ai`) holds a private `Map<Side, PlayerId> designatedIgls`, with
  no production caller constructing it with real data yet — only test call
  sites. This slice does **not** read or depend on that map at all; per the
  chosen design (confirmed with the user), P7 introduces its own,
  independent `boolean isDesignatedIgl` fixed on `Player`/`PlayerSetup` at
  round-construction time, entirely decoupled from P6's `engine.ai` type.
  This avoids any new dependency from `engine.core`/`engine.combat` onto
  `engine.ai`, and matches §12's explicit note that P6 and P7 are
  independent slices.

- Gated directories (CLAUDE.md): both `engine.combat` (`Combatant`,
  `DuelModel`) and the package holding `RoundSimulator`
  (`engine.core`, not gated, but calls into `engine.combat`) are touched.
  `engine.combat` changes require explicit go-ahead — obtained: the user
  approved this design in chat before authorizing implementation.

## 2. `Combatant`: new `designatedIgl` field

Ninth record component, appended after `flashPenalty` (matching that
field's own precedent as the most recently added optional-with-default
field):

```java
public record Combatant(
        Attributes attributes,
        WeaponDefinition weapon,
        double distance,
        MovementState movementState,
        double expectation,
        boolean armored,
        double health,
        double flashPenalty,
        boolean designatedIgl) {
```

No new validation needed in the compact constructor — a `boolean` has no
invalid values. Both existing convenience constructors (6-arg, 7-arg) are
extended to pass `false` for this new field, so every pre-P7 call site
(production and test) continues to compile and behaves identically. A new
7-arg-plus-flag convenience overload is **not** added; call sites that need
`designatedIgl = true` use the canonical 9-arg constructor directly (there
are few enough — `RoundSimulator.toCombatant` plus a handful of new unit
tests — that a dedicated overload would be premature).

## 3. `Player`: new `isDesignatedIgl` field

Fixed at construction, immutable for the round (designation does not change
mid-round even if the IGL dies — P6 already handles the "dead IGL"
consequence at the call-issuing level via `TransitionKind`, not by revoking
designation):

```java
private final boolean isDesignatedIgl;
```

The existing 5-arg constructor (delegating to the 6-arg canonical one with
`Disposition.NEUTRAL`) gains a compatibility overload: the current 5-arg
signature stays exactly as-is and now also delegates `isDesignatedIgl =
false`; the current 6-arg canonical constructor gains a 7-arg overload
accepting the new flag, and becomes the new canonical constructor. Concretely:

```java
public Player(PlayerId id, Side side, Mover mover, Attributes attributes) {
    this(id, side, mover, attributes, Disposition.NEUTRAL, false);
}

public Player(PlayerId id, Side side, Mover mover, Attributes attributes, Disposition disposition) {
    this(id, side, mover, attributes, disposition, false);
}

public Player(PlayerId id, Side side, Mover mover, Attributes attributes, Disposition disposition,
        boolean isDesignatedIgl) {
    this.id = id;
    this.side = side;
    this.mover = mover;
    this.attributes = attributes;
    this.disposition = disposition;
    this.isDesignatedIgl = isDesignatedIgl;
}
```

New public accessor:

```java
public boolean isDesignatedIgl() {
    return isDesignatedIgl;
}
```

Every existing 4-arg and 5-arg `new Player(...)` call site across the
codebase continues to compile unchanged and now explicitly defaults to
`isDesignatedIgl = false` — full backward compatibility.

## 4. `RoundSetup.PlayerSetup`: new `isDesignatedIgl` field

Sixth record component, with a compatibility constructor preserving the
existing 5-arg shape (mirroring `RoundSetup` itself, which already has this
exact pattern for `gameplanZoneObjectives`):

```java
public record PlayerSetup(PlayerId id, Side side, Position spawn, Attributes attributes,
        Disposition disposition, boolean isDesignatedIgl) {

    /**
     * Creates a player setup with no IGL designation (roadmap I, P0-P6
     * behavior, unchanged) — every caller predating roadmap I's P7.
     */
    public PlayerSetup(PlayerId id, Side side, Position spawn, Attributes attributes, Disposition disposition) {
        this(id, side, spawn, attributes, disposition, false);
    }

    public PlayerSetup {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(spawn, "spawn");
        Objects.requireNonNull(attributes, "attributes");
        Objects.requireNonNull(disposition, "disposition");
    }
}
```

`StandardRound.assemble` (`engine/src/main/java/.../engine/core/
StandardRound.java:59-62`) threads this straight through into the new
`Player` constructor:

```java
for (RoundSetup.PlayerSetup spec : setup.players()) {
    Mover mover = new Mover(map, spec.spawn(), MOVE_SPEED_UNITS_PER_SECOND);
    players.add(new Player(spec.id(), spec.side(), mover, spec.attributes(), spec.disposition(),
            spec.isDesignatedIgl()));
}
```

## 5. `DuelModel.tReact`: the cost itself

Two new constants and one new private helper, plus the `reactSkill` line's
GameSense term becomes conditional:

```java
/** Fraction of a designated IGL's GameSense contribution to tReact lost to
 *  personal attention burden, at leadership 0 (roadmap I, P7/§9). Unsourced
 *  placeholder pending P10 calibration. */
private static final double IGL_ATTENTION_COST_MAX = 0.35;
/** The same cost's floor, at leadership 100 — a stronger natural leader is
 *  less personally burdened by calling, not immune to it. Unsourced
 *  placeholder pending P10 calibration. */
private static final double IGL_ATTENTION_COST_MIN = 0.25;
```

```java
static double tReact(Combatant self) {
    double surprise = Math.pow(1 - self.expectation(), 2);
    double base = MIN_REACT_MS + (BASE_REACT_MS - MIN_REACT_MS) * surprise;
    double effectiveGameSense = self.designatedIgl()
            ? self.attributes().gameSense() * (1 - iglAttentionCost(self))
            : self.attributes().gameSense();
    double reactSkill = (self.attributes().reaction() + effectiveGameSense) / 200.0;
    return base * (1 - Math.pow(reactSkill, 1.5) * REACT_SKILL_MAX_REDUCTION)
            * (1 + FLASH_REACT_PENALTY_MAX * self.flashPenalty());
}

/**
 * The fraction of {@code self}'s GameSense contribution to {@link #tReact}
 * lost to the personal attention burden of being the designated IGL
 * (roadmap I, P7/§9): {@link #IGL_ATTENTION_COST_MAX} at {@code leadership
 * == 0}, linearly interpolating down to {@link #IGL_ATTENTION_COST_MIN} at
 * {@code leadership == 100} — a stronger natural leader carries the calling
 * load slightly better, without eliminating it. Only called for a
 * designated IGL; never affects a non-designated combatant's timing.
 *
 * @param self a designated-IGL combatant
 * @return the cost fraction, in {@code [IGL_ATTENTION_COST_MIN, IGL_ATTENTION_COST_MAX]}
 */
private static double iglAttentionCost(Combatant self) {
    double leadershipFraction = self.attributes().leadership() / 100.0;
    return IGL_ATTENTION_COST_MAX - (IGL_ATTENTION_COST_MAX - IGL_ATTENTION_COST_MIN) * leadershipFraction;
}
```

**Guarantees this preserves, all verifiable directly from the formula
shape:**

- `designatedIgl() == false` (the default for every existing call site):
  `effectiveGameSense == self.attributes().gameSense()` exactly —
  `reactSkill`, and therefore every downstream value, is byte-identical to
  today's formula. This is the "compatibility defaults" / "no change to...
  non-IGL context" exit criterion, satisfied structurally, not by
  convention.
- `gameSense == 0`: `effectiveGameSense = 0 * (1 - cost) = 0` regardless of
  `designatedIgl` or `leadership` — the boundary §9 asks to be tested
  explicitly holds by construction, not by a special case.
- Two designated IGLs with identical `reaction`/`gameSense` but different
  `leadership`: the higher-`leadership` one has a strictly smaller
  `iglAttentionCost`, so a strictly larger `effectiveGameSense`, so a
  strictly smaller (faster) `tReact` — "good IGLs are slightly less
  affected," as requested.
- `tAim` is untouched — it has its own separate `gameSenseFraction` read
  (`self.attributes().gameSense() / 100.0`, inside `preAimFactor`) that
  this slice does not modify at all.

## 6. `RoundSimulator.toCombatant`: wiring

One-line addition, threading the new flag through the single production
construction path:

```java
private Combatant toCombatant(Player self, Player opponent) {
    double distance = distanceBetween(self, opponent);
    double expectation = expectationOf(self, opponent);
    return new Combatant(
            self.attributes(), defaultWeapon, distance, movement.get(self.id()), expectation, false,
            self.health(), self.flashPenalty(engine.state().tickIndex()), self.isDesignatedIgl());
}
```

No other change to `RoundSimulator`, `advanceCombat()`, or any other
`engine.core` type. This is the complete extent of this slice's touch on
`engine.core` — everything else (constants, the cost formula) lives in
`engine.combat`.

## 7. Testing plan

1. **`CombatantTest`** (existing file, extend): a new 9-arg canonical
   construction with `designatedIgl = true` round-trips through the
   accessor; both existing convenience constructors default the new field
   to `false`.
2. **`DuelModelTest`** (existing file, extend):
   - Zero-cost reproduction: `tReact` for a non-designated combatant with
     given attributes equals `tReact` for the identical combatant built
     before this change would have produced — implemented as: construct
     two combatants differing only in `designatedIgl` (`false` vs `true`,
     otherwise identical attributes/expectation/flashPenalty), assert the
     `designatedIgl = false` one's `tReact` is unaffected by whatever the
     other produces, and separately assert its value is exactly what the
     pre-P7 formula would compute by hand for known inputs.
   - Nonzero-cost effect: a designated-IGL combatant with `gameSense > 0`
     has a strictly larger `tReact` than an otherwise-identical
     non-designated combatant.
   - GameSense-0 boundary: a designated-IGL combatant with `gameSense = 0`
     has `tReact` exactly equal to an otherwise-identical non-designated
     combatant's `tReact` — the cost has zero effect, tested explicitly per
     §9's own instruction, not just inferred from the formula.
   - Leadership scaling: two designated-IGL combatants, identical
     `reaction`/`gameSense`/expectation/flashPenalty, differing only in
     `leadership` (e.g. `0` vs `100`) — the `leadership = 100` combatant's
     `tReact` is strictly smaller (faster) than the `leadership = 0`
     combatant's, and both remain strictly larger than the non-designated
     baseline's `tReact` (leadership reduces the cost, never eliminates
     it — `IGL_ATTENTION_COST_MIN = 0.25 > 0`).
3. **`PlayerTest`** (existing file, extend): `isDesignatedIgl()` defaults to
   `false` via both existing constructors; the new 6-arg constructor
   round-trips `true`.
4. **`RoundSetupTest`** (existing file, extend): `PlayerSetup`'s 5-arg
   compatibility constructor defaults `isDesignatedIgl` to `false`; the
   6-arg canonical constructor round-trips `true`.
5. **One `RoundSimulator`-level integration test** (new or extended
   existing round-simulator test file): construct a round via
   `StandardRound.assemble` with one `PlayerSetup` marked
   `isDesignatedIgl = true`, run enough ticks to trigger a real acquisition
   event for that player, and confirm (via whatever existing test seam
   reads `CombatActivity`/timing events, or a direct
   `combatStatusOf`/`FireState`-adjacent read if one already exists in
   test code) that the observed reaction timing reflects the cost — proving
   the wiring end-to-end, not just the isolated formula.

## 8. Self-review

- **Placeholder scan:** no TBD/TODO. `IGL_ATTENTION_COST_MAX`/`_MIN` are
  explicitly documented as unsourced placeholders pending P10 calibration,
  matching this project's established convention for untuned constants
  (e.g. `FLASH_REACT_PENALTY_MAX`) — this is a deliberate, flagged
  placeholder value, not a gap.
- **Internal consistency:** the `Combatant`/`Player`/`PlayerSetup`
  compatibility-constructor pattern is applied identically at all three
  levels, each defaulting the new field to `false`/unaffected, matching
  `RoundSetup`'s own existing precedent for `gameplanZoneObjectives`.
- **Scope check:** touches exactly `Combatant`, `Player`,
  `RoundSetup.PlayerSetup`, `StandardRound.assemble`, `DuelModel.tReact`
  (plus two new constants and one new private helper), and
  `RoundSimulator.toCombatant`. No other file changes. Single, bounded
  mechanism — no decomposition needed.
- **Ambiguity check:** the formula's every guarantee (zero-cost-when-not-
  IGL, vanishes-at-GameSense-0, leadership-reduces-but-never-eliminates-
  cost) is stated precisely with the exact constant values, not left for
  an implementer to infer.
