package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import io.github.unofficialret3.cssim.engine.perception.InfoSource;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EnemyConfidenceInZoneAtLeastTest {

    @Test
    void trueWhenFreshConfidenceMeetsThreshold() {
        var belief = new EnemyBelief(new PlayerId(6), new ZoneId("A_SITE"), 10, 0.9, InfoSource.SIGHT);
        var view = new RestrictedRoundView(Side.T, 10, 100, BombStateSummary.NOT_PLANTED, List.of(), List.of(belief));

        assertEquals(TriState.TRUE, new EnemyConfidenceInZoneAtLeast(new ZoneId("A_SITE"), 0.5).evaluate(view, null));
    }

    @Test
    void unknownNeverFalseWhenConfidenceIsBelowThreshold() {
        var belief = new EnemyBelief(new PlayerId(6), new ZoneId("A_SITE"), 10, 0.2, InfoSource.SIGHT);
        var view = new RestrictedRoundView(Side.T, 10, 100, BombStateSummary.NOT_PLANTED, List.of(), List.of(belief));

        assertEquals(TriState.UNKNOWN, new EnemyConfidenceInZoneAtLeast(new ZoneId("A_SITE"), 0.5).evaluate(view, null));
    }

    @Test
    void unknownNeverFalseWhenNoBeliefExistsForTheZone() {
        var view = new RestrictedRoundView(Side.T, 10, 100, BombStateSummary.NOT_PLANTED, List.of(), List.of());

        assertEquals(TriState.UNKNOWN, new EnemyConfidenceInZoneAtLeast(new ZoneId("A_SITE"), 0.1).evaluate(view, null));
    }

    @Test
    void rejectsOutOfRangeThreshold() {
        assertThrows(IllegalArgumentException.class, () -> new EnemyConfidenceInZoneAtLeast(new ZoneId("A_SITE"), 1.5));
        assertThrows(IllegalArgumentException.class, () -> new EnemyConfidenceInZoneAtLeast(new ZoneId("A_SITE"), -0.1));
    }
}
