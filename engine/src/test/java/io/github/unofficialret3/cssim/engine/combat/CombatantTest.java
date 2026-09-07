package io.github.unofficialret3.cssim.engine.combat;

import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.engine.core.Side;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;

class CombatantTest {

    private static WeaponDefinition weapon() {
        return new WeaponDefinition(
                "test_weapon", "Test Weapon", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0,
                30, 0.7, 0.97, 4.0, 600);
    }

    @Test
    void negativeDistanceThrows() {
        assertThrows(IllegalArgumentException.class,
                () -> new Combatant(Attributes.AVERAGE, weapon(), -1, MovementState.STANDING, 0.5, false));
    }

    @Test
    void expectationBelowZeroThrows() {
        assertThrows(IllegalArgumentException.class,
                () -> new Combatant(Attributes.AVERAGE, weapon(), 0, MovementState.STANDING, -0.01, false));
    }

    @Test
    void expectationAboveOneThrows() {
        assertThrows(IllegalArgumentException.class,
                () -> new Combatant(Attributes.AVERAGE, weapon(), 0, MovementState.STANDING, 1.01, false));
    }

    @Test
    void nullAttributesThrows() {
        assertThrows(NullPointerException.class,
                () -> new Combatant(null, weapon(), 0, MovementState.STANDING, 0.5, false));
    }
}
