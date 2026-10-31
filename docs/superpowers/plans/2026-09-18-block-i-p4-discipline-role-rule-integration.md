# Block I — P4: Discipline / RoleRule Call Integration Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace Block I's P3 unconditional gameplan zone-objective mechanism with the
existing, already Discipline-gated `RoleRule` pipeline, so a gameplan call becomes a
judgment a player can disobey (per their own Disposition and effective Discipline)
rather than a hard rule — matching IGL-prework §12's P4 exit criterion: "Discipline
changes compliance."

**Architecture:** `TacticalAi`'s 9-arg constructor merges `gameplanZoneObjectives`
straight into the effective `roleAssignments` map at construction time, instead of
storing it as its own field read later by `candidatesFor()`. For each gameplan-bound
player, the merge rebinds their existing `RoleAssignment`'s zone to the gameplan
objective (or synthesizes a minimal role if they have none) and ensures — deduplicated
by `(rule type, action name)`, appended only if missing — an `InjectZoneCandidateRule`,
a `ForbidElsewhereRule` (governed by `Disposition.INDEPENDENCE`), and a
`PreferZoneRule` exist for both `Push` and `Hold`. Because these three existing rule
types already read `RoleAssignment.zone()` dynamically, this rebind alone makes every
rule — including a role's own pre-existing ones, like `Anchor`'s `Hold` rules —
retarget to the new zone automatically, with zero changes to the rules themselves.
`candidatesFor()` reverts to its pre-P3 unconditional site-pair generation; the
`atDestination` eligibility check (P3's other fix) now reads the *merged*
`roleAssignments` entry instead of a separate field. `gameplanUtilityObjectives` is
untouched — P3's bounded multiplier there never had a hard-obedience mechanism to
soften.

**Tech Stack:** Java 21+, Gradle multi-module (`engine` / `batch` / `viewer`), JUnit 5.

**Spec:** [docs/superpowers/specs/2026-09-18-block-i-p4-discipline-role-rule-integration-design.md](../specs/2026-09-18-block-i-p4-discipline-role-rule-integration-design.md)
(approved design), grounded against [roadmap.md](../../../roadmap.md) Block I and
[IGL-prework.md](../../archive/IGL-prework.md) §8 ("I7 — Discipline and local autonomy"),
§12's P4 row.

## Global Constraints

- **This is a determinism-sensitive `engine/ai` change** (CLAUDE.md: "changes to
  `combat/`, `perception/`, and `ai/` should only be made with explicit go-ahead...
  that's where the emergent behavior of the simulation lives"). Precise, surgical
  edits only.
- **Preserve F6's existing per-rule, disposition-specific disobedience semantics.**
  This plan does not add a second, blanket "obey the call?" roll — every rebind/merge
  routes through `RoleRule.filterCandidates`/`preferenceBonus` and
  `EffectiveDiscipline.disobeyChance`, exactly as those already work for F6 roles.
- **A gameplan-bound player's original F6 role rules for every action other than
  `Push`/`Hold` are untouched** (e.g. `Entry`'s `ThrowFlash` preference).
- **Rebind, don't duplicate:** if a player's existing F6 role already defines
  `InjectZoneCandidateRule`/`ForbidElsewhereRule`/`PreferZoneRule` for an action, that
  rule is kept and automatically retargeted by the zone rebind — never duplicated with
  a second, call-specific instance of the same rule type for the same action.
- **Non-negotiable backward compatibility:** an existing `TacticalAi` caller with no
  `gameplanZoneObjectives` entries must behave byte-for-byte unchanged — this merge
  activates only for gameplan-bound players.
- No `HashMap`/`HashSet` in decision-relevant code.
- `engine` must never gain a `project(...)` dependency.
- Every public class, method and record component gets Javadoc with
  `@param`/`@return`/`@throws` as applicable.
- No phase graphs (P6), IGL selection (P5), personal calling cost (P7), or utility-intent
  changes (P3's mechanism there already satisfies this slice's "no second obedience
  roll" requirement) in this patch.

---

## Task 1: Merge gameplan zone objectives into the RoleRule pipeline

**Files:**
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/TacticalAi.java`
- Modify: `engine/src/test/java/io/github/unofficialret3/cssim/engine/ai/GameplanZoneObjectiveTest.java`

**Interfaces:**
- Consumes: `RoleAssignment`, `Role`, `RoleRule`, `InjectZoneCandidateRule`,
  `ForbidElsewhereRule`, `PreferZoneRule`, `Disposition.DispositionAxis`,
  `EffectiveDiscipline` (all existing).
- Produces: no public signature change — `TacticalAi`'s 9-arg constructor keeps its
  exact parameter list; only what it *does* with `gameplanZoneObjectives` changes
  internally. `candidatesForTesting(Player)` (existing package-private test seam, from
  P3) is extended to also apply the `RoleRule` filter chain, so it reflects what
  `chooseAction` would actually evaluate — its signature is unchanged, only its body
  grows.

This task replaces P3's `GameplanZoneObjectiveTest`'s two now-invalid exact-list
assertions (the mechanism they tested was unconditional; it no longer is) with tests
proving the new, correctly Discipline-gated behavior. The other three tests in that
file (unbound-player regression, and the two `atDestination` tests from P3's own final
review fix wave) stay valid and are **not** rewritten — only confirmed still green.

- [ ] **Step 1: Write the failing/updated tests**

Read the current full content of
`engine/src/test/java/io/github/unofficialret3/cssim/engine/ai/GameplanZoneObjectiveTest.java`
first (it has 5 existing tests from P3). Replace the file's entire content with:

```java
package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.core.Disposition.DispositionAxis;
import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class GameplanZoneObjectiveTest {

    private static GridMap arena01() {
        java.nio.file.Path dataDir = java.nio.file.Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static Player player(GridMap map, int id, Side side, ZoneId spawnZone) {
        return player(map, id, side, spawnZone, Attributes.AVERAGE, Disposition.NEUTRAL);
    }

    private static Player player(GridMap map, int id, Side side, ZoneId spawnZone, Attributes attributes, Disposition disposition) {
        GridPosition at = map.walkableCellsInZone(spawnZone).getFirst();
        Mover mover = new Mover(map, map.cellCenter(at), 200);
        return new Player(new PlayerId(id), side, mover, attributes, disposition);
    }

    private static AiWeights weights() {
        return new AiWeights("test-gameplan-zone", Map.of());
    }

    /** Runs {@code tactical.candidatesForTesting(player)} {@code trials} times and
     * counts how often both hardcoded site Push candidates were forbidden, leaving
     * only the gameplan objective - i.e. how often the player fully complied. Mirrors
     * {@code ForbidElsewhereRuleTest.countDisobediences}'s exact pattern. */
    private static int countFullyCompliantTrials(TacticalAi tactical, Player player, ZoneId objective, int trials) {
        int compliant = 0;
        for (int i = 0; i < trials; i++) {
            List<TacticalAction> candidates = tactical.candidatesForTesting(player);
            List<ZoneId> pushZones = candidates.stream()
                    .filter(Push.class::isInstance).map(c -> ((Push) c).zone()).toList();
            if (pushZones.equals(List.of(objective))) {
                compliant++;
            }
        }
        return compliant;
    }

    @Test
    void zeroIndependenceMeansTheBoundPlayerAlwaysFollowsTheCall() {
        GridMap map = arena01();
        Attributes highDiscipline = new Attributes(50, 50, 50, 50, 50, 50, 50, 95);
        Disposition noIndependence = new Disposition(0, -1.0, 0);
        Player t = player(map, 1, Side.T, new ZoneId("T_SPAWN"), highDiscipline, noIndependence);
        Rng rng = new Rng(42L);
        var tactical = new TacticalAi(map, List.of(t), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), rng,
                Map.of(), Map.of(t.id(), new ZoneId("MID")), Map.of());

        int compliant = countFullyCompliantTrials(tactical, t, new ZoneId("MID"), 500);

        assertEquals(500, compliant, "zero (or negative) independence should never leak through, regardless of Discipline");
    }

    @Test
    void highIndependenceLowDisciplineDisobeysMeasurablyMoreOftenThanZeroIndependence() {
        GridMap map = arena01();
        Attributes lowDiscipline = new Attributes(50, 50, 50, 50, 50, 50, 50, 5);
        Disposition highIndependence = new Disposition(0, 1.0, 0);
        Player t = player(map, 1, Side.T, new ZoneId("T_SPAWN"), lowDiscipline, highIndependence);
        Rng rng = new Rng(42L);
        var tactical = new TacticalAi(map, List.of(t), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), rng,
                Map.of(), Map.of(t.id(), new ZoneId("MID")), Map.of());

        int compliant = countFullyCompliantTrials(tactical, t, new ZoneId("MID"), 1000);
        double rate = compliant / 1000.0;

        assertTrue(rate < 0.5,
                () -> "expected measurably less than fully compliant at low Discipline/high independence, observed rate " + rate);
    }

    @Test
    void higherDisciplineComplianceRateExceedsLowerDisciplineForTheSamePlayer() {
        GridMap map = arena01();
        Disposition someIndependence = new Disposition(0, 0.6, 0);
        Player lowDisciplinePlayer = player(map, 1, Side.T, new ZoneId("T_SPAWN"),
                new Attributes(50, 50, 50, 50, 50, 50, 50, 10), someIndependence);
        Player highDisciplinePlayer = player(map, 1, Side.T, new ZoneId("T_SPAWN"),
                new Attributes(50, 50, 50, 50, 50, 50, 50, 90), someIndependence);
        var lowTactical = new TacticalAi(map, List.of(lowDisciplinePlayer), new ZoneId("A_SITE"), new ZoneId("B_SITE"),
                weights(), new Rng(7L), Map.of(), Map.of(lowDisciplinePlayer.id(), new ZoneId("MID")), Map.of());
        var highTactical = new TacticalAi(map, List.of(highDisciplinePlayer), new ZoneId("A_SITE"), new ZoneId("B_SITE"),
                weights(), new Rng(7L), Map.of(), Map.of(highDisciplinePlayer.id(), new ZoneId("MID")), Map.of());

        int lowCompliant = countFullyCompliantTrials(lowTactical, lowDisciplinePlayer, new ZoneId("MID"), 1000);
        int highCompliant = countFullyCompliantTrials(highTactical, highDisciplinePlayer, new ZoneId("MID"), 1000);

        assertTrue(highCompliant > lowCompliant,
                () -> "high-Discipline compliant trials (" + highCompliant + ") should exceed low-Discipline (" + lowCompliant + ")");
    }

    @Test
    void aBoundPlayersCandidateListAlwaysIncludesTheHardcodedSitesAlongsideTheObjective() {
        // Proves the mechanism no longer replaces the site candidates outright (P3's
        // old behavior) - they're always present as raw candidates, then filtered
        // probabilistically by ForbidElsewhereRule, not by candidatesFor() itself.
        // Independence must be strictly positive here: EffectiveDiscipline.disobeyChance
        // returns exactly 0 whenever pull=0 (see EffectiveDiscipline.disobeyChance's own
        // doc), so a NEUTRAL (independence=0) player would never disobey and this test
        // would fail deterministically, not flakily - independence=0.7 with moderate
        // Discipline=30 gives disobeyChance ~=0.52 per forbidden candidate, so A_SITE
        // and B_SITE each surviving at least once in 500 trials is all but certain.
        GridMap map = arena01();
        Attributes moderateDiscipline = new Attributes(50, 50, 50, 50, 50, 50, 50, 30);
        Disposition someIndependence = new Disposition(0, 0.7, 0);
        Player t = player(map, 1, Side.T, new ZoneId("T_SPAWN"), moderateDiscipline, someIndependence);
        var tactical = new TacticalAi(map, List.of(t), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L),
                Map.of(), Map.of(t.id(), new ZoneId("MID")), Map.of());

        boolean sawMid = false;
        boolean sawASite = false;
        boolean sawBSite = false;
        for (int i = 0; i < 500; i++) {
            List<ZoneId> pushZones = tactical.candidatesForTesting(t).stream()
                    .filter(Push.class::isInstance).map(c -> ((Push) c).zone()).toList();
            if (pushZones.contains(new ZoneId("MID"))) sawMid = true;
            if (pushZones.contains(new ZoneId("A_SITE"))) sawASite = true;
            if (pushZones.contains(new ZoneId("B_SITE"))) sawBSite = true;
        }
        assertTrue(sawMid, "the gameplan objective must always be offered as a candidate, every trial");
        assertTrue(sawASite, "A_SITE must survive disobedience filtering at least once in 500 trials");
        assertTrue(sawBSite, "B_SITE must survive disobedience filtering at least once in 500 trials");
    }

    @Test
    void anExistingF6RolesOwnZoneMechanicRulesAreRebindNotDuplicated() {
        // An Anchor already carries its own ForbidElsewhereRule(Hold)/PreferZoneRule(Hold)
        // pinned via RoleAssignment.zone(). Binding the SAME player to a gameplan
        // objective must rebind that zone (retargeting Anchor's own rules), not add a
        // second, separate pair of call-specific rules alongside them.
        GridMap map = arena01();
        Player ct = player(map, 6, Side.CT, new ZoneId("CT_SPAWN"));
        Role anchor = new Role("Anchor", List.of(
                new ForbidElsewhereRule("Hold", DispositionAxis.AGGRESSION, false),
                new PreferZoneRule("Hold", 0.3)));
        RoleAssignment anchorAssignment = new RoleAssignment(anchor, Optional.of(new ZoneId("A_SITE")));
        var tactical = new TacticalAi(map, List.of(ct), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L),
                Map.of(ct.id(), anchorAssignment), Map.of(ct.id(), new ZoneId("MID")), Map.of());

        // If InjectZoneCandidateRule("Hold") were missing (Anchor's catalog entry never
        // needed one, since it only ever held a site), a rebind to MID with no inject
        // would leave MID never offered at all. This proves the merge added it.
        boolean sawMid = false;
        for (int i = 0; i < 200; i++) {
            List<ZoneId> holdZones = tactical.candidatesForTesting(ct).stream()
                    .filter(Hold.class::isInstance).map(c -> ((Hold) c).zone()).toList();
            if (holdZones.contains(new ZoneId("MID"))) sawMid = true;
        }
        assertTrue(sawMid, "Anchor's own rules had no InjectZoneCandidateRule for a non-site zone; the merge must add one");
    }

    @Test
    void aPlayerWithNoF6RoleGetsASyntheticGameplanCallRole() {
        GridMap map = arena01();
        Player t = player(map, 1, Side.T, new ZoneId("T_SPAWN"));
        var tactical = new TacticalAi(map, List.of(t), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L),
                Map.of(), Map.of(t.id(), new ZoneId("MID")), Map.of());

        boolean sawMid = false;
        for (int i = 0; i < 200; i++) {
            List<ZoneId> pushZones = tactical.candidatesForTesting(t).stream()
                    .filter(Push.class::isInstance).map(c -> ((Push) c).zone()).toList();
            if (pushZones.contains(new ZoneId("MID"))) sawMid = true;
        }
        assertTrue(sawMid, "a gameplan-bound player with no F6 role must still get the objective injected as a candidate");
    }

    @Test
    void anUnboundPlayerStillGetsBothHardcodedSites() {
        GridMap map = arena01();
        Player t = player(map, 1, Side.T, new ZoneId("T_SPAWN"));
        Rng rng = new Rng(1L);
        var tactical = new TacticalAi(map, List.of(t), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), rng);

        List<TacticalAction> candidates = tactical.candidatesForTesting(t);

        List<ZoneId> pushZones = candidates.stream()
                .filter(Push.class::isInstance).map(c -> ((Push) c).zone()).toList();
        assertEquals(List.of(new ZoneId("A_SITE"), new ZoneId("B_SITE")), pushZones);
    }

    @Test
    void aBoundPlayerStoppedAtTheirNonSiteObjectiveZoneIsEligibleToReposition() {
        GridMap map = arena01();
        var midCells = map.walkableCellsInZone(new ZoneId("MID"));
        Mover mover = new Mover(map, map.cellCenter(midCells.getFirst()), 200);
        Player t = new Player(new PlayerId(1), Side.T, mover, Attributes.AVERAGE);
        Rng rng = new Rng(1L);
        var tactical = new TacticalAi(map, List.of(t), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), rng,
                Map.of(), Map.of(t.id(), new ZoneId("MID")), Map.of());

        List<TacticalAction> candidates = tactical.candidatesForTesting(t);

        assertTrue(candidates.stream().anyMatch(Reposition.class::isInstance),
                "a player stopped at their own non-site gameplan objective must be eligible to reposition");
    }

    @Test
    void anUnboundPlayerStoppedInMidIsNotEligibleToRepositionThere() {
        GridMap map = arena01();
        var midCells = map.walkableCellsInZone(new ZoneId("MID"));
        Mover mover = new Mover(map, map.cellCenter(midCells.getFirst()), 200);
        Player t = new Player(new PlayerId(1), Side.T, mover, Attributes.AVERAGE);
        Rng rng = new Rng(1L);
        var tactical = new TacticalAi(map, List.of(t), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), rng);

        List<TacticalAction> candidates = tactical.candidatesForTesting(t);

        assertFalse(candidates.stream().anyMatch(Reposition.class::isInstance),
                "an unbound player standing in MID (not a site) must not be eligible to reposition there");
    }
}
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew :engine:test --tests "*.ai.GameplanZoneObjectiveTest"`
Expected: some failures — `zeroIndependenceMeansTheBoundPlayerAlwaysFollowsTheCall`
and the other new/changed tests fail because `candidatesForTesting` doesn't yet apply
`RoleRule` filtering, and `candidatesFor()` still contains P3's unconditional
replacement branch instead of the unconditional site-pair generation this task
restores.

- [ ] **Step 3: Implement the merge in `TacticalAi`**

Add this import alongside the existing ones:

```java
import io.github.unofficialret3.cssim.engine.core.Disposition.DispositionAxis;
```

Remove the `gameplanZoneObjectives` field declaration entirely:

```java
    // DELETE this line and its preceding comment:
    // Lookup-only: iteration order is not guaranteed stable, do not rely on it.
    private final Map<PlayerId, ZoneId> gameplanZoneObjectives;
```

(`gameplanUtilityObjectives`'s field declaration stays exactly as-is, unchanged.)

Add this constant near the class's other constants (find where `STICKY_BONUS` or a
similar constant is declared, and add alongside):

```java
    /** Unsourced placeholder, pending Block D6/G3 calibration, matching this file's
     * existing constants' status (roadmap I, P4): the PreferZoneRule bonus a gameplan
     * call gets for a player whose F6 role doesn't already define one for this action. */
    private static final double CALL_PREFER_BONUS = 0.3;
```

Replace the 9-arg constructor's body — find:

```java
        this.roleAssignments = Map.copyOf(Objects.requireNonNull(roleAssignments, "roleAssignments"));
        this.gameplanZoneObjectives = Map.copyOf(Objects.requireNonNull(gameplanZoneObjectives, "gameplanZoneObjectives"));
        this.gameplanUtilityObjectives = Map.copyOf(Objects.requireNonNull(gameplanUtilityObjectives, "gameplanUtilityObjectives"));
```

Replace with:

```java
        Objects.requireNonNull(roleAssignments, "roleAssignments");
        Objects.requireNonNull(gameplanZoneObjectives, "gameplanZoneObjectives");
        this.roleAssignments = Map.copyOf(mergeWithGameplanZoneObjectives(roleAssignments, gameplanZoneObjectives));
        this.gameplanUtilityObjectives = Map.copyOf(Objects.requireNonNull(gameplanUtilityObjectives, "gameplanUtilityObjectives"));
```

Update the constructor's Javadoc `@param gameplanZoneObjectives` line — find:

```java
     * @param gameplanZoneObjectives    a bound player's fixed zone objective (roadmap
     *                                  I, P3); replaces their site-based
     *                                  {@link Push}/{@link Hold} candidates with a
     *                                  single candidate at this zone — need not cover
     *                                  every player
```

Replace with:

```java
     * @param gameplanZoneObjectives    a bound player's fixed zone objective (roadmap
     *                                  I, P3/P4); merged into their effective {@link
     *                                  RoleAssignment} at construction — see {@link
     *                                  #mergeWithGameplanZoneObjectives} — so a call is
     *                                  a Discipline-gated judgment, not a hard rule;
     *                                  need not cover every player
```

Add these two new private static methods anywhere in the class (near the constructor,
or grouped with other private helpers — your choice):

```java
    /**
     * Merges a round's F6 role assignments with its gameplan zone objectives (roadmap
     * I, P4): a bound player's effective {@link RoleAssignment} has its zone rebound
     * to the gameplan objective — retargeting any of that role's own rules that read
     * {@link RoleAssignment#zone()} dynamically (e.g. an {@code Anchor}'s own {@link
     * ForbidElsewhereRule}/{@link PreferZoneRule}) — and is guaranteed to carry {@link
     * InjectZoneCandidateRule}/{@link ForbidElsewhereRule}/{@link PreferZoneRule} for
     * both {@code Push} and {@code Hold}, added only if the role doesn't already
     * define one for that action (deduplicated by rule type and action name, appended
     * in stable order). A player absent from {@code gameplanZoneObjectives} keeps
     * their original assignment (or lack of one) unchanged.
     *
     * @param roleAssignments        this round's F6 role assignments
     * @param gameplanZoneObjectives this round's gameplan zone objectives
     * @return the effective assignments {@code chooseAction} should use
     */
    private static Map<PlayerId, RoleAssignment> mergeWithGameplanZoneObjectives(
            Map<PlayerId, RoleAssignment> roleAssignments, Map<PlayerId, ZoneId> gameplanZoneObjectives) {
        if (gameplanZoneObjectives.isEmpty()) {
            return roleAssignments;
        }
        Map<PlayerId, RoleAssignment> merged = new LinkedHashMap<>(roleAssignments);
        for (Map.Entry<PlayerId, ZoneId> entry : gameplanZoneObjectives.entrySet()) {
            RoleAssignment existing = roleAssignments.get(entry.getKey());
            Role baseRole = existing != null ? existing.role() : new Role("GameplanCall", List.of());
            merged.put(entry.getKey(), new RoleAssignment(withCallMechanicRules(baseRole), Optional.of(entry.getValue())));
        }
        return merged;
    }

    /**
     * Ensures {@code base}'s rule list carries {@link InjectZoneCandidateRule}/{@link
     * ForbidElsewhereRule}/{@link PreferZoneRule} for both {@code Push} and {@code
     * Hold}, deduplicated by rule type and action name — a role that already defines
     * one for an action keeps its own (e.g. its own governing {@link DispositionAxis}
     * or bonus), never getting a second, call-specific instance alongside it.
     *
     * @param base the role to augment
     * @return a role with the same name and every original rule, plus whichever of
     *         the three call-mechanic rules per action were missing
     */
    private static Role withCallMechanicRules(Role base) {
        List<RoleRule> rules = new ArrayList<>(base.rules());
        for (String actionName : List.of("Push", "Hold")) {
            if (rules.stream().noneMatch(rule -> rule instanceof InjectZoneCandidateRule inject
                    && inject.actionName().equals(actionName))) {
                rules.add(new InjectZoneCandidateRule(actionName));
            }
            if (rules.stream().noneMatch(rule -> rule instanceof ForbidElsewhereRule forbid
                    && forbid.actionName().equals(actionName))) {
                rules.add(new ForbidElsewhereRule(actionName, DispositionAxis.INDEPENDENCE, false));
            }
            if (rules.stream().noneMatch(rule -> rule instanceof PreferZoneRule prefer
                    && prefer.actionName().equals(actionName))) {
                rules.add(new PreferZoneRule(actionName, CALL_PREFER_BONUS));
            }
        }
        return new Role(base.name(), rules);
    }
```

Now revert `candidatesFor()`'s zone-choice section back to unconditional site-pair
generation. Find:

```java
        ZoneId objectiveZone = gameplanZoneObjectives.get(player.id());
        if (player.side() == Side.T) {
            if (objectiveZone != null) {
                candidates.add(new Push(objectiveZone));
            } else {
                candidates.add(new Push(siteA));
                candidates.add(new Push(siteB));
            }
        } else {
            if (objectiveZone != null) {
                candidates.add(new Hold(objectiveZone));
            } else {
                candidates.add(new Hold(siteA));
                candidates.add(new Hold(siteB));
            }
        }
```

Replace with:

```java
        if (player.side() == Side.T) {
            candidates.add(new Push(siteA));
            candidates.add(new Push(siteB));
        } else {
            candidates.add(new Hold(siteA));
            candidates.add(new Hold(siteB));
        }
```

Then find the `atDestination` computation just below (still inside `candidatesFor()`):

```java
        // A gameplan-bound player's own objective zone counts as "arrived" too (roadmap
        // I, P3) - otherwise a player parked at a non-site objective like MID could
        // never peek or reposition once there.
        boolean atDestination = myZone != null && (myZone.equals(siteA) || myZone.equals(siteB)
                || (objectiveZone != null && myZone.equals(objectiveZone)));
```

Replace with:

```java
        // A player's own assigned zone counts as "arrived" too (roadmap I, P3/P4) -
        // otherwise a player parked at a non-site zone (a gameplan objective, or an F6
        // role's own non-site assignment) could never peek or reposition once there.
        // Reads the merged assignment (mergeWithGameplanZoneObjectives already folded
        // any gameplan objective's zone in at construction), not a separate field.
        RoleAssignment ownAssignment = roleAssignments.get(player.id());
        ZoneId assignedZone = ownAssignment != null ? ownAssignment.zone().orElse(null) : null;
        boolean atDestination = myZone != null && (myZone.equals(siteA) || myZone.equals(siteB)
                || (assignedZone != null && myZone.equals(assignedZone)));
```

- [ ] **Step 4: Extend `candidatesForTesting` to apply `RoleRule` filtering**

Find the existing method:

```java
    /** Package-private test seam: exercises the same candidate generation {@link
     * #chooseAction} uses, without needing a full round/tick to drive it. */
    List<TacticalAction> candidatesForTesting(Player player) {
        RoundState round = new RoundState(
                new RoundRules(RoundRules.DEFAULT_ROUND_TIME_TICKS, RoundRules.DEFAULT_PLANT_TICKS,
                        RoundRules.DEFAULT_DEFUSE_TICKS, RoundRules.DEFAULT_BOMB_FUSE_TICKS,
                        List.of(siteA, siteB)),
                map, players, players.stream().filter(p -> p.side() == Side.T).findFirst()
                        .map(Player::id).orElse(player.id()));
        return candidatesFor(player, round, player.id(), 0);
    }
```

(Note: this method's exact current body may use `List.of(new ZoneId("A_SITE"), new
ZoneId("B_SITE"))` instead of `List.of(siteA, siteB)` for the bomb sites — a prior
review fix changed it to use the instance fields; use whatever the current file
actually has, the fix below only changes what happens with the returned candidates.)

Replace with:

```java
    /** Package-private test seam: exercises the same candidate generation and {@link
     * RoleRule} filtering {@link #chooseAction} uses, without needing a full
     * round/tick to drive it — reflects what {@link #chooseAction} would actually
     * score, including any gameplan-call Discipline/Disposition-gated filtering
     * (roadmap I, P4). */
    List<TacticalAction> candidatesForTesting(Player player) {
        RoundState round = new RoundState(
                new RoundRules(RoundRules.DEFAULT_ROUND_TIME_TICKS, RoundRules.DEFAULT_PLANT_TICKS,
                        RoundRules.DEFAULT_DEFUSE_TICKS, RoundRules.DEFAULT_BOMB_FUSE_TICKS,
                        List.of(siteA, siteB)),
                map, players, players.stream().filter(p -> p.side() == Side.T).findFirst()
                        .map(Player::id).orElse(player.id()));
        List<TacticalAction> candidates = candidatesFor(player, round, player.id(), 0);
        RoleAssignment assignment = roleAssignments.get(player.id());
        if (assignment != null) {
            TacticalContext ctx = new TacticalContext(player, round, map, simulator, 0);
            for (RoleRule rule : assignment.role().rules()) {
                candidates = rule.filterCandidates(candidates, assignment, ctx, rng);
            }
        }
        return candidates;
    }
```

- [ ] **Step 5: Run the tests to verify they pass**

Run: `./gradlew :engine:test --tests "*.ai.GameplanZoneObjectiveTest"`
Expected: PASS, all 9 tests.

- [ ] **Step 6: Run the full regression suite**

Run: `./gradlew :engine:test`
Expected: PASS — in particular, `RoleIntegrationTest`, `TacticalAiTest`,
`ForbidElsewhereRuleTest`, `PreferZoneRuleTest`, `InjectZoneCandidateRuleTest` (every
existing F6/`RoleRule` test) and `StandardRoundTest` must stay green unmodified — none
of them supply `gameplanZoneObjectives`, so `mergeWithGameplanZoneObjectives` returns
the input map unchanged for all of them (the `gameplanZoneObjectives.isEmpty()` early
return). `UtilityPlannerRequestedZoneTest`/`TacticalAiUtilityObjectiveIsolationTest`
(from P3) must also stay green unmodified — neither touches zone objectives.

- [ ] **Step 7: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/TacticalAi.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/ai/GameplanZoneObjectiveTest.java
git commit -m "$(cat <<'EOF'
Route gameplan zone calls through the existing RoleRule pipeline (Block I P4)

Replaces P3's unconditional Push/Hold replacement with a merge into
the effective RoleAssignment map at construction: a bound player's
zone is rebound (retargeting any of their F6 role's own zone-mechanic
rules automatically, since those read RoleAssignment.zone()
dynamically) and guaranteed to carry InjectZoneCandidateRule/
ForbidElsewhereRule(INDEPENDENCE)/PreferZoneRule for Push/Hold,
deduplicated against whatever the role already defines. A call is now
a Discipline-gated judgment, exactly like every other F6 role rule -
no second "obey the IGL?" roll. candidatesForTesting now applies the
same RoleRule filtering chooseAction does, so it reflects real
decisions instead of only raw, unfiltered candidates.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Task 2: Full regression and decisions log

**Files:**
- Modify: `DECISIONS.md`

**Interfaces:** none — this task is verification and documentation only.

- [ ] **Step 1: Run the complete project test suite**

Run: `./gradlew test`
Expected: PASS across `engine`, `batch`, `viewer` and `tools`.

- [ ] **Step 2: Add a `DECISIONS.md` entry**

Read the last few entries in `DECISIONS.md` (search for `^## ` headings — there are
several from Block I's P0/P1/P2/P3 slices already on this branch, useful as direct
style references) then append one new entry dated `2026-09-18`, titled something like
"Block I P4: gameplan calls route through the existing RoleRule pipeline". Cover, in
narrative prose matching the file's existing register:

- The key grounding fact: `InjectZoneCandidateRule`/`ForbidElsewhereRule`/
  `PreferZoneRule` all read `RoleAssignment.zone()` dynamically, so rebinding a
  player's assignment zone alone retargets every rule that already reads it — no new
  `RoleRule` type was needed.
- Why the merge happens once at `TacticalAi` construction (into the effective
  `roleAssignments` map) rather than as a new branch inside `candidatesFor()` — keeps
  exactly one place (`chooseAction`'s existing `RoleRule` loop) responsible for
  Discipline-gated filtering, instead of two parallel mechanisms with different
  obedience semantics.
- Why `Disposition.INDEPENDENCE` was chosen as the default governing axis for a
  synthesized call rule (a player's own role, when it already defines its own
  zone-mechanic rules with a different axis — e.g. `Anchor`'s `AGGRESSION` — keeps
  that choice; `INDEPENDENCE` only applies to the rules the merge itself adds).
  `CALL_PREFER_BONUS = 0.3` is an unsourced placeholder, pending Block D6/G3
  calibration, matching this file's existing constants' status.
- That P3's exact-candidate-list tests were deliberately replaced (not merely
  extended) with statistical Discipline/Disposition compliance tests, mirroring
  `ForbidElsewhereRuleTest`'s established pattern — the old exact-list assumption is
  incompatible with a probabilistic mechanism by design, not a test regression.
- That `gameplanUtilityObjectives`/`UtilityPlanner`'s requested-zone mechanism from P3
  is untouched — it was already a bounded local-scoring multiplier with no hard
  obedience roll to soften, so IGL-prework §8's "no second obedience roll" requirement
  was already satisfied there.
- Reference the plan file:
  `docs/superpowers/plans/2026-09-18-block-i-p4-discipline-role-rule-integration.md`.

- [ ] **Step 3: Commit**

```bash
git add DECISIONS.md
git commit -m "$(cat <<'EOF'
Record Block I P4's RoleRule integration decisions

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

## Self-Review Notes

- **Spec coverage:** the design spec's §1 (key grounding fact), §2 (the merge
  mechanism), §3 (test consequence) are all covered by Task 1; §4 (testing plan) is
  covered by Task 1's new tests plus Task 2's regression run. §0's exclusions (no
  utility-intent changes, no phase graph, no IGL selection, no calling cost) are
  respected — no task touches `UtilityPlanner`, `engine.tactics`'s phase/selection
  concepts, or anything cost-related.
- **Placeholder scan:** no TBD/TODO; every step has complete code. The Task 1 Step 4
  note about `candidatesForTesting`'s exact current bomb-site list literal is a
  legitimate "verify against the real current file" instruction, not a placeholder —
  P3's own final-review fix wave already changed that one literal, so the plan
  explicitly flags it rather than assuming a stale quote.
- **Type consistency:** `mergeWithGameplanZoneObjectives`'s return type
  (`Map<PlayerId, RoleAssignment>`) matches exactly what the constructor assigns to
  `this.roleAssignments`; `withCallMechanicRules`'s `Role` return type matches what
  `RoleAssignment`'s constructor expects. `candidatesForTesting`'s filtering loop uses
  the exact same `RoleRule`/`TacticalContext`/`rng` types `chooseAction` already uses
  elsewhere in this file.
