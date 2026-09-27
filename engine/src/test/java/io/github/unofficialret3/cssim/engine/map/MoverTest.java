package io.github.unofficialret3.cssim.engine.map;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * B4: speed, path-following, collision (satisfied by construction — see {@link Mover}'s
 * class doc). cellSize is 32 throughout (from {@link TestMaps#openMap}), and test speeds
 * are chosen so every expected position is an exact double, not a rounded approximation.
 */
class MoverTest {

    @Test
    void skipsRedundantStartWaypointAndReachesNextWaypointExactly() {
        GridMap map = TestMaps.openMap("...", "...", "...");
        // 320 units/sec * 100ms = 32.0 units per tick - exactly one cell width.
        Mover mover = new Mover(map, map.cellCenter(new GridPosition(0, 0)), 320.0);
        mover.followPath(List.of(new GridPosition(0, 0), new GridPosition(1, 0)));

        mover.advanceOneTick();

        assertEquals(map.cellCenter(new GridPosition(1, 0)), mover.position());
        assertFalse(mover.isMoving());
    }

    @Test
    void movesPartiallyTowardWaypointWhenSpeedIsInsufficient() {
        GridMap map = TestMaps.openMap("...", "...", "...");
        // 160 units/sec * 100ms = 16.0 units per tick - half a cell width.
        Mover mover = new Mover(map, map.cellCenter(new GridPosition(0, 0)), 160.0);
        mover.followPath(List.of(new GridPosition(0, 0), new GridPosition(1, 0)));

        mover.advanceOneTick();

        assertEquals(new Position(32.0, 16.0), mover.position());
        assertTrue(mover.isMoving());
    }

    @Test
    void cascadesThroughMultipleWaypointsInOneTickAndStopsExactlyAtTheFinalOne() {
        GridMap map = TestMaps.openMap("...", "...", "...");
        // Far more distance budget than the whole path needs.
        Mover mover = new Mover(map, map.cellCenter(new GridPosition(0, 0)), 32_000.0);
        mover.followPath(List.of(
                new GridPosition(0, 0), new GridPosition(1, 0), new GridPosition(2, 0)));

        mover.advanceOneTick();

        assertEquals(map.cellCenter(new GridPosition(2, 0)), mover.position());
        assertFalse(mover.isMoving());
    }

    @Test
    void advanceOneTickAfterPathCompleteIsANoOp() {
        GridMap map = TestMaps.openMap("...", "...", "...");
        Mover mover = new Mover(map, map.cellCenter(new GridPosition(0, 0)), 32_000.0);
        mover.followPath(List.of(new GridPosition(0, 0), new GridPosition(1, 0)));
        mover.advanceOneTick();
        Position finished = mover.position();

        mover.advanceOneTick();

        assertEquals(finished, mover.position());
        assertFalse(mover.isMoving());
    }

    @Test
    void reachesADiagonalWaypointExactly() {
        GridMap map = TestMaps.openMap("...", "...", "...");
        Mover mover = new Mover(map, map.cellCenter(new GridPosition(0, 0)), 32_000.0);
        mover.followPath(List.of(new GridPosition(0, 0), new GridPosition(1, 1)));

        mover.advanceOneTick();

        assertEquals(map.cellCenter(new GridPosition(1, 1)), mover.position());
        assertFalse(mover.isMoving());
    }
    @Test
    void routeReadsAreBoundedImmutableAndFollowActualWaypointProgress() {
        var map=TestMaps.openMap("....");
        var mover=new Mover(map,map.cellCenter(new GridPosition(0,0)),160);
        var path=List.of(new GridPosition(0,0),new GridPosition(1,0),new GridPosition(2,0),new GridPosition(3,0));
        mover.followPath(path);
        var before=mover.remainingRoute(2);
        assertEquals(path.subList(0,2),before);
        org.junit.jupiter.api.Assertions.assertThrows(UnsupportedOperationException.class,()->before.clear());
        assertEquals(java.util.Optional.of(new GridPosition(3,0)),mover.destination());
        assertEquals(4,mover.remainingWaypointCount());
        mover.advanceOneTick();
        assertEquals(List.of(new GridPosition(1,0),new GridPosition(2,0)),mover.remainingRoute(2));
        assertEquals(path.subList(0,2),before);
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,()->mover.remainingRoute(-1));
        for(int i=0;i<10;i++)mover.advanceOneTick();
        assertTrue(mover.remainingRoute(2).isEmpty());
        assertTrue(mover.destination().isEmpty());
    }
}
