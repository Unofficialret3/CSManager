package io.github.unofficialret3.cssim.engine.combat;

import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.engine.core.Rng;
import io.github.unofficialret3.cssim.engine.core.Side;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * C3, "curve-based" variant. Boundary-value cases (expectation/attributes at exactly 0
 * or 1/100) are asserted exactly, since {@code 0^x = 0} and {@code 1^x = 1} make the
 * curve math land on clean numbers there — everywhere else the formulas are
 * intentionally uncalibrated (see {@link DuelModel}'s class doc), so statistical
 * direction (does X win more often when it should) is the meaningful thing to test, not
 * exact magnitudes.
 *
 * {@link Attributes} field order: {@code (aim, rifling, awping, reaction, gameSense,
 * consistency)}.
 */
class DuelModelTest {

    private static final double DELTA = 1e-9;

    private static WeaponDefinition weapon(WeaponCategory category, double baseDamage, double armorPenetration,
                                            double rangeModifier, double headshotMultiplier, double roundsPerMinute) {
        return new WeaponDefinition(
                "test_weapon", "Test Weapon", category, List.of(Side.T, Side.CT), 0,
                baseDamage, armorPenetration, rangeModifier, headshotMultiplier, roundsPerMinute);
    }

    private static Combatant combatant(
            Attributes attributes, WeaponDefinition weapon, double distance, MovementState movementState,
            double expectation, boolean armored) {
        return new Combatant(attributes, weapon, distance, movementState, expectation, armored);
    }

    private static Combatant flashedCombatant(
            Attributes attributes, WeaponDefinition weapon, double distance, MovementState movementState,
            double expectation, boolean armored, double flashPenalty) {
        return new Combatant(attributes, weapon, distance, movementState, expectation, armored,
                Combatant.FULL_HEALTH, flashPenalty, false);
    }

    // --- effectiveAim: the aim/rifling/awping split ---------------------------------

    @Test
    void effectiveAimForPistolIgnoresRiflingAndAwping() {
        Combatant c = combatant(
                new Attributes(80, 0, 0, 0, 0, 0, 50), weapon(WeaponCategory.PISTOL, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 0.0, false);

        assertEquals(0.8, DuelModel.effectiveAim(c), DELTA);
    }

    @Test
    void effectiveAimForRifleAtZeroRiflingIsFloorScaled() {
        Combatant c = combatant(
                new Attributes(100, 0, 0, 0, 0, 0, 50), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 0.0, false);

        assertEquals(0.6, DuelModel.effectiveAim(c), DELTA); // CATEGORY_SKILL_FLOOR
    }

    @Test
    void effectiveAimForRifleAtFullRiflingIsUnscaled() {
        Combatant c = combatant(
                new Attributes(100, 100, 0, 0, 0, 0, 50), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 0.0, false);

        assertEquals(1.0, DuelModel.effectiveAim(c), DELTA);
    }

    @Test
    void effectiveAimForSmgReadsRiflingJustLikeRifle() {
        Combatant c = combatant(
                new Attributes(100, 100, 0, 0, 0, 0, 50), weapon(WeaponCategory.SMG, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 0.0, false);

        assertEquals(1.0, DuelModel.effectiveAim(c), DELTA);
    }

    @Test
    void effectiveAimForSniperReadsAwpingNotRifling() {
        Combatant c = combatant(
                new Attributes(100, 0, 100, 0, 0, 0, 50), weapon(WeaponCategory.SNIPER, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 0.0, false);

        assertEquals(1.0, DuelModel.effectiveAim(c), DELTA); // full awping, zero rifling - rifling unused here
    }

    // --- tReact -------------------------------------------------------------------

    @Test
    void tReactAtFullExpectationAndZeroSkillIsExactlyMinReact() {
        Combatant c = combatant(
                new Attributes(0, 0, 0, 0, 0, 0, 50), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 1.0, false);

        assertEquals(50.0, DuelModel.tReact(c), DELTA);
    }

    @Test
    void tReactAtZeroExpectationAndZeroSkillIsExactlyBaseReact() {
        Combatant c = combatant(
                new Attributes(0, 0, 0, 0, 0, 0, 50), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 0.0, false);

        assertEquals(500.0, DuelModel.tReact(c), DELTA);
    }

    @Test
    void tReactAtMaxSkillAppliesFullSixtyPercentReduction() {
        Combatant expected = combatant(
                new Attributes(0, 0, 0, 100, 100, 0, 50), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 1.0, false);
        Combatant surprised = combatant(
                new Attributes(0, 0, 0, 100, 100, 0, 50), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 0.0, false);

        assertEquals(20.0, DuelModel.tReact(expected), DELTA); // 50 * (1 - 0.6)
        assertEquals(200.0, DuelModel.tReact(surprised), DELTA); // 500 * (1 - 0.6)
    }

    @Test
    void tReactAtZeroFlashPenaltyMatchesTheUnflashedBaseline() {
        Combatant c = flashedCombatant(
                new Attributes(0, 0, 0, 0, 0, 0, 50), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 1.0, false, 0.0);

        assertEquals(50.0, DuelModel.tReact(c), DELTA);
    }

    @Test
    void tReactAtMaxFlashPenaltyDoublesReactionTime() {
        Combatant c = flashedCombatant(
                new Attributes(0, 0, 0, 0, 0, 0, 50), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 1.0, false, 1.0);

        assertEquals(100.0, DuelModel.tReact(c), DELTA); // 50 * (1 + 1.0)
    }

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

    @Test
    void tAimAtZeroExpectationZeroAimStandingCloseRangeIsExactlyBaseFlickTime() {
        Combatant c = combatant(
                new Attributes(0, 0, 0, 0, 100, 0, 50), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 0.0, false);

        assertEquals(200.0, DuelModel.tAim(c), DELTA);
    }

    @Test
    void tAimAtFullExpectationAndSkillAppliesBothMaxReductions() {
        Combatant c = combatant(
                new Attributes(100, 100, 0, 0, 100, 0, 50), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 1.0, false);

        // effectiveAim = 1.0 (full aim, full rifling); 200 * (1-0.7) * (1-0.5) = 30
        assertEquals(30.0, DuelModel.tAim(c), DELTA);
    }

    @Test
    void sniperCategoryAddsScopeInTimeOnTopOfEverythingElse() {
        Combatant rifle = combatant(
                new Attributes(100, 100, 0, 0, 100, 0, 50), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 1.0, false);
        Combatant sniper = combatant(
                new Attributes(100, 0, 100, 0, 100, 0, 50), weapon(WeaponCategory.SNIPER, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 1.0, false);

        assertEquals(30.0, DuelModel.tAim(rifle), DELTA);
        // Real CS scoping is close enough to instant that a real delay would be wrong,
        // not just uncalibrated - +5ms, not the +300ms an earlier draft used.
        assertEquals(35.0, DuelModel.tAim(sniper), DELTA);
    }

    @Test
    void movementPenaltyTreatsJustStoppedTheSameAsStanding() {
        // Counter-strafing: the instant you stop, you're at full accuracy in real CS -
        // JUST_STOPPED is not a worse state than STANDING.
        assertEquals(1.0, DuelModel.movementPenalty(MovementState.STANDING), DELTA);
        assertEquals(1.0, DuelModel.movementPenalty(MovementState.JUST_STOPPED), DELTA);
        assertEquals(1.4, DuelModel.movementPenalty(MovementState.WALKING), DELTA);
        assertEquals(2.0, DuelModel.movementPenalty(MovementState.RUNNING), DELTA);
    }

    // --- missChance ---------------------------------------------------------------

    @Test
    void missChanceAtZeroAimCloseRangeStandingIsExactlyTheBase() {
        Combatant c = combatant(
                Attributes.AVERAGE, weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1), 0, MovementState.STANDING, 0.0, false);

        assertEquals(0.35, DuelModel.missChance(c, 0.0), DELTA);
    }

    @Test
    void missChanceAtFullEffectiveAimIsReducedByTheSkillFactor() {
        Combatant c = combatant(
                Attributes.AVERAGE, weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1), 0, MovementState.STANDING, 0.0, false);

        // skillFactor = 1 - 1.0*0.9 = 0.1; missChance = 0.35 * 0.1 = 0.035
        assertEquals(0.035, DuelModel.missChance(c, 1.0), DELTA);
    }

    @Test
    void missChanceIncreasesWithMovement() {
        WeaponDefinition w = weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1);
        Combatant standing = combatant(Attributes.AVERAGE, w, 0, MovementState.STANDING, 0.0, false);
        Combatant walking = combatant(Attributes.AVERAGE, w, 0, MovementState.WALKING, 0.0, false);
        Combatant running = combatant(Attributes.AVERAGE, w, 0, MovementState.RUNNING, 0.0, false);

        assertEquals(0.35, DuelModel.missChance(standing, 0.0), DELTA);
        assertEquals(0.455, DuelModel.missChance(walking, 0.0), DELTA); // 0.35 * 1.3
        assertEquals(0.63, DuelModel.missChance(running, 0.0), DELTA); // 0.35 * 1.8
    }

    // --- tDamage ----------------------------------------------------------------
    // Miss chance stretches effectiveIntervalMs (time between landed hits), not
    // effectiveDamagePerShot - so shotsNeeded here is identical to what it was before
    // misses existed (26.25/shot, unarmored; 13.125/shot, armored), and only the time
    // between those shots grows. See DuelModel's class doc for why.

    @Test
    void tDamageWithZeroAimUsesOnlyTheHeadshotChanceFloor() {
        WeaponDefinition w = weapon(WeaponCategory.RIFLE, 25, 0.5, 1.0, 2.0, 600);
        Combatant self = combatant(new Attributes(0, 0, 0, 0, 0, 0, 50), w, 0, MovementState.STANDING, 0.0, false);
        Combatant unarmoredOpponent = combatant(
                Attributes.AVERAGE, w, 0, MovementState.STANDING, 0.0, false);

        // headshotChance = 0.05, expectedMultiplier = 0.05*2 + 0.95 = 1.05
        // effectiveDamage = 25 * 1.05 = 26.25, shotsNeeded = ceil(100/26.25) = 4
        // missChance = 0.35 (zero aim, close range, standing) -> hitChance = 0.65
        // effectiveInterval = (60/600*1000) / 0.65 = 100/0.65ms; tDamage = 3 * that
        assertEquals(3 * (100.0 / 0.65), DuelModel.tDamage(self, unarmoredOpponent), DELTA);
    }

    @Test
    void tDamageWithFullEffectiveAimHasAHigherHeadshotChanceAndKillsFaster() {
        WeaponDefinition w = weapon(WeaponCategory.RIFLE, 25, 0.5, 1.0, 2.0, 600);
        Combatant self = combatant(new Attributes(100, 100, 0, 0, 0, 0, 50), w, 0, MovementState.STANDING, 0.0, false);
        Combatant unarmoredOpponent = combatant(
                Attributes.AVERAGE, w, 0, MovementState.STANDING, 0.0, false);

        // effectiveAim = 1.0; headshotChance = 0.4, effectiveDamage = 35, shotsNeeded = 3
        // missChance = 0.35*0.1 = 0.035 (full skill) -> hitChance = 0.965
        // effectiveInterval = 100/0.965ms; tDamage = 2 * that
        assertEquals(2 * (100.0 / 0.965), DuelModel.tDamage(self, unarmoredOpponent), DELTA);
    }

    @Test
    void armoredOpponentIncreasesTimeToKillViaArmorPenetration() {
        WeaponDefinition w = weapon(WeaponCategory.RIFLE, 25, 0.5, 1.0, 2.0, 600);
        Combatant self = combatant(new Attributes(0, 0, 0, 0, 0, 0, 50), w, 0, MovementState.STANDING, 0.0, false);
        Combatant armoredOpponent = combatant(Attributes.AVERAGE, w, 0, MovementState.STANDING, 0.0, true);

        // effectiveDamage = 25 * 1.05 * 0.5 = 13.125, shotsNeeded = ceil(100/13.125) = 8
        // hitChance = 0.65 (same zero-aim shooter as the unarmored case)
        assertEquals(7 * (100.0 / 0.65), DuelModel.tDamage(self, armoredOpponent), DELTA);
    }

    @Test
    void tDamageAgainstAWoundedOpponentNeedsFewerShots() {
        WeaponDefinition w = weapon(WeaponCategory.RIFLE, 25, 0.5, 1.0, 2.0, 600);
        Combatant self = combatant(new Attributes(0, 0, 0, 0, 0, 0, 50), w, 0, MovementState.STANDING, 0.0, false);
        Combatant woundedOpponent = new Combatant(
                Attributes.AVERAGE, w, 0, MovementState.STANDING, 0.0, false, 20.0);

        // effectiveDamage = 26.25 as in the full-health case, shotsNeeded = ceil(20/26.25) = 1
        // tDamage = (1-1) * anything = 0 - a single shot already finishes a target this
        // wounded, same threshold as before misses existed
        assertEquals(0.0, DuelModel.tDamage(self, woundedOpponent), DELTA);
    }

    // --- partialDamageDealt (C4: how wounded a trade's killer ends up) --------------

    @Test
    void partialDamageDealtIsZeroWhenCutoffIsBeforeTheAttackersFirstShot() {
        WeaponDefinition w = weapon(WeaponCategory.RIFLE, 25, 0.5, 1.0, 2.0, 600);
        Combatant attacker = combatant(new Attributes(0, 0, 0, 0, 0, 0, 50), w, 0, MovementState.STANDING, 0.0, false);
        Combatant defender = combatant(Attributes.AVERAGE, w, 0, MovementState.STANDING, 0.0, false);

        // attacker's firstShotTime = tReact(500) + tAim(200) = 700ms
        assertEquals(0.0, DuelModel.partialDamageDealt(attacker, defender, 100.0), DELTA);
    }

    @Test
    void partialDamageDealtCountsExactlyOneShotJustAfterTheFirstShotTime() {
        WeaponDefinition w = weapon(WeaponCategory.RIFLE, 25, 0.5, 1.0, 2.0, 600);
        Combatant attacker = combatant(new Attributes(0, 0, 0, 0, 0, 0, 50), w, 0, MovementState.STANDING, 0.0, false);
        Combatant defender = combatant(Attributes.AVERAGE, w, 0, MovementState.STANDING, 0.0, false);

        // firstShotTime = 700ms, effectiveInterval = 100/0.65 ~= 153.8ms; cutoff at 750ms
        // is only 50ms past the first shot - still within that first interval, so
        // exactly 1 shot has landed. damage = 1 * 26.25 (undiminished landed-hit damage)
        assertEquals(26.25, DuelModel.partialDamageDealt(attacker, defender, 750.0), DELTA);
    }

    @Test
    void partialDamageDealtIsCappedOneShotShortOfTheAttackersOwnKillingBlow() {
        WeaponDefinition w = weapon(WeaponCategory.RIFLE, 25, 0.5, 1.0, 2.0, 600);
        Combatant attacker = combatant(new Attributes(0, 0, 0, 0, 0, 0, 50), w, 0, MovementState.STANDING, 0.0, false);
        Combatant defender = combatant(Attributes.AVERAGE, w, 0, MovementState.STANDING, 0.0, false);

        // attacker's own shotsNeeded against a full-health defender is 4 (miss chance
        // doesn't change shot counts) - capped at 3 shots even with a huge cutoff,
        // since a 4th shot would have been attacker's own kill.
        assertEquals(3 * 26.25, DuelModel.partialDamageDealt(attacker, defender, 1_000_000.0), DELTA);
    }

    @Test
    void partialDamageDealtCapAdjustsForAnAlreadyWoundedDefender() {
        WeaponDefinition w = weapon(WeaponCategory.RIFLE, 25, 0.5, 1.0, 2.0, 600);
        Combatant attacker = combatant(new Attributes(0, 0, 0, 0, 0, 0, 50), w, 0, MovementState.STANDING, 0.0, false);
        Combatant woundedDefender = new Combatant(
                Attributes.AVERAGE, w, 0, MovementState.STANDING, 0.0, false, 30.0);

        // shotsNeeded(attacker, woundedDefender) = ceil(30/26.25) = 2, capped at 1 shot
        assertEquals(26.25, DuelModel.partialDamageDealt(attacker, woundedDefender, 1_000_000.0), DELTA);
    }

    // --- resolve(): winnerHealthRemaining --------------------------------------------

    @Test
    void winnerHealthRemainingIsFullHealthOnAnOverwhelmingCleanWin() {
        WeaponDefinition w = weapon(WeaponCategory.RIFLE, 25, 0.5, 1.0, 2.0, 600);
        Attributes max = new Attributes(100, 100, 100, 100, 100, 100, 50);
        Attributes min = new Attributes(0, 0, 0, 0, 0, 0, 50);
        Combatant fast = combatant(max, w, 0, MovementState.STANDING, 1.0, false);
        Combatant slow = combatant(min, w, 0, MovementState.STANDING, 0.0, false);

        // fast's worst-case total is far below slow's fixed firstShotTime (700ms,
        // unaffected by noise), across many seeds - slow never lands a single shot.
        for (long seed = 1; seed <= 20; seed++) {
            DuelResult result = DuelModel.resolve(fast, slow, new Rng(seed));
            assertTrue(result.aWon(), "expected the overwhelmingly stronger combatant to win, seed " + seed);
            assertEquals(Combatant.FULL_HEALTH, result.winnerHealthRemaining(), DELTA);
        }
    }

    @Test
    void winnerHealthRemainingIsSometimesReducedInAnEvenFight() {
        WeaponDefinition w = weapon(WeaponCategory.RIFLE, 30, 0.7, 0.97, 4.0, 600);
        Combatant a = combatant(Attributes.AVERAGE, w, 300, MovementState.STANDING, 0.5, false);
        Combatant b = combatant(Attributes.AVERAGE, w, 300, MovementState.STANDING, 0.5, false);

        boolean sawReducedHealth = false;
        Rng rng = new Rng(123L);
        for (int i = 0; i < 200; i++) {
            DuelResult result = DuelModel.resolve(a, b, rng);
            if (result.winnerHealthRemaining() < Combatant.FULL_HEALTH) {
                sawReducedHealth = true;
                assertTrue(result.winnerHealthRemaining() > 0, "winner must survive");
            }
        }
        assertTrue(sawReducedHealth, "expected at least one close fight to leave the winner wounded over 200 trials");
    }

    // --- sigma ------------------------------------------------------------------

    @Test
    void sigmaAtMaxConsistencyIsExactlyTheBaseFloor() {
        assertEquals(20.0, DuelModel.sigma(100), DELTA);
    }

    @Test
    void sigmaAtZeroConsistencyIsBaseFloorPlusFullScale() {
        assertEquals(220.0, DuelModel.sigma(0), DELTA);
    }

    // --- resolve() -----------------------------------------------------------------

    @Test
    void resolveIsDeterministicForTheSameSeedAndInputs() {
        WeaponDefinition w = weapon(WeaponCategory.RIFLE, 30, 0.7, 0.97, 4.0, 600);
        Combatant a = combatant(Attributes.AVERAGE, w, 300, MovementState.STANDING, 0.5, false);
        Combatant b = combatant(Attributes.AVERAGE, w, 300, MovementState.STANDING, 0.5, false);

        DuelResult first = DuelModel.resolve(a, b, new Rng(42L));
        DuelResult second = DuelModel.resolve(a, b, new Rng(42L));

        assertEquals(first, second);
    }

    @Test
    void higherExpectationWinsMoreOftenAllElseEqual() {
        WeaponDefinition w = weapon(WeaponCategory.RIFLE, 30, 0.7, 0.97, 4.0, 600);
        Combatant expecting = combatant(Attributes.AVERAGE, w, 300, MovementState.STANDING, 1.0, false);
        Combatant surprised = combatant(Attributes.AVERAGE, w, 300, MovementState.STANDING, 0.0, false);

        int expectingWins = 0;
        Rng rng = new Rng(1L);
        int trials = 2000;
        for (int i = 0; i < trials; i++) {
            if (DuelModel.resolve(expecting, surprised, rng).aWon()) {
                expectingWins++;
            }
        }

        assertTrue(expectingWins > trials * 0.9, "expected a strong peeker/expectation advantage, got " + expectingWins);
    }

    @Test
    void higherAimWinsMoreOftenAllElseEqualOnRifles() {
        WeaponDefinition w = weapon(WeaponCategory.RIFLE, 30, 0.7, 0.97, 4.0, 600);
        Attributes goodAim = new Attributes(100, 50, 50, 50, 50, 50, 50);
        Attributes poorAim = new Attributes(0, 50, 50, 50, 50, 50, 50);
        Combatant skilled = combatant(goodAim, w, 300, MovementState.STANDING, 0.5, false);
        Combatant unskilled = combatant(poorAim, w, 300, MovementState.STANDING, 0.5, false);

        int skilledWins = 0;
        Rng rng = new Rng(7L);
        int trials = 2000;
        for (int i = 0; i < trials; i++) {
            if (DuelModel.resolve(skilled, unskilled, rng).aWon()) {
                skilledWins++;
            }
        }

        assertTrue(skilledWins > trials * 0.6, "expected aim to matter, got " + skilledWins + "/" + trials);
    }

    @Test
    void higherRiflingWinsMoreOftenOnRiflesEvenWithEqualAim() {
        WeaponDefinition w = weapon(WeaponCategory.RIFLE, 30, 0.7, 0.97, 4.0, 600);
        Attributes goodRifling = new Attributes(70, 100, 50, 50, 50, 50, 50);
        Attributes poorRifling = new Attributes(70, 0, 50, 50, 50, 50, 50);
        Combatant skilled = combatant(goodRifling, w, 300, MovementState.STANDING, 0.5, false);
        Combatant unskilled = combatant(poorRifling, w, 300, MovementState.STANDING, 0.5, false);

        int skilledWins = 0;
        Rng rng = new Rng(11L);
        int trials = 2000;
        for (int i = 0; i < trials; i++) {
            if (DuelModel.resolve(skilled, unskilled, rng).aWon()) {
                skilledWins++;
            }
        }

        assertTrue(skilledWins > trials * 0.55, "expected rifling to matter, got " + skilledWins + "/" + trials);
    }

    @Test
    void higherAwpingWinsMoreOftenOnSnipersEvenWithEqualAim() {
        WeaponDefinition w = weapon(WeaponCategory.SNIPER, 115, 0.975, 0.99, 1.0, 41);
        Attributes goodAwping = new Attributes(70, 50, 100, 50, 50, 50, 50);
        Attributes poorAwping = new Attributes(70, 50, 0, 50, 50, 50, 50);
        Combatant skilled = combatant(goodAwping, w, 300, MovementState.STANDING, 0.5, false);
        Combatant unskilled = combatant(poorAwping, w, 300, MovementState.STANDING, 0.5, false);

        int skilledWins = 0;
        Rng rng = new Rng(13L);
        int trials = 2000;
        for (int i = 0; i < trials; i++) {
            if (DuelModel.resolve(skilled, unskilled, rng).aWon()) {
                skilledWins++;
            }
        }

        assertTrue(skilledWins > trials * 0.55, "expected awping to matter, got " + skilledWins + "/" + trials);
    }

    @Test
    void identicalCombatantsWinRoughlyHalfTheTimeOverManyTrials() {
        WeaponDefinition w = weapon(WeaponCategory.RIFLE, 30, 0.7, 0.97, 4.0, 600);
        Combatant a = combatant(Attributes.AVERAGE, w, 300, MovementState.STANDING, 0.5, false);
        Combatant b = combatant(Attributes.AVERAGE, w, 300, MovementState.STANDING, 0.5, false);

        int aWins = 0;
        Rng rng = new Rng(99L);
        int trials = 4000;
        for (int i = 0; i < trials; i++) {
            if (DuelModel.resolve(a, b, rng).aWon()) {
                aWins++;
            }
        }

        double winRate = aWins / (double) trials;
        assertTrue(winRate > 0.45 && winRate < 0.55, "expected roughly 50/50, got " + winRate);
    }
    @Test
    void unilateralContactCannotReturnDamageAndConsumesTheSameTwoDraws() {
        var gun = weapon(WeaponCategory.RIFLE, 30, 1, .97, 4, 600);
        var a = new Combatant(Attributes.AVERAGE, gun, 300, MovementState.STANDING, .5, false, 23);
        var b = new Combatant(Attributes.AVERAGE, gun, 300, MovementState.STANDING, .5, false, 100);
        for (long seed = 0; seed < 100; seed++) {
            var leftRng = new Rng(seed);
            var rightRng = new Rng(seed);
            var bothRng = new Rng(seed);
            var left = DuelModel.resolve(a, b, leftRng, true, false);
            var right = DuelModel.resolve(a, b, rightRng, false, true);
            DuelModel.resolve(a, b, bothRng);
            assertTrue(left.aWon());
            assertTrue(!right.aWon());
            assertEquals(23, left.winnerHealthRemaining());
            assertEquals(100, right.winnerHealthRemaining());
            double next = leftRng.nextDouble();
            assertEquals(next, rightRng.nextDouble());
            assertEquals(next, bothRng.nextDouble());
            // A separate expected sequence proves exactly two Gaussian draws were used.
            var expected = new Rng(seed);
            expected.nextGaussian(); expected.nextGaussian();
            assertEquals(expected.nextDouble(), next);
        }
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> DuelModel.resolve(a, b, new Rng(1), false, false));
    }

    @Test
    void everyResolvedDuelHasAStrictlyLivingWinnerEvenWhenWounded() {
        var gun = weapon(WeaponCategory.RIFLE, 30, 1, .97, 4, 600);
        for (double health : new double[]{.01, 1, 37.5, 100}) {
            for (long seed = 0; seed < 1000; seed++) {
                var a = new Combatant(Attributes.AVERAGE, gun, 700, MovementState.STANDING, .1, false, health);
                var b = new Combatant(Attributes.AVERAGE, gun, 700, MovementState.STANDING, .9, false, 100);
                var result = DuelModel.resolve(a, b, new Rng(seed));
                assertTrue(result.winnerHealthRemaining() > 0);
                assertTrue(result.winnerHealthRemaining() <= (result.aWon() ? health : 100));
            }
        }
    }

    @Test
    void aKillerWhoCannotSeeTheTraderCannotWinOrWoundThem() {
        var gun = weapon(WeaponCategory.RIFLE, 30, 1, .97, 4, 600);
        var killer = new Combatant(Attributes.AVERAGE, gun, 300, MovementState.STANDING, 1, false, 50);
        var trader = new Combatant(Attributes.AVERAGE, gun, 300, MovementState.STANDING, .1, false, 20);
        var result = Trade.resolveEngagement(killer, trader, false, new Rng(42));
        assertTrue(result.aWon(), "trader is combatant a");
        assertEquals(20, result.winnerHealthRemaining());
    }

}
