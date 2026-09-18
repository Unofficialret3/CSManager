# Block I — P5: IGL Designation, Profiles, Leadership, Recommendation Evaluator Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ship Block I's P5 slice — IGL designation, `IglProfile`, a `Leadership`
attribute, and an inspectable, pure recommendation evaluator (`TeamPlanEvaluator`) —
wired all the way from roster JSON through `RoundSetup`/`StandardRound` into a real
`TacticalAi` decision, using P3's existing fixed-binding gameplan mechanism.

**Architecture:** `Leadership` becomes a 9th `Attributes` field via the same
stacked-compatibility-constructor pattern already used for `Discipline`. A new
`engine.igl` package (parallel to `engine.tactics`/`engine.ai`, depending on both but
never depended on by either) holds `IglProfile` and the stateless
`TeamPlanEvaluator`, which scores candidate `GameplanDefinition`s
(`styleAffinity + estimatedTacticalValue - estimatedRiskMismatch`, with
Leadership-scaled bounded noise on the tactical-value term) and selects via
deterministic argmax. `RoundSetup` gains a flattened `Map<PlayerId, ZoneId>
gameplanZoneObjectives` field — never a typed `GameplanAssignment`, to avoid a real
`engine.core` → `engine.tactics` package cycle — which `StandardRound.assemble`
threads into `TacticalAi`'s existing 9-arg constructor unconditionally.
`batch.Roster`/`Scenario` gain designation/profile/candidate-plan fields and a new
`Scenario.toRoundSetup(Rng)` overload (additive; the existing no-arg overload is
untouched) that is the slice's first real `Leadership` consumer.

**Tech Stack:** Java 21+, Gradle multi-module (`engine` / `batch` / `viewer`), JUnit 5.

**Spec:** [docs/superpowers/specs/2026-09-18-block-i-p5-igl-designation-profiles-leadership-design.md](../specs/2026-09-18-block-i-p5-igl-designation-profiles-leadership-design.md)

## Global Constraints

- **`engine` must never gain a `project(...)` dependency** (CLAUDE.md).
- **`engine.core` must never import `engine.tactics`** — `engine.tactics` already
  imports `engine.core` (`GameplanDefinition` imports `Side`); a reverse edge would be
  a genuine two-node package cycle. `RoundSetup` therefore carries only
  `Map<PlayerId, ZoneId>` (an `engine.map` type), never `GameplanAssignment`/
  `UtilityObjective`.
- **Exactly one RNG instance per match**, consumed in a fixed, documented order.
  `TeamPlanEvaluator.recommend` consumes exactly one `rng.nextDouble()` per candidate,
  in the candidates list's own order — never re-sorted before that draw.
- **No `HashMap`/`HashSet` in decision-relevant code.** Use `ArrayList`,
  `LinkedHashMap`, or sort explicitly.
- **Backward compatibility is non-negotiable everywhere**: every existing
  `Attributes`/`Roster`/`Roster.Member`/`Scenario`/`RoundSetup` constructor call in
  the current codebase (production and test) must keep compiling and behaving
  identically. Every new field is added via a compatibility constructor defaulting to
  a neutral value (`leadership=50`, `iglName=""`, `iglProfile=IglProfile.NEUTRAL`,
  `candidatePlans=List.of()`, `gameplanZoneObjectives=Map.of()`) — never a required
  new parameter on an existing constructor.
- **`estimatedTacticalValue` is `0.0`, explicit and documented — never fabricated.**
  Pre-I9, no live enemy evidence exists; do not invent a plausible-looking signal.
- **This slice does not build the 5!-permutation assignment optimizer** — fixed,
  positional player-to-slot bindings only (P3's existing `GameplanAssignment`
  mechanism), per the user's explicit scoping choice.
- Every public class, method and record component gets Javadoc with
  `@param`/`@return`/`@throws` as applicable.

---

## Task 1: `Leadership` — a 9th `Attributes` field

**Files:**
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/Attributes.java`
- Modify: `batch/src/main/java/io/github/unofficialret3/cssim/batch/Skill.java`
- Modify: `batch/src/main/java/io/github/unofficialret3/cssim/batch/Inputs.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/AttributesTest.java` (create if absent, otherwise extend)
- Test: `batch/src/test/java/io/github/unofficialret3/cssim/batch/SkillTest.java` (create if absent, otherwise extend)

**Interfaces:**
- Produces: `Attributes`'s canonical 9-arg constructor
  `Attributes(double aim, double rifling, double awping, double reaction, double
  gameSense, double consistency, double communication, double discipline, double
  leadership)`, plus `Attributes#leadership()`. `Skill.LEADERSHIP`. Every later task
  reads `attributes.leadership()`.

- [ ] **Step 1: Write the failing tests**

Check whether `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/AttributesTest.java` already exists; if so, add these tests to it (matching its existing style), otherwise create it fresh with this content:

```java
package io.github.unofficialret3.cssim.engine.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AttributesTest {

    @Test
    void theEightArgConstructorDefaultsLeadershipToFifty() {
        Attributes attributes = new Attributes(10, 20, 30, 40, 50, 60, 70, 80);

        assertEquals(50, attributes.leadership());
        assertEquals(80, attributes.discipline());
    }

    @Test
    void theSevenArgConstructorStillDefaultsDisciplineAndLeadershipToFifty() {
        Attributes attributes = new Attributes(10, 20, 30, 40, 50, 60, 70);

        assertEquals(50, attributes.discipline());
        assertEquals(50, attributes.leadership());
    }

    @Test
    void theNineArgConstructorSetsLeadershipExplicitly() {
        Attributes attributes = new Attributes(10, 20, 30, 40, 50, 60, 70, 80, 95);

        assertEquals(95, attributes.leadership());
    }

    @Test
    void averageIsFiftyOnEveryAxisIncludingLeadership() {
        assertEquals(50, Attributes.AVERAGE.leadership());
    }

    @Test
    void rejectsOutOfRangeLeadership() {
        assertThrows(IllegalArgumentException.class,
                () -> new Attributes(50, 50, 50, 50, 50, 50, 50, 50, 101));
        assertThrows(IllegalArgumentException.class,
                () -> new Attributes(50, 50, 50, 50, 50, 50, 50, 50, Double.NaN));
    }
}
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew :engine:test --tests "*.core.AttributesTest"`
Expected: FAIL — `leadership()` does not exist yet, and the 9-arg constructor
doesn't exist yet.

- [ ] **Step 3: Add `leadership` to `Attributes`**

Read the current full content of
`engine/src/main/java/io/github/unofficialret3/cssim/engine/core/Attributes.java`
first. Its record header is currently:

```java
public record Attributes(double aim, double rifling, double awping, double reaction, double gameSense, double consistency, double communication, double discipline) {
```

Replace with:

```java
public record Attributes(double aim, double rifling, double awping, double reaction, double gameSense, double consistency, double communication, double discipline, double leadership) {
```

Find the class-level Javadoc's `@param discipline` block (the last `@param` before
the record header):

```java
 * @param discipline    reads how strongly a {@code RoleRule}'s forbidden candidates
 *                      actually stay forbidden, and how strongly its preferred candidate
 *                      is reinforced (F6, via {@code effectiveDiscipline}) — never a raw
 *                      field read at a call site, see {@code TacticalAi.effectiveDiscipline}
 */
```

Replace with (adding a new `@param leadership` line immediately after):

```java
 * @param discipline    reads how strongly a {@code RoleRule}'s forbidden candidates
 *                      actually stay forbidden, and how strongly its preferred candidate
 *                      is reinforced (F6, via {@code effectiveDiscipline}) — never a raw
 *                      field read at a call site, see {@code TacticalAi.effectiveDiscipline}
 * @param leadership    reads decision reliability in {@code engine.igl
 *                      .TeamPlanEvaluator} (roadmap I, P5) — scales the bounded error
 *                      applied to an estimated tactical value; never affects the IGL's
 *                      own style/risk preferences, and never a raw field read at a
 *                      call site
 */
```

Find:

```java
    /** A neutral 50-everywhere baseline, useful for tests and early demos. */
    public static final Attributes AVERAGE = new Attributes(50, 50, 50, 50, 50, 50, 50, 50);
```

Replace with:

```java
    /** A neutral 50-everywhere baseline, useful for tests and early demos. */
    public static final Attributes AVERAGE = new Attributes(50, 50, 50, 50, 50, 50, 50, 50, 50);
```

Find:

```java
    public Attributes(double aim, double rifling, double awping, double reaction, double gameSense, double consistency, double communication) {
        this(aim, rifling, awping, reaction, gameSense, consistency, communication, 50);
    }
```

Replace with (this constructor's body is unchanged — it still delegates to the 8-arg
constructor, which now itself delegates one layer further; only a new 8-arg
constructor is added below it):

```java
    public Attributes(double aim, double rifling, double awping, double reaction, double gameSense, double consistency, double communication) {
        this(aim, rifling, awping, reaction, gameSense, consistency, communication, 50);
    }

    /**
     * Convenience constructor for every caller that doesn't care about IGL
     * Leadership (every caller predating roadmap I's P5) — defaults {@code
     * leadership} to a neutral {@code 50}, matching {@link #AVERAGE}'s other axes.
     *
     * @param aim           see the canonical constructor
     * @param rifling       see the canonical constructor
     * @param awping        see the canonical constructor
     * @param reaction      see the canonical constructor
     * @param gameSense     see the canonical constructor
     * @param consistency   see the canonical constructor
     * @param communication see the canonical constructor
     * @param discipline    see the canonical constructor
     */
    public Attributes(double aim, double rifling, double awping, double reaction, double gameSense, double consistency, double communication, double discipline) {
        this(aim, rifling, awping, reaction, gameSense, consistency, communication, discipline, 50);
    }
```

Find:

```java
    public Attributes {
        requireRange("aim", aim);
        requireRange("rifling", rifling);
        requireRange("awping", awping);
        requireRange("reaction", reaction);
        requireRange("gameSense", gameSense);
        requireRange("consistency", consistency);
        requireRange("communication", communication);
        requireRange("discipline", discipline);
    }
```

Replace with:

```java
    public Attributes {
        requireRange("aim", aim);
        requireRange("rifling", rifling);
        requireRange("awping", awping);
        requireRange("reaction", reaction);
        requireRange("gameSense", gameSense);
        requireRange("consistency", consistency);
        requireRange("communication", communication);
        requireRange("discipline", discipline);
        requireRange("leadership", leadership);
    }
```

- [ ] **Step 4: Run the `Attributes` tests to verify they pass**

Run: `./gradlew :engine:test --tests "*.core.AttributesTest"`
Expected: PASS.

- [ ] **Step 5: Add `LEADERSHIP` to `batch.Skill` and thread it through `Inputs`**

Read the current full content of `batch/src/main/java/io/github/unofficialret3/cssim/batch/Skill.java`. Replace its entire content with:

```java
package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.Attributes;

/** Only attributes with implemented mechanics may be swept. */
public enum Skill {
    /** Universal tracking skill. */ AIM,
    /** Rifle and SMG mastery. */ RIFLING,
    /** Sniper mastery. */ AWPING,
    /** Reaction speed. */ REACTION,
    /** Contact expectation quality, confidence-decay speed, and inference strength. */ GAME_SENSE,
    /** Stability of performance. */ CONSISTENCY,
    /** Comms-channel reliability: drop probability and confidence discount on relayed beliefs. */ COMMUNICATION,
    /** Adherence to assigned role rules. */ DISCIPLINE,
    /** Decision reliability in the team-plan evaluator (roadmap I, P5). */ LEADERSHIP;

    /**
     * Replaces exactly one skill while preserving every other input.
     * @param original baseline attributes
     * @param value replacement in [0, 100]
     * @return new attributes
     * @throws IllegalArgumentException if value is out of range
     * @throws NullPointerException if original is null
     */
    public Attributes replace(Attributes original, double value) {
        return new Attributes(this == AIM ? value : original.aim(), this == RIFLING ? value : original.rifling(),
                this == AWPING ? value : original.awping(), this == REACTION ? value : original.reaction(),
                this == GAME_SENSE ? value : original.gameSense(), this == CONSISTENCY ? value : original.consistency(),
                this == COMMUNICATION ? value : original.communication(),
                this == DISCIPLINE ? value : original.discipline(),
                this == LEADERSHIP ? value : original.leadership());
    }
}
```

Read the current full content of `batch/src/main/java/io/github/unofficialret3/cssim/batch/Inputs.java`. Find:

```java
            Map<?, ?> skills = object(member.get("attributes"), List.of("aim", "rifling", "awping", "reaction", "gameSense", "consistency", "communication"), List.of("discipline"));
            players.add(new Roster.Member(string(member, "name"), new Attributes(number(skills, "aim"), number(skills, "rifling"),
                    number(skills, "awping"), number(skills, "reaction"), number(skills, "gameSense"), number(skills, "consistency"),
                    number(skills, "communication"), skills.containsKey("discipline") ? number(skills, "discipline") : 50),
                    disposition(member), member.containsKey("role") ? string(member, "role") : "",
                    member.containsKey("zone") ? string(member, "zone") : ""));
```

Replace with:

```java
            Map<?, ?> skills = object(member.get("attributes"), List.of("aim", "rifling", "awping", "reaction", "gameSense", "consistency", "communication"), List.of("discipline", "leadership"));
            players.add(new Roster.Member(string(member, "name"), new Attributes(number(skills, "aim"), number(skills, "rifling"),
                    number(skills, "awping"), number(skills, "reaction"), number(skills, "gameSense"), number(skills, "consistency"),
                    number(skills, "communication"), skills.containsKey("discipline") ? number(skills, "discipline") : 50,
                    skills.containsKey("leadership") ? number(skills, "leadership") : 50),
                    disposition(member), member.containsKey("role") ? string(member, "role") : "",
                    member.containsKey("zone") ? string(member, "zone") : ""));
```

(This is an intermediate state — Task 5 extends this same call site further to add
`iglProfile` as a 6th `Roster.Member` argument. Leave it as a 5-arg `Roster.Member`
call for now; Task 5's own diff will change it.)

- [ ] **Step 6: Write a failing `Skill`/`Inputs` test**

Check whether `batch/src/test/java/io/github/unofficialret3/cssim/batch/SkillTest.java`
exists; extend it, or create it fresh with:

```java
package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.Attributes;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SkillTest {

    @Test
    void leadershipReplacesOnlyLeadership() {
        Attributes original = new Attributes(10, 20, 30, 40, 50, 60, 70, 80, 90);

        Attributes replaced = Skill.LEADERSHIP.replace(original, 15);

        assertEquals(15, replaced.leadership());
        assertEquals(10, replaced.aim());
        assertEquals(80, replaced.discipline());
    }
}
```

Also add this test to `batch/src/test/java/io/github/unofficialret3/cssim/batch/InputsTest.java` (find this file first — extend it if it exists; if no such file exists, skip this specific test and note it in your report, since the roster-JSON-parsing test harness location may differ):

```java
    @Test
    void parseRosterDefaultsLeadershipToFiftyWhenAbsent() {
        String json = """
                {"schemaVersion":1,"name":"Test","players":[
                {"name":"p1","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50}},
                {"name":"p2","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50}},
                {"name":"p3","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50}},
                {"name":"p4","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50}},
                {"name":"p5","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50}}
                ]}""";

        Roster roster = Inputs.parseRoster(json);

        assertEquals(50, roster.players().get(0).attributes().leadership());
    }

    @Test
    void parseRosterReadsExplicitLeadership() {
        String json = """
                {"schemaVersion":1,"name":"Test","players":[
                {"name":"p1","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50,"leadership":88}},
                {"name":"p2","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50}},
                {"name":"p3","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50}},
                {"name":"p4","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50}},
                {"name":"p5","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50}}
                ]}""";

        Roster roster = Inputs.parseRoster(json);

        assertEquals(88, roster.players().get(0).attributes().leadership());
    }
```

If `InputsTest.java` doesn't exist under that exact path, search for the actual test
file that already exercises `Inputs.parseRoster` (e.g. `grep -rl "parseRoster"
batch/src/test`) and add these two tests there instead, adapting only import
statements if the package differs — the test bodies above are otherwise exact.

- [ ] **Step 7: Run the tests to verify they pass**

Run: `./gradlew :batch:test --tests "*.SkillTest" --tests "*InputsTest*"`
Expected: PASS (adjust the second filter to match whatever file you found/created in
Step 6).

- [ ] **Step 8: Run the full regression suite**

Run: `./gradlew test`
Expected: PASS — every existing `Attributes`/`Skill`/`Inputs`/`Roster`/`Scenario`
test, none of which supply a 9th `Attributes` argument or a `"leadership"` JSON
field, must stay green unmodified (they all flow through a compatibility
constructor defaulting to `50`).

- [ ] **Step 9: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/core/Attributes.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/core/AttributesTest.java \
        batch/src/main/java/io/github/unofficialret3/cssim/batch/Skill.java \
        batch/src/main/java/io/github/unofficialret3/cssim/batch/Inputs.java \
        batch/src/test/java/io/github/unofficialret3/cssim/batch/SkillTest.java
git add -u batch/src/test
git commit -m "$(cat <<'EOF'
Add Leadership as a 9th Attributes field (Block I P5)

Threaded through every non-test construction/copy site: the
Attributes record itself, batch.Skill's sweep enum, and
batch.Inputs.parseRoster's optional-fields JSON parsing. Every
existing caller keeps compiling and behaving identically via a new
compatibility constructor defaulting leadership=50, mirroring exactly
how discipline was added for F6.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 2: `IglProfile` — new `engine.igl` package

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/IglProfile.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/package-info.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/igl/IglProfileTest.java`

**Interfaces:**
- Consumes: `io.github.unofficialret3.cssim.engine.tactics.TacticArchetype` (existing,
  from P3).
- Produces: `IglProfile(List<TacticArchetype> tagPreferenceOrder, double
  riskTolerance, double adaptability)`, `IglProfile.NEUTRAL`. Task 3's
  `TeamPlanEvaluator` and Task 5's `Roster.Member` both consume this type directly.

- [ ] **Step 1: Write the failing tests**

```java
package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.tactics.TacticArchetype;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class IglProfileTest {

    @Test
    void neutralHasNoPreferencesAndZeroLeanRates() {
        assertEquals(List.of(), IglProfile.NEUTRAL.tagPreferenceOrder());
        assertEquals(0.0, IglProfile.NEUTRAL.riskTolerance());
        assertEquals(0.0, IglProfile.NEUTRAL.adaptability());
    }

    @Test
    void acceptsAPartialRanking() {
        IglProfile profile = new IglProfile(List.of(TacticArchetype.RUSH, TacticArchetype.MID_CONTROL), 0.5, 0.5);

        assertEquals(List.of(TacticArchetype.RUSH, TacticArchetype.MID_CONTROL), profile.tagPreferenceOrder());
    }

    @Test
    void rejectsADuplicateTagInThePreferenceOrder() {
        assertThrows(IllegalArgumentException.class,
                () -> new IglProfile(List.of(TacticArchetype.RUSH, TacticArchetype.RUSH), 0, 0));
    }

    @Test
    void rejectsOutOfRangeRiskTolerance() {
        assertThrows(IllegalArgumentException.class, () -> new IglProfile(List.of(), 1.5, 0));
        assertThrows(IllegalArgumentException.class, () -> new IglProfile(List.of(), -1.5, 0));
        assertThrows(IllegalArgumentException.class, () -> new IglProfile(List.of(), Double.NaN, 0));
    }

    @Test
    void rejectsOutOfRangeAdaptability() {
        assertThrows(IllegalArgumentException.class, () -> new IglProfile(List.of(), 0, 1.5));
        assertThrows(IllegalArgumentException.class, () -> new IglProfile(List.of(), 0, -0.1));
        assertThrows(IllegalArgumentException.class, () -> new IglProfile(List.of(), 0, Double.NaN));
    }

    @Test
    void rejectsANullTagPreferenceOrder() {
        assertThrows(NullPointerException.class, () -> new IglProfile(null, 0, 0));
    }

    @Test
    void defensivelyCopiesTheOrderList() {
        var mutable = new java.util.ArrayList<TacticArchetype>();
        mutable.add(TacticArchetype.RUSH);
        IglProfile profile = new IglProfile(mutable, 0, 0);

        mutable.add(TacticArchetype.SPLIT);

        assertEquals(List.of(TacticArchetype.RUSH), profile.tagPreferenceOrder());
    }
}
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew :engine:test --tests "*.igl.IglProfileTest"`
Expected: FAIL to compile — `engine.igl` package/`IglProfile` don't exist yet.

- [ ] **Step 3: Create the `engine.igl` package**

```java
// engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/package-info.java
/** Roadmap I, P5's IGL designation, profile and recommendation types. */
package io.github.unofficialret3.cssim.engine.igl;
```

```java
// engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/IglProfile.java
package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.tactics.TacticArchetype;

import java.util.List;
import java.util.Objects;

/**
 * One player's IGL leadership style (roadmap I, P5's I3/I5): canonical ordered tag
 * preferences, risk tolerance and adaptability. Every player gets a valid profile,
 * even when not currently designated (roadmap I §5) — a designation change never
 * needs new data, only a different lookup.
 *
 * @param tagPreferenceOrder this player's {@link TacticArchetype} tags, ranked most-
 *                           to-least preferred; may be empty or a partial ranking —
 *                           not every archetype need be ranked
 * @param riskTolerance      a bipolar lean in {@code [-1, 1]}, matching {@code
 *                           Disposition}'s own convention: {@code -1} risk-averse,
 *                           {@code +1} risk-seeking
 * @param adaptability       a unipolar rate in {@code [0, 1]}: how quickly
 *                           accumulated evidence changes this player's preference for
 *                           repeating or abandoning a style. Validated and stored now;
 *                           not read until Block I's P9 tendency memory exists.
 */
public record IglProfile(List<TacticArchetype> tagPreferenceOrder, double riskTolerance, double adaptability) {

    /** No ranked preferences, no risk lean, no adaptability — the default for
     *  legacy roster JSON and fixtures that don't care about IGL personality. */
    public static final IglProfile NEUTRAL = new IglProfile(List.of(), 0.0, 0.0);

    /**
     * Validates and defensively copies a profile.
     *
     * @throws NullPointerException     if {@code tagPreferenceOrder} or any of its
     *                                  elements is null
     * @throws IllegalArgumentException if {@code tagPreferenceOrder} contains a
     *                                  duplicate tag, or {@code riskTolerance}/{@code
     *                                  adaptability} is non-finite or out of range
     */
    public IglProfile {
        tagPreferenceOrder = List.copyOf(Objects.requireNonNull(tagPreferenceOrder, "tagPreferenceOrder"));
        for (int i = 0; i < tagPreferenceOrder.size(); i++) {
            for (int j = 0; j < i; j++) {
                if (tagPreferenceOrder.get(i) == tagPreferenceOrder.get(j)) {
                    throw new IllegalArgumentException("Duplicate tag in tagPreferenceOrder: " + tagPreferenceOrder.get(i));
                }
            }
        }
        requireRange("riskTolerance", riskTolerance, -1, 1);
        requireRange("adaptability", adaptability, 0, 1);
    }

    private static void requireRange(String name, double value, double min, double max) {
        if (!Double.isFinite(value) || value < min || value > max) {
            throw new IllegalArgumentException(name + " must be in [" + min + ", " + max + "], was " + value);
        }
    }
}
```

- [ ] **Step 4: Run the tests to verify they pass**

Run: `./gradlew :engine:test --tests "*.igl.IglProfileTest"`
Expected: PASS, all 7 tests.

- [ ] **Step 5: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/ \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/igl/IglProfileTest.java
git commit -m "$(cat <<'EOF'
Add IglProfile and the engine.igl package (Block I P5)

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 3: `TeamPlanEvaluator` — the I6 recommendation engine

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/ReasonCode.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/CandidateScore.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/Recommendation.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/TeamPlanEvaluator.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/igl/TeamPlanEvaluatorTest.java`

**Interfaces:**
- Consumes: `IglProfile` (Task 2); `engine.tactics.GameplanDefinition`,
  `GameplanAssignment`, `TacticArchetype` (existing, P3); `engine.core.PlayerId`,
  `Rng`, `Side` (existing).
- Produces: `TeamPlanEvaluator.recommend(IglProfile, double leadership,
  List<GameplanDefinition> candidates, List<PlayerId> orderedPlayers, Side side, Rng
  rng)` returning `Recommendation`. Task 5's `Scenario.toRoundSetup(Rng)` calls this
  directly.

- [ ] **Step 1: Write the failing tests**

```java
package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Rng;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.tactics.GameplanDefinition;
import io.github.unofficialret3.cssim.engine.tactics.GameplanSlot;
import io.github.unofficialret3.cssim.engine.tactics.TacticArchetype;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class TeamPlanEvaluatorTest {

    private static GameplanDefinition plan(String id, Side side, TacticArchetype... tags) {
        List<GameplanSlot> slots = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            slots.add(new GameplanSlot("", new ZoneId("A_SITE"), Optional.empty()));
        }
        return new GameplanDefinition(id, "rev-1", new MapId("arena_01"), side, id, Set.of(tags), slots);
    }

    private static List<PlayerId> fivePlayers() {
        return List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5));
    }

    @Test
    void rejectsEmptyCandidates() {
        assertThrows(IllegalArgumentException.class, () -> TeamPlanEvaluator.recommend(
                IglProfile.NEUTRAL, 50, List.of(), fivePlayers(), Side.T, new Rng(1L)));
    }

    @Test
    void rejectsASideMismatchedCandidate() {
        GameplanDefinition ctPlan = plan("ct-plan", Side.CT, TacticArchetype.DEFAULT);

        assertThrows(IllegalArgumentException.class, () -> TeamPlanEvaluator.recommend(
                IglProfile.NEUTRAL, 50, List.of(ctPlan), fivePlayers(), Side.T, new Rng(1L)));
    }

    @Test
    void isDeterministicForTheSameSeed() {
        GameplanDefinition planA = plan("rush-plan", Side.T, TacticArchetype.RUSH);
        GameplanDefinition planB = plan("slow-plan", Side.T, TacticArchetype.SLOW_TEMPO);
        List<GameplanDefinition> candidates = List.of(planA, planB);
        IglProfile profile = new IglProfile(List.of(TacticArchetype.RUSH), 0.0, 0.0);

        var first = TeamPlanEvaluator.recommend(profile, 30, candidates, fivePlayers(), Side.T, new Rng(42L));
        var second = TeamPlanEvaluator.recommend(profile, 30, candidates, fivePlayers(), Side.T, new Rng(42L));

        assertEquals(first.selected(), second.selected());
        assertEquals(first.candidateScores(), second.candidateScores());
        assertEquals(first.reasons(), second.reasons());
    }

    @Test
    void higherLeadershipPicksTheDesignatedIglsOwnTruePreferenceMoreReliably() {
        GameplanDefinition planA = plan("rush-plan", Side.T, TacticArchetype.RUSH);
        GameplanDefinition planB = plan("slow-plan", Side.T, TacticArchetype.SLOW_TEMPO);
        List<GameplanDefinition> candidates = List.of(planA, planB);
        IglProfile profile = new IglProfile(List.of(TacticArchetype.RUSH), 0.0, 0.0);
        List<PlayerId> players = fivePlayers();

        int highLeadershipCorrect = 0;
        int lowLeadershipCorrect = 0;
        for (int seed = 0; seed < 500; seed++) {
            if (TeamPlanEvaluator.recommend(profile, 100, candidates, players, Side.T, new Rng(seed))
                    .selected().equals(planA)) {
                highLeadershipCorrect++;
            }
            if (TeamPlanEvaluator.recommend(profile, 10, candidates, players, Side.T, new Rng(seed))
                    .selected().equals(planA)) {
                lowLeadershipCorrect++;
            }
        }

        assertEquals(500, highLeadershipCorrect, "leadership=100 must be perfectly noise-free (deterministic ceiling)");
        assertTrue(lowLeadershipCorrect < 500,
                () -> "low-leadership picks (" + lowLeadershipCorrect + "/500) should be measurably less reliable");
    }

    @Test
    void differentStylePreferencesSelectDifferentPlansAtFullLeadership() {
        GameplanDefinition planA = plan("rush-plan", Side.T, TacticArchetype.RUSH);
        GameplanDefinition planB = plan("slow-plan", Side.T, TacticArchetype.SLOW_TEMPO);
        List<GameplanDefinition> candidates = List.of(planA, planB);
        IglProfile prefersRush = new IglProfile(List.of(TacticArchetype.RUSH), 0.0, 0.0);
        IglProfile prefersSlow = new IglProfile(List.of(TacticArchetype.SLOW_TEMPO), 0.0, 0.0);
        List<PlayerId> players = fivePlayers();

        var rushPick = TeamPlanEvaluator.recommend(prefersRush, 100, candidates, players, Side.T, new Rng(1L));
        var slowPick = TeamPlanEvaluator.recommend(prefersSlow, 100, candidates, players, Side.T, new Rng(1L));

        assertEquals(planA, rushPick.selected());
        assertEquals(planB, slowPick.selected());
    }

    @Test
    void reasonsIncludePreferredStyleWhenSelectedHasMaxStyleAffinity() {
        GameplanDefinition planA = plan("rush-plan", Side.T, TacticArchetype.RUSH);
        GameplanDefinition planB = plan("slow-plan", Side.T, TacticArchetype.SLOW_TEMPO);
        IglProfile prefersRush = new IglProfile(List.of(TacticArchetype.RUSH), 0.0, 0.0);

        var recommendation = TeamPlanEvaluator.recommend(prefersRush, 100, List.of(planA, planB), fivePlayers(), Side.T, new Rng(1L));

        assertTrue(recommendation.reasons().contains(ReasonCode.PREFERRED_STYLE));
    }

    @Test
    void reasonsIncludeLowLeadershipBelowFiftyOnly() {
        GameplanDefinition planA = plan("rush-plan", Side.T, TacticArchetype.RUSH);

        var low = TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 30, List.of(planA), fivePlayers(), Side.T, new Rng(1L));
        var high = TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 70, List.of(planA), fivePlayers(), Side.T, new Rng(1L));

        assertTrue(low.reasons().contains(ReasonCode.LOW_LEADERSHIP));
        assertFalse(high.reasons().contains(ReasonCode.LOW_LEADERSHIP));
    }

    @Test
    void candidateScoresAreSortedBestFirst() {
        GameplanDefinition planA = plan("rush-plan", Side.T, TacticArchetype.RUSH);
        GameplanDefinition planB = plan("slow-plan", Side.T, TacticArchetype.SLOW_TEMPO);
        IglProfile prefersRush = new IglProfile(List.of(TacticArchetype.RUSH), 0.0, 0.0);

        var recommendation = TeamPlanEvaluator.recommend(prefersRush, 100, List.of(planA, planB), fivePlayers(), Side.T, new Rng(1L));

        assertEquals(2, recommendation.candidateScores().size());
        assertTrue(recommendation.candidateScores().get(0).totalScore()
                >= recommendation.candidateScores().get(1).totalScore());
    }

    @Test
    void assignmentBindsCandidatesPositionallyToOrderedPlayers() {
        GameplanDefinition planA = plan("rush-plan", Side.T, TacticArchetype.RUSH);
        List<PlayerId> players = fivePlayers();

        var recommendation = TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 50, List.of(planA), players, Side.T, new Rng(1L));

        assertEquals(players, recommendation.assignment().playerBySlot());
        assertEquals(planA, recommendation.assignment().plan());
    }
}
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew :engine:test --tests "*.igl.TeamPlanEvaluatorTest"`
Expected: FAIL to compile — `ReasonCode`/`CandidateScore`/`Recommendation`/
`TeamPlanEvaluator` don't exist yet.

- [ ] **Step 3: Create `ReasonCode`**

```java
package io.github.unofficialret3.cssim.engine.igl;

/**
 * A concise, structured reason a {@link TeamPlanEvaluator} recommendation was made
 * (roadmap I, §6.1) — a caller renders prose from these, never the reverse; multiple
 * may apply to one {@link Recommendation}.
 */
public enum ReasonCode {
    /** The selected plan also has the highest {@link CandidateScore#styleAffinity()} among candidates. */
    PREFERRED_STYLE,
    /** The selected plan also has the lowest {@link CandidateScore#estimatedRiskMismatch()} among candidates. */
    RISK_ALIGNED,
    /** The selected plan differs from the noise-free argmax — Leadership's bounded error changed the outcome. */
    NOISE_INFLUENCED_SELECTION,
    /** The designated IGL's Leadership is below 50 — a contextual flag independent of whether noise flipped this call. */
    LOW_LEADERSHIP
}
```

- [ ] **Step 4: Create `CandidateScore`**

```java
package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.tactics.GameplanDefinition;

import java.util.Objects;

/**
 * One candidate gameplan's scored breakdown (roadmap I, P5's I6 evaluator) — every
 * component kept separate so a caller can explain a selection without re-deriving it.
 *
 * @param plan                    the scored candidate
 * @param styleAffinity           how well {@code plan}'s tags match the IGL's ranked
 *                                preferences (higher is better)
 * @param estimatedTacticalValue  a pre-I9 prior on this plan's tactical value —
 *                                {@code 0.0} until Block I's P9 supplies real
 *                                evidence (see {@link TeamPlanEvaluator})
 * @param estimatedRiskMismatch   distance between {@code plan}'s implied risk and the
 *                                IGL's risk tolerance (lower is better)
 * @param noise                   this candidate's Leadership-scaled bounded error
 *                                draw, added to {@code estimatedTacticalValue}
 * @param totalScore              {@code styleAffinity + (estimatedTacticalValue +
 *                                noise) - estimatedRiskMismatch}
 */
public record CandidateScore(GameplanDefinition plan, double styleAffinity, double estimatedTacticalValue,
        double estimatedRiskMismatch, double noise, double totalScore) {

    /**
     * Validates a candidate score.
     *
     * @throws NullPointerException if {@code plan} is null
     */
    public CandidateScore {
        Objects.requireNonNull(plan, "plan");
    }
}
```

- [ ] **Step 5: Create `Recommendation`**

```java
package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.tactics.GameplanAssignment;
import io.github.unofficialret3.cssim.engine.tactics.GameplanDefinition;

import java.util.List;
import java.util.Objects;

/**
 * One {@link TeamPlanEvaluator} recommendation (roadmap I, §6.1): the selected plan,
 * its fixed-binding assignment, every candidate's score breakdown, and structured
 * reasons — a caller renders user-facing prose from {@link #reasons()}, never
 * inventing knowledge the evaluator didn't have.
 *
 * @param selected        the winning {@link GameplanDefinition}
 * @param assignment       {@code selected} bound to five players, in slot order
 * @param candidateScores  every candidate's score breakdown, sorted best-first by
 *                         {@link CandidateScore#totalScore()} — the "top
 *                         alternatives" view; slice past index 0 for alternatives
 *                         alone
 * @param reasons          structured reason codes for this selection
 */
public record Recommendation(GameplanDefinition selected, GameplanAssignment assignment,
        List<CandidateScore> candidateScores, List<ReasonCode> reasons) {

    /**
     * Validates and defensively copies a recommendation.
     *
     * @throws NullPointerException if any argument, or any element of {@code
     *                              candidateScores}/{@code reasons}, is null
     */
    public Recommendation {
        Objects.requireNonNull(selected, "selected");
        Objects.requireNonNull(assignment, "assignment");
        candidateScores = List.copyOf(Objects.requireNonNull(candidateScores, "candidateScores"));
        reasons = List.copyOf(Objects.requireNonNull(reasons, "reasons"));
    }
}
```

- [ ] **Step 6: Create `TeamPlanEvaluator`**

```java
package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Rng;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.tactics.GameplanAssignment;
import io.github.unofficialret3.cssim.engine.tactics.GameplanDefinition;
import io.github.unofficialret3.cssim.engine.tactics.TacticArchetype;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Roadmap I6's recommendation evaluator: scores every compatible {@link
 * GameplanDefinition} against one designated IGL's {@link IglProfile} and Leadership,
 * and selects one via deterministic argmax (roadmap I §6.1/§6.2) — a pure, stateless
 * function, never holding state between calls, so its reads are provably pure
 * (roadmap I §12's P5 exit criterion).
 */
public final class TeamPlanEvaluator {

    /** The bounded-uniform noise draw's magnitude at {@code leadership = 0},
     *  scaling to zero at {@code leadership = 100} — unsourced placeholder, same
     *  order of magnitude as a single top-ranked tag's {@link #styleAffinity}
     *  contribution, pending Block D6/G3 calibration like every other constant in
     *  this package. */
    private static final double NOISE_MAGNITUDE = 1.0;

    private TeamPlanEvaluator() {
    }

    /**
     * Recommends one gameplan for one side, from a fixed candidate list, using one
     * designated IGL's profile and Leadership.
     *
     * @param designatedIglProfile the designated IGL's {@link IglProfile}
     * @param leadership           the designated IGL's {@code Leadership} attribute,
     *                             in {@code [0, 100]} — scales only the bounded error
     *                             on the estimated tactical value, never {@link
     *                             #styleAffinity}
     * @param candidates           every compatible {@link GameplanDefinition} to
     *                             score, in the exact order RNG is consumed — never
     *                             re-sorted
     * @param orderedPlayers       this side's five players, in the stable slot order
     *                             the winning plan's {@link GameplanAssignment} binds
     *                             positionally
     * @param side                 the side this recommendation is for
     * @param rng                  the caller's RNG instance for this draw
     * @return the recommendation: selected plan, its fixed-binding assignment, every
     *         candidate's score breakdown (sorted best-first), and reason codes
     * @throws NullPointerException     if any argument is null
     * @throws IllegalArgumentException if {@code candidates} is empty, if any
     *                                  candidate's {@link GameplanDefinition#side()}
     *                                  does not equal {@code side}, or if {@code
     *                                  orderedPlayers}' size does not match the
     *                                  selected plan's slot count (via {@link
     *                                  GameplanAssignment})
     */
    public static Recommendation recommend(IglProfile designatedIglProfile, double leadership,
            List<GameplanDefinition> candidates, List<PlayerId> orderedPlayers, Side side, Rng rng) {
        Objects.requireNonNull(designatedIglProfile, "designatedIglProfile");
        Objects.requireNonNull(candidates, "candidates");
        Objects.requireNonNull(orderedPlayers, "orderedPlayers");
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(rng, "rng");
        if (candidates.isEmpty()) {
            throw new IllegalArgumentException("candidates must not be empty");
        }
        for (GameplanDefinition candidate : candidates) {
            if (candidate.side() != side) {
                throw new IllegalArgumentException(
                        "candidate " + candidate.id() + " is for " + candidate.side() + ", expected " + side);
            }
        }

        List<CandidateScore> scores = new ArrayList<>(candidates.size());
        for (GameplanDefinition candidate : candidates) {
            double styleAffinity = styleAffinity(candidate, designatedIglProfile);
            double estimatedTacticalValue = 0.0;
            double estimatedRiskMismatch = Math.abs(impliedRisk(candidate) - designatedIglProfile.riskTolerance());
            double noise = (2 * rng.nextDouble() - 1) * NOISE_MAGNITUDE * (1 - leadership / 100.0);
            double totalScore = styleAffinity + (estimatedTacticalValue + noise) - estimatedRiskMismatch;
            scores.add(new CandidateScore(candidate, styleAffinity, estimatedTacticalValue, estimatedRiskMismatch, noise, totalScore));
        }

        CandidateScore best = scores.get(0);
        for (CandidateScore score : scores) {
            if (score.totalScore() > best.totalScore()) {
                best = score;
            }
        }
        GameplanAssignment assignment = new GameplanAssignment(best.plan(), orderedPlayers);

        List<CandidateScore> sorted = new ArrayList<>(scores);
        sorted.sort(Comparator.comparingDouble(CandidateScore::totalScore).reversed());

        List<ReasonCode> reasons = reasonsFor(best, scores, leadership);
        return new Recommendation(best.plan(), assignment, List.copyOf(sorted), reasons);
    }

    private static double styleAffinity(GameplanDefinition candidate, IglProfile profile) {
        double affinity = 0.0;
        List<TacticArchetype> preferences = profile.tagPreferenceOrder();
        for (int i = 0; i < preferences.size(); i++) {
            if (candidate.tags().contains(preferences.get(i))) {
                affinity += 1.0 / (i + 1);
            }
        }
        return affinity;
    }

    private static double impliedRisk(GameplanDefinition candidate) {
        double total = 0.0;
        int count = 0;
        for (TacticArchetype tag : TacticArchetype.values()) {
            if (candidate.tags().contains(tag)) {
                total += impliedRiskOf(tag);
                count++;
            }
        }
        return count == 0 ? 0.0 : total / count;
    }

    /** Unsourced placeholder risk lean per tag, pending Block D6/G3 calibration — an
     *  exhaustive switch so a future archetype fails to compile here unscored. */
    private static double impliedRiskOf(TacticArchetype tag) {
        return switch (tag) {
            case RUSH -> 1.0;
            case FAST_TEMPO -> 0.6;
            case CONTACT_PLAY -> 0.4;
            case SPLIT -> 0.3;
            case MID_CONTROL -> 0.1;
            case DEFAULT -> 0.0;
            case ECO_ADAPTED -> -0.2;
            case UTILITY_HEAVY, EXECUTE -> -0.3;
            case LURK_HEAVY -> -0.4;
            case SLOW_TEMPO, RETAKE_ORIENTED -> -0.6;
        };
    }

    private static List<ReasonCode> reasonsFor(CandidateScore best, List<CandidateScore> scores, double leadership) {
        List<ReasonCode> reasons = new ArrayList<>();
        boolean maxStyleAffinity = scores.stream().allMatch(s -> s.styleAffinity() <= best.styleAffinity());
        if (maxStyleAffinity) {
            reasons.add(ReasonCode.PREFERRED_STYLE);
        }
        boolean minRiskMismatch = scores.stream().allMatch(s -> s.estimatedRiskMismatch() >= best.estimatedRiskMismatch());
        if (minRiskMismatch) {
            reasons.add(ReasonCode.RISK_ALIGNED);
        }
        CandidateScore noiseFreeBest = scores.get(0);
        double noiseFreeBestScore = noiseFreeScore(noiseFreeBest);
        for (CandidateScore score : scores) {
            double candidateNoiseFreeScore = noiseFreeScore(score);
            if (candidateNoiseFreeScore > noiseFreeBestScore) {
                noiseFreeBest = score;
                noiseFreeBestScore = candidateNoiseFreeScore;
            }
        }
        if (!noiseFreeBest.plan().equals(best.plan())) {
            reasons.add(ReasonCode.NOISE_INFLUENCED_SELECTION);
        }
        if (leadership < 50) {
            reasons.add(ReasonCode.LOW_LEADERSHIP);
        }
        return List.copyOf(reasons);
    }

    private static double noiseFreeScore(CandidateScore score) {
        return score.styleAffinity() + score.estimatedTacticalValue() - score.estimatedRiskMismatch();
    }
}
```

- [ ] **Step 7: Run the tests to verify they pass**

Run: `./gradlew :engine:test --tests "*.igl.TeamPlanEvaluatorTest"`
Expected: PASS, all 9 tests.

- [ ] **Step 8: Run the full engine regression suite**

Run: `./gradlew :engine:test`
Expected: PASS.

- [ ] **Step 9: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/ReasonCode.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/CandidateScore.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/Recommendation.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/TeamPlanEvaluator.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/igl/TeamPlanEvaluatorTest.java
git commit -m "$(cat <<'EOF'
Add TeamPlanEvaluator, the I6 recommendation engine (Block I P5)

Pure, stateless deterministic argmax over styleAffinity +
estimatedTacticalValue - estimatedRiskMismatch, with a
Leadership-scaled bounded-noise draw on the tactical-value term only
(never on style preferences). estimatedTacticalValue is explicitly
0.0 pre-I9 - no fabricated evidence. Proves the quality/style exit
criteria directly: leadership=100 picks the noise-free best plan
every time; low leadership measurably less often; different style
preferences select different plans.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 4: `RoundSetup`/`StandardRound` wiring

**Files:**
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundSetup.java`
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/StandardRound.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/StandardRoundGameplanWiringTest.java`

**Interfaces:**
- Consumes: nothing new from Tasks 1-3 — this task only threads an already-shaped
  `Map<PlayerId, ZoneId>` through existing types.
- Produces: `RoundSetup`'s new 6-arg canonical constructor (adds `Map<PlayerId,
  ZoneId> gameplanZoneObjectives` as the trailing parameter) and `RoundSetup
  #gameplanZoneObjectives()`. Task 5's `Scenario.toRoundSetup(Rng)` calls this new
  constructor directly.

- [ ] **Step 1: Write the failing test**

```java
package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.map.StaticSightBlocker;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Proves Block I P5's RoundSetup/StandardRound wiring is live end-to-end, not just
 *  reachable at the TacticalAi constructor level (which P3/P4 already proved). */
class StandardRoundGameplanWiringTest {

    private static GridMap arena01() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static WeaponDefinition dummyWeapon() {
        return new WeaponDefinition("test_weapon", "Test Weapon", WeaponCategory.RIFLE,
                List.of(Side.T, Side.CT), 0, 30, 0.7, 0.97, 4.0, 600);
    }

    private static RoundSetup.PlayerSetup playerSetup(GridMap map, int id, Side side, String spawnZone) {
        var cells = map.walkableCellsInZone(new ZoneId(spawnZone));
        var position = map.cellCenter(cells.get((id - 1) % cells.size()));
        return new RoundSetup.PlayerSetup(new PlayerId(id), side, position, Attributes.AVERAGE, Disposition.NEUTRAL);
    }

    private static List<RoundSetup.PlayerSetup> tenPlayers(GridMap map) {
        List<RoundSetup.PlayerSetup> players = new ArrayList<>();
        for (int i = 1; i <= 5; i++) players.add(playerSetup(map, i, Side.T, "T_SPAWN"));
        for (int i = 6; i <= 10; i++) players.add(playerSetup(map, i, Side.CT, "CT_SPAWN"));
        return players;
    }

    private static double averageMidPresenceTicks(RoundSetup setup, long seedBase, int seeds) {
        long totalMidTicks = 0;
        for (int s = 0; s < seeds; s++) {
            long seed = seedBase + s;
            var assembly = StandardRound.assemble(setup, seed);
            var simulator = new RoundSimulator(assembly.engine(), assembly.round(), assembly.map(),
                    List.of(new StaticSightBlocker(assembly.map())), dummyWeapon(), assembly.look());
            assembly.look().attachSimulator(simulator);
            assembly.tactical().attachSimulator(simulator);

            for (int tick = 0; tick < 200 && !assembly.round().isOver(); tick++) {
                simulator.advanceOneTick();
                for (var player : assembly.round().players()) {
                    if (player.side() != Side.T || !player.alive()) continue;
                    var cell = assembly.map().gridPositionOf(player.mover().position());
                    var zone = assembly.map().cellAt(cell.x(), cell.y()).zoneId();
                    if (zone != null && zone.equals(new ZoneId("MID"))) totalMidTicks++;
                }
            }
        }
        return totalMidTicks / (double) seeds;
    }

    @Test
    void aRoundSetupsGameplanZoneObjectivesReachTacticalAiThroughStandardRound() {
        GridMap map = arena01();
        AiWeights zeroWeights = new AiWeights("test-p5-wiring", Map.of());
        List<RoundSetup.PlayerSetup> players = tenPlayers(map);

        RoundSetup withoutGameplan = new RoundSetup(map, dummyWeapon(), players, Map.of(), zeroWeights);
        Map<PlayerId, ZoneId> midForEveryT = Map.of(
                new PlayerId(1), new ZoneId("MID"), new PlayerId(2), new ZoneId("MID"),
                new PlayerId(3), new ZoneId("MID"), new PlayerId(4), new ZoneId("MID"),
                new PlayerId(5), new ZoneId("MID"));
        RoundSetup withGameplan = new RoundSetup(map, dummyWeapon(), players, Map.of(), zeroWeights, midForEveryT);

        double baselineMid = averageMidPresenceTicks(withoutGameplan, 100L, 10);
        double gameplanMid = averageMidPresenceTicks(withGameplan, 100L, 10);

        assertTrue(gameplanMid > baselineMid,
                () -> "expected the MID-bound RoundSetup (" + gameplanMid + " avg MID ticks) to exceed the baseline ("
                        + baselineMid + " avg MID ticks)");
    }

    @Test
    void theCompatibilityConstructorDefaultsGameplanZoneObjectivesToEmpty() {
        GridMap map = arena01();
        AiWeights zeroWeights = new AiWeights("test-p5-wiring-compat", Map.of());
        RoundSetup setup = new RoundSetup(map, dummyWeapon(), tenPlayers(map), Map.of(), zeroWeights);

        assertTrue(setup.gameplanZoneObjectives().isEmpty());
    }
}
```

- [ ] **Step 2: Run the test to verify it fails**

Run: `./gradlew :engine:test --tests "*.core.StandardRoundGameplanWiringTest"`
Expected: FAIL to compile — `RoundSetup`'s 6-arg constructor doesn't exist yet.

- [ ] **Step 3: Add `gameplanZoneObjectives` to `RoundSetup`**

Read the current full content of
`engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundSetup.java`
first. Add this import alongside the existing ones:

```java
import io.github.unofficialret3.cssim.engine.map.ZoneId;
```

Find the class-level Javadoc's final `@param aiWeights` line:

```java
 * @param aiWeights       per-action, per-consideration scoring weights (roadmap F2)
 */
```

Replace with:

```java
 * @param aiWeights       per-action, per-consideration scoring weights (roadmap F2)
 * @param gameplanZoneObjectives a bound player's fixed gameplan zone objective
 *                        (roadmap I, P5), flattened from whatever {@code
 *                        engine.tactics.GameplanAssignment} produced it — a {@code
 *                        Map<PlayerId, ZoneId>}, deliberately not the typed
 *                        assignment itself, since {@code engine.core} must never
 *                        import {@code engine.tactics} (that package already imports
 *                        {@code engine.core}); need not cover every player
 */
```

Find:

```java
public record RoundSetup(
        GridMap map,
        WeaponDefinition weapon,
        List<PlayerSetup> players,
        Map<PlayerId, RoleAssignment> roleAssignments,
        AiWeights aiWeights) {

    /**
     * Validates and defensively copies a round setup.
     *
     * @throws NullPointerException     if any argument, or any element of
     *                                   {@code players}, is null
     * @throws IllegalArgumentException if {@code players} does not contain exactly
     *                                   five {@link Side#T} and five {@link Side#CT}
     *                                   entries
     */
    public RoundSetup {
        Objects.requireNonNull(map, "map");
        Objects.requireNonNull(weapon, "weapon");
        Objects.requireNonNull(aiWeights, "aiWeights");
        players = List.copyOf(Objects.requireNonNull(players, "players"));
        roleAssignments = Map.copyOf(Objects.requireNonNull(roleAssignments, "roleAssignments"));
        long tCount = players.stream().filter(p -> p.side() == Side.T).count();
        long ctCount = players.stream().filter(p -> p.side() == Side.CT).count();
        if (tCount != 5 || ctCount != 5) {
            throw new IllegalArgumentException(
                    "RoundSetup needs exactly five T and five CT players, got " + tCount + " T and " + ctCount + " CT");
        }
    }
```

Replace with:

```java
public record RoundSetup(
        GridMap map,
        WeaponDefinition weapon,
        List<PlayerSetup> players,
        Map<PlayerId, RoleAssignment> roleAssignments,
        AiWeights aiWeights,
        Map<PlayerId, ZoneId> gameplanZoneObjectives) {

    /**
     * Creates a round setup with no gameplan zone objectives (roadmap I, P0-P4
     * behavior, unchanged) — every caller predating roadmap I's P5.
     *
     * @param map             the map players spawn and move on
     * @param weapon          the shared weapon every player is treated as carrying
     * @param players         ten players, five per side
     * @param roleAssignments this round's role assignments, keyed by player
     * @param aiWeights       per-action, per-consideration scoring weights
     */
    public RoundSetup(GridMap map, WeaponDefinition weapon, List<PlayerSetup> players,
            Map<PlayerId, RoleAssignment> roleAssignments, AiWeights aiWeights) {
        this(map, weapon, players, roleAssignments, aiWeights, Map.of());
    }

    /**
     * Validates and defensively copies a round setup.
     *
     * @throws NullPointerException     if any argument, or any element of
     *                                   {@code players}, is null
     * @throws IllegalArgumentException if {@code players} does not contain exactly
     *                                   five {@link Side#T} and five {@link Side#CT}
     *                                   entries
     */
    public RoundSetup {
        Objects.requireNonNull(map, "map");
        Objects.requireNonNull(weapon, "weapon");
        Objects.requireNonNull(aiWeights, "aiWeights");
        players = List.copyOf(Objects.requireNonNull(players, "players"));
        roleAssignments = Map.copyOf(Objects.requireNonNull(roleAssignments, "roleAssignments"));
        gameplanZoneObjectives = Map.copyOf(Objects.requireNonNull(gameplanZoneObjectives, "gameplanZoneObjectives"));
        long tCount = players.stream().filter(p -> p.side() == Side.T).count();
        long ctCount = players.stream().filter(p -> p.side() == Side.CT).count();
        if (tCount != 5 || ctCount != 5) {
            throw new IllegalArgumentException(
                    "RoundSetup needs exactly five T and five CT players, got " + tCount + " T and " + ctCount + " CT");
        }
    }
```

- [ ] **Step 4: Wire `StandardRound.assemble` to always pass it through**

Read the current full content of
`engine/src/main/java/io/github/unofficialret3/cssim/engine/core/StandardRound.java`
first. Add this import alongside the existing ones:

```java
import java.util.Map;
```

Find:

```java
        TacticalAi tactical = new TacticalAi(map, aiPlayers, new ZoneId("A_SITE"), new ZoneId("B_SITE"),
                setup.aiWeights(), engine.state().rng(), setup.roleAssignments());
```

Replace with:

```java
        // Always the 9-arg TacticalAi constructor now: with two empty maps it is,
        // by that constructor's own delegation chain, byte-for-byte identical to the
        // 7-arg one, so every setup predating roadmap I's P5 (which defaults
        // gameplanZoneObjectives to Map.of() via RoundSetup's compatibility
        // constructor) behaves unchanged. gameplanUtilityObjectives production
        // wiring stays deferred: UtilityObjective is an engine.tactics type, and
        // RoundSetup must never import engine.tactics (see its own Javadoc).
        TacticalAi tactical = new TacticalAi(map, aiPlayers, new ZoneId("A_SITE"), new ZoneId("B_SITE"),
                setup.aiWeights(), engine.state().rng(), setup.roleAssignments(),
                setup.gameplanZoneObjectives(), Map.of());
```

- [ ] **Step 5: Run the tests to verify they pass**

Run: `./gradlew :engine:test --tests "*.core.StandardRoundGameplanWiringTest"`
Expected: PASS, both tests.

- [ ] **Step 6: Run the full engine regression suite**

Run: `./gradlew :engine:test`
Expected: PASS — every existing `RoundSetup`/`StandardRound` test (none of which
supply a 6th `RoundSetup` argument) stays green via the new compatibility
constructor.

- [ ] **Step 7: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundSetup.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/core/StandardRound.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/core/StandardRoundGameplanWiringTest.java
git commit -m "$(cat <<'EOF'
Wire RoundSetup/StandardRound to gameplan zone objectives (Block I P5)

Closes the gap P3's own DECISIONS.md entry named explicitly ("that's
P5's job, once an IGL selects a plan"): RoundSetup gains a flattened
Map<PlayerId, ZoneId> (never a typed GameplanAssignment, to avoid a
real engine.core -> engine.tactics package cycle), and
StandardRound.assemble threads it into TacticalAi's existing 9-arg
constructor unconditionally - proven byte-for-byte backward
compatible via the existing regression suite, and proven live via a
StandardRound-level MID-presence comparison mirroring P3's own
GameplanBehaviorComparisonTest harness.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 5: `batch` wiring — designation, profile, `Scenario.toRoundSetup(Rng)`

**Files:**
- Modify: `batch/src/main/java/io/github/unofficialret3/cssim/batch/Roster.java`
- Modify: `batch/src/main/java/io/github/unofficialret3/cssim/batch/Inputs.java`
- Modify: `batch/src/main/java/io/github/unofficialret3/cssim/batch/Scenario.java`
- Test: `batch/src/test/java/io/github/unofficialret3/cssim/batch/ScenarioGameplanRecommendationTest.java`

**Interfaces:**
- Consumes: `IglProfile` (Task 2), `TeamPlanEvaluator`/`Recommendation` (Task 3),
  `RoundSetup`'s 6-arg constructor (Task 4), `engine.tactics.GameplanDefinition`/
  `GameplanLoader` (existing, P3).
- Produces: `Roster(String name, List<Member> players, String iglName)`,
  `Roster.Member`'s new `iglProfile` component, `Scenario`'s new `candidatePlans`
  field and `toRoundSetup(Rng rng)` overload. Nothing later in this plan consumes
  these — this is the plan's last feature task.

- [ ] **Step 1: Write the failing test**

```java
package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.tactics.GameplanDefinition;
import io.github.unofficialret3.cssim.engine.tactics.GameplanLoader;
import io.github.unofficialret3.cssim.engine.tactics.TacticArchetype;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Proves Block I P5's full pipeline: a Roster's designation/profile, through
 *  Scenario.toRoundSetup(Rng), reaches a real StandardRound's TacticalAi decision. */
class ScenarioGameplanRecommendationTest {

    private static GameplanDefinition load(String fileName, GridMap map) {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GameplanLoader.load(dataDir.resolve("tactics/" + fileName), map, Inputs.roles()::contains);
    }

    private static Roster.Member plainMember(String name) {
        return new Roster.Member(name, Attributes.AVERAGE);
    }

    private static Roster designatedRoster(String iglName, IglProfile iglProfile, double leadership) {
        List<Roster.Member> members = List.of(
                new Roster.Member(iglName, new Attributes(50, 50, 50, 50, 50, 50, 50, 50, leadership),
                        Disposition.NEUTRAL, "", "", iglProfile),
                plainMember("p2"), plainMember("p3"), plainMember("p4"), plainMember("p5"));
        return new Roster("Team A", members, iglName);
    }

    @Test
    void toRoundSetupWithoutRngIsUnaffectedByDesignationOrCandidatePlans() {
        GridMap map = Inputs.map("arena_01");
        GameplanDefinition midPush = load("mid-push-t.json", map);
        IglProfile prefersMidControl = new IglProfile(List.of(TacticArchetype.MID_CONTROL, TacticArchetype.RUSH), 0.5, 0.5);
        Roster a = designatedRoster("igl", prefersMidControl, 90);
        Roster b = Inputs.roster("", false);
        Scenario scenario = new Scenario(a, b, map, Inputs.weapons(""), "ak_47", Side.T, Inputs.aiWeights(""), List.of(midPush));

        RoundSetup setup = scenario.toRoundSetup();

        assertTrue(setup.gameplanZoneObjectives().isEmpty());
    }

    @Test
    void toRoundSetupWithRngAppliesTheEvaluatorsRecommendation() {
        GridMap map = Inputs.map("arena_01");
        GameplanDefinition midPush = load("mid-push-t.json", map);
        GameplanDefinition measuredDefault = load("measured-default-t.json", map);
        IglProfile prefersMidControl = new IglProfile(List.of(TacticArchetype.MID_CONTROL, TacticArchetype.RUSH), 0.5, 0.5);
        Roster a = designatedRoster("igl", prefersMidControl, 100);
        Roster b = Inputs.roster("", false);
        Scenario scenario = new Scenario(a, b, map, Inputs.weapons(""), "ak_47", Side.T, Inputs.aiWeights(""),
                List.of(midPush, measuredDefault));

        RoundSetup setup = scenario.toRoundSetup(new Rng(1L));

        assertFalse(setup.gameplanZoneObjectives().isEmpty());
        assertEquals(new io.github.unofficialret3.cssim.engine.map.ZoneId("MID"),
                setup.gameplanZoneObjectives().get(new PlayerId(1)));
    }

    @Test
    void toRoundSetupWithRngDoesNothingWhenNoIglIsDesignated() {
        GridMap map = Inputs.map("arena_01");
        GameplanDefinition midPush = load("mid-push-t.json", map);
        Roster a = Inputs.roster("", true);
        Roster b = Inputs.roster("", false);
        Scenario scenario = new Scenario(a, b, map, Inputs.weapons(""), "ak_47", Side.T, Inputs.aiWeights(""), List.of(midPush));

        RoundSetup setup = scenario.toRoundSetup(new Rng(1L));

        assertTrue(setup.gameplanZoneObjectives().isEmpty());
    }

    @Test
    void varyingPreservesIglNameAndProfile() {
        IglProfile profile = new IglProfile(List.of(TacticArchetype.RUSH), 0.0, 0.0);
        Roster a = designatedRoster("igl", profile, 90);
        Roster b = Inputs.roster("", false);
        GridMap map = Inputs.map("arena_01");
        Scenario scenario = new Scenario(a, b, map, Inputs.weapons(""), "ak_47", Side.T);

        Scenario varied = scenario.varying(Skill.AIM, 75);

        assertEquals("igl", varied.a().iglName());
        assertEquals(profile, varied.a().players().get(0).iglProfile());
        assertEquals(75, varied.a().players().get(0).attributes().aim());
    }
}
```

- [ ] **Step 2: Run the test to verify it fails**

Run: `./gradlew :batch:test --tests "*.ScenarioGameplanRecommendationTest"`
Expected: FAIL to compile — `Roster`'s 6-arg `Member`/3-arg `Roster` constructors and
`Scenario.toRoundSetup(Rng)` don't exist yet.

- [ ] **Step 3: Add designation and `IglProfile` to `Roster`**

Read the current full content of
`batch/src/main/java/io/github/unofficialret3/cssim/batch/Roster.java` first. Add
this import:

```java
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
```

Find:

```java
public record Roster(String name, List<Member> players) {
    /**
     * Copies and validates a roster.
     * @param name team name
     * @param players five distinct player names in slot order
     * @throws NullPointerException if an argument or member is null
     * @throws IllegalArgumentException if names are blank/duplicate or the size is not five
     */
    public Roster {
        Objects.requireNonNull(name, "name");
        players = List.copyOf(players);
        if (name.isBlank() || players.size() != 5) throw new IllegalArgumentException("Roster needs a name and five players");
        for (int i = 0; i < players.size(); i++) {
            for (int j = 0; j < i; j++) {
                if (players.get(i).name().equals(players.get(j).name())) throw new IllegalArgumentException("Duplicate player name");
            }
        }
    }
```

Replace with:

```java
public record Roster(String name, List<Member> players, String iglName) {
    /**
     * Creates a roster with no IGL designation (roadmap I, P0-P4 behavior,
     * unchanged) - every caller predating roadmap I's P5.
     * @param name team name
     * @param players five named players in slot order
     */
    public Roster(String name, List<Member> players) {
        this(name, players, "");
    }

    /**
     * Copies and validates a roster.
     * @param name team name
     * @param players five distinct player names in slot order
     * @param iglName the designated IGL's player name (roadmap I, P5), or blank for
     *                no designation - stable identity, not the current CT/T side
     * @throws NullPointerException if an argument or member is null
     * @throws IllegalArgumentException if names are blank/duplicate, the size is not
     *                five, or {@code iglName} is non-blank and matches no member
     */
    public Roster {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(iglName, "iglName");
        players = List.copyOf(players);
        if (name.isBlank() || players.size() != 5) throw new IllegalArgumentException("Roster needs a name and five players");
        for (int i = 0; i < players.size(); i++) {
            for (int j = 0; j < i; j++) {
                if (players.get(i).name().equals(players.get(j).name())) throw new IllegalArgumentException("Duplicate player name");
            }
        }
        if (!iglName.isBlank() && players.stream().noneMatch(m -> m.name().equals(iglName))) {
            throw new IllegalArgumentException("Unknown IGL name: " + iglName);
        }
    }
```

Find:

```java
    public record Member(String name, Attributes attributes, Disposition disposition, String role, String zone) {
        /**
         * Creates a neutral, unassigned member for existing callers.
         * @param name player name
         * @param attributes skill values
         * @throws NullPointerException if an argument is null
         * @throws IllegalArgumentException if the name is blank
         */
        public Member(String name, Attributes attributes) {
            this(name, attributes, Disposition.NEUTRAL, "", "");
        }

        /**
         * Validates a roster member.
         * @param name player name
         * @param attributes skill values
         * @param disposition personal preferences
         * @param role catalog name or blank
         * @param zone assigned zone or blank
         * @throws NullPointerException if any argument is null
         * @throws IllegalArgumentException if the name is blank or a zone has no role
         */
        public Member {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(attributes, "attributes");
            Objects.requireNonNull(disposition); Objects.requireNonNull(role); Objects.requireNonNull(zone);
            if (role.isBlank() && !zone.isBlank()) throw new IllegalArgumentException("Zone requires a role");
            if (name.isBlank()) throw new IllegalArgumentException("Player name must not be blank");
        }
    }
```

Replace with:

```java
    public record Member(String name, Attributes attributes, Disposition disposition, String role, String zone, IglProfile iglProfile) {
        /**
         * Creates a neutral, unassigned member for existing callers.
         * @param name player name
         * @param attributes skill values
         * @throws NullPointerException if an argument is null
         * @throws IllegalArgumentException if the name is blank
         */
        public Member(String name, Attributes attributes) {
            this(name, attributes, Disposition.NEUTRAL, "", "", IglProfile.NEUTRAL);
        }

        /**
         * Creates a member with no {@link IglProfile} (roadmap I, P0-P4 behavior,
         * unchanged) - every caller predating roadmap I's P5.
         * @param name player name
         * @param attributes skill values
         * @param disposition personal preferences
         * @param role catalog name or blank
         * @param zone assigned zone or blank
         */
        public Member(String name, Attributes attributes, Disposition disposition, String role, String zone) {
            this(name, attributes, disposition, role, zone, IglProfile.NEUTRAL);
        }

        /**
         * Validates a roster member.
         * @param name player name
         * @param attributes skill values
         * @param disposition personal preferences
         * @param role catalog name or blank
         * @param zone assigned zone or blank
         * @param iglProfile this player's IGL leadership style (roadmap I, P5) -
         *                   every player gets a valid profile, even when inactive
         * @throws NullPointerException if any argument is null
         * @throws IllegalArgumentException if the name is blank or a zone has no role
         */
        public Member {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(attributes, "attributes");
            Objects.requireNonNull(disposition); Objects.requireNonNull(role); Objects.requireNonNull(zone);
            Objects.requireNonNull(iglProfile, "iglProfile");
            if (role.isBlank() && !zone.isBlank()) throw new IllegalArgumentException("Zone requires a role");
            if (name.isBlank()) throw new IllegalArgumentException("Player name must not be blank");
        }
    }
```

- [ ] **Step 4: Parse `iglName`/`iglProfile` in `Inputs.parseRoster`**

Read the current full content of
`batch/src/main/java/io/github/unofficialret3/cssim/batch/Inputs.java` (post-Task-1
state). Find:

```java
    public static Roster parseRoster(String json) {
        Map<?, ?> root = object(JsonParser.parse(json), List.of("schemaVersion", "name", "players"));
        if (integer(root, "schemaVersion") != 1) throw new IllegalArgumentException("Unsupported roster schemaVersion");
        if (!(root.get("players") instanceof List<?> rows)) throw new IllegalArgumentException("players must be an array");
        List<Roster.Member> players = new ArrayList<>();
        for (Object row : rows) {
            Map<?, ?> member = object(row, List.of("name", "attributes"), List.of("disposition", "role", "zone"));
            Map<?, ?> skills = object(member.get("attributes"), List.of("aim", "rifling", "awping", "reaction", "gameSense", "consistency", "communication"), List.of("discipline", "leadership"));
            players.add(new Roster.Member(string(member, "name"), new Attributes(number(skills, "aim"), number(skills, "rifling"),
                    number(skills, "awping"), number(skills, "reaction"), number(skills, "gameSense"), number(skills, "consistency"),
                    number(skills, "communication"), skills.containsKey("discipline") ? number(skills, "discipline") : 50,
                    skills.containsKey("leadership") ? number(skills, "leadership") : 50),
                    disposition(member), member.containsKey("role") ? string(member, "role") : "",
                    member.containsKey("zone") ? string(member, "zone") : ""));
        }
        return new Roster(string(root, "name"), players);
    }
```

Replace with:

```java
    public static Roster parseRoster(String json) {
        Map<?, ?> root = object(JsonParser.parse(json), List.of("schemaVersion", "name", "players"), List.of("iglName"));
        if (integer(root, "schemaVersion") != 1) throw new IllegalArgumentException("Unsupported roster schemaVersion");
        if (!(root.get("players") instanceof List<?> rows)) throw new IllegalArgumentException("players must be an array");
        List<Roster.Member> players = new ArrayList<>();
        for (Object row : rows) {
            Map<?, ?> member = object(row, List.of("name", "attributes"), List.of("disposition", "role", "zone", "iglProfile"));
            Map<?, ?> skills = object(member.get("attributes"), List.of("aim", "rifling", "awping", "reaction", "gameSense", "consistency", "communication"), List.of("discipline", "leadership"));
            players.add(new Roster.Member(string(member, "name"), new Attributes(number(skills, "aim"), number(skills, "rifling"),
                    number(skills, "awping"), number(skills, "reaction"), number(skills, "gameSense"), number(skills, "consistency"),
                    number(skills, "communication"), skills.containsKey("discipline") ? number(skills, "discipline") : 50,
                    skills.containsKey("leadership") ? number(skills, "leadership") : 50),
                    disposition(member), member.containsKey("role") ? string(member, "role") : "",
                    member.containsKey("zone") ? string(member, "zone") : "",
                    iglProfile(member)));
        }
        return new Roster(string(root, "name"), players, root.containsKey("iglName") ? string(root, "iglName") : "");
    }
```

Find:

```java
    /** Optional disposition preserves legacy roster defaults. */
    private static Disposition disposition(Map<?, ?> member) {
        if (!member.containsKey("disposition")) return Disposition.NEUTRAL;
        var value = object(member.get("disposition"), List.of("aggression", "independence", "utilityFocus"));
        return new Disposition(number(value,"aggression"), number(value,"independence"), number(value,"utilityFocus"));
    }
```

Replace with (adding a new sibling helper immediately after):

```java
    /** Optional disposition preserves legacy roster defaults. */
    private static Disposition disposition(Map<?, ?> member) {
        if (!member.containsKey("disposition")) return Disposition.NEUTRAL;
        var value = object(member.get("disposition"), List.of("aggression", "independence", "utilityFocus"));
        return new Disposition(number(value,"aggression"), number(value,"independence"), number(value,"utilityFocus"));
    }

    /** Optional IGL profile preserves legacy roster defaults (roadmap I, P5). */
    private static io.github.unofficialret3.cssim.engine.igl.IglProfile iglProfile(Map<?, ?> member) {
        if (!member.containsKey("iglProfile")) return io.github.unofficialret3.cssim.engine.igl.IglProfile.NEUTRAL;
        var value = object(member.get("iglProfile"), List.of("tagPreferenceOrder", "riskTolerance", "adaptability"));
        if (!(value.get("tagPreferenceOrder") instanceof List<?> rawTags)) {
            throw new IllegalArgumentException("iglProfile.tagPreferenceOrder must be an array");
        }
        List<io.github.unofficialret3.cssim.engine.tactics.TacticArchetype> tags = new ArrayList<>();
        for (Object rawTag : rawTags) {
            if (!(rawTag instanceof String tagName)) throw new IllegalArgumentException("iglProfile.tagPreferenceOrder entries must be text");
            tags.add(io.github.unofficialret3.cssim.engine.tactics.TacticArchetype.valueOf(tagName));
        }
        return new io.github.unofficialret3.cssim.engine.igl.IglProfile(tags, number(value, "riskTolerance"), number(value, "adaptability"));
    }
```

Note: `object(root, List.of("schemaVersion", "name", "players"), List.of("iglName"))`
is a NEW call signature for the top-level `object(...)` helper — the existing
`object(Object value, List<String> fields, List<String> optional)` 3-arg overload
already supports this exact shape (used elsewhere in this same file for `member`);
just confirm the top-level `root` parsing line actually needs this 3-arg form (it
previously used the 2-arg `object(root, List.of(...))` form, since it had no optional
fields before this change) — this is exactly the "Find/Replace" shown above, no
further changes needed to the `object(...)` helper methods themselves.

- [ ] **Step 5: Add `candidatePlans` and `toRoundSetup(Rng)` to `Scenario`**

Read the current full content of
`batch/src/main/java/io/github/unofficialret3/cssim/batch/Scenario.java` first. Add
these imports:

```java
import io.github.unofficialret3.cssim.engine.core.Rng;
import io.github.unofficialret3.cssim.engine.igl.Recommendation;
import io.github.unofficialret3.cssim.engine.igl.TeamPlanEvaluator;
import io.github.unofficialret3.cssim.engine.tactics.GameplanDefinition;
```

Find:

```java
public record Scenario(Roster a, Roster b, GridMap map, WeaponCatalog weapons, String weaponId, Side aSide, AiWeights aiWeights) {
    /**
     * Creates a scenario using bundled weights.
     * @param a team A
     * @param b team B
     * @param map map geometry
     * @param weapons catalog
     * @param weaponId shared weapon
     * @param aSide team A side
     * @throws IllegalArgumentException if inputs are invalid
     * @throws NullPointerException if an argument is null
     */
    public Scenario(Roster a, Roster b, GridMap map, WeaponCatalog weapons, String weaponId, Side aSide) {
        this(a, b, map, weapons, weaponId, aSide, Inputs.aiWeights(""));
    }

    /**
     * Validates inputs before workers start.
     * @param a team A
     * @param b team B
     * @param map spatial input
     * @param weapons weapon catalog
     * @param weaponId shared weapon ID
     * @param aSide team A side
     * @param aiWeights scenario scoring weights
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if a weapon, role or required walkable zone is invalid
     */
    public Scenario {
```

Replace with:

```java
public record Scenario(Roster a, Roster b, GridMap map, WeaponCatalog weapons, String weaponId, Side aSide, AiWeights aiWeights, List<GameplanDefinition> candidatePlans) {
    /**
     * Creates a scenario using bundled weights.
     * @param a team A
     * @param b team B
     * @param map map geometry
     * @param weapons catalog
     * @param weaponId shared weapon
     * @param aSide team A side
     * @throws IllegalArgumentException if inputs are invalid
     * @throws NullPointerException if an argument is null
     */
    public Scenario(Roster a, Roster b, GridMap map, WeaponCatalog weapons, String weaponId, Side aSide) {
        this(a, b, map, weapons, weaponId, aSide, Inputs.aiWeights(""), List.of());
    }

    /**
     * Creates a scenario with no gameplan candidates (roadmap I, P0-P4 behavior,
     * unchanged) - every caller predating roadmap I's P5.
     * @param a team A
     * @param b team B
     * @param map spatial input
     * @param weapons weapon catalog
     * @param weaponId shared weapon ID
     * @param aSide team A side
     * @param aiWeights scenario scoring weights
     */
    public Scenario(Roster a, Roster b, GridMap map, WeaponCatalog weapons, String weaponId, Side aSide, AiWeights aiWeights) {
        this(a, b, map, weapons, weaponId, aSide, aiWeights, List.of());
    }

    /**
     * Validates inputs before workers start.
     * @param a team A
     * @param b team B
     * @param map spatial input
     * @param weapons weapon catalog
     * @param weaponId shared weapon ID
     * @param aSide team A side
     * @param aiWeights scenario scoring weights
     * @param candidatePlans gameplans a designated IGL may be recommended (roadmap
     *                       I, P5); need not cover every side - {@link
     *                       #toRoundSetup(Rng)} filters to compatible ones
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if a weapon, role or required walkable zone is invalid
     */
    public Scenario {
```

Find:

```java
        weapons.require(weaponId);
        if (zoneCells(map, "T_SPAWN").size() < 5 || zoneCells(map, "CT_SPAWN").size() < 5
                || zoneCells(map, "A_SITE").isEmpty() || zoneCells(map, "B_SITE").isEmpty()) {
            throw new IllegalArgumentException("Map needs 5 walkable cells in each spawn and walkable A_SITE/B_SITE zones");
        }
    }
```

Replace with:

```java
        weapons.require(weaponId);
        candidatePlans = List.copyOf(Objects.requireNonNull(candidatePlans, "candidatePlans"));
        if (zoneCells(map, "T_SPAWN").size() < 5 || zoneCells(map, "CT_SPAWN").size() < 5
                || zoneCells(map, "A_SITE").isEmpty() || zoneCells(map, "B_SITE").isEmpty()) {
            throw new IllegalArgumentException("Map needs 5 walkable cells in each spawn and walkable A_SITE/B_SITE zones");
        }
    }
```

Find:

```java
    public Scenario varying(Skill skill, double value) {
        var members = a.players().stream().map(member -> new Roster.Member(member.name(), skill.replace(member.attributes(), value), member.disposition(), member.role(), member.zone())).toList();
        return new Scenario(new Roster(a.name(), members), b, map, weapons, weaponId, aSide, aiWeights);
    }
```

Replace with:

```java
    public Scenario varying(Skill skill, double value) {
        var members = a.players().stream().map(member -> new Roster.Member(member.name(), skill.replace(member.attributes(), value), member.disposition(), member.role(), member.zone(), member.iglProfile())).toList();
        return new Scenario(new Roster(a.name(), members, a.iglName()), b, map, weapons, weaponId, aSide, aiWeights, candidatePlans);
    }
```

Find the existing `toRoundSetup()` method in full:

```java
    public RoundSetup toRoundSetup() {
        List<RoundSetup.PlayerSetup> players = new ArrayList<>();
        Map<PlayerId, RoleAssignment> roleAssignments = new LinkedHashMap<>();
        var catalog = Inputs.roles();
        for (int team = 0; team < 2; team++) {
            Side side = team == 0 ? aSide : (aSide == Side.T ? Side.CT : Side.T);
            var cells = zoneCells(map, side == Side.T ? "T_SPAWN" : "CT_SPAWN");
            var roster = team == 0 ? a : b;
            for (int slot = 0; slot < 5; slot++) {
                var member = roster.players().get(slot);
                var id = new PlayerId(team * 5 + slot + 1);
                var position = cells.get(slot * (cells.size() - 1) / 4);
                players.add(new RoundSetup.PlayerSetup(id, side, map.cellCenter(position),
                        member.attributes(), member.disposition()));
                if (!member.role().isBlank()) {
                    roleAssignments.put(id, new RoleAssignment(catalog.require(member.role()),
                            member.zone().isBlank() ? Optional.empty() : Optional.of(new ZoneId(member.zone()))));
                }
            }
        }
        return new RoundSetup(map, weapons.require(weaponId), players, roleAssignments, aiWeights);
    }
```

Replace with (extracting the shared loop into a private `buildPlayers()` helper, then
adding the new `toRoundSetup(Rng)` overload — the existing method's *behavior* is
unchanged, verified by the regression suite):

```java
    private record BuiltPlayers(List<RoundSetup.PlayerSetup> players, Map<PlayerId, RoleAssignment> roleAssignments,
            List<PlayerId> teamAPlayerIds, List<PlayerId> teamBPlayerIds) {
    }

    private BuiltPlayers buildPlayers() {
        List<RoundSetup.PlayerSetup> players = new ArrayList<>();
        Map<PlayerId, RoleAssignment> roleAssignments = new LinkedHashMap<>();
        List<PlayerId> teamAPlayerIds = new ArrayList<>();
        List<PlayerId> teamBPlayerIds = new ArrayList<>();
        var catalog = Inputs.roles();
        for (int team = 0; team < 2; team++) {
            Side side = team == 0 ? aSide : (aSide == Side.T ? Side.CT : Side.T);
            var cells = zoneCells(map, side == Side.T ? "T_SPAWN" : "CT_SPAWN");
            var roster = team == 0 ? a : b;
            List<PlayerId> teamIds = team == 0 ? teamAPlayerIds : teamBPlayerIds;
            for (int slot = 0; slot < 5; slot++) {
                var member = roster.players().get(slot);
                var id = new PlayerId(team * 5 + slot + 1);
                teamIds.add(id);
                var position = cells.get(slot * (cells.size() - 1) / 4);
                players.add(new RoundSetup.PlayerSetup(id, side, map.cellCenter(position),
                        member.attributes(), member.disposition()));
                if (!member.role().isBlank()) {
                    roleAssignments.put(id, new RoleAssignment(catalog.require(member.role()),
                            member.zone().isBlank() ? Optional.empty() : Optional.of(new ZoneId(member.zone()))));
                }
            }
        }
        return new BuiltPlayers(players, roleAssignments, teamAPlayerIds, teamBPlayerIds);
    }

    /**
     * Converts this scenario into the engine-owned {@link RoundSetup} used to
     * assemble a standard round (roadmap I, P1) - the single construction path
     * {@code BatchRunner} and the viewer's standard {@code LiveRound} both use. Team
     * A occupies player ids 1-5, team B occupies ids 6-10, in roster slot order.
     * Never performs gameplan recommendation, regardless of designation or {@link
     * #candidatePlans} - see {@link #toRoundSetup(Rng)} for that.
     *
     * @return an immutable {@link RoundSetup} built from this scenario's rosters,
     *         map, weapon and weights, with no gameplan zone objectives
     */
    public RoundSetup toRoundSetup() {
        BuiltPlayers built = buildPlayers();
        return new RoundSetup(map, weapons.require(weaponId), built.players(), built.roleAssignments(), aiWeights);
    }

    /**
     * Converts this scenario into a {@link RoundSetup}, additionally recommending a
     * gameplan for each side that has both a designated IGL ({@link
     * Roster#iglName()} non-blank) and at least one compatible entry in {@link
     * #candidatePlans} (matching that side's {@link Side} and this scenario's own
     * {@link #map}'s {@code mapId}) - the slice's first real {@code Leadership}
     * consumer (roadmap I, P5). A side with no designation, or no compatible
     * candidates, contributes nothing, identical to {@link #toRoundSetup()}.
     *
     * @param rng the caller's RNG instance, consumed by {@link
     *            TeamPlanEvaluator#recommend} once per compatible candidate, per
     *            designated side, in {@link #candidatePlans}' filtered order
     * @return an immutable {@link RoundSetup}, with gameplan zone objectives merged
     *         from every side's recommendation, if any
     * @throws NullPointerException if {@code rng} is null
     */
    public RoundSetup toRoundSetup(Rng rng) {
        Objects.requireNonNull(rng, "rng");
        BuiltPlayers built = buildPlayers();
        Map<PlayerId, ZoneId> gameplanZoneObjectives = new LinkedHashMap<>();
        for (int team = 0; team < 2; team++) {
            Side side = team == 0 ? aSide : (aSide == Side.T ? Side.CT : Side.T);
            var roster = team == 0 ? a : b;
            if (roster.iglName().isBlank()) {
                continue;
            }
            List<GameplanDefinition> compatiblePlans = candidatePlans.stream()
                    .filter(p -> p.side() == side && p.mapId().equals(map.mapId()))
                    .toList();
            if (compatiblePlans.isEmpty()) {
                continue;
            }
            List<PlayerId> orderedPlayerIds = team == 0 ? built.teamAPlayerIds() : built.teamBPlayerIds();
            var iglMember = roster.players().stream().filter(m -> m.name().equals(roster.iglName())).findFirst().orElseThrow();
            Recommendation recommendation = TeamPlanEvaluator.recommend(iglMember.iglProfile(),
                    iglMember.attributes().leadership(), compatiblePlans, orderedPlayerIds, side, rng);
            gameplanZoneObjectives.putAll(recommendation.assignment().zoneObjectivesByPlayer());
        }
        return new RoundSetup(map, weapons.require(weaponId), built.players(), built.roleAssignments(), aiWeights, gameplanZoneObjectives);
    }
```

- [ ] **Step 6: Run the tests to verify they pass**

Run: `./gradlew :batch:test --tests "*.ScenarioGameplanRecommendationTest"`
Expected: PASS, all 4 tests.

- [ ] **Step 7: Run the full batch regression suite**

Run: `./gradlew :batch:test`
Expected: PASS — every existing `Roster`/`Scenario`/`Inputs`/`BatchRunner` test
(none of which supply `iglName`, `iglProfile`, or `candidatePlans`) stays green via
the new compatibility constructors, and every existing caller of the no-arg
`toRoundSetup()` is provably unaffected (Step 5's refactor only changed how that
method's own body is *organized*, not what it returns).

- [ ] **Step 8: Commit**

```bash
git add batch/src/main/java/io/github/unofficialret3/cssim/batch/Roster.java \
        batch/src/main/java/io/github/unofficialret3/cssim/batch/Inputs.java \
        batch/src/main/java/io/github/unofficialret3/cssim/batch/Scenario.java \
        batch/src/test/java/io/github/unofficialret3/cssim/batch/ScenarioGameplanRecommendationTest.java
git commit -m "$(cat <<'EOF'
Wire IGL designation/profiles into Roster/Scenario (Block I P5)

Roster gains a stable-identity iglName field and per-member
IglProfile; Inputs.parseRoster gains matching optional JSON parsing.
Scenario gains candidatePlans and a new toRoundSetup(Rng) overload -
additive, not a change to the existing no-arg one - that filters
compatible candidates per side and folds TeamPlanEvaluator's
recommendation into the resulting RoundSetup. This is Leadership's
first real, tested consumer end-to-end: Roster JSON through the
evaluator through StandardRound into an actual TacticalAi decision.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 6: Full regression and decisions log

**Files:**
- Modify: `DECISIONS.md`

**Interfaces:** none — verification and documentation only.

- [ ] **Step 1: Run the complete project test suite**

Run: `./gradlew test`
Expected: PASS across `engine`, `batch`, `viewer` and `tools`.

- [ ] **Step 2: Add a `DECISIONS.md` entry**

Read the last few entries in `DECISIONS.md` (search for `^## ` headings — Block I's
P0-P4 entries are directly above, useful style references) then append one new entry
dated `2026-09-18`, titled "Block I P5: IGL designation, profiles, Leadership,
recommendation evaluator". Cover, in narrative prose matching the file's existing
register:

- Why `Leadership` was added via the same stacked-compatibility-constructor pattern
  `Discipline` already established, and the exhaustive list of copy sites threaded
  (`Attributes`, `batch.Skill`, `batch.Inputs.parseRoster`) — explicitly note
  `viewer.LiveRound`'s hardcoded 7-arg `Attributes` call needed **no** change, since
  the 7-arg constructor still exists and defaults both `discipline`/`leadership`
  transitively.
- The package-cycle constraint discovered and resolved during this slice's own
  grounding: why `RoundSetup` carries a flattened `Map<PlayerId, ZoneId>` rather than
  a typed `GameplanAssignment` — `engine.core` must never import `engine.tactics`,
  which already imports `engine.core`.
- Why `gameplanUtilityObjectives` production wiring remains deferred (same status as
  before this slice) — `UtilityObjective` hits the identical cycle constraint, and
  nothing in this slice's own scope required it.
- The RNG-sequencing reason `Scenario.toRoundSetup(Rng)` is a new, additive overload
  rather than a change to the existing no-arg one — the evaluator's noise draw needs
  an `Rng` that doesn't exist yet at the point `toRoundSetup()` traditionally runs,
  and full unification with the match's single RNG stream is `DecisionPoint`
  territory (P6/P8), out of scope here.
- Why `estimatedTacticalValue` is an explicit `0.0` rather than a fabricated
  per-plan prior, and how "quality" is still measurable through decision reliability
  alone even with a flat prior (leadership=100 always picks the noise-free best plan;
  lower leadership measurably less often).
- That the 5!-permutation assignment optimizer was explicitly scoped out, per the
  user's own choice, leaving P3's fixed-binding mechanism as the only assignment path.
- Reference the plan file:
  `docs/superpowers/plans/2026-09-18-block-i-p5-igl-designation-profiles-leadership.md`.

- [ ] **Step 3: Commit**

```bash
git add DECISIONS.md
git commit -m "$(cat <<'EOF'
Record Block I P5's IGL designation/profiles/Leadership decisions

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Self-Review Notes

- **Spec coverage:** §2 (Leadership) → Task 1. §3 (IglProfile) → Task 2. §4
  (Designation) → Task 5 (Roster.iglName). §5 (TeamPlanEvaluator) → Task 3. §6
  (RoundSetup/StandardRound wiring, including the package-cycle resolution) → Task 4.
  §7 (first consumer, the RNG-sequencing resolution) → Task 5. §8 (testing plan,
  items 1-7) → covered across Tasks 1-6's own test steps and the final regression
  run. §0's exclusions (no permutation optimizer, no I9 memory, no phase graphs, no
  personal calling cost, no viewer UI, `adaptability` unread) are respected — no task
  adds an assignment search, opponent-tendency memory, phase-graph types, calling-cost
  fields, viewer changes, or an `adaptability` reader.
- **Placeholder scan:** no TBD/TODO; every step has complete, concrete code — Task
  5's test fixtures (`Inputs.aiWeights("")`, weapon id `"ak_47"`,
  `engine.map.StaticSightBlocker`) were verified against the actual current files
  during planning, not left as open questions for the implementer.
- **Type consistency:** `TeamPlanEvaluator.recommend`'s signature is identical
  everywhere it's named (spec §5, Task 3's production code, Task 3's tests, Task 5's
  `Scenario.toRoundSetup(Rng)`). `RoundSetup`'s new field name
  (`gameplanZoneObjectives`) and type (`Map<PlayerId, ZoneId>`) match exactly between
  Task 4's production code, Task 4's test, and Task 5's consumer. `Roster.Member`'s
  new `iglProfile` component name matches between Task 5's `Roster.java` edit,
  `Inputs.java`'s `iglProfile(...)` parser, and `Scenario.java`'s `varying()`/
  `toRoundSetup(Rng)` reads.
