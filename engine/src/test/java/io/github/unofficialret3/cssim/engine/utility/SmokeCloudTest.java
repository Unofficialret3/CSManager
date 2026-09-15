package io.github.unofficialret3.cssim.engine.utility;

import io.github.unofficialret3.cssim.engine.map.GridPosition;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SmokeCloudTest {

    private static void tick(SmokeCloud smoke, int times) {
        for (int i = 0; i < times; i++) {
            smoke.advanceOneTick();
        }
    }

    @Test
    void doesNotBlockWhileStillFlying() {
        SmokeCloud smoke = new SmokeCloud(new GridPosition(5, 5), 5, 3, 10, 2.0);
        tick(smoke, 4);

        assertFalse(smoke.isBlocked(new GridPosition(5, 5)));
    }

    @Test
    void doesNotBlockWhileBlooming() {
        SmokeCloud smoke = new SmokeCloud(new GridPosition(5, 5), 5, 3, 10, 2.0);
        tick(smoke, 7);

        assertFalse(smoke.isBlocked(new GridPosition(5, 5)));
    }

    @Test
    void blocksCenterCellOnceFullyBloomed() {
        SmokeCloud smoke = new SmokeCloud(new GridPosition(5, 5), 5, 3, 10, 2.0);
        tick(smoke, 8);

        assertTrue(smoke.isBlocked(new GridPosition(5, 5)));
    }

    @Test
    void blocksCellWithinRadiusOnceActive() {
        SmokeCloud smoke = new SmokeCloud(new GridPosition(5, 5), 5, 3, 10, 4.5);
        tick(smoke, 8);

        assertTrue(smoke.isBlocked(new GridPosition(9, 7)));
    }

    @Test
    void doesNotBlockCellOutsideRadiusEvenWhileActive() {
        SmokeCloud smoke = new SmokeCloud(new GridPosition(5, 5), 5, 3, 10, 4.5);
        tick(smoke, 8);

        assertFalse(smoke.isBlocked(new GridPosition(9, 8)));
    }

    @Test
    void stillBlocksOnTheLastActiveTick() {
        SmokeCloud smoke = new SmokeCloud(new GridPosition(5, 5), 5, 3, 10, 2.0);
        tick(smoke, 17);

        assertTrue(smoke.isBlocked(new GridPosition(5, 5)));
    }

    @Test
    void stopsBlockingOnceTheActiveWindowExpires() {
        SmokeCloud smoke = new SmokeCloud(new GridPosition(5, 5), 5, 3, 10, 2.0);
        tick(smoke, 18);

        assertFalse(smoke.isBlocked(new GridPosition(5, 5)));
    }

    @Test
    void thrownAtComputesFlightTimeFromDistanceAndStillBlocksOnceLanded() {
        GridPosition origin = new GridPosition(0, 0);
        GridPosition target = new GridPosition(10, 0);
        SmokeCloud smoke = SmokeCloud.thrownAt(origin, target);
        int flightTicks = (int) Math.ceil(10 / GrenadeFlight.FLIGHT_SPEED_CELLS_PER_TICK);
        int ticksUntilActive = flightTicks + SmokeCloud.BLOOM_TICKS;

        tick(smoke, ticksUntilActive - 1);
        assertFalse(smoke.isBlocked(target));

        smoke.advanceOneTick();
        assertTrue(smoke.isBlocked(target));
    }

    @Test
    void rejectsNegativeFlightTicks() {
        assertThrows(IllegalArgumentException.class,
                () -> new SmokeCloud(new GridPosition(0, 0), -1, 0, 1, 1.0));
    }

    @Test
    void rejectsNegativeBloomTicks() {
        assertThrows(IllegalArgumentException.class,
                () -> new SmokeCloud(new GridPosition(0, 0), 0, -1, 1, 1.0));
    }

    @Test
    void rejectsNegativeActiveTicks() {
        assertThrows(IllegalArgumentException.class,
                () -> new SmokeCloud(new GridPosition(0, 0), 0, 0, -1, 1.0));
    }

    @Test
    void rejectsNonPositiveRadius() {
        assertThrows(IllegalArgumentException.class,
                () -> new SmokeCloud(new GridPosition(0, 0), 0, 0, 1, 0.0));
    }

    @Test
    void justActivatedIsFalseWhileStillFlyingOrBlooming() {
        SmokeCloud smoke = new SmokeCloud(new GridPosition(5, 5), 5, 3, 10, 2.0);
        tick(smoke, 7);

        assertFalse(smoke.justActivated());
    }

    @Test
    void justActivatedIsTrueOnlyOnTheExactTickItBecomesActive() {
        SmokeCloud smoke = new SmokeCloud(new GridPosition(5, 5), 5, 3, 10, 2.0);
        tick(smoke, 7);

        smoke.advanceOneTick(); // elapsed == 8 == flightTicks + bloomTicks
        assertTrue(smoke.justActivated());

        smoke.advanceOneTick();
        assertFalse(smoke.justActivated(), "only true for the one tick of the transition");
    }

    @Test
    void thrownAtAThrowersOwnFeetStillTakesAtLeastOneFlightTick() {
        GridPosition samePoint = new GridPosition(3, 3);
        SmokeCloud smoke = SmokeCloud.thrownAt(samePoint, samePoint);
        int ticksUntilActive = 1 + SmokeCloud.BLOOM_TICKS;

        tick(smoke, ticksUntilActive - 1);
        assertFalse(smoke.isBlocked(samePoint));

        smoke.advanceOneTick();
        assertTrue(smoke.isBlocked(samePoint));
    }
}
