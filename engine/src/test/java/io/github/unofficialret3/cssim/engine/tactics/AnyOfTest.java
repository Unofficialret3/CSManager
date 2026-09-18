package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AnyOfTest {

    private static RestrictedRoundView viewAt(int tick) {
        return new RestrictedRoundView(Side.T, tick, 50, BombStateSummary.NOT_PLANTED, List.of(), List.of());
    }

    @Test
    void trueWhenAtLeastOneChildIsTrue() {
        var anyOf = new AnyOf(List.of(new ElapsedRoundTicksAtLeast(100), new ElapsedRoundTicksAtLeast(5)));

        assertEquals(TriState.TRUE, anyOf.evaluate(viewAt(10), null));
    }

    @Test
    void falseOnlyWhenEveryChildIsFalse() {
        var anyOf = new AnyOf(List.of(new ElapsedRoundTicksAtLeast(100), new ElapsedRoundTicksAtLeast(50)));

        assertEquals(TriState.FALSE, anyOf.evaluate(viewAt(10), null));
    }

    @Test
    void trueWhenAnyOfThreeChildrenIsTrueRegardlessOfPosition() {
        var anyOf = new AnyOf(List.of(
                new ElapsedRoundTicksAtLeast(100), new ElapsedRoundTicksAtLeast(5), new ElapsedRoundTicksAtLeast(200)));

        assertEquals(TriState.TRUE, anyOf.evaluate(viewAt(10), null));
        assertEquals(TriState.FALSE, anyOf.evaluate(viewAt(3), null));
    }

    @Test
    void rejectsOutOfRangeChildCount() {
        assertThrows(IllegalArgumentException.class, () -> new AnyOf(List.of(new ElapsedRoundTicksAtLeast(1))));
    }
}
