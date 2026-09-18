package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Side;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class OwnSurvivorCountTest {

    private static TeammateStatus status(int id, boolean alive) {
        return new TeammateStatus(new PlayerId(id), alive, Optional.empty());
    }

    @Test
    void atLeastComparesCorrectly() {
        var view = new RestrictedRoundView(Side.T, 0, 50, BombStateSummary.NOT_PLANTED,
                List.of(status(1, true), status(2, true), status(3, false)), List.of());
        var predicate = new OwnSurvivorCount(OwnSurvivorCount.Comparison.AT_LEAST, 2);

        assertEquals(TriState.TRUE, predicate.evaluate(view, null));
        assertEquals(TriState.FALSE, new OwnSurvivorCount(OwnSurvivorCount.Comparison.AT_LEAST, 3).evaluate(view, null));
    }

    @Test
    void atMostComparesCorrectly() {
        var view = new RestrictedRoundView(Side.T, 0, 50, BombStateSummary.NOT_PLANTED,
                List.of(status(1, true), status(2, false), status(3, false)), List.of());

        assertEquals(TriState.TRUE, new OwnSurvivorCount(OwnSurvivorCount.Comparison.AT_MOST, 1).evaluate(view, null));
        assertEquals(TriState.FALSE, new OwnSurvivorCount(OwnSurvivorCount.Comparison.AT_MOST, 0).evaluate(view, null));
    }

    @Test
    void rejectsNegativeThreshold() {
        assertThrows(IllegalArgumentException.class,
                () -> new OwnSurvivorCount(OwnSurvivorCount.Comparison.AT_LEAST, -1));
    }
}
