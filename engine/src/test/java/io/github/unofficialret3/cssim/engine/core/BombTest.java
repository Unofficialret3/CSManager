package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.Position;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BombTest {

    private static final PlayerId CARRIER = new PlayerId(1);
    private static final PlayerId OTHER = new PlayerId(2);
    private static final ZoneId SITE = new ZoneId("A_SITE");
    private static final GridPosition CELL = new GridPosition(5, 5);

    private static Bomb bomb(int plantTicks, int defuseTicks, int fuseTicks) {
        RoundRules rules = new RoundRules(1000, plantTicks, defuseTicks, fuseTicks, java.util.List.of(SITE));
        return new Bomb(rules, CARRIER);
    }

    @Test
    void startsCarried() {
        assertEquals(new Carried(CARRIER), bomb(1, 1, 1).state());
    }

    @Test
    void plantingCompletesAfterExactlyPlantTicks() {
        Bomb bomb = bomb(2, 1, 10);
        bomb.startPlant(CARRIER, CELL, SITE);

        bomb.advanceOneTick();
        assertInstanceOf(Planting.class, bomb.state());

        bomb.advanceOneTick();
        assertEquals(new Planted(CELL, SITE, 10), bomb.state());
    }

    @Test
    void plantedExplodesAfterExactlyFuseTicks() {
        Bomb bomb = bomb(1, 1, 2);
        bomb.startPlant(CARRIER, CELL, SITE);
        bomb.advanceOneTick(); // -> Planted(fuse=2)

        bomb.advanceOneTick();
        assertEquals(new Planted(CELL, SITE, 1), bomb.state());

        bomb.advanceOneTick();
        assertEquals(new Exploded(), bomb.state());
    }

    @Test
    void defusingCompletesAfterExactlyDefuseTicks() {
        Bomb bomb = bomb(1, 2, 100);
        bomb.startPlant(CARRIER, CELL, SITE);
        bomb.advanceOneTick(); // -> Planted
        bomb.startDefuse(OTHER);

        bomb.advanceOneTick();
        assertInstanceOf(Defusing.class, bomb.state());

        bomb.advanceOneTick();
        assertEquals(new Defused(), bomb.state());
    }

    @Test
    void defuseCompletingExactlyWhenFuseWouldExpireStillCountsAsDefused() {
        Bomb bomb = bomb(1, 2, 2);
        bomb.startPlant(CARRIER, CELL, SITE);
        bomb.advanceOneTick(); // -> Planted(fuse=2)
        bomb.startDefuse(OTHER); // -> Defusing(fuse=2, defuse=2)

        bomb.advanceOneTick(); // fuse=1, defuse=1
        bomb.advanceOneTick(); // both would hit 0 - defuse wins the tie

        assertEquals(new Defused(), bomb.state());
    }

    @Test
    void dropAndPickupCycle() {
        Bomb bomb = bomb(1, 1, 1);
        Position dropPoint = new Position(64.0, 96.0);

        bomb.drop(dropPoint);
        assertEquals(new Dropped(dropPoint), bomb.state());

        bomb.pickup(OTHER);
        assertEquals(new Carried(OTHER), bomb.state());
    }

    @Test
    void cancelPlantReturnsToCarriedByThePlanter() {
        Bomb bomb = bomb(5, 1, 1);
        bomb.startPlant(CARRIER, CELL, SITE);

        bomb.cancelPlant();

        assertEquals(new Carried(CARRIER), bomb.state());
    }

    @Test
    void cancelDefuseReturnsToPlantedWithoutLosingFuseProgress() {
        Bomb bomb = bomb(1, 5, 10);
        bomb.startPlant(CARRIER, CELL, SITE);
        bomb.advanceOneTick(); // -> Planted(fuse=10)
        bomb.startDefuse(OTHER);
        bomb.advanceOneTick(); // fuse=9, defuse=4

        bomb.cancelDefuse();

        assertEquals(new Planted(CELL, SITE, 9), bomb.state());
    }

    @Test
    void startPlantByNonCarrierThrows() {
        Bomb bomb = bomb(1, 1, 1);

        assertThrows(IllegalStateException.class, () -> bomb.startPlant(OTHER, CELL, SITE));
    }

    @Test
    void dropWhenNotCarriedThrows() {
        Bomb bomb = bomb(1, 1, 1);
        bomb.startPlant(CARRIER, CELL, SITE);

        assertThrows(IllegalStateException.class, () -> bomb.drop(new Position(0, 0)));
    }

    @Test
    void pickupWhenNotDroppedThrows() {
        assertThrows(IllegalStateException.class, () -> bomb(1, 1, 1).pickup(OTHER));
    }

    @Test
    void startDefuseWhenNotPlantedThrows() {
        assertThrows(IllegalStateException.class, () -> bomb(1, 1, 1).startDefuse(OTHER));
    }

    @Test
    void cancelPlantWhenNotPlantingThrows() {
        assertThrows(IllegalStateException.class, () -> bomb(1, 1, 1).cancelPlant());
    }

    @Test
    void cancelDefuseWhenNotDefusingThrows() {
        assertThrows(IllegalStateException.class, () -> bomb(1, 1, 1).cancelDefuse());
    }
}
