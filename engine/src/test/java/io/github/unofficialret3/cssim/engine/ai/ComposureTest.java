package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ComposureTest {
    private static Attributes attributes(double consistency, double composure) {
        return new Attributes(50,50,50,50,50,consistency,50,50,50,composure);
    }

    @Test void zeroPressureIsBitIdenticalAcrossComposureAndNeutralMatchesLegacyFormula() {
        for (double consistency : new double[]{0, 25.5, 50, 100}) {
            double baseline = TacticalAi.scoreNoiseSigma(attributes(consistency, 50), 0);
            for (double composure : new double[]{0, 20, 50, 80, 100})
                assertEquals(baseline, TacticalAi.scoreNoiseSigma(attributes(consistency, composure), 0));
            for (double pressure : new double[]{0, .25, .8, 1})
                assertEquals(baseline + pressure * .15,
                        TacticalAi.scoreNoiseSigma(attributes(consistency, 50), pressure));
        }
    }

    @Test void consistencyChangesInterceptAndComposureChangesOnlySlope() {
        double pressure = .75;
        for (double consistency : new double[]{0, 50, 100}) {
            double baseline = TacticalAi.scoreNoiseSigma(attributes(consistency, 50), 0);
            double low = TacticalAi.scoreNoiseSigma(attributes(consistency, 20), pressure);
            double high = TacticalAi.scoreNoiseSigma(attributes(consistency, 80), pressure);
            assertTrue(low > high);
            assertEquals(.18, low - baseline, 1e-14);
            assertEquals(.045, high - baseline, 1e-14);
            assertEquals(baseline, TacticalAi.scoreNoiseSigma(attributes(consistency, 100), pressure));
        }
        assertTrue(TacticalAi.scoreNoiseSigma(attributes(0, 100), 0)
                > TacticalAi.scoreNoiseSigma(attributes(100, 0), 0));
    }

    @Test void composureValidationAndLegacyDefaultsAreExplicit() {
        assertEquals(50, new Attributes(1,2,3,4,5,6,7).composure());
        assertEquals(50, new Attributes(1,2,3,4,5,6,7,8,9).composure());
        for (double invalid : new double[]{-1,101,Double.NaN,Double.POSITIVE_INFINITY})
            assertThrows(IllegalArgumentException.class, () -> attributes(50,invalid));
    }
}
