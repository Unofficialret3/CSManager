package io.github.unofficialret3.cssim.engine.perception;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BeliefStateTest {

    private static final PlayerId ENEMY = new PlayerId(9);
    private static final ZoneId MID = new ZoneId("MID");
    private static final ZoneId A_SITE = new ZoneId("A_SITE");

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

        assertEquals(BeliefState.NO_INFORMATION_EXPECTATION, state.expectationOf(ENEMY, MID, 0));
    }

    @Test
    void expectationIsTheFloorWhenTheBeliefIsForADifferentZone() {
        BeliefState state = new BeliefState();
        state.update(new EnemyBelief(ENEMY, A_SITE, 0, 1.0, InfoSource.SIGHT));

        // Full confidence, but about A_SITE - contact is happening at MID instead, so
        // this specific contact is still a positional surprise ("I knew he was on A").
        assertEquals(BeliefState.NO_INFORMATION_EXPECTATION, state.expectationOf(ENEMY, MID, 0));
    }

    @Test
    void expectationIsTheFloorOnceTheBeliefIsStale() {
        BeliefState state = new BeliefState();
        state.update(new EnemyBelief(ENEMY, MID, 0, 1.0, InfoSource.SIGHT));

        int justStale = BeliefState.STALE_AFTER_TICKS + 1;
        assertEquals(BeliefState.NO_INFORMATION_EXPECTATION, state.expectationOf(ENEMY, MID, justStale));
    }

    @Test
    void expectationScalesWithConfidenceWhileFreshAndZoneMatched() {
        BeliefState state = new BeliefState();
        state.update(new EnemyBelief(ENEMY, MID, 5, 1.0, InfoSource.SIGHT));

        int stillFresh = 5 + BeliefState.STALE_AFTER_TICKS;
        double expectation = state.expectationOf(ENEMY, MID, stillFresh);

        assertEquals(1.0, expectation, 1e-9, "full confidence should mean full expectation");
    }

    @Test
    void lowerConfidenceProducesLowerExpectationThanFullConfidence() {
        BeliefState sound = new BeliefState();
        sound.update(new EnemyBelief(ENEMY, MID, 0, 0.5, InfoSource.SOUND));
        BeliefState sight = new BeliefState();
        sight.update(new EnemyBelief(ENEMY, MID, 0, 1.0, InfoSource.SIGHT));

        double soundExpectation = sound.expectationOf(ENEMY, MID, 0);
        double sightExpectation = sight.expectationOf(ENEMY, MID, 0);

        assertTrue(soundExpectation < sightExpectation);
        assertTrue(soundExpectation > BeliefState.NO_INFORMATION_EXPECTATION,
                "even a lower-confidence match should beat having no information at all");
    }

    @Test
    void rejectsNullArguments() {
        BeliefState state = new BeliefState();
        assertThrows(NullPointerException.class, () -> state.update(null));
        assertThrows(NullPointerException.class, () -> state.beliefAbout(null));
        assertThrows(NullPointerException.class, () -> state.expectationOf(null, MID, 0));
        assertThrows(NullPointerException.class, () -> state.expectationOf(ENEMY, null, 0));
    }

    @Test
    void aFreshBeliefIsIndependentPerEnemy() {
        BeliefState state = new BeliefState();
        PlayerId otherEnemy = new PlayerId(11);
        state.update(new EnemyBelief(ENEMY, MID, 0, 1.0, InfoSource.SIGHT));

        assertFalse(state.beliefAbout(otherEnemy).isPresent());
        assertEquals(BeliefState.NO_INFORMATION_EXPECTATION, state.expectationOf(otherEnemy, MID, 0));
    }
}
