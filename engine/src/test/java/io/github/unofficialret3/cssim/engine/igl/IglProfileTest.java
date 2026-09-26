package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.tactics.TacticArchetype;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class IglProfileTest {

    @Test
    void neutralHasNoPreferencesAndZeroLeanRates() {
        assertEquals(List.of(), IglProfile.NEUTRAL.tagPreferenceOrder());
        assertEquals(0.0, IglProfile.NEUTRAL.riskTolerance());
        assertEquals(0.0, IglProfile.NEUTRAL.adaptability());
    }

    @Test
    void acceptsAPartialRanking() {
        IglProfile profile = new IglProfile(List.of(TacticArchetype.RUSH, TacticArchetype.MID_CONTROL), 0.5, 0.5);

        assertEquals(List.of(TacticArchetype.RUSH, TacticArchetype.MID_CONTROL), profile.tagPreferenceOrder());
    }

    @Test
    void rejectsADuplicateTagInThePreferenceOrder() {
        assertThrows(IllegalArgumentException.class,
                () -> new IglProfile(List.of(TacticArchetype.RUSH, TacticArchetype.RUSH), 0, 0));
    }

    @Test
    void rejectsOutOfRangeRiskTolerance() {
        assertThrows(IllegalArgumentException.class, () -> new IglProfile(List.of(), 1.5, 0));
        assertThrows(IllegalArgumentException.class, () -> new IglProfile(List.of(), -1.5, 0));
        assertThrows(IllegalArgumentException.class, () -> new IglProfile(List.of(), Double.NaN, 0));
    }

    @Test
    void rejectsOutOfRangeAdaptability() {
        assertThrows(IllegalArgumentException.class, () -> new IglProfile(List.of(), 0, 1.5));
        assertThrows(IllegalArgumentException.class, () -> new IglProfile(List.of(), 0, -0.1));
        assertThrows(IllegalArgumentException.class, () -> new IglProfile(List.of(), 0, Double.NaN));
    }

    @Test
    void rejectsANullTagPreferenceOrder() {
        assertThrows(NullPointerException.class, () -> new IglProfile(null, 0, 0));
    }

    @Test
    void defensivelyCopiesTheOrderList() {
        var mutable = new java.util.ArrayList<TacticArchetype>();
        mutable.add(TacticArchetype.RUSH);
        IglProfile profile = new IglProfile(mutable, 0, 0);

        mutable.add(TacticArchetype.SPLIT);

        assertEquals(List.of(TacticArchetype.RUSH), profile.tagPreferenceOrder());
    }

    @Test
    void patienceDefaultsToNeutralOnTheThreeArgConstructor() {
        IglProfile profile = new IglProfile(List.of(), 0.0, 0.0);
        assertEquals(0.5, profile.patience());
    }

    @Test
    void fourArgConstructorSetsPatienceExplicitly() {
        IglProfile profile = new IglProfile(List.of(), 0.0, 0.0, 0.9);
        assertEquals(0.9, profile.patience());
    }

    @Test
    void patienceOutOfRangeThrows() {
        assertThrows(IllegalArgumentException.class, () -> new IglProfile(List.of(), 0.0, 0.0, 1.5));
        assertThrows(IllegalArgumentException.class, () -> new IglProfile(List.of(), 0.0, 0.0, -0.1));
    }

    @Test
    void neutralHasMidRangePatience() {
        assertEquals(0.5, IglProfile.NEUTRAL.patience());
    }
}
