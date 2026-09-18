package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AllOfTest {

    private static RestrictedRoundView viewAt(int tick) {
        return new RestrictedRoundView(Side.T, tick, 50, BombStateSummary.NOT_PLANTED, List.of(), List.of());
    }

    @Test
    void trueOnlyWhenEveryChildIsTrue() {
        var allOf = new AllOf(List.of(new ElapsedRoundTicksAtLeast(10), new ElapsedRoundTicksAtLeast(5)));

        assertEquals(TriState.TRUE, allOf.evaluate(viewAt(10), null));
        assertEquals(TriState.FALSE, allOf.evaluate(viewAt(7), null));
    }

    @Test
    void unknownPropagatesWhenNoChildIsFalse() {
        var allOf = new AllOf(List.of(
                new EnemyConfidenceInZoneAtLeast(new io.github.unofficialret3.cssim.engine.map.ZoneId("A_SITE"), 0.5),
                new ElapsedRoundTicksAtLeast(0)));

        assertEquals(TriState.UNKNOWN, allOf.evaluate(viewAt(10), null));
    }

    @Test
    void trueOnlyWhenAllThreeChildrenAreTrue() {
        var allOf = new AllOf(List.of(
                new ElapsedRoundTicksAtLeast(10), new ElapsedRoundTicksAtLeast(5), new ElapsedRoundTicksAtLeast(0)));

        assertEquals(TriState.TRUE, allOf.evaluate(viewAt(10), null));
        assertEquals(TriState.FALSE, allOf.evaluate(viewAt(3), null));
    }

    @Test
    void rejectsOutOfRangeChildCount() {
        assertThrows(IllegalArgumentException.class, () -> new AllOf(List.of(new ElapsedRoundTicksAtLeast(1))));
        assertThrows(IllegalArgumentException.class, () -> new AllOf(List.of(
                new ElapsedRoundTicksAtLeast(1), new ElapsedRoundTicksAtLeast(1), new ElapsedRoundTicksAtLeast(1),
                new ElapsedRoundTicksAtLeast(1), new ElapsedRoundTicksAtLeast(1))));
    }
}
