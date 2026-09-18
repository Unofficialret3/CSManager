package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BombStateIsTest {

    @Test
    void matchesExactStateOnly() {
        var view = new RestrictedRoundView(Side.T, 0, 50, BombStateSummary.PLANTED, List.of(), List.of());

        assertEquals(TriState.TRUE, new BombStateIs(BombStateSummary.PLANTED).evaluate(view, null));
        assertEquals(TriState.FALSE, new BombStateIs(BombStateSummary.NOT_PLANTED).evaluate(view, null));
    }
}
