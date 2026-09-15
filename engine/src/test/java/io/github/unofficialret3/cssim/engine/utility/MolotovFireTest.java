package io.github.unofficialret3.cssim.engine.utility;

import io.github.unofficialret3.cssim.engine.map.GridPosition;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MolotovFireTest {

    private static void tick(MolotovFire fire, int times) {
        for (int i = 0; i < times; i++) {
            fire.advanceOneTick();
        }
    }

    @Test
    void doesNotBurnWhileStillFlyingOrIgniting() {
        MolotovFire fire = new MolotovFire(new GridPosition(5, 5), 5, 3, 10, 2.0);
        tick(fire, 7);

        assertFalse(fire.isBurning(new GridPosition(5, 5)));
    }

    @Test
    void burnsCenterCellOnceIgnited() {
        MolotovFire fire = new MolotovFire(new GridPosition(5, 5), 5, 3, 10, 2.0);
        tick(fire, 8);

        assertTrue(fire.isBurning(new GridPosition(5, 5)));
    }

    @Test
    void doesNotBurnOutsideRadiusEvenWhileActive() {
        MolotovFire fire = new MolotovFire(new GridPosition(5, 5), 5, 3, 10, 2.0);
        tick(fire, 8);

        assertFalse(fire.isBurning(new GridPosition(5, 8)));
    }

    @Test
    void stopsBurningOnceTheActiveWindowExpires() {
        MolotovFire fire = new MolotovFire(new GridPosition(5, 5), 5, 3, 10, 2.0);
        tick(fire, 18);

        assertFalse(fire.isBurning(new GridPosition(5, 5)));
    }

    @Test
    void justActivatedIsTrueOnlyOnTheExactIgnitionTick() {
        MolotovFire fire = new MolotovFire(new GridPosition(5, 5), 5, 3, 10, 2.0);
        tick(fire, 7);
        assertFalse(fire.justActivated());

        fire.advanceOneTick();
        assertTrue(fire.justActivated());

        fire.advanceOneTick();
        assertFalse(fire.justActivated());
    }

    @Test
    void extraCostIsZeroWhenNotBurningAndThePlaceholderConstantWhenBurning() {
        MolotovFire fire = new MolotovFire(new GridPosition(5, 5), 1, 0, 10, 2.0);

        assertEquals(0.0, fire.extraCost(new GridPosition(5, 5)), "still flying");

        fire.advanceOneTick();

        assertEquals(MolotovFire.EXTRA_PATH_COST, fire.extraCost(new GridPosition(5, 5)));
        assertEquals(0.0, fire.extraCost(new GridPosition(9, 9)));
    }

    @Test
    void damagePerTickRampsFromMinToMaxThenPlateaus() {
        assertEquals(MolotovFire.MIN_DAMAGE_PER_TICK, MolotovFire.damagePerTick(0));
        assertEquals(MolotovFire.MAX_DAMAGE_PER_TICK, MolotovFire.damagePerTick(MolotovFire.DAMAGE_RAMP_TICKS));
        assertEquals(MolotovFire.MAX_DAMAGE_PER_TICK, MolotovFire.damagePerTick(MolotovFire.DAMAGE_RAMP_TICKS + 100));

        double half = MolotovFire.damagePerTick(MolotovFire.DAMAGE_RAMP_TICKS / 2);
        assertTrue(half > MolotovFire.MIN_DAMAGE_PER_TICK && half < MolotovFire.MAX_DAMAGE_PER_TICK);
    }

    @Test
    void thrownAtComputesFlightTimeAndStillIgnitesOnceLanded() {
        GridPosition origin = new GridPosition(0, 0);
        GridPosition target = new GridPosition(10, 0);
        MolotovFire fire = MolotovFire.thrownAt(origin, target);
        int flightTicks = (int) Math.ceil(10 / GrenadeFlight.FLIGHT_SPEED_CELLS_PER_TICK);
        int ticksUntilActive = flightTicks + MolotovFire.IGNITE_TICKS;

        tick(fire, ticksUntilActive - 1);
        assertFalse(fire.isBurning(target));

        fire.advanceOneTick();
        assertTrue(fire.isBurning(target));
    }

    @Test
    void rejectsNegativeInputs() {
        assertThrows(IllegalArgumentException.class,
                () -> new MolotovFire(new GridPosition(0, 0), -1, 0, 1, 1.0));
        assertThrows(IllegalArgumentException.class,
                () -> new MolotovFire(new GridPosition(0, 0), 0, -1, 1, 1.0));
        assertThrows(IllegalArgumentException.class,
                () -> new MolotovFire(new GridPosition(0, 0), 0, 0, -1, 1.0));
        assertThrows(IllegalArgumentException.class,
                () -> new MolotovFire(new GridPosition(0, 0), 0, 0, 1, 0.0));
    }
}
