package io.github.unofficialret3.cssim.engine.map;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Geometry regression checks, kept in the map package to share small map fixtures. */
class SightConeTest {
    private static final Position ORIGIN = new Position(0, 0);

    /** Front, rear and cone boundaries must be distinguished without any wall present. */
    @Test
    void includesEdgesButRejectsSidesAndRear() {
        var cone = new SightCone(0, 90);
        assertTrue(cone.contains(ORIGIN, new Position(10, 0)));
        assertTrue(cone.contains(ORIGIN, new Position(10, 10)));
        assertTrue(cone.contains(ORIGIN, new Position(10, -10)));
        assertFalse(cone.contains(ORIGIN, new Position(10, 10.001)));
        assertFalse(cone.contains(ORIGIN, new Position(0, 10)));
        assertFalse(cone.contains(ORIGIN, new Position(-10, 0)));
        assertTrue(cone.contains(ORIGIN, ORIGIN));
        assertTrue(new SightCone(0, 360).contains(ORIGIN, new Position(-10, 0)));
        assertTrue(new SightCone(0, 270).contains(ORIGIN, new Position(-1, 1)));
        assertFalse(new SightCone(0, 270).contains(ORIGIN, new Position(-1, 0)));
    }

    /** Normalization and the wrap at north/east do not introduce a blind seam. */
    @Test
    void handlesWrappedFacingAndDownwardMapY() {
        assertEquals(new SightCone(350, 90), new SightCone(-10, 90));
        assertEquals(new SightCone(10, 90), new SightCone(730, 90));
        assertTrue(new SightCone(350, 40).contains(ORIGIN, new Position(10, 0)));
        assertTrue(new SightCone(90, 90).contains(ORIGIN, new Position(0, 10)));
        assertFalse(new SightCone(90, 90).contains(ORIGIN, new Position(0, -10)));
    }

    /** Obstacles still win inside the cone, including removable dynamic blockers. */
    @Test
    void composesWithStaticAndDynamicOcclusion() {
        var map = TestMaps.openMap(".....", "..#..", ".....");
        var cone = new SightCone(0, 90);
        var observer = new Position(16, 48);
        var target = new Position(144, 48);
        assertTrue(cone.contains(observer, target));
        assertFalse(cone.isVisible(map, observer, target, List.of(new StaticSightBlocker(map))));
        var open = TestMaps.openMap(".....");
        observer = new Position(16, 16);
        target = new Position(144, 16);
        assertTrue(cone.isVisible(open, observer, target, List.of(new StaticSightBlocker(open))));
        assertFalse(cone.isVisible(open, observer, target,
                List.of(new StaticSightBlocker(open), cell -> cell.x() == 2)));
        assertFalse(cone.isVisible(open, target, observer, List.of(new StaticSightBlocker(open))));
        assertTrue(new SightCone(180, 90).isVisible(open, target, observer, List.of(new StaticSightBlocker(open))));
    }

    /** Bearing uses subcell positions even when the raycast sees a single shared cell. */
    @Test
    void distinguishesTargetsWithinTheSameCell() {
        var map = TestMaps.openMap(".");
        var cone = new SightCone(0, 90);
        assertTrue(cone.isVisible(map, new Position(16, 16), new Position(20, 16), List.of()));
        assertFalse(cone.isVisible(map, new Position(16, 16), new Position(12, 16), List.of()));
    }

    /** Invalid inputs fail explicitly, including coordinates outside the grid. */
    @Test
    void rejectsInvalidAnglesAndPositions() {
        for (double width : new double[]{0, -1, 361, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> new SightCone(0, width));
        }
        assertThrows(IllegalArgumentException.class, () -> new SightCone(Double.NaN, 90));
        var cone = new SightCone(0, 90);
        var map = TestMaps.openMap(".");
        assertThrows(IllegalArgumentException.class, () -> cone.contains(ORIGIN, new Position(Double.NaN, 0)));
        assertThrows(NullPointerException.class, () -> cone.contains(null, ORIGIN));
        assertThrows(IllegalArgumentException.class, () -> cone.isVisible(map, ORIGIN, new Position(32, 0), List.of()));
        assertThrows(IllegalArgumentException.class, () -> cone.isVisible(map, new Position(-1, 0), ORIGIN, List.of()));
    }
}
