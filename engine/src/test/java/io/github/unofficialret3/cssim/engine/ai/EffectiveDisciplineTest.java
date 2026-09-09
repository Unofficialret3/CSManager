package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Attributes;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Direct tests for roadmap F6's effectiveDiscipline/disobedience-chance math. */
class EffectiveDisciplineTest {

    @Test
    void effectiveDisciplineIsUnreducedAtZeroPressure() {
        Attributes attrs = new Attributes(50, 50, 50, 50, 50, 50, 50, 80);
        assertEquals(80.0, EffectiveDiscipline.effectiveDiscipline(attrs, 0.0), 1e-9);
    }

    @Test
    void effectiveDisciplineFallsUnderPressure() {
        Attributes attrs = new Attributes(50, 50, 50, 50, 50, 50, 50, 80);
        double atMaxPressure = EffectiveDiscipline.effectiveDiscipline(attrs, 1.0);
        assertEquals(80.0 * (1 - EffectiveDiscipline.PRESSURE_SLOPE), atMaxPressure, 1e-9);
        assertTrue(atMaxPressure < 80.0, "pressure should erode Discipline, not raise it");
    }

    @Test
    void zeroPullMeansZeroDisobedienceRegardlessOfDiscipline() {
        assertEquals(0.0, EffectiveDiscipline.disobeyChance(0.0, 0.0), 1e-12);
        assertEquals(0.0, EffectiveDiscipline.disobeyChance(0.0, 100.0), 1e-12);
    }

    @Test
    void maxPullAtMaxDisciplineStaysAboveTheFloorNeverAtZero() {
        double chance = EffectiveDiscipline.disobeyChance(1.0, 100.0);
        assertEquals(EffectiveDiscipline.DISOBEY_FLOOR, chance, 1e-9);
        assertTrue(chance > 0.0, "a maximally leaning player's nature must never be hardcoded out entirely");
    }

    @Test
    void maxPullAtZeroDisciplineIsNearCertainDisobedience() {
        double chance = EffectiveDiscipline.disobeyChance(1.0, 0.0);
        assertEquals(1.0, chance, 1e-9);
    }

    @Test
    void disobedienceChanceDecreasesAsDisciplineRises() {
        double lowDiscipline = EffectiveDiscipline.disobeyChance(1.0, 20.0);
        double highDiscipline = EffectiveDiscipline.disobeyChance(1.0, 90.0);
        assertTrue(lowDiscipline > highDiscipline,
                () -> "expected low-discipline chance (" + lowDiscipline + ") > high-discipline chance (" + highDiscipline + ")");
    }
}
