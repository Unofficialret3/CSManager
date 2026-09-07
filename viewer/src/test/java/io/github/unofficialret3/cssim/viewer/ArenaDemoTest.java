package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.engine.map.Position;
import io.github.unofficialret3.cssim.engine.map.StaticSightBlocker;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Headless integration checks for the viewer's demo fixture. */
class ArenaDemoTest {
    /** Verifies step semantics, patrol reversals, map collision and reproducibility together. */
    @Test
    void tenPlayersKeepMovingDeterministicallyOnWalkableCells() throws IOException {
        var map = ArenaDemo.loadMap();
        var first = new ArenaDemo(map);
        var second = new ArenaDemo(map);
        List<Position> initial = new ArrayList<>();
        for (int id = 0; id < 10; id++) initial.add(first.position(id));
        assertEquals(0, first.tick());
        for (int tick = 1; tick <= 600; tick++) {
            first.step();
            second.step();
            assertEquals(tick, first.tick());
            for (int id = 0; id < 10; id++) {
                assertEquals(first.position(id), second.position(id));
                assertEquals(first.cone(id), second.cone(id));
                assertTrue(map.cellAt(first.cell(id).x(), first.cell(id).y()).walkable());
                if (tick == 1) assertNotEquals(initial.get(id), first.position(id));
            }
        }
        for (int id = 0; id < 10; id++) initial.set(id, first.position(id));
        first.step();
        for (int id = 0; id < 10; id++) assertNotEquals(initial.get(id), first.position(id));
    }

    /** Facing can change without reversing movement, and FOV changes do not advance time. */
    @Test
    void gazeAndFieldOfViewAreIndependentOfMovement() throws IOException {
        var demo = new ArenaDemo(ArenaDemo.loadMap());
        assertTrue(demo.visible(0, 5));
        assertFalse(demo.visible(5, 0));
        for (int i = 0; i < 39; i++) demo.step();
        var before = demo.position(0);
        var facing = demo.cone(0).facingDegrees();
        demo.step();
        assertTrue(demo.position(0).x() > before.x());
        assertNotEquals(facing, demo.cone(0).facingDegrees());
        assertFalse(demo.visible(0, 5));
        var position = demo.position(0);
        demo.setFieldOfView(60);
        assertEquals(60, demo.cone(0).fieldOfViewDegrees());
        assertEquals(position, demo.position(0));
        assertEquals(40, demo.tick());
        assertThrows(IllegalArgumentException.class, () -> demo.setFieldOfView(0));
        assertEquals(60, demo.cone(0).fieldOfViewDegrees());
    }

    /** Checks both blocked and open rays and preserves the engine's directed LOS semantics. */
    @Test
    void visibilityTracksEngineRaycastsAsPlayersMove() throws IOException {
        var demo = new ArenaDemo(ArenaDemo.loadMap());
        var blockers = List.of(new StaticSightBlocker(demo.map()));
        boolean open = false;
        boolean blocked = false;
        for (int tick = 0; tick < 150; tick++) {
            for (int a = 0; a < 10; a++) {
                assertFalse(demo.visible(a, a));
                for (int b = 0; b < 10; b++) {
                    if (a == b) continue;
                    boolean expected = demo.cone(a).isVisible(demo.map(), demo.position(a), demo.position(b), List.copyOf(blockers));
                    assertEquals(expected, demo.visible(a, b));
                    open |= expected;
                    blocked |= !expected;
                }
            }
            demo.step();
        }
        assertTrue(open);
        assertTrue(blocked);
    }
}
