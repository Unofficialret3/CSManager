package io.github.unofficialret3.cssim.engine.perception;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BeliefStateTest {

    private static final PlayerId ENEMY = new PlayerId(9);
    private static final PlayerId ENEMY_2 = new PlayerId(10);
    private static final ZoneId MID = new ZoneId("MID");
    private static final ZoneId A_SITE = new ZoneId("A_SITE");
    private static final double AVERAGE_GAME_SENSE = 50;

    /** Public death overrides all sources, including delayed observations with later timestamps. */
    @Test void confirmedDeathCannotBeResurrectedByAReport() {
        var state = new BeliefState();
        state.update(new EnemyBelief(ENEMY, A_SITE, 0, 1, InfoSource.SIGHT));
        state.update(new EnemyBelief(ENEMY_2, MID, 0, 1, InfoSource.SIGHT));
        state.recordConfirmedDeath(ENEMY);
        state.recordConfirmedDeath(ENEMY);
        for (InfoSource source : InfoSource.values()) {
            state.update(new EnemyBelief(ENEMY, A_SITE, 100, 1, source));
            assertTrue(state.beliefAbout(ENEMY).isEmpty());
        }
        assertEquals(0, state.expectationOf(ENEMY, A_SITE, 100, 0));
        assertEquals(0, state.stillUnaccounted(List.of(ENEMY), 100, 0));
        assertTrue(state.beliefAbout(ENEMY_2).isPresent());
        var freshRound = new BeliefState();
        freshRound.update(new EnemyBelief(ENEMY, MID, 0, 1, InfoSource.SIGHT));
        assertTrue(freshRound.beliefAbout(ENEMY).isPresent());
        assertThrows(NullPointerException.class, () -> state.recordConfirmedDeath(null));
    }

    @Test
    void hasNoBeliefAboutAnEnemyUntilOneIsRecorded() {
        BeliefState state = new BeliefState();

        assertTrue(state.beliefAbout(ENEMY).isEmpty());
    }

    @Test
    void updateReplacesTheOldBeliefOutright() {
        BeliefState state = new BeliefState();
        state.update(new EnemyBelief(ENEMY, MID, 10, 0.5, InfoSource.SOUND));
        state.update(new EnemyBelief(ENEMY, A_SITE, 20, 1.0, InfoSource.SIGHT));

        EnemyBelief current = state.beliefAbout(ENEMY).orElseThrow();
        assertEquals(A_SITE, current.lastKnownZone());
        assertEquals(20, current.lastUpdatedTick());
        assertEquals(InfoSource.SIGHT, current.source());
    }

    @Test
    void expectationIsTheFloorWithNoBeliefAtAll() {
        BeliefState state = new BeliefState();

        assertEquals(BeliefState.NO_INFORMATION_EXPECTATION, state.expectationOf(ENEMY, MID, 0, AVERAGE_GAME_SENSE));
    }

    @Test
    void expectationIsTheFloorWhenTheBeliefIsForADifferentZone() {
        BeliefState state = new BeliefState();
        state.update(new EnemyBelief(ENEMY, A_SITE, 0, 1.0, InfoSource.SIGHT));

        // Full confidence, but about A_SITE - contact is happening at MID instead, so
        // this specific contact is still a positional surprise ("I knew he was on A").
        assertEquals(BeliefState.NO_INFORMATION_EXPECTATION, state.expectationOf(ENEMY, MID, 0, AVERAGE_GAME_SENSE));
    }

    @Test
    void expectationApproachesTheFloorAsABeliefGrowsOldEnough() {
        BeliefState state = new BeliefState();
        state.update(new EnemyBelief(ENEMY, MID, 0, 1.0, InfoSource.SIGHT));

        // No hard cutoff anymore (E4): far enough out, decay has done effectively all
        // the work a STALE_AFTER_TICKS cliff used to do in one step.
        int wayPastStale = (int) (50 * BeliefState.MAX_HALF_LIFE_TICKS);
        double expectation = state.expectationOf(ENEMY, MID, wayPastStale, AVERAGE_GAME_SENSE);

        assertEquals(BeliefState.NO_INFORMATION_EXPECTATION, expectation, 1e-6);
    }

    @Test
    void expectationScalesWithConfidenceWhileFresh() {
        BeliefState state = new BeliefState();
        state.update(new EnemyBelief(ENEMY, MID, 5, 1.0, InfoSource.SIGHT));

        double expectation = state.expectationOf(ENEMY, MID, 5, AVERAGE_GAME_SENSE);

        assertEquals(1.0, expectation, 1e-9, "full confidence, zero elapsed time, should mean full expectation");
    }

    @Test
    void lowerConfidenceProducesLowerExpectationThanFullConfidence() {
        BeliefState sound = new BeliefState();
        sound.update(new EnemyBelief(ENEMY, MID, 0, 0.5, InfoSource.SOUND));
        BeliefState sight = new BeliefState();
        sight.update(new EnemyBelief(ENEMY, MID, 0, 1.0, InfoSource.SIGHT));

        double soundExpectation = sound.expectationOf(ENEMY, MID, 0, AVERAGE_GAME_SENSE);
        double sightExpectation = sight.expectationOf(ENEMY, MID, 0, AVERAGE_GAME_SENSE);

        assertTrue(soundExpectation < sightExpectation);
        assertTrue(soundExpectation > BeliefState.NO_INFORMATION_EXPECTATION,
                "even a lower-confidence match should beat having no information at all");
    }

    @Test
    void rejectsNullArguments() {
        BeliefState state = new BeliefState();
        assertThrows(NullPointerException.class, () -> state.update(null));
        assertThrows(NullPointerException.class, () -> state.beliefAbout(null));
        assertThrows(NullPointerException.class, () -> state.expectationOf(null, MID, 0, AVERAGE_GAME_SENSE));
        assertThrows(NullPointerException.class, () -> state.expectationOf(ENEMY, null, 0, AVERAGE_GAME_SENSE));
        assertThrows(NullPointerException.class, () -> state.stillUnaccounted(null, 0, AVERAGE_GAME_SENSE));
    }

    @Test
    void aFreshBeliefIsIndependentPerEnemy() {
        BeliefState state = new BeliefState();
        PlayerId otherEnemy = new PlayerId(11);
        state.update(new EnemyBelief(ENEMY, MID, 0, 1.0, InfoSource.SIGHT));

        assertTrue(state.beliefAbout(otherEnemy).isEmpty());
        assertEquals(BeliefState.NO_INFORMATION_EXPECTATION, state.expectationOf(otherEnemy, MID, 0, AVERAGE_GAME_SENSE));
    }

    // --- decayedConfidence: roadmap E4 -------------------------------------------------

    @Test
    void decayedConfidenceIsUnchangedBeforeAnyTimeHasElapsed() {
        EnemyBelief belief = new EnemyBelief(ENEMY, MID, 10, 0.8, InfoSource.SIGHT);

        assertEquals(0.8, BeliefState.decayedConfidence(belief, 10, AVERAGE_GAME_SENSE));
        assertEquals(0.8, BeliefState.decayedConfidence(belief, 5, AVERAGE_GAME_SENSE), "a query before the belief's own tick shouldn't decay it");
    }

    @Test
    void decayedConfidenceHalvesAfterOneHalfLife() {
        EnemyBelief belief = new EnemyBelief(ENEMY, MID, 0, 1.0, InfoSource.SIGHT);

        double afterOneHalfLifeAtMaxGameSense = BeliefState.decayedConfidence(belief, (int) BeliefState.MIN_HALF_LIFE_TICKS, 100);

        assertEquals(0.5, afterOneHalfLifeAtMaxGameSense, 1e-6);
    }

    @Test
    void higherGameSenseDecaysFaster() {
        EnemyBelief belief = new EnemyBelief(ENEMY, MID, 0, 1.0, InfoSource.SIGHT);
        int elapsed = 60;

        double sharpPlayer = BeliefState.decayedConfidence(belief, elapsed, 100);
        double dullPlayer = BeliefState.decayedConfidence(belief, elapsed, 0);

        assertTrue(sharpPlayer < dullPlayer,
                "high GameSense should recognize stale information as stale faster, not hold onto it longer");
    }

    @Test
    void decayedConfidenceRejectsNullBelief() {
        assertThrows(NullPointerException.class, () -> BeliefState.decayedConfidence(null, 0, AVERAGE_GAME_SENSE));
    }

    // --- stillUnaccounted: roadmap E4 inference groundwork -----------------------------

    @Test
    void stillUnaccountedIsTheFullRosterWithNoBeliefsAtAll() {
        BeliefState state = new BeliefState();

        double unaccounted = state.stillUnaccounted(List.of(ENEMY, ENEMY_2), 0, AVERAGE_GAME_SENSE);

        assertEquals(2.0, unaccounted, 1e-9);
    }

    @Test
    void aFreshFullConfidenceBeliefRemovesNearlyOneFromThePool() {
        BeliefState state = new BeliefState();
        state.update(new EnemyBelief(ENEMY, A_SITE, 0, 1.0, InfoSource.SIGHT));

        double unaccounted = state.stillUnaccounted(List.of(ENEMY, ENEMY_2), 0, AVERAGE_GAME_SENSE);

        assertEquals(1.0, unaccounted, 1e-9, "one of two enemies is fully accounted for, one isn't tracked at all");
    }

    @Test
    void aWeakOrStaleBeliefOnlyPartiallyAccountsForAnEnemy() {
        BeliefState confident = new BeliefState();
        confident.update(new EnemyBelief(ENEMY, A_SITE, 0, 1.0, InfoSource.SIGHT));
        BeliefState shaky = new BeliefState();
        shaky.update(new EnemyBelief(ENEMY, A_SITE, 0, 0.3, InfoSource.SOUND));

        double confidentUnaccounted = confident.stillUnaccounted(List.of(ENEMY), 0, AVERAGE_GAME_SENSE);
        double shakyUnaccounted = shaky.stillUnaccounted(List.of(ENEMY), 0, AVERAGE_GAME_SENSE);

        assertTrue(shakyUnaccounted > confidentUnaccounted,
                "a low-confidence read should leave more of that enemy 'still unaccounted for' than a certain one");
    }

    @Test
    void stillUnaccountedNeverGoesNegative() {
        BeliefState state = new BeliefState();
        state.update(new EnemyBelief(ENEMY, A_SITE, 0, 1.0, InfoSource.SIGHT));

        double unaccounted = state.stillUnaccounted(List.of(ENEMY), 0, AVERAGE_GAME_SENSE);

        assertTrue(unaccounted >= 0);
    }

    @Test
    void allBeliefsReturnsEveryTrackedLiveBeliefInInsertionOrderExcludingConfirmedDeaths() {
        BeliefState beliefs = new BeliefState();
        EnemyBelief first = new EnemyBelief(new PlayerId(6), new ZoneId("A_SITE"), 10, 0.8, InfoSource.SIGHT);
        EnemyBelief second = new EnemyBelief(new PlayerId(7), new ZoneId("MID"), 12, 0.5, InfoSource.SOUND);
        beliefs.update(first);
        beliefs.update(second);
        beliefs.update(new EnemyBelief(new PlayerId(8), new ZoneId("B_SITE"), 5, 0.9, InfoSource.SIGHT));
        beliefs.recordConfirmedDeath(new PlayerId(8));

        List<EnemyBelief> all = beliefs.allBeliefs();

        assertEquals(List.of(first, second), all);
    }

    @Test
    void allBeliefsIsDefensivelyCopied() {
        BeliefState beliefs = new BeliefState();
        beliefs.update(new EnemyBelief(new PlayerId(6), new ZoneId("A_SITE"), 10, 0.8, InfoSource.SIGHT));

        List<EnemyBelief> snapshot = beliefs.allBeliefs();
        beliefs.update(new EnemyBelief(new PlayerId(7), new ZoneId("MID"), 11, 0.5, InfoSource.SOUND));

        assertEquals(1, snapshot.size());
    }
}
