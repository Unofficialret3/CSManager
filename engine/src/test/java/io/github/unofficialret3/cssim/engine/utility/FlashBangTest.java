package io.github.unofficialret3.cssim.engine.utility;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FlashBangTest {

    @Test
    void pointBlankGetsTheFullMaxExposure() {
        FlashBang.Exposure exposure = FlashBang.exposureAt(0.0);

        assertEquals(FlashBang.MAX_FULL_BLIND_TICKS, exposure.fullBlindTicks());
        assertEquals(FlashBang.MAX_FADE_TICKS, exposure.fadeTicks());
    }

    @Test
    void atMaxEffectiveRangeExposureIsZero() {
        FlashBang.Exposure exposure = FlashBang.exposureAt(FlashBang.MAX_EFFECTIVE_RANGE_UNITS);

        assertEquals(0, exposure.fullBlindTicks());
        assertEquals(0, exposure.fadeTicks());
    }

    @Test
    void beyondMaxEffectiveRangeExposureIsStillZeroNotNegative() {
        FlashBang.Exposure exposure = FlashBang.exposureAt(FlashBang.MAX_EFFECTIVE_RANGE_UNITS * 10);

        assertEquals(0, exposure.fullBlindTicks());
        assertEquals(0, exposure.fadeTicks());
    }

    @Test
    void atHalfEffectiveRangeExposureIsHalfMax() {
        FlashBang.Exposure exposure = FlashBang.exposureAt(FlashBang.MAX_EFFECTIVE_RANGE_UNITS / 2);

        assertEquals(FlashBang.MAX_FULL_BLIND_TICKS / 2, exposure.fullBlindTicks());
        assertEquals(FlashBang.MAX_FADE_TICKS / 2, exposure.fadeTicks());
    }

    @Test
    void negativeDistanceThrows() {
        assertThrows(IllegalArgumentException.class, () -> FlashBang.exposureAt(-1.0));
    }
}
