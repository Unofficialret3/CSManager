package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import io.github.unofficialret3.cssim.engine.perception.InfoSource;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EstimatedResistanceAtMostTest {

    private static final ZoneId B_SITE = new ZoneId("B_SITE");
    private static final ZoneId A_SITE = new ZoneId("A_SITE");

    @Test
    void lowOnlyWithPositiveEvidenceElsewhereAndWeakOwnConfidence() {
        var strongOnA = new EnemyBelief(new PlayerId(6), A_SITE, 10, 0.9, InfoSource.SIGHT);
        var view = new RestrictedRoundView(Side.T, 10, 100, BombStateSummary.NOT_PLANTED, List.of(), List.of(strongOnA));

        var predicate = new EstimatedResistanceAtMost(B_SITE, List.of(A_SITE), ResistanceLevel.LOW);

        assertEquals(TriState.TRUE, predicate.evaluate(view, null));
    }

    @Test
    void neverLowFromSilenceAlone() {
        var view = new RestrictedRoundView(Side.T, 10, 100, BombStateSummary.NOT_PLANTED, List.of(), List.of());

        var predicate = new EstimatedResistanceAtMost(B_SITE, List.of(A_SITE), ResistanceLevel.LOW);

        assertEquals(TriState.FALSE, predicate.evaluate(view, null));
    }

    @Test
    void highWhenOwnConfidenceIsStrong() {
        var strongOnB = new EnemyBelief(new PlayerId(6), B_SITE, 10, 0.9, InfoSource.SIGHT);
        var view = new RestrictedRoundView(Side.T, 10, 100, BombStateSummary.NOT_PLANTED, List.of(), List.of(strongOnB));

        assertEquals(TriState.FALSE, new EstimatedResistanceAtMost(B_SITE, List.of(A_SITE), ResistanceLevel.LOW).evaluate(view, null));
        assertEquals(TriState.FALSE, new EstimatedResistanceAtMost(B_SITE, List.of(A_SITE), ResistanceLevel.MEDIUM).evaluate(view, null));
        assertEquals(TriState.TRUE, new EstimatedResistanceAtMost(B_SITE, List.of(A_SITE), ResistanceLevel.HIGH).evaluate(view, null));
    }

    @Test
    void rejectsEmptyAlternativeZones() {
        assertThrows(IllegalArgumentException.class,
                () -> new EstimatedResistanceAtMost(B_SITE, List.of(), ResistanceLevel.LOW));
    }
}
