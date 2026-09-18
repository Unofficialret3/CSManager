# Block I P7: Personal IGL Cost Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a constant, explicit personal attention cost to a designated IGL's own reaction-acquisition timing (`DuelModel.tReact`), isolated to the GameSense term, scaled down by the player's Leadership — with full backward compatibility for every existing caller.

**Architecture:** `Combatant` and `Player` each gain a new boolean field (`designatedIgl`/`isDesignatedIgl`), fixed at construction, threaded from `RoundSetup.PlayerSetup` through `StandardRound.assemble` into `Player`, and from `Player` into `Combatant` via `RoundSimulator.toCombatant` — the single production path that builds a `Combatant` from live match state. `DuelModel.tReact` reads the flag (and, when set, the combatant's `leadership` attribute) to compute a reduced effective GameSense contribution. Every new field defaults to `false`/unaffected via compatibility constructors, so no pre-P7 call site changes behavior.

**Tech Stack:** Java 21, Gradle, JUnit 5.

**Spec:** `docs/superpowers/specs/2026-09-18-block-i-p7-personal-igl-cost-design.md`

## Global Constraints

- Zero change to `Reaction` or any stored attribute value — only `tReact`'s *use* of GameSense changes, and only for a designated IGL.
- A non-designated combatant's `tReact` is byte-identical to today's formula (`designatedIgl() == false` is every pre-P7 call site's implicit default).
- At `gameSense == 0`, the cost has zero effect regardless of `designatedIgl`/`leadership` — test this boundary explicitly, not just by formula inspection.
- `IGL_ATTENTION_COST_MAX = 0.35` (at `leadership == 0`), `IGL_ATTENTION_COST_MIN = 0.25` (at `leadership == 100`), linear interpolation between them — both are documented, unsourced placeholders pending P10 calibration.
- `tAim` is not touched — its own separate GameSense read (`preAimFactor`) is out of scope for this slice.
- No wiring of a real selector-driven designation into production match setup — this slice proves the mechanism against test/fixture-supplied designation, matching the exit criterion "isolated personal cost measured with fixed plans."
- No new dependency from `engine.core`/`engine.combat` onto `engine.ai`/`engine.igl` — the new fields are plain booleans, entirely independent of P6's `GameplanPhaseExecutor.designatedIgls`.
- `engine.combat` is a CLAUDE.md-gated directory; this plan's changes there were explicitly approved by the user during brainstorming.
- No `HashMap`/`HashSet` in decision-relevant code; no wall-clock reads in `engine`; every public/package-private member gets Javadoc per CLAUDE.md's convention.

---

### Task 1: `Combatant` — add the `designatedIgl` field

**Files:**
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/combat/Combatant.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/combat/CombatantTest.java`

**Interfaces:**
- Produces: `Combatant`'s canonical constructor becomes 9-arg, gaining a trailing `boolean designatedIgl` component and its accessor `designatedIgl()`. Both existing convenience constructors (6-arg, 7-arg) default it to `false`. Task 2 reads `self.designatedIgl()` inside `DuelModel.tReact`. Task 5 constructs designated-IGL `Combatant`s via `RoundSimulator.toCombatant`.

- [ ] **Step 1: Write the failing tests**

Read the current full content of
`engine/src/test/java/io/github/unofficialret3/cssim/engine/combat/CombatantTest.java`
first. Find its import block:

```java
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
```

Replace with:

```java
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
```

Find the file's closing brace (the very last line):

```java
    @Test
    void nullAttributesThrows() {
        assertThrows(NullPointerException.class,
                () -> new Combatant(null, weapon(), 0, MovementState.STANDING, 0.5, false));
    }
}
```

Replace with:

```java
    @Test
    void nullAttributesThrows() {
        assertThrows(NullPointerException.class,
                () -> new Combatant(null, weapon(), 0, MovementState.STANDING, 0.5, false));
    }

    @Test
    void sixArgConvenienceConstructorDefaultsToNotDesignatedIgl() {
        Combatant c = new Combatant(Attributes.AVERAGE, weapon(), 0, MovementState.STANDING, 0.5, false);

        assertFalse(c.designatedIgl());
    }

    @Test
    void sevenArgConvenienceConstructorDefaultsToNotDesignatedIgl() {
        Combatant c = new Combatant(Attributes.AVERAGE, weapon(), 0, MovementState.STANDING, 0.5, false, 40.0);

        assertFalse(c.designatedIgl());
    }

    @Test
    void canonicalConstructorCarriesAnExplicitDesignatedIglFlag() {
        Combatant c = new Combatant(
                Attributes.AVERAGE, weapon(), 0, MovementState.STANDING, 0.5, false, 100.0, 0.75, true);

        assertTrue(c.designatedIgl());
    }
}
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew :engine:test --tests "*.combat.CombatantTest"`
Expected: FAIL to compile — `designatedIgl()` doesn't exist yet, and the
canonical constructor doesn't accept a 9th argument yet.

- [ ] **Step 3: Add the `designatedIgl` field**

Read the current full content of
`engine/src/main/java/io/github/unofficialret3/cssim/engine/combat/Combatant.java`
first. Find the record's Javadoc and declaration:

```java
 * @param flashPenalty   this combatant's current flash-induced reaction penalty,
 *                       {@code [0, 1]} — {@code 0} unaffected, {@code 1} maximal (just
 *                       past full blindness). Externally supplied, same as {@code
 *                       expectation}: {@code engine.core.Player#flashPenalty} is the
 *                       real source (roadmap H2). Read by {@link DuelModel#tReact}
 */
public record Combatant(
        Attributes attributes,
        WeaponDefinition weapon,
        double distance,
        MovementState movementState,
        double expectation,
        boolean armored,
        double health,
        double flashPenalty) {
```

Replace with:

```java
 * @param flashPenalty   this combatant's current flash-induced reaction penalty,
 *                       {@code [0, 1]} — {@code 0} unaffected, {@code 1} maximal (just
 *                       past full blindness). Externally supplied, same as {@code
 *                       expectation}: {@code engine.core.Player#flashPenalty} is the
 *                       real source (roadmap H2). Read by {@link DuelModel#tReact}
 * @param designatedIgl  whether this combatant is currently their side's designated
 *                       IGL (roadmap I, P7/§9) — {@code false} for every pre-P7 call
 *                       site via the convenience constructors below. Externally
 *                       supplied, same as {@code expectation}/{@code flashPenalty}:
 *                       {@code engine.core.Player#isDesignatedIgl} is the real source.
 *                       Read by {@link DuelModel#tReact}, which also reads {@code
 *                       attributes().leadership()} when this is {@code true}
 */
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

Find the two convenience constructors:

```java
    public Combatant(
            Attributes attributes, WeaponDefinition weapon, double distance, MovementState movementState,
            double expectation, boolean armored) {
        this(attributes, weapon, distance, movementState, expectation, armored, FULL_HEALTH, 0.0);
    }

    /**
     * Creates a combatant with no flash penalty — the common case outside a trade
     * (roadmap C4), which is the only place a nonzero {@code health} matters today.
     *
     * @param attributes    this combatant's skill attributes
     * @param weapon        this combatant's weapon
     * @param distance      distance to the opponent, in game units
     * @param movementState this combatant's own movement state
     * @param expectation   how much this combatant expects contact right now, {@code [0, 1]}
     * @param armored       whether this combatant is wearing armor
     * @param health        this combatant's current health entering this fight
     */
    public Combatant(
            Attributes attributes, WeaponDefinition weapon, double distance, MovementState movementState,
            double expectation, boolean armored, double health) {
        this(attributes, weapon, distance, movementState, expectation, armored, health, 0.0);
    }
}
```

Replace with:

```java
    public Combatant(
            Attributes attributes, WeaponDefinition weapon, double distance, MovementState movementState,
            double expectation, boolean armored) {
        this(attributes, weapon, distance, movementState, expectation, armored, FULL_HEALTH, 0.0, false);
    }

    /**
     * Creates a combatant with no flash penalty — the common case outside a trade
     * (roadmap C4), which is the only place a nonzero {@code health} matters today.
     *
     * @param attributes    this combatant's skill attributes
     * @param weapon        this combatant's weapon
     * @param distance      distance to the opponent, in game units
     * @param movementState this combatant's own movement state
     * @param expectation   how much this combatant expects contact right now, {@code [0, 1]}
     * @param armored       whether this combatant is wearing armor
     * @param health        this combatant's current health entering this fight
     */
    public Combatant(
            Attributes attributes, WeaponDefinition weapon, double distance, MovementState movementState,
            double expectation, boolean armored, double health) {
        this(attributes, weapon, distance, movementState, expectation, armored, health, 0.0, false);
    }
}
```

- [ ] **Step 4: Run the tests to verify they pass**

Run: `./gradlew :engine:test --tests "*.combat.CombatantTest"`
Expected: PASS, all tests (7 existing + 3 new).

- [ ] **Step 5: Run the full engine regression suite**

Run: `./gradlew :engine:test`
Expected: PASS. This adds a field to a widely-used record — confirm nothing
else in the engine module broke.

- [ ] **Step 6: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/combat/Combatant.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/combat/CombatantTest.java
git commit -m "$(cat <<'EOF'
Add Combatant.designatedIgl, defaulting to false (Block I P7)

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

### Task 2: `DuelModel.tReact` — the attention-cost formula

**Files:**
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/combat/DuelModel.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/combat/DuelModelTest.java`

**Interfaces:**
- Consumes: `Combatant#designatedIgl(): boolean` (Task 1); `Attributes#leadership(): double` (already exists, `[0, 100]`).
- Produces: two new package-private-visible-via-class constants
  `IGL_ATTENTION_COST_MAX = 0.35`, `IGL_ATTENTION_COST_MIN = 0.25`; a new
  private static method `iglAttentionCost(Combatant self): double`. No new
  public surface — `tReact`'s own signature is unchanged.

- [ ] **Step 1: Write the failing tests**

Read the current full content of
`engine/src/test/java/io/github/unofficialret3/cssim/engine/combat/DuelModelTest.java`
first (it's 547 lines; you only need to edit the `// --- tReact ---` section
around lines 95-155). Find:

```java
    @Test
    void tReactScalesLinearlyWithPartialFlashPenalty() {
        Combatant c = flashedCombatant(
                new Attributes(0, 0, 0, 0, 0, 0, 50), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 1.0, false, 0.5);

        assertEquals(75.0, DuelModel.tReact(c), DELTA); // 50 * (1 + 0.5)
    }

    // --- tAim -----------------------------------------------------------------------
```

Replace with:

```java
    @Test
    void tReactScalesLinearlyWithPartialFlashPenalty() {
        Combatant c = flashedCombatant(
                new Attributes(0, 0, 0, 0, 0, 0, 50), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 1.0, false, 0.5);

        assertEquals(75.0, DuelModel.tReact(c), DELTA); // 50 * (1 + 0.5)
    }

    // --- Personal IGL cost (roadmap I, P7/§9) ---------------------------------------

    @Test
    void tReactForANonDesignatedCombatantIsUnaffectedRegardlessOfLeadership() {
        Combatant lowLeadershipNotDesignated = new Combatant(
                new Attributes(0, 0, 0, 100, 100, 0, 50, 50, 0), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 1.0, false, Combatant.FULL_HEALTH, 0.0, false);
        Combatant highLeadershipNotDesignated = new Combatant(
                new Attributes(0, 0, 0, 100, 100, 0, 50, 50, 100), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 1.0, false, Combatant.FULL_HEALTH, 0.0, false);

        assertEquals(20.0, DuelModel.tReact(lowLeadershipNotDesignated), DELTA); // 50 * (1 - 0.6), unaffected
        assertEquals(20.0, DuelModel.tReact(highLeadershipNotDesignated), DELTA);
    }

    @Test
    void tReactForADesignatedIglVanishesTheGameSenseCostAtZeroGameSense() {
        Combatant designatedZeroGameSense = new Combatant(
                new Attributes(0, 0, 0, 0, 0, 0, 50, 50, 0), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 1.0, false, Combatant.FULL_HEALTH, 0.0, true);
        Combatant baseline = combatant(
                new Attributes(0, 0, 0, 0, 0, 0, 50), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 1.0, false);

        assertEquals(50.0, DuelModel.tReact(designatedZeroGameSense), DELTA); // MIN_REACT_MS, cost has no term to act on
        assertEquals(DuelModel.tReact(baseline), DuelModel.tReact(designatedZeroGameSense), DELTA);
    }

    @Test
    void tReactForADesignatedIglAtZeroLeadershipIsSlowerThanAnIdenticalNonDesignatedCombatant() {
        Combatant designated = new Combatant(
                new Attributes(0, 0, 0, 100, 100, 0, 50, 50, 0), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 1.0, false, Combatant.FULL_HEALTH, 0.0, true);
        Combatant baseline = combatant(
                new Attributes(0, 0, 0, 100, 100, 0, 50), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 1.0, false);

        assertTrue(DuelModel.tReact(designated) > DuelModel.tReact(baseline),
                () -> "expected the designated IGL's tReact (" + DuelModel.tReact(designated)
                        + "ms) to exceed the identical non-designated baseline (" + DuelModel.tReact(baseline) + "ms)");
    }

    @Test
    void tReactForADesignatedIglImprovesWithHigherLeadershipButNeverReachesTheNonDesignatedBaseline() {
        Combatant lowLeadership = new Combatant(
                new Attributes(0, 0, 0, 100, 100, 0, 50, 50, 0), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 1.0, false, Combatant.FULL_HEALTH, 0.0, true);
        Combatant highLeadership = new Combatant(
                new Attributes(0, 0, 0, 100, 100, 0, 50, 50, 100), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 1.0, false, Combatant.FULL_HEALTH, 0.0, true);
        Combatant baseline = combatant(
                new Attributes(0, 0, 0, 100, 100, 0, 50), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 1.0, false);

        assertTrue(DuelModel.tReact(highLeadership) < DuelModel.tReact(lowLeadership),
                () -> "expected higher leadership (" + DuelModel.tReact(highLeadership)
                        + "ms) to react faster than lower leadership (" + DuelModel.tReact(lowLeadership) + "ms)");
        assertTrue(DuelModel.tReact(highLeadership) > DuelModel.tReact(baseline),
                () -> "expected even max leadership (" + DuelModel.tReact(highLeadership)
                        + "ms) to remain slower than the non-designated baseline (" + DuelModel.tReact(baseline)
                        + "ms), since IGL_ATTENTION_COST_MIN > 0");
    }

    // --- tAim -----------------------------------------------------------------------
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew :engine:test --tests "*.combat.DuelModelTest"`
Expected: `tReactForANonDesignatedCombatantIsUnaffectedRegardlessOfLeadership`
passes already (the formula hasn't changed yet, and `designatedIgl=false`
plus any leadership is a no-op under the *old* formula too — this is
expected and fine, it's asserting a property that must stay true).
`tReactForADesignatedIglVanishesTheGameSenseCostAtZeroGameSense` also
passes trivially today (gameSense=0 already makes both sides equal). The
two comparison tests
(`tReactForADesignatedIglAtZeroLeadershipIsSlowerThanAnIdenticalNonDesignatedCombatant`,
`tReactForADesignatedIglImprovesWithHigherLeadershipButNeverReachesTheNonDesignatedBaseline`)
FAIL, since `designatedIgl`/`leadership` have no effect on `tReact` yet —
both assert a strict difference that doesn't exist before Step 3.

- [ ] **Step 3: Implement the attention-cost formula**

Read the current full content of
`engine/src/main/java/io/github/unofficialret3/cssim/engine/combat/DuelModel.java`
first. Find the constants block:

```java
    private static final double BASE_REACT_MS = 500.0;
    private static final double MIN_REACT_MS = 50.0;
    private static final double REACT_SKILL_MAX_REDUCTION = 0.6;
    /** Placeholder (roadmap H2, unsourced): at max flash penalty, reaction time doubles. */
    private static final double FLASH_REACT_PENALTY_MAX = 1.0;
```

Replace with:

```java
    private static final double BASE_REACT_MS = 500.0;
    private static final double MIN_REACT_MS = 50.0;
    private static final double REACT_SKILL_MAX_REDUCTION = 0.6;
    /** Placeholder (roadmap H2, unsourced): at max flash penalty, reaction time doubles. */
    private static final double FLASH_REACT_PENALTY_MAX = 1.0;
    /** Fraction of a designated IGL's GameSense contribution to {@link #tReact} lost to
     *  personal attention burden, at leadership 0 (roadmap I, P7/§9). Unsourced
     *  placeholder pending P10 calibration. */
    private static final double IGL_ATTENTION_COST_MAX = 0.35;
    /** The same cost's floor, at leadership 100 — a stronger natural leader is less
     *  personally burdened by calling, not immune to it. Unsourced placeholder pending
     *  P10 calibration. */
    private static final double IGL_ATTENTION_COST_MIN = 0.25;
```

Find `tReact` itself:

```java
    static double tReact(Combatant self) {
        double surprise = Math.pow(1 - self.expectation(), 2);
        double base = MIN_REACT_MS + (BASE_REACT_MS - MIN_REACT_MS) * surprise;
        double reactSkill = (self.attributes().reaction() + self.attributes().gameSense()) / 200.0;
        return base * (1 - Math.pow(reactSkill, 1.5) * REACT_SKILL_MAX_REDUCTION)
                * (1 + FLASH_REACT_PENALTY_MAX * self.flashPenalty());
    }
```

Replace with:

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
     * The fraction of {@code self}'s GameSense contribution to {@link #tReact} lost to
     * the personal attention burden of being the designated IGL (roadmap I, P7/§9):
     * {@link #IGL_ATTENTION_COST_MAX} at {@code leadership == 0}, linearly interpolating
     * down to {@link #IGL_ATTENTION_COST_MIN} at {@code leadership == 100} — a stronger
     * natural leader carries the calling load slightly better, without eliminating it.
     * Only meaningful for a designated IGL; {@link #tReact} never calls this for a
     * non-designated combatant.
     *
     * @param self a designated-IGL combatant
     * @return the cost fraction, in {@code [IGL_ATTENTION_COST_MIN, IGL_ATTENTION_COST_MAX]}
     */
    private static double iglAttentionCost(Combatant self) {
        double leadershipFraction = self.attributes().leadership() / 100.0;
        return IGL_ATTENTION_COST_MAX - (IGL_ATTENTION_COST_MAX - IGL_ATTENTION_COST_MIN) * leadershipFraction;
    }
```

- [ ] **Step 4: Run the tests to verify they pass**

Run: `./gradlew :engine:test --tests "*.combat.DuelModelTest"`
Expected: PASS, all tests (the full file's existing ~547 lines of tests plus
the 4 new ones).

- [ ] **Step 5: Run the full engine regression suite**

Run: `./gradlew :engine:test`
Expected: PASS. `tReact`'s non-designated path is untouched, but this
touches the most heavily-relied-on timing function in the module — confirm
every existing combat test (trade resolution, timeline tests, etc.) is
still green.

- [ ] **Step 6: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/combat/DuelModel.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/combat/DuelModelTest.java
git commit -m "$(cat <<'EOF'
Add the personal IGL attention cost to DuelModel.tReact (Block I P7)

Reduces only a designated IGL's GameSense contribution to reaction
timing, scaled by their leadership (0.35 at leadership 0, down to
0.25 at leadership 100 - unsourced placeholders pending P10
calibration). Non-designated combatants are unaffected; the cost
vanishes at GameSense 0 by construction.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

### Task 3: `Player` — add the `isDesignatedIgl` field

**Files:**
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/Player.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/PlayerTest.java`

**Interfaces:**
- Produces: `Player` gains a new public accessor `isDesignatedIgl(): boolean`
  and a new 6-arg canonical constructor
  `Player(PlayerId, Side, Mover, Attributes, Disposition, boolean)`. The
  existing 4-arg and 5-arg constructors are preserved exactly and now
  default the new field to `false`. Task 4 threads `spec.isDesignatedIgl()`
  through `StandardRound.assemble` into this constructor. Task 5 reads
  `self.isDesignatedIgl()` inside `RoundSimulator.toCombatant`.

- [ ] **Step 1: Write the failing tests**

Read the current full content of
`engine/src/test/java/io/github/unofficialret3/cssim/engine/core/PlayerTest.java`
first. Find the file's closing brace:

```java
    @Test
    void updateFireExposureResetsAsSoonAsTheyLeaveFire() {
        Player player = player();
        player.updateFireExposure(true);
        player.updateFireExposure(true);

        player.updateFireExposure(false);

        assertEquals(0, player.fireExposureTicks());
    }
}
```

Replace with:

```java
    @Test
    void updateFireExposureResetsAsSoonAsTheyLeaveFire() {
        Player player = player();
        player.updateFireExposure(true);
        player.updateFireExposure(true);

        player.updateFireExposure(false);

        assertEquals(0, player.fireExposureTicks());
    }

    @Test
    void notDesignatedIglByDefaultViaTheFourArgConstructor() {
        assertFalse(player().isDesignatedIgl());
    }

    @Test
    void notDesignatedIglByDefaultViaTheFiveArgConstructor() {
        GridMap map = testMap();
        Mover mover = new Mover(map, map.cellCenter(new GridPosition(0, 0)), 100.0);
        Player player = new Player(new PlayerId(1), Side.T, mover, Attributes.AVERAGE, Disposition.NEUTRAL);

        assertFalse(player.isDesignatedIgl());
    }

    @Test
    void theSixArgConstructorCarriesAnExplicitDesignation() {
        GridMap map = testMap();
        Mover mover = new Mover(map, map.cellCenter(new GridPosition(0, 0)), 100.0);
        Player player = new Player(new PlayerId(1), Side.T, mover, Attributes.AVERAGE, Disposition.NEUTRAL, true);

        assertTrue(player.isDesignatedIgl());
    }
}
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew :engine:test --tests "*.core.PlayerTest"`
Expected: FAIL to compile — `isDesignatedIgl()` doesn't exist yet, and the
6-arg constructor doesn't exist yet.

- [ ] **Step 3: Add the field, accessor and constructor**

Read the current full content of
`engine/src/main/java/io/github/unofficialret3/cssim/engine/core/Player.java`
first. Find the field declarations:

```java
    private final PlayerId id;
    private final Side side;
    private final Mover mover;
    private final Attributes attributes;
    private final Disposition disposition;
    private boolean alive = true;
```

Replace with:

```java
    private final PlayerId id;
    private final Side side;
    private final Mover mover;
    private final Attributes attributes;
    private final Disposition disposition;
    private final boolean isDesignatedIgl;
    private boolean alive = true;
```

Find the two existing constructors:

```java
    public Player(PlayerId id, Side side, Mover mover, Attributes attributes) {
        this(id, side, mover, attributes, Disposition.NEUTRAL);
    }

    /**
     * Creates a player, alive, at whatever position its {@link Mover} starts at.
     *
     * @param id          this player's identifier
     * @param side        this player's team side
     * @param mover       this player's position and movement
     * @param attributes  this player's skill attributes
     * @param disposition this player's disposition (roadmap F5) — what they want to do,
     *                    distinct from {@code attributes}' what they're capable of
     */
    public Player(PlayerId id, Side side, Mover mover, Attributes attributes, Disposition disposition) {
        this.id = id;
        this.side = side;
        this.mover = mover;
        this.attributes = attributes;
        this.disposition = disposition;
    }
```

Replace with:

```java
    public Player(PlayerId id, Side side, Mover mover, Attributes attributes) {
        this(id, side, mover, attributes, Disposition.NEUTRAL, false);
    }

    /**
     * Creates a player, alive, at whatever position its {@link Mover} starts at, not
     * currently designated IGL (roadmap I, P0-P6 behavior, unchanged) — every caller
     * predating roadmap I's P7.
     *
     * @param id          this player's identifier
     * @param side        this player's team side
     * @param mover       this player's position and movement
     * @param attributes  this player's skill attributes
     * @param disposition this player's disposition (roadmap F5) — what they want to do,
     *                    distinct from {@code attributes}' what they're capable of
     */
    public Player(PlayerId id, Side side, Mover mover, Attributes attributes, Disposition disposition) {
        this(id, side, mover, attributes, disposition, false);
    }

    /**
     * Creates a player, alive, at whatever position its {@link Mover} starts at.
     *
     * @param id              this player's identifier
     * @param side            this player's team side
     * @param mover           this player's position and movement
     * @param attributes      this player's skill attributes
     * @param disposition     this player's disposition (roadmap F5) — what they want to
     *                        do, distinct from {@code attributes}' what they're capable of
     * @param isDesignatedIgl whether this player is currently their side's designated
     *                        IGL (roadmap I, P7/§9) — fixed for the whole round; a dead
     *                        IGL is still "the IGL" for this purpose, see
     *                        {@code engine.ai.TransitionKind}'s dead-IGL policy for how
     *                        P6 handles that case at the call level instead
     */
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

Find the `disposition()` accessor:

```java
    /**
     * Returns this player's disposition.
     *
     * @return the {@link Disposition}
     */
    public Disposition disposition() {
        return disposition;
    }
```

Replace with:

```java
    /**
     * Returns this player's disposition.
     *
     * @return the {@link Disposition}
     */
    public Disposition disposition() {
        return disposition;
    }

    /**
     * Returns whether this player is currently their side's designated IGL (roadmap I,
     * P7/§9) — fixed for the whole round.
     *
     * @return {@code true} if this player is the designated IGL
     */
    public boolean isDesignatedIgl() {
        return isDesignatedIgl;
    }
```

- [ ] **Step 4: Run the tests to verify they pass**

Run: `./gradlew :engine:test --tests "*.core.PlayerTest"`
Expected: PASS, all tests (existing plus 3 new).

- [ ] **Step 5: Run the full engine regression suite**

Run: `./gradlew :engine:test`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/core/Player.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/core/PlayerTest.java
git commit -m "$(cat <<'EOF'
Add Player.isDesignatedIgl, defaulting to false (Block I P7)

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

### Task 4: `RoundSetup.PlayerSetup` + `StandardRound.assemble` wiring

**Files:**
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundSetup.java`
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/StandardRound.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/RoundSetupTest.java`
- Test: create `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/StandardRoundIglDesignationWiringTest.java`

**Interfaces:**
- Consumes: `Player`'s new 6-arg constructor (Task 3).
- Produces: `RoundSetup.PlayerSetup` gains a 6th component,
  `boolean isDesignatedIgl`, with a 5-arg compatibility constructor
  defaulting it to `false`. `StandardRound.assemble` threads
  `spec.isDesignatedIgl()` into the `Player` it constructs for each spec.

- [ ] **Step 1: Write the failing tests — `RoundSetupTest`**

Read the current full content of
`engine/src/test/java/io/github/unofficialret3/cssim/engine/core/RoundSetupTest.java`
first. Find:

```java
    @Test
    void playerSetupRejectsNullFields() {
        GridMap map = openMap();
        var spawn = map.cellCenter(new GridPosition(0, 0));
        assertThrows(NullPointerException.class,
                () -> new RoundSetup.PlayerSetup(null, Side.T, spawn, Attributes.AVERAGE, Disposition.NEUTRAL));
        assertThrows(NullPointerException.class,
                () -> new RoundSetup.PlayerSetup(new PlayerId(1), null, spawn, Attributes.AVERAGE, Disposition.NEUTRAL));
        assertThrows(NullPointerException.class,
                () -> new RoundSetup.PlayerSetup(new PlayerId(1), Side.T, null, Attributes.AVERAGE, Disposition.NEUTRAL));
        assertThrows(NullPointerException.class,
                () -> new RoundSetup.PlayerSetup(new PlayerId(1), Side.T, spawn, null, Disposition.NEUTRAL));
        assertThrows(NullPointerException.class,
                () -> new RoundSetup.PlayerSetup(new PlayerId(1), Side.T, spawn, Attributes.AVERAGE, null));
    }
}
```

Replace with:

```java
    @Test
    void playerSetupRejectsNullFields() {
        GridMap map = openMap();
        var spawn = map.cellCenter(new GridPosition(0, 0));
        assertThrows(NullPointerException.class,
                () -> new RoundSetup.PlayerSetup(null, Side.T, spawn, Attributes.AVERAGE, Disposition.NEUTRAL));
        assertThrows(NullPointerException.class,
                () -> new RoundSetup.PlayerSetup(new PlayerId(1), null, spawn, Attributes.AVERAGE, Disposition.NEUTRAL));
        assertThrows(NullPointerException.class,
                () -> new RoundSetup.PlayerSetup(new PlayerId(1), Side.T, null, Attributes.AVERAGE, Disposition.NEUTRAL));
        assertThrows(NullPointerException.class,
                () -> new RoundSetup.PlayerSetup(new PlayerId(1), Side.T, spawn, null, Disposition.NEUTRAL));
        assertThrows(NullPointerException.class,
                () -> new RoundSetup.PlayerSetup(new PlayerId(1), Side.T, spawn, Attributes.AVERAGE, null));
    }

    @Test
    void playerSetupFiveArgConstructorDefaultsToNotDesignatedIgl() {
        GridMap map = openMap();
        var spawn = map.cellCenter(new GridPosition(0, 0));
        var setup = new RoundSetup.PlayerSetup(new PlayerId(1), Side.T, spawn, Attributes.AVERAGE, Disposition.NEUTRAL);

        assertFalse(setup.isDesignatedIgl());
    }

    @Test
    void playerSetupSixArgConstructorCarriesAnExplicitDesignation() {
        GridMap map = openMap();
        var spawn = map.cellCenter(new GridPosition(0, 0));
        var setup = new RoundSetup.PlayerSetup(
                new PlayerId(1), Side.T, spawn, Attributes.AVERAGE, Disposition.NEUTRAL, true);

        assertTrue(setup.isDesignatedIgl());
    }
}
```

- [ ] **Step 2: Write the failing test — `StandardRoundIglDesignationWiringTest`**

Create `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/StandardRoundIglDesignationWiringTest.java`:

```java
package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Proves Block I P7's isDesignatedIgl flag reaches a live Player through
 *  StandardRound.assemble, not just the RoundSetup.PlayerSetup level. */
class StandardRoundIglDesignationWiringTest {

    private static GridMap arena01() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static WeaponDefinition dummyWeapon() {
        return new WeaponDefinition("test_weapon", "Test Weapon", WeaponCategory.RIFLE,
                List.of(Side.T, Side.CT), 0, 30, 0.7, 0.97, 4.0, 600);
    }

    private static RoundSetup.PlayerSetup playerSetup(GridMap map, int id, Side side, String spawnZone,
            boolean isDesignatedIgl) {
        var cells = map.walkableCellsInZone(new ZoneId(spawnZone));
        var position = map.cellCenter(cells.get((id - 1) % cells.size()));
        return new RoundSetup.PlayerSetup(new PlayerId(id), side, position, Attributes.AVERAGE, Disposition.NEUTRAL,
                isDesignatedIgl);
    }

    @Test
    void theDesignatedIglSpecReachesTheAssembledPlayer() {
        GridMap map = arena01();
        AiWeights zeroWeights = new AiWeights("test-p7-wiring", Map.of());
        List<RoundSetup.PlayerSetup> players = new ArrayList<>();
        players.add(playerSetup(map, 1, Side.T, "T_SPAWN", true));
        for (int i = 2; i <= 5; i++) players.add(playerSetup(map, i, Side.T, "T_SPAWN", false));
        for (int i = 6; i <= 10; i++) players.add(playerSetup(map, i, Side.CT, "CT_SPAWN", false));
        RoundSetup setup = new RoundSetup(map, dummyWeapon(), players, Map.of(), zeroWeights);

        var assembly = StandardRound.assemble(setup, 100L);

        for (Player player : assembly.round().players()) {
            if (player.id().equals(new PlayerId(1))) {
                assertTrue(player.isDesignatedIgl());
            } else {
                assertFalse(player.isDesignatedIgl(),
                        () -> player.id() + " was not marked as the designated IGL in the setup");
            }
        }
    }
}
```

- [ ] **Step 3: Run the tests to verify they fail**

Run: `./gradlew :engine:test --tests "*.core.RoundSetupTest" --tests "*.core.StandardRoundIglDesignationWiringTest"`
Expected: FAIL to compile — `RoundSetup.PlayerSetup`'s 6-arg constructor and
`isDesignatedIgl()` don't exist yet.

- [ ] **Step 4: Add the field and wire it through `StandardRound.assemble`**

Read the current full content of
`engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundSetup.java`
first. Find the `PlayerSetup` record:

```java
    /**
     * One player's identity, side, spawn position and skills — everything
     * {@code StandardRound.assemble} needs to construct a {@link Player}.
     *
     * @param id          player identity
     * @param side        team side
     * @param spawn       where this player starts, in map units
     * @param attributes  skill attributes
     * @param disposition tactical preferences (roadmap F5)
     */
    public record PlayerSetup(PlayerId id, Side side, Position spawn, Attributes attributes, Disposition disposition) {

        /**
         * Validates a player setup.
         *
         * @throws NullPointerException if any argument is null
         */
        public PlayerSetup {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(side, "side");
            Objects.requireNonNull(spawn, "spawn");
            Objects.requireNonNull(attributes, "attributes");
            Objects.requireNonNull(disposition, "disposition");
        }
    }
```

Replace with:

```java
    /**
     * One player's identity, side, spawn position and skills — everything
     * {@code StandardRound.assemble} needs to construct a {@link Player}.
     *
     * @param id              player identity
     * @param side            team side
     * @param spawn           where this player starts, in map units
     * @param attributes      skill attributes
     * @param disposition     tactical preferences (roadmap F5)
     * @param isDesignatedIgl whether this player is their side's designated IGL
     *                        (roadmap I, P7/§9) — fixed for the whole round
     */
    public record PlayerSetup(PlayerId id, Side side, Position spawn, Attributes attributes, Disposition disposition,
            boolean isDesignatedIgl) {

        /**
         * Creates a player setup with no IGL designation (roadmap I, P0-P6 behavior,
         * unchanged) — every caller predating roadmap I's P7.
         *
         * @param id          player identity
         * @param side        team side
         * @param spawn       where this player starts, in map units
         * @param attributes  skill attributes
         * @param disposition tactical preferences (roadmap F5)
         */
        public PlayerSetup(PlayerId id, Side side, Position spawn, Attributes attributes, Disposition disposition) {
            this(id, side, spawn, attributes, disposition, false);
        }

        /**
         * Validates a player setup.
         *
         * @throws NullPointerException if any argument is null
         */
        public PlayerSetup {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(side, "side");
            Objects.requireNonNull(spawn, "spawn");
            Objects.requireNonNull(attributes, "attributes");
            Objects.requireNonNull(disposition, "disposition");
        }
    }
```

Read the current full content of
`engine/src/main/java/io/github/unofficialret3/cssim/engine/core/StandardRound.java`
next. Find:

```java
        List<Player> players = new ArrayList<>();
        for (RoundSetup.PlayerSetup spec : setup.players()) {
            Mover mover = new Mover(map, spec.spawn(), MOVE_SPEED_UNITS_PER_SECOND);
            players.add(new Player(spec.id(), spec.side(), mover, spec.attributes(), spec.disposition()));
        }
```

Replace with:

```java
        List<Player> players = new ArrayList<>();
        for (RoundSetup.PlayerSetup spec : setup.players()) {
            Mover mover = new Mover(map, spec.spawn(), MOVE_SPEED_UNITS_PER_SECOND);
            players.add(new Player(spec.id(), spec.side(), mover, spec.attributes(), spec.disposition(),
                    spec.isDesignatedIgl()));
        }
```

- [ ] **Step 5: Run the tests to verify they pass**

Run: `./gradlew :engine:test --tests "*.core.RoundSetupTest" --tests "*.core.StandardRoundIglDesignationWiringTest"`
Expected: PASS, all tests.

- [ ] **Step 6: Run the full engine regression suite**

Run: `./gradlew :engine:test`
Expected: PASS.

- [ ] **Step 7: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundSetup.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/core/StandardRound.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/core/RoundSetupTest.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/core/StandardRoundIglDesignationWiringTest.java
git commit -m "$(cat <<'EOF'
Thread isDesignatedIgl through RoundSetup.PlayerSetup and StandardRound (Block I P7)

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

### Task 5: `RoundSimulator.toCombatant` wiring + integration test

**Files:**
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundSimulator.java`
- Test: create `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/PersonalIglCostInRoundSimulatorTest.java`

**Interfaces:**
- Consumes: `Player#isDesignatedIgl(): boolean` (Task 3); `Combatant`'s 9-arg
  canonical constructor (Task 1).
- Produces: nothing new for later tasks — this is the last production-code
  change in this plan. `toCombatant`'s own signature is unchanged.

- [ ] **Step 1: Write the failing test**

Create `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/PersonalIglCostInRoundSimulatorTest.java`:

```java
package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.Mover;
import io.github.unofficialret3.cssim.engine.map.StaticSightBlocker;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Proves Block I P7's personal IGL cost reaches {@code DuelModel.tReact} through a
 * real, ticked {@link RoundSimulator} — not just the isolated formula already covered
 * by {@code DuelModelTest} (roadmap I, P7/§9). Mirrors {@code CombatTimelineTest}'s
 * minimal-fixture style: a small open map, a no-op {@link RoundDriver} for movement, and
 * fixed facing so acquisition timing is the only thing under test.
 */
class PersonalIglCostInRoundSimulatorTest {

    private static final class Fixture implements RoundDriver {
        private final GridMap map = GridMapLoader.load("""
                {"mapId":"igl_cost_test","cellSize":32,"width":12,"height":5,
                "legend":{".":{"walkable":true,"blocksSight":false}},
                "cells":["............","............","............","............","............"],
                "zoneLegend":{"Z":"ZONE"},"zones":["ZZZZZZZZZZZZ","ZZZZZZZZZZZZ","ZZZZZZZZZZZZ","ZZZZZZZZZZZZ","ZZZZZZZZZZZZ"]}
                """);
        private final List<Player> players = new ArrayList<>();
        private final Map<PlayerId, Double> facing = new LinkedHashMap<>();
        private RoundSimulator sim;

        private Player add(int id, Side side, int x, int y, double gaze, boolean isDesignatedIgl) {
            var p = new Player(new PlayerId(id), side, new Mover(map, map.cellCenter(new GridPosition(x, y)), 320),
                    Attributes.AVERAGE, Disposition.NEUTRAL, isDesignatedIgl);
            players.add(p);
            facing.put(p.id(), gaze);
            return p;
        }

        private void start(long seed) {
            var weapon = new WeaponDefinition("test", "Test", WeaponCategory.RIFLE,
                    List.of(Side.T, Side.CT), 0, 10, 1, 1, 1, 600);
            var engine = new Engine(new MatchSetup(map.mapId()), seed);
            var round = new RoundState(new RoundRules(100, 32, 100, 400, List.of()), map, players,
                    players.stream().filter(p -> p.side() == Side.T).findFirst().orElseThrow().id());
            sim = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)), weapon, this);
        }

        @Override
        public void advanceOneTick(RoundState state) {
        }

        @Override
        public double facingDegrees(PlayerId id) {
            return facing.get(id);
        }
    }

    /**
     * Advances a fresh two-player fixture until player 1's combat status leaves
     * {@code IDLE} (i.e. acquisition has happened), then returns that status.
     */
    private static CombatStatus reactionStatusAtAcquisition(boolean designated, long seed) {
        var f = new Fixture();
        var a = f.add(1, Side.T, 3, 3, 0, designated);
        f.add(2, Side.CT, 8, 3, 180, false);
        f.start(seed);

        CombatStatus status = f.sim.combatStatusOf(a.id());
        for (int tick = 0; tick < 5 && status.phase() == CombatStatus.Phase.IDLE; tick++) {
            f.sim.advanceOneTick();
            status = f.sim.combatStatusOf(a.id());
        }
        return status;
    }

    @Test
    void aDesignatedIglTakesMeasurablyLongerToReactThanAnIdenticalNonDesignatedTeammate() {
        long seed = 42L;

        CombatStatus designated = reactionStatusAtAcquisition(true, seed);
        CombatStatus baseline = reactionStatusAtAcquisition(false, seed);

        assertEquals(CombatStatus.Phase.REACTING, designated.phase(),
                "expected acquisition to still be in its reaction window at the tick it's first observed");
        assertEquals(CombatStatus.Phase.REACTING, baseline.phase());
        assertTrue(designated.remainingMs() > baseline.remainingMs(),
                () -> "expected the designated IGL's reaction remaining-time (" + designated.remainingMs()
                        + "ms) to exceed the identical non-designated baseline (" + baseline.remainingMs() + "ms)");
    }
}
```

**A note on this test's timing assumption, since it wasn't independently
re-verified against every RoundSimulator internal before writing this
plan:** the loop bound of 5 ticks and the expectation that both runs land
on `Phase.REACTING` (not already `AIMING`/`FIRING`) the first time
`combatStatusOf` leaves `IDLE` are derived from `Attributes.AVERAGE`'s
values (reaction=50, gameSense=50) producing a first-sight `tReact` well
above 100ms (low first-contact expectation keeps `surprise` near 1, so
`base` stays close to `BASE_REACT_MS=500`), and from the same map/fixture
geometry `CombatTimelineTest`'s own
`firstContactTakesTimeAndDamageArrivesInSeparateQuanta` test already proves
triggers acquisition for both players within the very first tick. If, when
you run this, the observed phase is something other than `REACTING` on the
first non-`IDLE` tick, that's a genuine finding — read what
`combatStatusOf` actually returns at each tick (a temporary debug print is
fine to figure this out, then remove it) and adjust the test to compare
whatever field is actually comparable between the two runs at the same
point, rather than forcing the assertion to match this note's assumption.

- [ ] **Step 2: Run the test to verify it fails**

Run: `./gradlew :engine:test --tests "*.core.PersonalIglCostInRoundSimulatorTest"`
Expected: FAIL — either a compile error (the 6-arg `Player` constructor from
Task 3 should already exist by now, so this should compile) or a runtime
assertion failure, since `RoundSimulator.toCombatant` doesn't read
`isDesignatedIgl()` yet, so both runs currently produce the same timing.

- [ ] **Step 3: Wire `toCombatant`**

Read the current full content of
`engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundSimulator.java`
first. Find:

```java
    /** Internal projection uses current movement, health, distance, flash penalty
     * (roadmap H2) and belief-based expectation. */
    private Combatant toCombatant(Player self, Player opponent) {
        double distance = distanceBetween(self, opponent);
        double expectation = expectationOf(self, opponent);
        return new Combatant(
                self.attributes(), defaultWeapon, distance, movement.get(self.id()), expectation, false,
                self.health(), self.flashPenalty(engine.state().tickIndex()));
    }
```

Replace with:

```java
    /** Internal projection uses current movement, health, distance, flash penalty
     * (roadmap H2), belief-based expectation, and IGL designation (roadmap I, P7). */
    private Combatant toCombatant(Player self, Player opponent) {
        double distance = distanceBetween(self, opponent);
        double expectation = expectationOf(self, opponent);
        return new Combatant(
                self.attributes(), defaultWeapon, distance, movement.get(self.id()), expectation, false,
                self.health(), self.flashPenalty(engine.state().tickIndex()), self.isDesignatedIgl());
    }
```

- [ ] **Step 4: Run the test to verify it passes**

Run: `./gradlew :engine:test --tests "*.core.PersonalIglCostInRoundSimulatorTest"`
Expected: PASS. If the phase assumption noted in Step 1 turned out wrong and
you adjusted the test, re-run with your adjusted version instead.

- [ ] **Step 5: Run the full engine regression suite**

Run: `./gradlew :engine:test`
Expected: PASS. This is the last production-code change in this plan —
confirm the full suite (every combat, perception, and AI test) is still
green.

- [ ] **Step 6: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundSimulator.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/core/PersonalIglCostInRoundSimulatorTest.java
git commit -m "$(cat <<'EOF'
Wire isDesignatedIgl into RoundSimulator.toCombatant (Block I P7)

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

### Task 6: Full regression and decisions log

**Files:**
- Modify: `DECISIONS.md`

**Interfaces:** none — verification and documentation only.

- [ ] **Step 1: Run the complete project test suite**

Run: `./gradlew test`
Expected: PASS across `engine`, `batch`, `viewer` and `tools`.

- [ ] **Step 2: Add a `DECISIONS.md` entry**

Read the last few entries in `DECISIONS.md` (search for `^## ` headings —
Block I's P0-P6 entries are directly above this one) then append one new
entry dated `2026-09-18`, titled "Block I P7: personal IGL attention cost".
Cover, in narrative prose matching the file's existing register:

- The mechanism: a constant, explicit attention cost reducing only a
  designated IGL's GameSense contribution to `DuelModel.tReact`, scaled by
  their `leadership` attribute (0.35 at leadership 0, down to 0.25 at
  leadership 100 — both unsourced placeholders pending P10 calibration).
  Reaction and every stored attribute stay unchanged; only `tReact`'s *use*
  of GameSense is affected, and only for a designated IGL. `tAim` is
  untouched.
- Why `leadership` was chosen as the scaling attribute over introducing a
  new one: it's already in `Attributes`, and P5 already uses it for
  recommendation/decision quality — this is a second, mechanically distinct
  consequence of the same "how good a leader are you" concept, not a
  redundant attribute.
- The `Combatant`/`Player`/`RoundSetup.PlayerSetup` compatibility-
  constructor pattern used at all three levels (each defaulting the new
  field to `false`), matching `RoundSetup`'s own existing precedent for
  `gameplanZoneObjectives` — full backward compatibility for every pre-P7
  caller, verified by the full regression suite staying green.
  threading through `RoundSimulator.toCombatant`, the single production
  path building a `Combatant` from live match state.
- The deliberate scope boundary: this slice proves the mechanism against
  test/fixture-supplied designation (`RoundSetup.PlayerSetup.isDesignatedIgl`),
  not a real selector-driven production designation — matching how P6
  shipped a proven-but-not-yet-reachable mechanism, and matching §12's own
  note that P6 and P7 are independent slices sharing an input concept, not
  a producer/consumer relationship.
- Reference the plan file:
  `docs/superpowers/plans/2026-09-18-block-i-p7-personal-igl-cost.md`.

- [ ] **Step 3: Commit**

```bash
git add DECISIONS.md
git commit -m "$(cat <<'EOF'
Record Block I P7's personal IGL attention cost decisions

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Self-Review Notes

- **Spec coverage:** §1's grounding facts (exact `tReact`/`Combatant`/
  `Player`/`RoundSetup.PlayerSetup`/`toCombatant` current state) are
  reflected in Tasks 1, 2, 3, 4, 5's exact Find blocks, each read directly
  from source before this plan was written. §2 (`Combatant`) → Task 1. §3
  (`Player`) → Task 3. §4 (`RoundSetup.PlayerSetup`) → Task 4. §5
  (`tReact` formula) → Task 2. §6 (`toCombatant` wiring) → Task 5. §7
  (testing plan, items 1-5) → covered across Tasks 1-5's own tests, plus
  Task 5's dedicated `RoundSimulator`-level integration test for item 5.
- **Placeholder scan:** no TBD/TODO. `IGL_ATTENTION_COST_MAX`/`_MIN` are
  explicitly documented as unsourced placeholders pending P10 calibration,
  matching the spec's own §8 self-review finding and this project's
  established convention for untuned constants. Task 5's timing-assumption
  note is a deliberate, flagged hedge (matching this project's established
  practice, e.g. Block I P6's own timing-margin notes), not a placeholder —
  the test code itself is fully concrete either way.
- **Type consistency:** `Combatant#designatedIgl()`, `Player#isDesignatedIgl()`,
  and `RoundSetup.PlayerSetup#isDesignatedIgl()` are used with matching
  names/types everywhere they're read across Tasks 1-5 (verified while
  writing this plan by cross-checking each task's "Find" block against the
  immediately preceding task's "Replace" output where they touch the same
  file, and against Task 1/3's produced accessor names everywhere else).
  `DuelModel.iglAttentionCost`'s signature (`Combatant self`) matches how
  Task 2's `tReact` replacement calls it.
