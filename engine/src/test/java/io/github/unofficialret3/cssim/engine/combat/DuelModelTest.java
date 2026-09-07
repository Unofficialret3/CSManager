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

    // --- effectiveAim: the aim/rifling/awping split ---------------------------------

    @Test
    void effectiveAimForPistolIgnoresRiflingAndAwping() {
        Combatant c = combatant(
                new Attributes(80, 0, 0, 0, 0, 0), weapon(WeaponCategory.PISTOL, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 0.0, false);

        assertEquals(0.8, DuelModel.effectiveAim(c), DELTA);
    }

    @Test
    void effectiveAimForRifleAtZeroRiflingIsFloorScaled() {
        Combatant c = combatant(
                new Attributes(100, 0, 0, 0, 0, 0), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 0.0, false);

        assertEquals(0.6, DuelModel.effectiveAim(c), DELTA); // CATEGORY_SKILL_FLOOR
    }

    @Test
    void effectiveAimForRifleAtFullRiflingIsUnscaled() {
        Combatant c = combatant(
                new Attributes(100, 100, 0, 0, 0, 0), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 0.0, false);

        assertEquals(1.0, DuelModel.effectiveAim(c), DELTA);
    }

    @Test
    void effectiveAimForSmgReadsRiflingJustLikeRifle() {
        Combatant c = combatant(
                new Attributes(100, 100, 0, 0, 0, 0), weapon(WeaponCategory.SMG, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 0.0, false);

        assertEquals(1.0, DuelModel.effectiveAim(c), DELTA);
    }

    @Test
    void effectiveAimForSniperReadsAwpingNotRifling() {
        Combatant c = combatant(
                new Attributes(100, 0, 100, 0, 0, 0), weapon(WeaponCategory.SNIPER, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 0.0, false);

        assertEquals(1.0, DuelModel.effectiveAim(c), DELTA); // full awping, zero rifling - rifling unused here
    }

    // --- tReact -------------------------------------------------------------------

    @Test
    void tReactAtFullExpectationAndZeroSkillIsExactlyMinReact() {
        Combatant c = combatant(
                new Attributes(0, 0, 0, 0, 0, 0), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 1.0, false);

        assertEquals(50.0, DuelModel.tReact(c), DELTA);
    }

    @Test
    void tReactAtZeroExpectationAndZeroSkillIsExactlyBaseReact() {
        Combatant c = combatant(
                new Attributes(0, 0, 0, 0, 0, 0), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 0.0, false);

        assertEquals(500.0, DuelModel.tReact(c), DELTA);
    }

    @Test
    void tReactAtMaxSkillAppliesFullSixtyPercentReduction() {
        Combatant expected = combatant(
                new Attributes(0, 0, 0, 100, 100, 0), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 1.0, false);
        Combatant surprised = combatant(
                new Attributes(0, 0, 0, 100, 100, 0), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 0.0, false);

        assertEquals(20.0, DuelModel.tReact(expected), DELTA); // 50 * (1 - 0.6)
        assertEquals(200.0, DuelModel.tReact(surprised), DELTA); // 500 * (1 - 0.6)
    }

    // --- tAim -----------------------------------------------------------------------

    @Test
    void tAimAtZeroExpectationZeroAimStandingCloseRangeIsExactlyBaseFlickTime() {
        Combatant c = combatant(
                new Attributes(0, 0, 0, 0, 100, 0), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 0.0, false);

        assertEquals(200.0, DuelModel.tAim(c), DELTA);
    }

    @Test
    void tAimAtFullExpectationAndSkillAppliesBothMaxReductions() {
        Combatant c = combatant(
                new Attributes(100, 100, 0, 0, 100, 0), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 1.0, false);

        // effectiveAim = 1.0 (full aim, full rifling); 200 * (1-0.7) * (1-0.5) = 30
        assertEquals(30.0, DuelModel.tAim(c), DELTA);
    }

    @Test
    void sniperCategoryAddsScopeInTimeOnTopOfEverythingElse() {
        Combatant rifle = combatant(
                new Attributes(100, 100, 0, 0, 100, 0), weapon(WeaponCategory.RIFLE, 1, 1, 1, 1, 1),
                0, MovementState.STANDING, 1.0, false);
        Combatant sniper = combatant(
                new Attributes(100, 0, 100, 0, 100, 0), weapon(WeaponCategory.SNIPER, 1, 1, 1, 1, 1),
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

    // --- tDamage ----------------------------------------------------------------

    @Test
    void tDamageWithZeroAimUsesOnlyTheHeadshotChanceFloor() {
        WeaponDefinition w = weapon(WeaponCategory.RIFLE, 25, 0.5, 1.0, 2.0, 600);
        Combatant self = combatant(new Attributes(0, 0, 0, 0, 0, 0), w, 0, MovementState.STANDING, 0.0, false);
        Combatant unarmoredOpponent = combatant(
                Attributes.AVERAGE, w, 0, MovementState.STANDING, 0.0, false);

        // headshotChance = 0.05, expectedMultiplier = 0.05*2 + 0.95 = 1.05
        // effectiveDamage = 25 * 1.05 = 26.25, shotsNeeded = ceil(100/26.25) = 4
        // tDamage = (4-1) * (60/600) * 1000 = 3 * 100 = 300
        assertEquals(300.0, DuelModel.tDamage(self, unarmoredOpponent), DELTA);
    }

    @Test
    void tDamageWithFullEffectiveAimHasAHigherHeadshotChanceAndKillsFaster() {
        WeaponDefinition w = weapon(WeaponCategory.RIFLE, 25, 0.5, 1.0, 2.0, 600);
        Combatant self = combatant(new Attributes(100, 100, 0, 0, 0, 0), w, 0, MovementState.STANDING, 0.0, false);
        Combatant unarmoredOpponent = combatant(
                Attributes.AVERAGE, w, 0, MovementState.STANDING, 0.0, false);

        // effectiveAim = 1.0 (full aim, full rifling); headshotChance = 0.4
        // expectedMultiplier = 0.4*2 + 0.6 = 1.4, effectiveDamage = 25*1.4 = 35
        // shotsNeeded = ceil(100/35) = 3, tDamage = (3-1) * 100 = 200
        assertEquals(200.0, DuelModel.tDamage(self, unarmoredOpponent), DELTA);
    }

    @Test
    void armoredOpponentIncreasesTimeToKillViaArmorPenetration() {
        WeaponDefinition w = weapon(WeaponCategory.RIFLE, 25, 0.5, 1.0, 2.0, 600);
        Combatant self = combatant(new Attributes(0, 0, 0, 0, 0, 0), w, 0, MovementState.STANDING, 0.0, false);
        Combatant armoredOpponent = combatant(Attributes.AVERAGE, w, 0, MovementState.STANDING, 0.0, true);

        // effectiveDamage = 25 * 1.05 * 0.5 = 13.125, shotsNeeded = ceil(100/13.125) = 8
        // tDamage = (8-1) * 100 = 700
        assertEquals(700.0, DuelModel.tDamage(self, armoredOpponent), DELTA);
    }

    @Test
    void tDamageAgainstAWoundedOpponentNeedsFewerShots() {
        WeaponDefinition w = weapon(WeaponCategory.RIFLE, 25, 0.5, 1.0, 2.0, 600);
        Combatant self = combatant(new Attributes(0, 0, 0, 0, 0, 0), w, 0, MovementState.STANDING, 0.0, false);
        Combatant woundedOpponent = new Combatant(
                Attributes.AVERAGE, w, 0, MovementState.STANDING, 0.0, false, 20.0);

        // effectiveDamage = 26.25 as in the full-health case, but shotsNeeded = ceil(20/26.25) = 1
        // tDamage = (1-1) * 100 = 0 - a single shot already finishes a target this wounded
        assertEquals(0.0, DuelModel.tDamage(self, woundedOpponent), DELTA);
    }

    // --- partialDamageDealt (C4: how wounded a trade's killer ends up) --------------

    @Test
    void partialDamageDealtIsZeroWhenCutoffIsBeforeTheAttackersFirstShot() {
        WeaponDefinition w = weapon(WeaponCategory.RIFLE, 25, 0.5, 1.0, 2.0, 600);
        Combatant attacker = combatant(new Attributes(0, 0, 0, 0, 0, 0), w, 0, MovementState.STANDING, 0.0, false);
        Combatant defender = combatant(Attributes.AVERAGE, w, 0, MovementState.STANDING, 0.0, false);

        // attacker's firstShotTime = tReact(500) + tAim(200) = 700ms
        assertEquals(0.0, DuelModel.partialDamageDealt(attacker, defender, 100.0), DELTA);
    }

    @Test
    void partialDamageDealtCountsExactlyOneShotJustAfterTheFirstShotTime() {
        WeaponDefinition w = weapon(WeaponCategory.RIFLE, 25, 0.5, 1.0, 2.0, 600);
        Combatant attacker = combatant(new Attributes(0, 0, 0, 0, 0, 0), w, 0, MovementState.STANDING, 0.0, false);
        Combatant defender = combatant(Attributes.AVERAGE, w, 0, MovementState.STANDING, 0.0, false);

        // firstShotTime = 700ms, interval = 100ms; cutoff at 750ms is half an interval
        // past the first shot - exactly 1 shot has landed. damage = 1 * 26.25
        assertEquals(26.25, DuelModel.partialDamageDealt(attacker, defender, 750.0), DELTA);
    }

    @Test
    void partialDamageDealtIsCappedOneShotShortOfTheAttackersOwnKillingBlow() {
        WeaponDefinition w = weapon(WeaponCategory.RIFLE, 25, 0.5, 1.0, 2.0, 600);
        Combatant attacker = combatant(new Attributes(0, 0, 0, 0, 0, 0), w, 0, MovementState.STANDING, 0.0, false);
        Combatant defender = combatant(Attributes.AVERAGE, w, 0, MovementState.STANDING, 0.0, false);

        // attacker's own shotsNeeded against a full-health defender is 4 (see
        // tDamageWithZeroAimUsesOnlyTheHeadshotChanceFloor) - capped at 3 shots even
        // with a huge cutoff, since a 4th shot would have been attacker's own kill.
        assertEquals(3 * 26.25, DuelModel.partialDamageDealt(attacker, defender, 1_000_000.0), DELTA);
    }

    @Test
    void partialDamageDealtCapAdjustsForAnAlreadyWoundedDefender() {
        WeaponDefinition w = weapon(WeaponCategory.RIFLE, 25, 0.5, 1.0, 2.0, 600);
        Combatant attacker = combatant(new Attributes(0, 0, 0, 0, 0, 0), w, 0, MovementState.STANDING, 0.0, false);
        Combatant woundedDefender = new Combatant(
                Attributes.AVERAGE, w, 0, MovementState.STANDING, 0.0, false, 30.0);

        // shotsNeeded(attacker, woundedDefender) = ceil(30/26.25) = 2, capped at 1 shot
        assertEquals(26.25, DuelModel.partialDamageDealt(attacker, woundedDefender, 1_000_000.0), DELTA);
    }

    // --- resolve(): winnerHealthRemaining --------------------------------------------

    @Test
    void winnerHealthRemainingIsFullHealthOnAnOverwhelmingCleanWin() {
        WeaponDefinition w = weapon(WeaponCategory.RIFLE, 25, 0.5, 1.0, 2.0, 600);
        Attributes max = new Attributes(100, 100, 100, 100, 100, 100);
        Attributes min = new Attributes(0, 0, 0, 0, 0, 0);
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
        Attributes goodAim = new Attributes(100, 50, 50, 50, 50, 50);
        Attributes poorAim = new Attributes(0, 50, 50, 50, 50, 50);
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
        Attributes goodRifling = new Attributes(70, 100, 50, 50, 50, 50);
        Attributes poorRifling = new Attributes(70, 0, 50, 50, 50, 50);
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
        Attributes goodAwping = new Attributes(70, 50, 100, 50, 50, 50);
        Attributes poorAwping = new Attributes(70, 50, 0, 50, 50, 50);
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
}
