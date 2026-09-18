package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UtilityReadinessTest {

    @Test
    void constructsWithValidInputs() {
        var readiness = new UtilityReadiness(new PlayerId(1), ReadinessStage.CALLED, 10);

        assertEquals(ReadinessStage.CALLED, readiness.stage());
        assertEquals(10, readiness.tick());
    }

    @Test
    void rejectsNegativeTick() {
        assertThrows(IllegalArgumentException.class,
                () -> new UtilityReadiness(new PlayerId(1), ReadinessStage.CALLED, -1));
    }

    @Test
    void rejectsNullThrowerOrStage() {
        assertThrows(NullPointerException.class, () -> new UtilityReadiness(null, ReadinessStage.CALLED, 0));
        assertThrows(NullPointerException.class, () -> new UtilityReadiness(new PlayerId(1), null, 0));
    }
}
