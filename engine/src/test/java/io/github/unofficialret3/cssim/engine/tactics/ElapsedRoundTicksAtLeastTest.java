package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ElapsedRoundTicksAtLeastTest {

    private static RestrictedRoundView viewAt(int tick) {
        return new RestrictedRoundView(Side.T, tick, 50, BombStateSummary.NOT_PLANTED, List.of(), List.of());
    }

    @Test
    void trueOnceThresholdReached() {
        var predicate = new ElapsedRoundTicksAtLeast(100);

        assertEquals(TriState.FALSE, predicate.evaluate(viewAt(99), null));
        assertEquals(TriState.TRUE, predicate.evaluate(viewAt(100), null));
        assertEquals(TriState.TRUE, predicate.evaluate(viewAt(101), null));
    }

    @Test
    void rejectsNegativeTicks() {
        assertThrows(IllegalArgumentException.class, () -> new ElapsedRoundTicksAtLeast(-1));
    }
}
